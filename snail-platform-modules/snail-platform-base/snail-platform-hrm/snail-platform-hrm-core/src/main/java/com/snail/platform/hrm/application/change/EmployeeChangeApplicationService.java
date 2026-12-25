package com.snail.platform.hrm.application.change;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.error.SnailException;
import com.snail.platform.framework.security.permission.PermissionChecker;
import com.snail.platform.hrm.api.dto.change.EmployeeChangeResult;
import com.snail.platform.hrm.api.dto.change.OffboardRequest;
import com.snail.platform.hrm.api.dto.change.OnboardRequest;
import com.snail.platform.hrm.api.dto.change.RegularizeRequest;
import com.snail.platform.hrm.api.dto.change.RehireRequest;
import com.snail.platform.hrm.api.dto.change.TransferRequest;
import com.snail.platform.hrm.api.enums.change.ChangeType;
import com.snail.platform.hrm.api.enums.common.EnableStatus;
import com.snail.platform.hrm.api.enums.employee.EmploymentStatus;
import com.snail.platform.hrm.api.enums.employee.EmploymentType;
import com.snail.platform.hrm.api.enums.organization.OrganizationType;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import com.snail.platform.hrm.api.event.employee.EmployeeMovementPayload;
import com.snail.platform.hrm.api.event.HrmEventTypes;
import com.snail.platform.hrm.config.BusinessDateProvider;
import com.snail.platform.hrm.config.HrmAuditContext;
import com.snail.platform.hrm.config.HrmTenantContext;
import com.snail.platform.hrm.config.HrmTransactions;
import com.snail.platform.hrm.domain.employee.AssignmentPolicy;
import com.snail.platform.hrm.domain.employee.EmploymentPolicy;
import com.snail.platform.hrm.domain.common.HrmInputPolicy;
import com.snail.platform.hrm.domain.employee.ProfileInputPolicy;
import com.snail.platform.hrm.infrastructure.event.HrmEventPublisher;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistence;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistenceErrors;
import com.snail.platform.hrm.infrastructure.persistence.mapper.employee.AssignmentMapper;
import com.snail.platform.hrm.infrastructure.persistence.mapper.change.EmployeeChangeMapper;
import com.snail.platform.hrm.infrastructure.persistence.mapper.employee.EmployeeMapper;
import com.snail.platform.hrm.infrastructure.persistence.mapper.employee.EmployeeProfileMapper;
import com.snail.platform.hrm.infrastructure.persistence.mapper.employee.EmploymentMapper;
import com.snail.platform.hrm.infrastructure.persistence.mapper.organization.OrganizationMapper;
import com.snail.platform.hrm.infrastructure.persistence.mapper.position.PositionMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.AssignmentPo;
import com.snail.platform.hrm.infrastructure.persistence.po.change.EmployeeChangePo;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.EmployeePo;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.EmployeeProfilePo;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.EmploymentPo;
import com.snail.platform.hrm.infrastructure.persistence.po.organization.OrganizationPo;
import com.snail.platform.hrm.infrastructure.persistence.po.position.PositionPo;
import com.snail.platform.hrm.infrastructure.security.HrmCryptoService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 已生效人事异动应用服务：入职、再次入职、转正、调动、离职统一走员工行锁、幂等重放、同日限制与事务内事件。
 */
@Service
public class EmployeeChangeApplicationService {

    /** 入职内嵌敏感资料写入所需独立权限。 */
    private static final String PERMISSION_PROFILE_UPDATE = "hrm:employee-profile:update";
    /** 幂等键并发插入冲突后的最大尝试次数。 */
    private static final int MAX_DUPLICATE_ATTEMPTS = 3;

    /** HRM Mapper 获取入口。 */
    private final HrmPersistence persistence;
    /** HRM 模块事务入口。 */
    private final HrmTransactions transactions;
    /** 可信租户上下文。 */
    private final HrmTenantContext tenantContext;
    /** 可信审计上下文。 */
    private final HrmAuditContext audit;
    /** 业务日期提供者。 */
    private final BusinessDateProvider dates;
    /** 领域事件发布适配。 */
    private final HrmEventPublisher events;
    /** 证件号加解密组件。 */
    private final HrmCryptoService crypto;
    /** 功能权限检查器提供者。 */
    private final ObjectProvider<PermissionChecker> permissionCheckers;

    /**
     * 创建异动应用服务。
     *
     * @param persistence Mapper 入口
     * @param transactions 模块事务入口
     * @param tenantContext 可信租户上下文
     * @param audit 可信审计上下文
     * @param dates 业务日期提供者
     * @param events 事件发布适配
     * @param crypto 证件号加解密组件
     * @param permissionCheckers 功能权限检查器
     */
    public EmployeeChangeApplicationService(HrmPersistence persistence, HrmTransactions transactions,
                                            HrmTenantContext tenantContext, HrmAuditContext audit,
                                            BusinessDateProvider dates, HrmEventPublisher events,
                                            HrmCryptoService crypto,
                                            ObjectProvider<PermissionChecker> permissionCheckers) {
        this.persistence = persistence;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.audit = audit;
        this.dates = dates;
        this.events = events;
        this.crypto = crypto;
        this.permissionCheckers = permissionCheckers;
    }

    /**
     * 首次入职：即时生效、新建员工/雇佣/主任职/异动流水，同事务发布 onboarded 事件。
     *
     * @param idempotencyKey 请求头 Idempotency-Key
     * @param request 入职请求
     * @return 异动结果（replayed=false 表示首次成功）
     */
    public EmployeeChangeResult onboard(String idempotencyKey, OnboardRequest request) {
        String requestId = HrmInputPolicy.requireIdempotencyKey(idempotencyKey);
        require(request != null && request.effectiveDate() != null && request.employeeNo() != null
                && request.name() != null && request.legalEntityId() != null && request.orgId() != null
                && request.positionId() != null && request.employmentType() != null);
        return executeWithDuplicateRecovery(() -> transactions.execute(() -> doOnboard(requestId, request)));
    }

    /**
     * 再次入职：复用既有员工主体/工号，新建雇佣与主任职，同事务发布 rehired 事件。
     *
     * @param idempotencyKey 请求头 Idempotency-Key
     * @param request 再次入职请求
     * @return 异动结果
     */
    public EmployeeChangeResult rehire(String idempotencyKey, RehireRequest request) {
        String requestId = HrmInputPolicy.requireIdempotencyKey(idempotencyKey);
        require(request != null && request.employeeId() != null && request.effectiveDate() != null
                && request.legalEntityId() != null && request.orgId() != null
                && request.positionId() != null && request.employmentType() != null);
        return executeWithDuplicateRecovery(() -> transactions.execute(() -> doRehire(requestId, request)));
    }

    /**
     * 转正：仅 PROBATION → ACTIVE，保留原试用计划结束日，同事务发布 regularized 事件。
     *
     * @param idempotencyKey 请求头 Idempotency-Key
     * @param request 转正请求
     * @return 异动结果
     */
    public EmployeeChangeResult regularize(String idempotencyKey, RegularizeRequest request) {
        String requestId = HrmInputPolicy.requireIdempotencyKey(idempotencyKey);
        require(request != null && request.employeeId() != null && request.effectiveDate() != null);
        return executeWithDuplicateRecovery(() -> transactions.execute(() -> doRegularize(requestId, request)));
    }

    /**
     * 调动：同法人关闭旧主任职新建主任职；跨法人同时结束旧雇佣并新建雇佣；同事务发布 transferred 事件。
     *
     * @param idempotencyKey 请求头 Idempotency-Key
     * @param request 调动请求
     * @return 异动结果
     */
    public EmployeeChangeResult transfer(String idempotencyKey, TransferRequest request) {
        String requestId = HrmInputPolicy.requireIdempotencyKey(idempotencyKey);
        require(request != null && request.getEmployeeId() != null && request.getEffectiveDate() != null
                && request.getTargetLegalEntityId() != null && request.getTargetOrgId() != null
                && request.getTargetPositionId() != null && request.isReportToAssignmentIdProvided());
        return executeWithDuplicateRecovery(() -> transactions.execute(() -> doTransfer(requestId, request)));
    }

    /**
     * 离职：最后工作日等于业务日，结束日/流水生效日为次日，关闭全部当前任职，同事务发布 offboarded 事件。
     *
     * @param idempotencyKey 请求头 Idempotency-Key
     * @param request 离职请求
     * @return 异动结果（effectiveDate 为雇佣结束日）
     */
    public EmployeeChangeResult offboard(String idempotencyKey, OffboardRequest request) {
        String requestId = HrmInputPolicy.requireIdempotencyKey(idempotencyKey);
        require(request != null && request.employeeId() != null && request.lastWorkingDate() != null);
        return executeWithDuplicateRecovery(() -> transactions.execute(() -> doOffboard(requestId, request)));
    }

    /**
     * 首次入职事务内实现：校验目标与经理，创建员工/雇佣/主任职/流水并发布 onboarded 事件。
     *
     * <p>先按幂等键检查是否已有成功流水并尝试重放；首次执行时依次完成业务日期校验、输入规范化、
     * 工号唯一性检查、目标组织/岗位锁与汇报经理校验，再写入员工、可选敏感资料、雇佣、主任职与异动流水，
     * 最后在同一事务内发布 onboarded 事件。</p>
     *
     * @param requestId 已校验的幂等键请求 ID
     * @param request 入职请求
     * @return 异动结果；首次成功时 replayed=false
     */
    private EmployeeChangeResult doOnboard(String requestId, OnboardRequest request) {
        long tenantId = tenantContext.requireTenantId();
        EmployeeChangeMapper changeMapper = persistence.mapper(EmployeeChangeMapper.class);
        // 幂等优先：同 requestId 已成功时校验请求意图，一致则返回首次结果，不一致则报幂等冲突。
        EmployeeChangePo existing = changeMapper.selectByRequestId(tenantId, requestId);
        if (existing != null) {
            return replay(tenantId, existing, ChangeType.ONBOARD, false,
                    (employee, ctx) -> matchesOnboard(employee, ctx, request));
        }
        EmployeeMapper employeeMapper = persistence.mapper(EmployeeMapper.class);
        LocalDate today = dates.today();
        // 入职即时生效：请求生效日必须等于服务端业务日。
        require(today.equals(request.effectiveDate()), HrmErrorCode.CHANGE_INVALID_DATE);
        String employeeNo = HrmInputPolicy.normalizeEmployeeNo(request.employeeNo());
        String name = HrmInputPolicy.normalizeEmployeeName(request.name());
        String reason = HrmInputPolicy.normalizeReasonCode(request.reasonCode());
        String remark = HrmInputPolicy.normalizeRemark(request.remark());
        EmploymentPolicy.validateProbationEndDate(today, request.probationEndDate());
        // 敏感资料随入职写入时需独立资料更新权限，并先完成规范化再落库加密。
        ProfileInputPolicy.NormalizedProfile profile = null;
        if (request.profile() != null) {
            requireProfileUpdatePermission();
            profile = ProfileInputPolicy.normalize(request.profile());
        }
        if (employeeMapper.selectByEmployeeNo(tenantId, employeeNo) != null) {
            throw new BizException(HrmErrorCode.EMPLOYEE_NO_EXISTS);
        }
        // 组织按 ID 升序、岗位随后加锁，避免并发停用与新建引用交错。
        validateAndLockTarget(tenantId, request.legalEntityId(), request.orgId(), request.positionId());
        validateManager(tenantId, request.reportToAssignmentId(), today, null);

        // 写入员工自然人主档；唯一键冲突同样映射为工号已存在。
        EmployeePo employee = new EmployeePo();
        employee.setTenantId(tenantId);
        employee.setEmployeeNo(employeeNo);
        employee.setName(name);
        try {
            employeeMapper.insert(employee);
        } catch (DuplicateKeyException ex) {
            throw new BizException(HrmErrorCode.EMPLOYEE_NO_EXISTS);
        }
        if (profile != null && profile.hasAny()) {
            insertProfile(tenantId, employee.getId(), profile);
        }
        // 按试用期结束日决定初始雇佣状态，并创建雇佣与主任职。
        EmploymentStatus initialStatus = EmploymentPolicy.initialStatus(request.probationEndDate());
        EmploymentPo employment = newEmployment(tenantId, employee.getId(), request.legalEntityId(),
                request.employmentType(), initialStatus, request.probationEndDate(), today);
        persistence.mapper(EmploymentMapper.class).insert(employment);
        AssignmentPo assignment = newAssignment(tenantId, employee.getId(), employment.getId(),
                request.orgId(), request.positionId(), request.reportToAssignmentId(), today);
        persistence.mapper(AssignmentMapper.class).insert(assignment);

        // 追加只追加的异动流水（requestId 唯一键保证幂等），随后发布事件。
        EmployeeChangePo change = newChange(tenantId, employee.getId(), ChangeType.ONBOARD, today, requestId,
                null, employment.getId(), null, assignment.getId(), initialStatus, reason, remark);
        insertChangeOrThrowDuplicate(change);
        Instant occurredAt = occurrenceInstant(change);
        publishMovement(HrmEventTypes.EMPLOYEE_ONBOARDED, tenantId, employee, change, false,
                request.employmentType(), request.legalEntityId(), request.orgId(), request.positionId(),
                request.reportToAssignmentId(), occurredAt);
        return buildResult(change, employee, false, false);
    }

    /**
     * 再次入职事务内实现：确认历史雇佣均已结束，新建雇佣与主任职并发布 rehired 事件。
     *
     * <p>先锁定员工主行并按幂等键重放；首次执行时校验员工不存在未结束雇佣/任职、
     * 目标组织与岗位可用且无同日异动，再新建雇佣与主任职并追加流水。</p>
     *
     * @param requestId 已校验的幂等键请求 ID
     * @param request 再次入职请求
     * @return 异动结果；首次成功时 replayed=false
     */
    private EmployeeChangeResult doRehire(String requestId, RehireRequest request) {
        long tenantId = tenantContext.requireTenantId();
        EmployeePo employee = lockEmployeeOrConflict(tenantId, request.employeeId(), requestId);
        EmployeeChangeMapper changeMapper = persistence.mapper(EmployeeChangeMapper.class);
        // 幂等优先：已成功流水按 requestId 重放，并与再次入职接口意图比对。
        EmployeeChangePo existing = changeMapper.selectByRequestId(tenantId, requestId);
        if (existing != null) {
            return replay(tenantId, existing, ChangeType.ONBOARD, true,
                    (replayedEmployee, ctx) -> matchesRehire(replayedEmployee, ctx, request));
        }
        LocalDate today = dates.today();
        require(today.equals(request.effectiveDate()), HrmErrorCode.CHANGE_INVALID_DATE);
        String reason = HrmInputPolicy.normalizeReasonCode(request.reasonCode());
        String remark = HrmInputPolicy.normalizeRemark(request.remark());
        EmploymentPolicy.validateProbationEndDate(today, request.probationEndDate());
        EmploymentMapper employmentMapper = persistence.mapper(EmploymentMapper.class);
        AssignmentMapper assignmentMapper = persistence.mapper(AssignmentMapper.class);
        // 锁员工全部雇佣与任职，确认历史记录均已结束才允许再次入职。
        List<EmploymentPo> employments = employmentMapper.selectByEmployeeIdForUpdate(tenantId, employee.getId());
        List<AssignmentPo> assignments = assignmentMapper.selectByEmployeeIdForUpdate(tenantId, employee.getId());
        if (employments.isEmpty()) {
            throw new BizException(HrmErrorCode.EMPLOYEE_NOT_REHIRABLE);
        }
        for (EmploymentPo item : employments) {
            if (item.getEndDate() == null
                    || !EmploymentStatus.LEFT.name().equals(item.getEmploymentStatus())) {
                throw new BizException(HrmErrorCode.EMPLOYEE_NOT_REHIRABLE);
            }
        }
        for (AssignmentPo item : assignments) {
            if (item.getValidTo() == null) {
                throw new BizException(HrmErrorCode.EMPLOYEE_NOT_REHIRABLE);
            }
        }
        rejectSameDayChange(tenantId, employee.getId(), List.of(today));
        validateAndLockTarget(tenantId, request.legalEntityId(), request.orgId(), request.positionId());
        validateManager(tenantId, request.reportToAssignmentId(), today, null);

        // 新建雇佣与主任职，并追加异动流水、发布 rehired 事件。
        EmploymentStatus initialStatus = EmploymentPolicy.initialStatus(request.probationEndDate());
        EmploymentPo employment = newEmployment(tenantId, employee.getId(), request.legalEntityId(),
                request.employmentType(), initialStatus, request.probationEndDate(), today);
        employmentMapper.insert(employment);
        AssignmentPo assignment = newAssignment(tenantId, employee.getId(), employment.getId(),
                request.orgId(), request.positionId(), request.reportToAssignmentId(), today);
        assignmentMapper.insert(assignment);

        EmployeeChangePo change = newChange(tenantId, employee.getId(), ChangeType.ONBOARD, today, requestId,
                null, employment.getId(), null, assignment.getId(), initialStatus, reason, remark);
        insertChangeOrThrowDuplicate(change);
        Instant occurredAt = occurrenceInstant(change);
        publishMovement(HrmEventTypes.EMPLOYEE_REHIRED, tenantId, employee, change, true,
                request.employmentType(), request.legalEntityId(), request.orgId(), request.positionId(),
                request.reportToAssignmentId(), occurredAt);
        return buildResult(change, employee, true, false);
    }

    /**
     * 转正事务内实现：校验试用状态与主任职，更新雇佣为 ACTIVE 并发布 regularized 事件。
     *
     * @param requestId 已校验的幂等键请求 ID
     * @param request 转正请求
     * @return 异动结果；首次成功时 replayed=false
     */
    private EmployeeChangeResult doRegularize(String requestId, RegularizeRequest request) {
        long tenantId = tenantContext.requireTenantId();
        EmployeePo employee = lockEmployeeOrConflict(tenantId, request.employeeId(), requestId);
        EmployeeChangeMapper changeMapper = persistence.mapper(EmployeeChangeMapper.class);
        // 幂等优先：已成功流水按 requestId 重放，并校验员工与生效日一致。
        EmployeeChangePo existing = changeMapper.selectByRequestId(tenantId, requestId);
        if (existing != null) {
            return replay(tenantId, existing, ChangeType.REGULARIZE, false,
                    (replayedEmployee, ctx) -> matchesRegularize(ctx, request));
        }
        LocalDate today = dates.today();
        require(today.equals(request.effectiveDate()), HrmErrorCode.CHANGE_INVALID_DATE);
        String reason = HrmInputPolicy.normalizeReasonCode(request.reasonCode());
        String remark = HrmInputPolicy.normalizeRemark(request.remark());
        EmploymentMapper employmentMapper = persistence.mapper(EmploymentMapper.class);
        AssignmentMapper assignmentMapper = persistence.mapper(AssignmentMapper.class);
        // 锁该员工全部雇佣与任职，只允许当前唯一未结束雇佣处于试用状态时转正。
        List<EmploymentPo> employments = employmentMapper.selectByEmployeeIdForUpdate(tenantId, employee.getId());
        List<AssignmentPo> assignments = assignmentMapper.selectByEmployeeIdForUpdate(tenantId, employee.getId());
        EmploymentPo employment = requireOpenEmployment(employments);
        EmploymentStatus currentStatus = EmploymentStatus.valueOf(employment.getEmploymentStatus());
        if (!EmploymentPolicy.canRegularize(currentStatus)) {
            throw new BizException(HrmErrorCode.EMPLOYMENT_INVALID_STATE);
        }
        AssignmentPo primary = requireCurrentPrimaryAssignment(assignments, employment.getId(), today);
        rejectSameDayChange(tenantId, employee.getId(), List.of(today));

        // 显式传入可信操作者、更新时间与原版本号完成乐观锁更新。
        long actorId = audit.requireActorId();
        Instant now = audit.now();
        int updated = employmentMapper.updateStatusAndEndDate(tenantId, employment.getId(),
                versionOf(employment), EmploymentStatus.ACTIVE.name(), null, actorId, now, null);
        if (updated != 1) {
            throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
        }
        // 追加转正流水（保留原试用结束日），并按目标雇佣发布 regularized 事件。
        EmployeeChangePo change = newChange(tenantId, employee.getId(), ChangeType.REGULARIZE, today, requestId,
                employment.getId(), employment.getId(), primary.getId(), primary.getId(),
                EmploymentStatus.PROBATION, reason, remark);
        change.setFromStatus(EmploymentStatus.PROBATION.name());
        change.setToStatus(EmploymentStatus.ACTIVE.name());
        insertChangeOrThrowDuplicate(change);
        Instant occurredAt = occurrenceInstant(change);
        publishMovement(HrmEventTypes.EMPLOYEE_REGULARIZED, tenantId, employee, change, false,
                EmploymentType.valueOf(employment.getEmploymentType()), employment.getLegalEntityId(),
                primary.getOrgId(), primary.getPositionId(), primary.getReportToAssignmentId(), occurredAt);
        return buildResult(change, employee, false, false);
    }

    /**
     * 调动事务内实现：校验目标与汇报关系，关闭旧主任职并按需重建雇佣后发布事件。
     *
     * <p>同法人仅关闭旧主任职并新增主任职；跨法人还需结束原雇佣并新建目标法人雇佣。
     * 旧主任职当日生效前须已开始，跨法人调动还要求当前雇佣在业务日前已开始；
     * 被调员工有未关闭下属或存在同日异动时拒绝。</p>
     *
     * @param requestId 已校验的幂等键请求 ID
     * @param request 调动请求
     * @return 异动结果；首次成功时 replayed=false
     */
    private EmployeeChangeResult doTransfer(String requestId, TransferRequest request) {
        long tenantId = tenantContext.requireTenantId();
        EmployeePo employee = lockEmployeeOrConflict(tenantId, request.getEmployeeId(), requestId);
        EmployeeChangeMapper changeMapper = persistence.mapper(EmployeeChangeMapper.class);
        // 幂等优先：已成功流水按 requestId 重放，并校验调动目标与汇报经理一致。
        EmployeeChangePo existing = changeMapper.selectByRequestId(tenantId, requestId);
        if (existing != null) {
            return replay(tenantId, existing, ChangeType.TRANSFER, false,
                    (replayedEmployee, ctx) -> matchesTransfer(replayedEmployee, ctx, request));
        }
        LocalDate today = dates.today();
        require(today.equals(request.getEffectiveDate()), HrmErrorCode.CHANGE_INVALID_DATE);
        String reason = HrmInputPolicy.normalizeReasonCode(request.getReasonCode());
        String remark = HrmInputPolicy.normalizeRemark(request.getRemark());
        EmploymentMapper employmentMapper = persistence.mapper(EmploymentMapper.class);
        AssignmentMapper assignmentMapper = persistence.mapper(AssignmentMapper.class);
        // 锁该员工全部雇佣与任职，要求存在唯一未结束可调动雇佣及当前主任职。
        List<EmploymentPo> employments = employmentMapper.selectByEmployeeIdForUpdate(tenantId, employee.getId());
        List<AssignmentPo> assignments = assignmentMapper.selectByEmployeeIdForUpdate(tenantId, employee.getId());
        EmploymentPo employment = requireOpenEmployment(employments);
        EmploymentStatus currentStatus = EmploymentStatus.valueOf(employment.getEmploymentStatus());
        if (!EmploymentPolicy.canTransfer(currentStatus)) {
            throw new BizException(HrmErrorCode.EMPLOYMENT_INVALID_STATE);
        }
        AssignmentPo oldAssignment = requireCurrentPrimaryAssignment(assignments, employment.getId(), today);
        boolean sameLegalEntity = request.getTargetLegalEntityId().equals(employment.getLegalEntityId());
        // 目标与原任职完全一致时无实际异动；当日新建的任职不可当日调动，跨法人还要求原雇佣已开始。
        if (sameLegalEntity && oldAssignment.getOrgId().equals(request.getTargetOrgId())
                && oldAssignment.getPositionId().equals(request.getTargetPositionId())
                && Objects.equals(oldAssignment.getReportToAssignmentId(), request.getReportToAssignmentId())) {
            throw new BizException(HrmErrorCode.CHANGE_NOT_ALLOWED);
        }
        if (!oldAssignment.getValidFrom().isBefore(today)) {
            throw new BizException(HrmErrorCode.CHANGE_NOT_ALLOWED);
        }
        if (!sameLegalEntity && !employment.getStartDate().isBefore(today)) {
            throw new BizException(HrmErrorCode.CHANGE_NOT_ALLOWED);
        }
        // 校验目标法人/组织/岗位并加锁，确认汇报经理有效且旧任职下无未关闭下属。
        validateAndLockTarget(tenantId, request.getTargetLegalEntityId(), request.getTargetOrgId(),
                request.getTargetPositionId());
        validateManager(tenantId, request.getReportToAssignmentId(), today, oldAssignment.getId());
        if (assignmentMapper.countOpenReportees(tenantId, oldAssignment.getId()) > 0) {
            throw new BizException(HrmErrorCode.ASSIGNMENT_HAS_REPORTEES);
        }
        rejectSameDayChange(tenantId, employee.getId(), List.of(today));

        // 关闭旧主任职（半开区间在今日终止），跨法人时同步结束旧雇佣并新建目标法人雇佣。
        long actorId = audit.requireActorId();
        Instant now = audit.now();
        int closed = assignmentMapper.updateClose(tenantId, oldAssignment.getId(),
                versionOf(oldAssignment), today, actorId, now, null);
        if (closed != 1) {
            throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
        }
        Long toEmploymentId = employment.getId();
        if (!sameLegalEntity) {
            int ended = employmentMapper.updateStatusAndEndDate(tenantId, employment.getId(),
                    versionOf(employment), EmploymentStatus.LEFT.name(), today, actorId, now, null);
            if (ended != 1) {
                throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
            }
            EmploymentPo newEmployment = newEmployment(tenantId, employee.getId(),
                    request.getTargetLegalEntityId(), EmploymentType.valueOf(employment.getEmploymentType()),
                    EmploymentStatus.ACTIVE, null, today);
            employmentMapper.insert(newEmployment);
            toEmploymentId = newEmployment.getId();
        }
        // 新建目标主任职，并复核同一员工在今日仅有一个有效主任职。
        AssignmentPo newAssignment = newAssignment(tenantId, employee.getId(), toEmploymentId,
                request.getTargetOrgId(), request.getTargetPositionId(), request.getReportToAssignmentId(), today);
        assignmentMapper.insert(newAssignment);
        int validPrimaryCount = assignmentMapper.countValidPrimary(tenantId, employee.getId(), today);
        if (validPrimaryCount != 1) {
            throw new BizException(HrmErrorCode.CHANGE_NOT_ALLOWED);
        }

        // 追加调动流水；事件负载按同法人保留原法人、跨法人取目标法人。
        EmployeeChangePo change = newChange(tenantId, employee.getId(), ChangeType.TRANSFER, today, requestId,
                employment.getId(), toEmploymentId, oldAssignment.getId(), newAssignment.getId(),
                EmploymentStatus.ACTIVE, reason, remark);
        change.setFromStatus(EmploymentStatus.ACTIVE.name());
        change.setToStatus(EmploymentStatus.ACTIVE.name());
        insertChangeOrThrowDuplicate(change);
        Instant occurredAt = occurrenceInstant(change);
        Long payloadLegalEntity = sameLegalEntity ? employment.getLegalEntityId() : request.getTargetLegalEntityId();
        publishMovement(HrmEventTypes.EMPLOYEE_TRANSFERRED, tenantId, employee, change, false,
                EmploymentType.valueOf(employment.getEmploymentType()), payloadLegalEntity,
                request.getTargetOrgId(), request.getTargetPositionId(), request.getReportToAssignmentId(),
                occurredAt);
        return buildResult(change, employee, false, false);
    }

    /**
     * 离职事务内实现：以最后工作日次日为结束日关闭任职与雇佣并发布 offboarded 事件。
     *
     * <p>最后工作日必须等于服务端业务日，结束日与异动流水生效日为其次日；
     * 关闭全部未结束任职及唯一未结束雇佣前，会检查任职下无未关闭下属且不存在同日/次日异动。</p>
     *
     * @param requestId 已校验的幂等键请求 ID
     * @param request 离职请求
     * @return 异动结果（effectiveDate 为雇佣结束日）；首次成功时 replayed=false
     */
    private EmployeeChangeResult doOffboard(String requestId, OffboardRequest request) {
        long tenantId = tenantContext.requireTenantId();
        EmployeePo employee = lockEmployeeOrConflict(tenantId, request.employeeId(), requestId);
        EmployeeChangeMapper changeMapper = persistence.mapper(EmployeeChangeMapper.class);
        // 幂等优先：已成功流水按 requestId 重放，并校验员工及最后工作日一致。
        EmployeeChangePo existing = changeMapper.selectByRequestId(tenantId, requestId);
        if (existing != null) {
            return replay(tenantId, existing, ChangeType.OFFBOARD, false,
                    (replayedEmployee, ctx) -> matchesOffboard(ctx, request));
        }
        LocalDate lastWorkingDate = request.lastWorkingDate();
        LocalDate today = dates.today();
        // 离职只能对业务日当天发起，结束日左闭右开取次日。
        require(today.equals(lastWorkingDate), HrmErrorCode.CHANGE_INVALID_DATE);
        LocalDate endDate = lastWorkingDate.plusDays(1);
        String reason = HrmInputPolicy.normalizeReasonCode(request.reasonCode());
        String remark = HrmInputPolicy.normalizeRemark(request.remark());
        EmploymentMapper employmentMapper = persistence.mapper(EmploymentMapper.class);
        AssignmentMapper assignmentMapper = persistence.mapper(AssignmentMapper.class);
        // 锁员工全部雇佣与任职，要求存在唯一未结束可离职雇佣及当前主任职。
        List<EmploymentPo> employments = employmentMapper.selectByEmployeeIdForUpdate(tenantId, employee.getId());
        List<AssignmentPo> assignments = assignmentMapper.selectByEmployeeIdForUpdate(tenantId, employee.getId());
        EmploymentPo employment = requireOpenEmployment(employments);
        EmploymentStatus currentStatus = EmploymentStatus.valueOf(employment.getEmploymentStatus());
        if (!EmploymentPolicy.canOffboard(currentStatus)) {
            throw new BizException(HrmErrorCode.EMPLOYMENT_INVALID_STATE);
        }
        AssignmentPo primary = requireCurrentPrimaryAssignment(assignments, employment.getId(), today);
        // 收集全部未结束任职；任职开始日不得晚于最后工作日，且其下不能有未关闭下属。
        List<AssignmentPo> openAssignments = new ArrayList<>();
        for (AssignmentPo assignment : assignments) {
            if (assignment.getValidTo() == null) {
                if (assignment.getValidFrom().isAfter(lastWorkingDate) || !endDate.isAfter(assignment.getValidFrom())) {
                    throw new BizException(HrmErrorCode.CHANGE_INVALID_DATE);
                }
                if (assignmentMapper.countOpenReportees(tenantId, assignment.getId()) > 0) {
                    throw new BizException(HrmErrorCode.ASSIGNMENT_HAS_REPORTEES);
                }
                openAssignments.add(assignment);
            }
        }
        rejectSameDayChange(tenantId, employee.getId(), List.of(today, endDate));

        // 以次日为结束日逐个关闭任职并结束雇佣，均以原版本号执行乐观锁更新。
        long actorId = audit.requireActorId();
        Instant now = audit.now();
        for (AssignmentPo assignment : openAssignments) {
            int closed = assignmentMapper.updateClose(tenantId, assignment.getId(),
                    versionOf(assignment), endDate, actorId, now, null);
            if (closed != 1) {
                throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
            }
        }
        int ended = employmentMapper.updateStatusAndEndDate(tenantId, employment.getId(),
                versionOf(employment), EmploymentStatus.LEFT.name(), endDate, actorId, now, null);
        if (ended != 1) {
            throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
        }
        // 追加离职流水（生效日为次日），事件负载不带目标组织/岗位/经理。
        EmployeeChangePo change = newChange(tenantId, employee.getId(), ChangeType.OFFBOARD, endDate, requestId,
                employment.getId(), employment.getId(), primary.getId(), null, currentStatus, reason, remark);
        change.setFromStatus(currentStatus.name());
        change.setToStatus(EmploymentStatus.LEFT.name());
        insertChangeOrThrowDuplicate(change);
        Instant occurredAt = occurrenceInstant(change);
        publishMovement(HrmEventTypes.EMPLOYEE_OFFBOARDED, tenantId, employee, change, false,
                EmploymentType.valueOf(employment.getEmploymentType()), employment.getLegalEntityId(),
                null, null, null, occurredAt);
        return buildResult(change, employee, false, false);
    }

    /**
     * 幂等重放或冲突判定：校验异动类型、再次入职标记与业务意图后返回首次结果，否则抛幂等冲突。
     *
     * @param tenantId 租户 ID
     * @param change 已成功流水
     * @param expectedType 当前接口期望的异动类型
     * @param endpointRehire 当前接口是否为再次入职
     * @param matcher 业务意图比对器
     * @return 首次成功结果（replayed=true）
     */
    private EmployeeChangeResult replay(long tenantId, EmployeeChangePo change, ChangeType expectedType,
                                        boolean endpointRehire,
                                        BiPredicate<EmployeePo, ReplayContext> matcher) {
        if (!expectedType.name().equals(change.getChangeType())) {
            throw idempotencyConflict();
        }
        EmployeePo employee = persistence.mapper(EmployeeMapper.class).selectCurrentById(tenantId, change.getEmployeeId());
        if (employee == null) {
            throw new BizException(HrmErrorCode.EMPLOYEE_NOT_FOUND);
        }
        if (expectedType == ChangeType.ONBOARD) {
            boolean storedRehire = persistence.mapper(EmploymentMapper.class)
                    .countPriorEmployments(tenantId, employee.getId(), change.getToEmploymentId()) > 0;
            if (storedRehire != endpointRehire) {
                throw idempotencyConflict();
            }
        } else if (endpointRehire) {
            throw idempotencyConflict();
        }
        EmploymentPo toEmployment = change.getToEmploymentId() == null ? null
                : persistence.mapper(EmploymentMapper.class).selectCurrentById(tenantId, change.getToEmploymentId());
        AssignmentPo toAssignment = change.getToPrimaryAssignmentId() == null ? null
                : persistence.mapper(AssignmentMapper.class)
                .selectCurrentById(tenantId, change.getToPrimaryAssignmentId());
        ReplayContext context = new ReplayContext(change, employee, toEmployment, toAssignment);
        if (!matcher.test(employee, context)) {
            throw idempotencyConflict();
        }
        return buildResult(change, employee, endpointRehire, true);
    }

    /**
     * 锁定员工主行；员工不存在时若幂等键已有流水则判冲突，否则返回员工不存在。
     *
     * @param tenantId 租户 ID
     * @param employeeId 员工 ID
     * @param requestId 幂等键请求 ID
     * @return 已加锁的员工主档
     */
    private EmployeePo lockEmployeeOrConflict(long tenantId, Long employeeId, String requestId) {
        EmployeePo locked = persistence.mapper(EmployeeMapper.class)
                .selectCurrentByIdForUpdate(tenantId, employeeId);
        if (locked == null) {
            if (persistence.mapper(EmployeeChangeMapper.class).selectByRequestId(tenantId, requestId) != null) {
                throw idempotencyConflict();
            }
            throw new BizException(HrmErrorCode.EMPLOYEE_NOT_FOUND);
        }
        return locked;
    }

    /**
     * 比较入职重放请求与首次流水的工号、雇佣及主任职目标是否一致。
     *
     * @param employee 已重放的员工主档
     * @param ctx 重放比对上下文
     * @param request 本次入职请求
     * @return 意图一致返回 true，否则返回 false
     */
    private boolean matchesOnboard(EmployeePo employee, ReplayContext ctx, OnboardRequest request) {
        if (ctx.toEmployment() == null || ctx.toAssignment() == null
                || !Objects.equals(ctx.change().getEffectiveDate(), request.effectiveDate())
                || request.legalEntityId() == null || request.orgId() == null || request.positionId() == null
                || request.employmentType() == null) {
            return false;
        }
        String employeeNo;
        try {
            employeeNo = HrmInputPolicy.normalizeEmployeeNo(request.employeeNo());
        } catch (BizException ex) {
            return false;
        }
        return employeeNo.equals(employee.getEmployeeNo())
                && request.legalEntityId().equals(ctx.toEmployment().getLegalEntityId())
                && request.employmentType().name().equals(ctx.toEmployment().getEmploymentType())
                && Objects.equals(request.probationEndDate(), ctx.toEmployment().getProbationEndDate())
                && request.orgId().equals(ctx.toAssignment().getOrgId())
                && request.positionId().equals(ctx.toAssignment().getPositionId())
                && Objects.equals(request.reportToAssignmentId(), ctx.toAssignment().getReportToAssignmentId());
    }

    /**
     * 比较再次入职重放请求与首次流水的员工、雇佣及主任职目标是否一致。
     *
     * @param employee 已重放的员工主档
     * @param ctx 重放比对上下文
     * @param request 本次再次入职请求
     * @return 意图一致返回 true，否则返回 false
     */
    private boolean matchesRehire(EmployeePo employee, ReplayContext ctx, RehireRequest request) {
        if (ctx.toEmployment() == null || ctx.toAssignment() == null
                || request.employeeId() == null || !request.employeeId().equals(employee.getId())
                || !request.employeeId().equals(ctx.change().getEmployeeId())
                || !Objects.equals(ctx.change().getEffectiveDate(), request.effectiveDate())
                || request.legalEntityId() == null || request.orgId() == null || request.positionId() == null
                || request.employmentType() == null) {
            return false;
        }
        return request.legalEntityId().equals(ctx.toEmployment().getLegalEntityId())
                && request.employmentType().name().equals(ctx.toEmployment().getEmploymentType())
                && Objects.equals(request.probationEndDate(), ctx.toEmployment().getProbationEndDate())
                && request.orgId().equals(ctx.toAssignment().getOrgId())
                && request.positionId().equals(ctx.toAssignment().getPositionId())
                && Objects.equals(request.reportToAssignmentId(), ctx.toAssignment().getReportToAssignmentId());
    }

    /**
     * 比较转正重放请求与首次流水的员工及生效日是否一致。
     *
     * @param ctx 重放比对上下文
     * @param request 本次转正请求
     * @return 意图一致返回 true，否则返回 false
     */
    private boolean matchesRegularize(ReplayContext ctx, RegularizeRequest request) {
        return request.employeeId() != null
                && request.employeeId().equals(ctx.change().getEmployeeId())
                && Objects.equals(ctx.change().getEffectiveDate(), request.effectiveDate());
    }

    /**
     * 比较调动重放请求与首次流水的员工、目标法人/组织/岗位及汇报经理是否一致。
     *
     * @param employee 已重放的员工主档
     * @param ctx 重放比对上下文
     * @param request 本次调动请求
     * @return 意图一致返回 true，否则返回 false
     */
    private boolean matchesTransfer(EmployeePo employee, ReplayContext ctx, TransferRequest request) {
        if (ctx.toEmployment() == null || ctx.toAssignment() == null
                || request.getEmployeeId() == null || !request.getEmployeeId().equals(employee.getId())
                || !request.getEmployeeId().equals(ctx.change().getEmployeeId())
                || !Objects.equals(ctx.change().getEffectiveDate(), request.getEffectiveDate())
                || request.getTargetLegalEntityId() == null || request.getTargetOrgId() == null
                || request.getTargetPositionId() == null) {
            return false;
        }
        return request.getTargetLegalEntityId().equals(ctx.toEmployment().getLegalEntityId())
                && request.getTargetOrgId().equals(ctx.toAssignment().getOrgId())
                && request.getTargetPositionId().equals(ctx.toAssignment().getPositionId())
                && Objects.equals(request.getReportToAssignmentId(), ctx.toAssignment().getReportToAssignmentId());
    }

    /**
     * 比较离职重放请求与首次流水：员工一致且流水生效日等于最后工作日次日。
     *
     * @param ctx 重放比对上下文
     * @param request 本次离职请求
     * @return 意图一致返回 true，否则返回 false
     */
    private boolean matchesOffboard(ReplayContext ctx, OffboardRequest request) {
        if (request.employeeId() == null || request.lastWorkingDate() == null
                || !request.employeeId().equals(ctx.change().getEmployeeId())) {
            return false;
        }
        return ctx.change().getEffectiveDate().equals(request.lastWorkingDate().plusDays(1));
    }

    /**
     * 校验并锁定目标法人、组织、岗位：锁定顺序为组织 ID 升序后岗位，确保停用与新引用互斥。
     *
     * @param tenantId 租户 ID
     * @param legalEntityId 目标法人组织 ID
     * @param orgId 目标任职组织 ID
     * @param positionId 目标岗位 ID
     */
    private void validateAndLockTarget(long tenantId, Long legalEntityId, Long orgId, Long positionId) {
        OrganizationMapper orgMapper = persistence.mapper(OrganizationMapper.class);
        List<Long> orgIds = java.util.stream.Stream.of(legalEntityId, orgId)
                .filter(Objects::nonNull).distinct().sorted().toList();
        if (orgIds.isEmpty()) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        List<OrganizationPo> orgs = orgMapper.selectCurrentByIdsForUpdate(tenantId, orgIds);
        Map<Long, OrganizationPo> orgById = new java.util.LinkedHashMap<>();
        for (OrganizationPo org : orgs) {
            orgById.put(org.getId(), org);
        }
        OrganizationPo legalEntity = orgById.get(legalEntityId);
        if (legalEntity == null) {
            throw new BizException(HrmErrorCode.ORGANIZATION_NOT_FOUND);
        }
        if (!EnableStatus.ENABLED.name().equals(legalEntity.getStatus())
                || !OrganizationType.LEGAL_ENTITY.name().equals(legalEntity.getOrgType())) {
            throw new BizException(HrmErrorCode.CHANGE_NOT_ALLOWED);
        }
        OrganizationPo org = orgById.get(orgId);
        if (org == null) {
            throw new BizException(HrmErrorCode.ORGANIZATION_NOT_FOUND);
        }
        if (!EnableStatus.ENABLED.name().equals(org.getStatus())) {
            throw new BizException(HrmErrorCode.CHANGE_NOT_ALLOWED);
        }
        PositionPo position = persistence.mapper(PositionMapper.class)
                .selectCurrentByIdForUpdate(tenantId, positionId);
        if (position == null) {
            throw new BizException(HrmErrorCode.POSITION_NOT_FOUND);
        }
        if (!orgId.equals(position.getOrgId())) {
            throw new BizException(HrmErrorCode.POSITION_ORG_MISMATCH);
        }
        if (!EnableStatus.ENABLED.name().equals(position.getStatus())) {
            throw new BizException(HrmErrorCode.CHANGE_NOT_ALLOWED);
        }
    }

    /**
     * 校验直接汇报经理任职：同租户存在、未关闭、任职与雇佣在生效日有效、沿汇报链无环且不指向将关闭任职。
     *
     * @param tenantId 租户 ID
     * @param reportToAssignmentId 经理任职 ID，可为空
     * @param effectiveDate 新生效日
     * @param closingAssignmentId 本次将关闭的旧任职 ID，可为空
     */
    private void validateManager(long tenantId, Long reportToAssignmentId, LocalDate effectiveDate,
                                 Long closingAssignmentId) {
        if (reportToAssignmentId == null) {
            return;
        }
        if (closingAssignmentId != null && closingAssignmentId.equals(reportToAssignmentId)) {
            throw new BizException(HrmErrorCode.ASSIGNMENT_MANAGER_CYCLE);
        }
        AssignmentMapper assignmentMapper = persistence.mapper(AssignmentMapper.class);
        AssignmentPo manager = assignmentMapper.selectCurrentById(tenantId, reportToAssignmentId);
        if (manager == null) {
            throw new BizException(HrmErrorCode.ASSIGNMENT_NOT_FOUND);
        }
        if (manager.getValidTo() != null || manager.getValidFrom().isAfter(effectiveDate)) {
            throw new BizException(HrmErrorCode.ASSIGNMENT_MANAGER_INVALID);
        }
        EmployeePo managerEmployee = persistence.mapper(EmployeeMapper.class)
                .selectCurrentById(tenantId, manager.getEmployeeId());
        EmploymentPo managerEmployment = persistence.mapper(EmploymentMapper.class)
                .selectCurrentById(tenantId, manager.getEmploymentId());
        if (managerEmployee == null || managerEmployment == null
                || !manager.getEmployeeId().equals(managerEmployment.getEmployeeId())
                || !AssignmentPolicy.isEffective(managerEmployment.getStartDate(), managerEmployment.getEndDate(),
                effectiveDate)
                || EmploymentStatus.LEFT.name().equals(managerEmployment.getEmploymentStatus())) {
            throw new BizException(HrmErrorCode.ASSIGNMENT_MANAGER_INVALID);
        }
        Set<Long> visited = new HashSet<>();
        Long current = manager.getId();
        while (current != null) {
            if (closingAssignmentId != null && current.equals(closingAssignmentId)) {
                throw new BizException(HrmErrorCode.ASSIGNMENT_MANAGER_CYCLE);
            }
            if (!visited.add(current)) {
                throw new BizException(HrmErrorCode.ASSIGNMENT_MANAGER_CYCLE);
            }
            AssignmentPo node = assignmentMapper.selectCurrentById(tenantId, current);
            if (node == null) {
                break;
            }
            current = node.getReportToAssignmentId();
        }
    }

    /**
     * 返回员工唯一未结束雇佣；缺失或多条时按业务规则报错。
     *
     * @param employments 已加锁的员工全部雇佣
     * @return 唯一未结束雇佣
     */
    private EmploymentPo requireOpenEmployment(List<EmploymentPo> employments) {
        List<EmploymentPo> open = new ArrayList<>();
        for (EmploymentPo employment : employments) {
            if (employment.getEndDate() == null) {
                open.add(employment);
            }
        }
        if (open.isEmpty()) {
            throw new BizException(HrmErrorCode.EMPLOYMENT_NOT_FOUND);
        }
        if (open.size() > 1) {
            throw new BizException(HrmErrorCode.CHANGE_NOT_ALLOWED);
        }
        return open.get(0);
    }

    /**
     * 返回指定雇佣在基准日唯一有效的主任职；数量异常时以冲突错误拒绝。
     *
     * @param assignments 已加锁的员工全部任职
     * @param employmentId 雇佣 ID
     * @param asOf 基准日
     * @return 唯一有效主任职
     */
    private AssignmentPo requireCurrentPrimaryAssignment(List<AssignmentPo> assignments, Long employmentId,
                                                         LocalDate asOf) {
        List<AssignmentPo> valid = new ArrayList<>();
        for (AssignmentPo assignment : assignments) {
            if (Boolean.TRUE.equals(assignment.getIsPrimary())
                    && employmentId.equals(assignment.getEmploymentId())
                    && assignment.getValidTo() == null
                    && AssignmentPolicy.isEffective(assignment.getValidFrom(), null, asOf)) {
                valid.add(assignment);
            }
        }
        if (valid.size() != 1) {
            throw new SnailException(HrmErrorCode.ASSIGNMENT_NOT_FOUND, 409, new Object[0]);
        }
        return valid.get(0);
    }

    /**
     * 检查员工在指定日期是否已有异动流水，命中则拒绝同日重复异动。
     *
     * @param tenantId 租户 ID
     * @param employeeId 员工 ID
     * @param dates 需要检查的日期列表
     */
    private void rejectSameDayChange(long tenantId, long employeeId, List<LocalDate> dates) {
        EmployeeChangeMapper changeMapper = persistence.mapper(EmployeeChangeMapper.class);
        for (LocalDate date : dates) {
            if (changeMapper.countByEmployeeAndEffectiveDate(tenantId, employeeId, date) > 0) {
                throw new BizException(HrmErrorCode.CHANGE_SAME_DAY_CONFLICT);
            }
        }
    }

    /**
     * 写入入职内嵌敏感资料，证件号加密并写入独立 HMAC 摘要。
     *
     * @param tenantId 租户 ID
     * @param employeeId 员工 ID
     * @param profile 规范化后的敏感资料
     */
    private void insertProfile(long tenantId, long employeeId, ProfileInputPolicy.NormalizedProfile profile) {
        EmployeeProfilePo po = new EmployeeProfilePo();
        po.setTenantId(tenantId);
        po.setEmployeeId(employeeId);
        po.setGenderCode(profile.genderCode());
        po.setBirthDate(profile.birthDate());
        po.setMobile(profile.mobile());
        po.setEmail(profile.email());
        po.setIdType(profile.idType());
        if (profile.idNo() != null) {
            HrmCryptoService.EncryptedIdNo encrypted = crypto.encryptIdNo(profile.idNo());
            po.setIdNoCipher(encrypted.cipher());
            po.setIdNoHash(encrypted.hash());
        }
        try {
            persistence.mapper(EmployeeProfileMapper.class).insert(po);
        } catch (DuplicateKeyException ex) {
            throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
        }
    }

    /**
     * 构造新建雇佣持久化对象。
     *
     * @param tenantId 租户 ID
     * @param employeeId 员工 ID
     * @param legalEntityId 法人组织 ID
     * @param employmentType 雇佣类型
     * @param status 初始雇佣状态
     * @param probationEndDate 试用期结束日，可空
     * @param startDate 雇佣开始日
     * @return 未入库的雇佣持久化对象
     */
    private EmploymentPo newEmployment(long tenantId, Long employeeId, Long legalEntityId,
                                       EmploymentType employmentType, EmploymentStatus status,
                                       LocalDate probationEndDate, LocalDate startDate) {
        EmploymentPo po = new EmploymentPo();
        po.setTenantId(tenantId);
        po.setEmployeeId(employeeId);
        po.setLegalEntityId(legalEntityId);
        po.setEmploymentType(employmentType.name());
        po.setEmploymentStatus(status.name());
        po.setProbationEndDate(probationEndDate);
        po.setStartDate(startDate);
        return po;
    }

    /**
     * 构造新建主任职持久化对象。
     *
     * @param tenantId 租户 ID
     * @param employeeId 员工 ID
     * @param employmentId 雇佣 ID
     * @param orgId 任职组织 ID
     * @param positionId 任职岗位 ID
     * @param reportToAssignmentId 汇报经理任职 ID，可空
     * @param validFrom 任职生效日
     * @return 未入库的主任职持久化对象
     */
    private AssignmentPo newAssignment(long tenantId, Long employeeId, Long employmentId, Long orgId,
                                       Long positionId, Long reportToAssignmentId, LocalDate validFrom) {
        AssignmentPo po = new AssignmentPo();
        po.setTenantId(tenantId);
        po.setEmployeeId(employeeId);
        po.setEmploymentId(employmentId);
        po.setOrgId(orgId);
        po.setPositionId(positionId);
        po.setIsPrimary(Boolean.TRUE);
        po.setReportToAssignmentId(reportToAssignmentId);
        po.setValidFrom(validFrom);
        return po;
    }

    /**
     * 构造异动流水持久化对象。
     *
     * @param tenantId 租户 ID
     * @param employeeId 员工 ID
     * @param type 异动类型
     * @param effectiveDate 异动生效日
     * @param requestId 幂等键请求 ID
     * @param fromEmploymentId 原雇佣 ID，可空
     * @param toEmploymentId 目标雇佣 ID，可空
     * @param fromAssignmentId 原主任职 ID，可空
     * @param toAssignmentId 目标主任职 ID，可空
     * @param toStatus 目标雇佣状态，可空
     * @param reasonCode 原因编码，可空
     * @param remark 备注，可空
     * @return 未入库的异动流水持久化对象
     */
    private EmployeeChangePo newChange(long tenantId, Long employeeId, ChangeType type, LocalDate effectiveDate,
                                       String requestId, Long fromEmploymentId, Long toEmploymentId,
                                       Long fromAssignmentId, Long toAssignmentId, EmploymentStatus toStatus,
                                       String reasonCode, String remark) {
        EmployeeChangePo po = new EmployeeChangePo();
        po.setTenantId(tenantId);
        po.setEmployeeId(employeeId);
        po.setChangeType(type.name());
        po.setEffectiveDate(effectiveDate);
        po.setRequestId(requestId);
        po.setFromEmploymentId(fromEmploymentId);
        po.setToEmploymentId(toEmploymentId);
        po.setFromPrimaryAssignmentId(fromAssignmentId);
        po.setToPrimaryAssignmentId(toAssignmentId);
        if (toStatus != null) {
            po.setToStatus(toStatus.name());
        }
        po.setReasonCode(reasonCode);
        po.setRemark(remark);
        return po;
    }

    /**
     * 插入异动流水；幂等键唯一冲突转为标记异常，触发外层新事务重放。
     *
     * @param change 异动流水持久化对象
     */
    private void insertChangeOrThrowDuplicate(EmployeeChangePo change) {
        try {
            persistence.mapper(EmployeeChangeMapper.class).insert(change);
        } catch (DuplicateKeyException ex) {
            throw new ChangeRequestDuplicateException();
        }
    }

    /**
     * 取流水创建时间作为事件发生时刻，缺失时退回当前审计时间。
     *
     * @param change 已插入的异动流水
     * @return 事件发生时刻
     */
    private Instant occurrenceInstant(EmployeeChangePo change) {
        return change.getCreateTime() == null ? audit.now() : change.getCreateTime();
    }

    /**
     * 装配员工异动事件载荷并发布到 HRM 租户事件通道。
     *
     * @param eventType 事件类型
     * @param tenantId 租户 ID
     * @param employee 员工主档
     * @param change 异动流水
     * @param rehire 是否再次入职
     * @param employmentType 雇佣类型
     * @param legalEntityId 事件负载中的法人组织 ID
     * @param orgId 目标组织 ID，可空
     * @param positionId 目标岗位 ID，可空
     * @param reportToAssignmentId 目标汇报经理任职 ID，可空
     * @param occurredAt 事件发生时刻
     */
    private void publishMovement(String eventType, long tenantId, EmployeePo employee, EmployeeChangePo change,
                                 boolean rehire, EmploymentType employmentType, Long legalEntityId,
                                 Long orgId, Long positionId, Long reportToAssignmentId, Instant occurredAt) {
        EmployeeMovementPayload payload = new EmployeeMovementPayload(
                change.getId(), ChangeType.valueOf(change.getChangeType()), rehire,
                employee.getId(), employee.getEmployeeNo(), employee.getName(), change.getEffectiveDate(),
                employmentType, legalEntityId,
                change.getFromEmploymentId(), change.getToEmploymentId(),
                change.getFromPrimaryAssignmentId(), change.getToPrimaryAssignmentId(),
                parseStatus(change.getFromStatus()), parseStatus(change.getToStatus()),
                orgId, positionId, reportToAssignmentId, occurredAt);
        events.publish(eventType, tenantId, employee.getId(), payload, occurredAt);
    }

    /**
     * 将流水与员工信息装配为异动接口结果。
     *
     * @param change 异动流水
     * @param employee 员工主档
     * @param rehire 是否再次入职
     * @param replayed 是否幂等重放结果
     * @return 异动接口结果
     */
    private EmployeeChangeResult buildResult(EmployeeChangePo change, EmployeePo employee, boolean rehire,
                                             boolean replayed) {
        return new EmployeeChangeResult(change.getId(), ChangeType.valueOf(change.getChangeType()), rehire,
                change.getEmployeeId(), employee.getEmployeeNo(), change.getEffectiveDate(),
                change.getFromEmploymentId(), change.getToEmploymentId(),
                change.getFromPrimaryAssignmentId(), change.getToPrimaryAssignmentId(),
                parseStatus(change.getFromStatus()), parseStatus(change.getToStatus()), replayed);
    }

    /**
     * 在事务中执行异动动作，幂等键并发冲突时回滚并重试，最多尝试 MAX_DUPLICATE_ATTEMPTS 次。
     *
     * @param txAction 事务内异动动作
     * @return 异动结果
     */
    private EmployeeChangeResult executeWithDuplicateRecovery(Supplier<EmployeeChangeResult> txAction) {
        for (int attempt = 1; attempt <= MAX_DUPLICATE_ATTEMPTS; attempt++) {
            try {
                return HrmPersistenceErrors.translate(() -> transactions.execute(txAction));
            } catch (ChangeRequestDuplicateException ex) {
                // 唯一键冲突表示并发请求已抢先写入，重开事务后按幂等键重放最新结果。
                if (attempt == MAX_DUPLICATE_ATTEMPTS) {
                    throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
                }
            }
        }
        throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
    }

    /** 校验入职内嵌敏感资料所需的资料更新权限。 */
    private void requireProfileUpdatePermission() {
        PermissionChecker checker = permissionCheckers.getIfAvailable();
        if (checker == null || !checker.hasPermission(PERMISSION_PROFILE_UPDATE)) {
            throw BizException.forbidden();
        }
    }

    /**
     * 将可空雇佣状态编码解析为枚举。
     *
     * @param value 雇佣状态编码，可空
     * @return 雇佣状态枚举或 null
     */
    private static EmploymentStatus parseStatus(String value) {
        return value == null ? null : EmploymentStatus.valueOf(value);
    }

    /**
     * 取雇佣乐观锁版本号，空值按 0 处理。
     *
     * @param po 雇佣持久化对象
     * @return 版本号
     */
    private static int versionOf(EmploymentPo po) {
        return po.getVersion() == null ? 0 : po.getVersion();
    }

    /**
     * 取任职乐观锁版本号，空值按 0 处理。
     *
     * @param po 任职持久化对象
     * @return 版本号
     */
    private static int versionOf(AssignmentPo po) {
        return po.getVersion() == null ? 0 : po.getVersion();
    }

    /**
     * 构造幂等键冲突业务异常。
     *
     * @return 幂等冲突异常
     */
    private static BizException idempotencyConflict() {
        return new BizException(HrmErrorCode.CHANGE_IDEMPOTENCY_CONFLICT);
    }

    /**
     * 校验通用请求条件，不满足时抛出请求非法。
     *
     * @param condition 校验条件
     */
    private static void require(boolean condition) {
        if (!condition) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
    }

    /**
     * 校验业务条件，不满足时抛出指定错误码。
     *
     * @param condition 校验条件
     * @param errorCode 不满足时抛出的错误码
     */
    private static void require(boolean condition, HrmErrorCode errorCode) {
        if (!condition) {
            throw new BizException(errorCode);
        }
    }

    /**
     * 幂等重放比对上下文：已成功流水及推导的目标雇佣/任职。
     *
     * @param change 已成功流水
     * @param employee 员工主体
     * @param toEmployment 目标雇佣
     * @param toAssignment 目标任职
     */
    private record ReplayContext(EmployeeChangePo change, EmployeePo employee, EmploymentPo toEmployment,
                                 AssignmentPo toAssignment) {
    }

    /**
     * 幂等键并发唯一冲突标记异常；异常逃出事务使业务与事件整体回滚。
     */
    private static final class ChangeRequestDuplicateException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
