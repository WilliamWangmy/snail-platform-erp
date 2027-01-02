package com.snail.platform.hrm.application.employee;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.query.PageLimits;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.i18n.I18nMessageResolver;
import com.snail.platform.hrm.api.dto.employee.AssignmentView;
import com.snail.platform.hrm.api.dto.change.ChangeQuery;
import com.snail.platform.hrm.api.dto.change.ChangeView;
import com.snail.platform.hrm.api.dto.employee.EmployeeProfileSummary;
import com.snail.platform.hrm.api.dto.employee.EmployeeProfileView;
import com.snail.platform.hrm.api.dto.employee.EmployeeQuery;
import com.snail.platform.hrm.api.dto.employee.EmployeeSummary;
import com.snail.platform.hrm.api.dto.employee.EmployeeUpdateRequest;
import com.snail.platform.hrm.api.dto.employee.EmployeeView;
import com.snail.platform.hrm.api.dto.employee.EmploymentView;
import com.snail.platform.hrm.api.dto.employee.ProfileInput;
import com.snail.platform.hrm.api.dto.employee.ProfileUpsertRequest;
import com.snail.platform.hrm.api.enums.change.ChangeType;
import com.snail.platform.hrm.api.enums.employee.EmploymentStatus;
import com.snail.platform.hrm.api.enums.employee.EmploymentType;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import com.snail.platform.hrm.api.event.employee.EmployeeBasicSnapshot;
import com.snail.platform.hrm.api.event.HrmEventTypes;
import com.snail.platform.hrm.application.common.HrmNameAssembler;
import com.snail.platform.hrm.application.datascope.HrmDataScopeResolver;
import com.snail.platform.hrm.application.common.HrmPages;
import com.snail.platform.hrm.application.common.HrmPersistenceErrors;
import com.snail.platform.hrm.application.domain.AssignmentData;
import com.snail.platform.hrm.application.domain.EmployeeChangeData;
import com.snail.platform.hrm.application.domain.EmployeeData;
import com.snail.platform.hrm.application.domain.EmployeeProfileData;
import com.snail.platform.hrm.application.domain.EmployeeSummaryData;
import com.snail.platform.hrm.application.domain.EmploymentData;
import com.snail.platform.hrm.application.repository.AssignmentRepository;
import com.snail.platform.hrm.application.repository.EmployeeChangeRepository;
import com.snail.platform.hrm.application.repository.EmployeeProfileRepository;
import com.snail.platform.hrm.application.repository.EmployeeRepository;
import com.snail.platform.hrm.application.repository.EmploymentRepository;
import com.snail.platform.hrm.config.BusinessDateProvider;
import com.snail.platform.hrm.config.HrmAuditContext;
import com.snail.platform.hrm.config.HrmLocaleSupport;
import com.snail.platform.hrm.config.HrmTenantContext;
import com.snail.platform.hrm.config.HrmTransactions;
import com.snail.platform.hrm.domain.employee.AssignmentPolicy;
import com.snail.platform.hrm.domain.common.HrmInputPolicy;
import com.snail.platform.hrm.domain.employee.ProfileInputPolicy;
import com.snail.platform.hrm.infrastructure.event.HrmEventPublisher;
import com.snail.platform.hrm.infrastructure.security.HrmCryptoService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 员工基本档案、敏感资料、雇佣/任职历史与异动流水查询应用服务。
 */
@Service
public class EmployeeApplicationService {

    /** 员工档案查看与失败安全审计日志记录器。 */
    private static final Logger log = LoggerFactory.getLogger(EmployeeApplicationService.class);
    /** 资料查看安全审计结果：成功。 */
    private static final String AUDIT_SUCCESS = "success";
    /** 资料查看安全审计结果：解密失败。 */
    private static final String AUDIT_FAILURE = "failure";

    /** 员工主档仓库。 */
    private final EmployeeRepository employees;
    /** 员工敏感资料仓库。 */
    private final EmployeeProfileRepository profiles;
    /** 雇佣关系仓库。 */
    private final EmploymentRepository employments;
    /** 任职关系仓库。 */
    private final AssignmentRepository assignments;
    /** 异动流水仓库。 */
    private final EmployeeChangeRepository changes;
    /** 名称装配组件。 */
    private final HrmNameAssembler names;
    /** HRM 模块事务入口。 */
    private final HrmTransactions transactions;
    /** 可信租户上下文。 */
    private final HrmTenantContext tenantContext;
    /** Locale 规则适配。 */
    private final HrmLocaleSupport localeSupport;
    /** 可信审计上下文。 */
    private final HrmAuditContext audit;
    /** 业务日期提供者。 */
    private final BusinessDateProvider dates;
    /** 领域事件发布适配。 */
    private final HrmEventPublisher events;
    /** 证件号加解密组件。 */
    private final HrmCryptoService crypto;
    /** 国际化消息解析器提供者。 */
    private final ObjectProvider<I18nMessageResolver> messageResolvers;
    /** 员工查询数据范围解析组件。 */
    private final HrmDataScopeResolver dataScope;

    /**
     * 创建员工应用服务。
     *
     * @param employees 员工主档仓库
     * @param profiles 员工敏感资料仓库
     * @param employments 雇佣关系仓库
     * @param assignments 任职关系仓库
     * @param changes 异动流水仓库
     * @param names 名称装配组件
     * @param transactions 模块事务入口
     * @param tenantContext 可信租户上下文
     * @param localeSupport Locale 规则适配
     * @param audit 可信审计上下文
     * @param dates 业务日期提供者
     * @param events 事件发布适配
     * @param crypto 证件号加解密组件
     * @param messageResolvers 国际化消息解析器
     * @param dataScope 数据范围解析组件
     */
    public EmployeeApplicationService(EmployeeRepository employees, EmployeeProfileRepository profiles,
                                      EmploymentRepository employments, AssignmentRepository assignments,
                                      EmployeeChangeRepository changes, HrmNameAssembler names,
                                      HrmTransactions transactions, HrmTenantContext tenantContext,
                                      HrmLocaleSupport localeSupport, HrmAuditContext audit,
                                      BusinessDateProvider dates, HrmEventPublisher events,
                                      HrmCryptoService crypto, ObjectProvider<I18nMessageResolver> messageResolvers,
                                      HrmDataScopeResolver dataScope) {
        this.employees = employees;
        this.profiles = profiles;
        this.employments = employments;
        this.assignments = assignments;
        this.changes = changes;
        this.names = names;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.localeSupport = localeSupport;
        this.audit = audit;
        this.dates = dates;
        this.events = events;
        this.crypto = crypto;
        this.messageResolvers = messageResolvers;
        this.dataScope = dataScope;
    }

    /**
     * 分页查询基准日有效员工摘要；asOf 默认服务端业务日。
     *
     * @param query 查询条件
     * @return 员工摘要分页结果
     */
    public PageResult<EmployeeSummary> list(EmployeeQuery query) {
        if (query == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        LocalDate asOf = query.asOf() == null ? dates.today() : query.asOf();
        String keyword = HrmInputPolicy.normalizeOptionalText(query.keyword(), 128);
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            // 数据权限范围：受管且无可命中组织时失败关闭直接返回空页，不触发全表查询
            HrmDataScopeResolver.OrgScope scope = dataScope.resolveEmployeeScope(tenantId);
            Set<Long> scopedOrgIds = scope.unrestricted() ? null : scope.orgIds();
            if (scopedOrgIds != null && scopedOrgIds.isEmpty()) {
                PageLimits.Normalized page = PageLimits.normalize(query);
                return new PageResult<>(List.of(), 0L, page.pageNum(), page.pageSize());
            }
            Locale locale = localeSupport.currentLocale();
            var result = employees.page(tenantId, keyword, query.orgId(), scopedOrgIds, asOf, query);
            // 先收集当前页组织与岗位 ID 批量装配显示名，避免逐行回表。
            List<Long> orgIds = result.items().stream().map(EmployeeSummaryData::orgId).toList();
            List<Long> positionIds = result.items().stream().map(EmployeeSummaryData::positionId).toList();
            Map<Long, String> orgDisplay = names.resolveOrgDisplayNames(
                    tenantId, orgIds, locale, localeSupport.defaultLocale());
            Map<Long, String> positionDisplay = names.resolvePositionDisplayNames(
                    tenantId, positionIds, locale, localeSupport.defaultLocale());
            return HrmPages.map(result, row -> new EmployeeSummary(
                    row.id(), row.employeeNo(), row.name(),
                    row.orgId(), orgDisplay.get(row.orgId()),
                    row.positionId(), positionDisplay.get(row.positionId()),
                    row.employmentId(), EmploymentStatus.valueOf(row.employmentStatus()),
                    row.validFrom()));
        }));
    }

    /**
     * 查询员工基本档案详情，不含敏感资料。
     *
     * @param id 员工 ID
     * @return 基本档案
     */
    public EmployeeView get(long id) {
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            EmployeeData employee = employees.findById(tenantId, id);
            if (employee == null) {
                throw new BizException(HrmErrorCode.EMPLOYEE_NOT_FOUND);
            }
            // 详情同样受数据范围约束，越权按员工不存在处理，避免按 ID 探测他人档案
            ensureReadable(tenantId, id);
            return toView(employee);
        }));
    }

    /**
     * 员工读路径数据范围校验：受管时员工当前主任职组织必须落在允许组织集合内。
     *
     * <p>越权统一抛员工不存在（404），不暴露目标是否存在；无有效任职的受管员工同样拒绝。</p>
     *
     * @param tenantId 租户 ID
     * @param employeeId 员工 ID
     */
    private void ensureReadable(long tenantId, long employeeId) {
        HrmDataScopeResolver.OrgScope scope = dataScope.resolveEmployeeScope(tenantId);
        if (scope.unrestricted()) {
            return;
        }
        Long orgId = employees.currentPrimaryOrgId(tenantId, employeeId, dates.today());
        if (scope.orgIds().isEmpty() || orgId == null || !scope.orgIds().contains(orgId)) {
            throw new BizException(HrmErrorCode.EMPLOYEE_NOT_FOUND);
        }
    }

    /**
     * 维护员工规范姓名；乐观锁校验版本，实际变化才发布 employee.updated 事件。
     *
     * @param id 员工 ID
     * @param request 更新请求
     * @return 更新后的基本档案
     */
    public EmployeeView updateBasic(long id, EmployeeUpdateRequest request) {
        if (request == null || request.version() == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        String name = HrmInputPolicy.normalizeEmployeeName(request.name());
        return HrmPersistenceErrors.translate(() -> transactions.execute(() -> {
            long tenantId = tenantContext.requireTenantId();
            // 先锁员工行再校验版本，名称未变化时直接返回，不增版本也不发事件。
            EmployeeData employee = employees.lockById(tenantId, id);
            if (employee == null) {
                throw new BizException(HrmErrorCode.EMPLOYEE_NOT_FOUND);
            }
            requireVersion(request.version(), employee);
            if (name.equals(employee.getName())) {
                return toView(employee);
            }
            // 自定义 SQL 不会触发实体审计填充，必须显式传入可信操作者与时刻。
            long actorId = audit.requireActorId();
            Instant now = audit.now();
            int updated = employees.updateName(tenantId, id, request.version(), name, actorId, now);
            if (updated != 1) {
                throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
            }
            employee.setName(name);
            employee.setVersion(nextVersion(employee));
            employee.setUpdaterId(actorId);
            employee.setUpdateTime(now);
            // 事件快照只带员工基础字段，不携带敏感资料。
            events.publish(HrmEventTypes.EMPLOYEE_UPDATED, tenantId, id,
                    new EmployeeBasicSnapshot(employee.getId(), employee.getEmployeeNo(), employee.getName(),
                            safeVersion(employee)), now);
            return toView(employee);
        }));
    }

    /**
     * 查看敏感资料并解密证件号；写安全审计日志（只含操作人/员工/时间/结果，不含字段值）。
     *
     * @param id 员工 ID
     * @return 敏感资料详情
     */
    public EmployeeProfileView getProfile(long id) {
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            if (employees.findById(tenantId, id) == null) {
                throw new BizException(HrmErrorCode.EMPLOYEE_NOT_FOUND);
            }
            // 敏感资料读取同样受数据范围约束
            ensureReadable(tenantId, id);
            EmployeeProfileData profile = profiles.findByEmployeeId(tenantId, id);
            if (profile == null) {
                throw new BizException(HrmErrorCode.PROFILE_NOT_FOUND);
            }
            long operatorId = audit.requireActorId();
            try {
                // 仅在只读事务内解密证件号；审计日志记录成功/失败结果，不写任何明文字段。
                String idNo = profile.getIdNoCipher() == null ? null : crypto.decryptIdNo(profile.getIdNoCipher());
                log.info("HRM profile viewed operatorId={} employeeId={} at={} result={}",
                        operatorId, id, dates.now(), AUDIT_SUCCESS);
                return new EmployeeProfileView(id, profile.getGenderCode(), profile.getBirthDate(),
                        profile.getMobile(), profile.getEmail(), profile.getIdType(), idNo,
                        safeVersion(profile));
            } catch (BizException ex) {
                log.warn("HRM profile view failed operatorId={} employeeId={} at={} result={} code={}",
                        operatorId, id, dates.now(), AUDIT_FAILURE, ex.getErrorCode().code());
                throw ex;
            }
        }));
    }

    /**
     * 新增或更新敏感资料；PUT 为全量替换，证件号成对校验并加密+Hmac 落库，不回显完整证件号。
     *
     * @param id 员工 ID
     * @param request 资料请求
     * @return 脱敏摘要
     */
    public EmployeeProfileSummary upsertProfile(long id, ProfileUpsertRequest request) {
        if (request == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        ProfileInputPolicy.NormalizedProfile input = ProfileInputPolicy.normalize(new ProfileInput(
                request.genderCode(), request.birthDate(), request.mobile(), request.email(),
                request.idType(), request.idNo()));
        return HrmPersistenceErrors.translate(() -> transactions.execute(() -> {
            long tenantId = tenantContext.requireTenantId();
            // 固定加锁顺序：先锁员工主行再锁资料行，避免与异动流程交叉死锁。
            if (employees.lockById(tenantId, id) == null) {
                throw new BizException(HrmErrorCode.EMPLOYEE_NOT_FOUND);
            }
            EmployeeProfileData existing = profiles.lockByEmployeeId(tenantId, id);
            // 进入持久化前完成证件号加密与摘要生成；未提供证件号时两者均为空。
            byte[] cipher = null;
            String hash = null;
            if (input.idNo() != null) {
                HrmCryptoService.EncryptedIdNo encrypted = crypto.encryptIdNo(input.idNo());
                cipher = encrypted.cipher();
                hash = encrypted.hash();
            }
            if (existing == null) {
                // 新增资料只接受未提供版本或 0，避免覆盖已有档案。
                if (request.version() != null && request.version() != 0) {
                    throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
                }
                EmployeeProfileData po = new EmployeeProfileData();
                po.setTenantId(tenantId);
                po.setEmployeeId(id);
                po.setGenderCode(input.genderCode());
                po.setBirthDate(input.birthDate());
                po.setMobile(input.mobile());
                po.setEmail(input.email());
                po.setIdType(input.idType());
                po.setIdNoCipher(cipher);
                po.setIdNoHash(hash);
                try {
                    po = profiles.insert(po);
                } catch (DuplicateKeyException ex) {
                    throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
                }
                return new EmployeeProfileSummary(id, input.genderCode(), input.birthDate(),
                        input.mobile(), input.email(), input.idType(),
                        HrmCryptoService.maskIdNo(input.idNo()), safeVersion(po));
            }
            if (request.version() == null || request.version() != safeVersion(existing)) {
                throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
            }
            long actorId = audit.requireActorId();
            Instant now = audit.now();
            int updated = profiles.updateProfile(tenantId, existing.getId(), request.version(),
                    input.genderCode(), input.birthDate(), input.mobile(), input.email(),
                    input.idType(), cipher, hash, actorId, now);
            if (updated != 1) {
                throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
            }
            // 响应仅回显脱敏证件号，不回显密文或完整明文。
            return new EmployeeProfileSummary(id, input.genderCode(), input.birthDate(),
                    input.mobile(), input.email(), input.idType(),
                    HrmCryptoService.maskIdNo(input.idNo()), request.version() + 1);
        }));
    }

    /**
     * 查询员工全部雇佣历史，按开始日倒序。
     *
     * @param employeeId 员工 ID
     * @return 雇佣历史
     */
    public List<EmploymentView> employments(long employeeId) {
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            if (employees.findById(tenantId, employeeId) == null) {
                throw new BizException(HrmErrorCode.EMPLOYEE_NOT_FOUND);
            }
            List<EmploymentData> rows = employments.findByEmployeeId(tenantId, employeeId);
            Locale locale = localeSupport.currentLocale();
            Map<Long, String> legalNames = names.resolveOrgDisplayNames(tenantId,
                    rows.stream().map(EmploymentData::getLegalEntityId).toList(),
                    locale, localeSupport.defaultLocale());
            List<EmploymentView> result = new ArrayList<>();
            for (EmploymentData row : rows) {
                result.add(new EmploymentView(row.getId(), row.getEmployeeId(), row.getLegalEntityId(),
                        legalNames.get(row.getLegalEntityId()),
                        EmploymentType.valueOf(row.getEmploymentType()),
                        EmploymentStatus.valueOf(row.getEmploymentStatus()),
                        row.getStartDate(), row.getEndDate(), row.getProbationEndDate(),
                        row.getVersion() == null ? 0 : row.getVersion()));
            }
            return result;
        }));
    }

    /**
     * 查询员工任职历史；传 asOf 时仅返回该日有效主任职，未传返回全部历史。
     *
     * @param employeeId 员工 ID
     * @param asOf 可选查询日
     * @return 任职记录
     */
    public List<AssignmentView> assignments(long employeeId, LocalDate asOf) {
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            if (employees.findById(tenantId, employeeId) == null) {
                throw new BizException(HrmErrorCode.EMPLOYEE_NOT_FOUND);
            }
            List<AssignmentData> rows = assignments.findByEmployeeId(tenantId, employeeId);
            List<AssignmentData> selected = new ArrayList<>();
            for (AssignmentData row : rows) {
                // asOf 非空时仅保留该日有效的主任职，按半开区间判断。
                if (asOf != null && !(Boolean.TRUE.equals(row.getIsPrimary())
                        && AssignmentPolicy.isEffective(row.getValidFrom(), row.getValidTo(), asOf))) {
                    continue;
                }
                selected.add(row);
            }
            Locale locale = localeSupport.currentLocale();
            Map<Long, String> orgNames = names.resolveOrgDisplayNames(tenantId,
                    selected.stream().map(AssignmentData::getOrgId).toList(),
                    locale, localeSupport.defaultLocale());
            Map<Long, String> positionNames = names.resolvePositionDisplayNames(tenantId,
                    selected.stream().map(AssignmentData::getPositionId).toList(),
                    locale, localeSupport.defaultLocale());
            List<AssignmentView> result = new ArrayList<>();
            for (AssignmentData row : selected) {
                result.add(new AssignmentView(row.getId(), row.getEmployeeId(), row.getEmploymentId(),
                        row.getOrgId(), orgNames.get(row.getOrgId()), row.getPositionId(),
                        positionNames.get(row.getPositionId()), row.getReportToAssignmentId(),
                        row.getValidFrom(), row.getValidTo(), Boolean.TRUE.equals(row.getIsPrimary())));
            }
            return result;
        }));
    }

    /**
     * 分页查询员工异动流水，按生效日与 ID 升序；原因文案经消息资源解析并回退原因编码。
     *
     * @param employeeId 员工 ID
     * @param query 查询条件
     * @return 异动流水分页结果
     */
    public PageResult<ChangeView> changes(long employeeId, ChangeQuery query) {
        if (query == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        if (query.fromDate() != null && query.toDate() != null
                && query.fromDate().isAfter(query.toDate())) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            if (employees.findById(tenantId, employeeId) == null) {
                throw new BizException(HrmErrorCode.EMPLOYEE_NOT_FOUND);
            }
            Locale locale = localeSupport.currentLocale();
            I18nMessageResolver resolver = messageResolvers.getIfAvailable();
            String changeType = query.changeType() == null ? null : query.changeType().name();
            var result = changes.page(tenantId, employeeId, changeType, query.fromDate(), query.toDate(), query);
            return HrmPages.map(result, row -> new ChangeView(
                    row.getId(), ChangeType.valueOf(row.getChangeType()), row.getEffectiveDate(),
                    row.getReasonCode(), resolveReasonText(resolver, row.getReasonCode(), locale),
                    row.getRemark(), row.getCreatorId(), row.getCreatorName(), row.getCreateTime(),
                    row.getFromEmploymentId(), row.getToEmploymentId(),
                    row.getFromPrimaryAssignmentId(), row.getToPrimaryAssignmentId(),
                    parseStatus(row.getFromStatus()), parseStatus(row.getToStatus())));
        }));
    }

    /**
     * 解析原因编码对应消息文案，缺翻译或编码为空时回退原因编码。
     *
     * @param resolver 国际化消息解析器，可为空
     * @param reasonCode 原因编码，可空
     * @param locale 目标 Locale
     * @return 原因文案或回退的原因编码
     */
    private static String resolveReasonText(I18nMessageResolver resolver, String reasonCode, Locale locale) {
        if (reasonCode == null) {
            return null;
        }
        if (resolver == null) {
            return reasonCode;
        }
        String key = "hrm.reason." + reasonCode.toLowerCase(Locale.ROOT).replace('_', '-');
        return resolver.resolve(key, locale, null, reasonCode);
    }

    /**
     * 将员工主档持久化对象转换为基本档案视图。
     *
     * @param employee 员工主档
     * @return 员工基本档案视图
     */
    private static EmployeeView toView(EmployeeData employee) {
        return new EmployeeView(employee.getId(), employee.getEmployeeNo(), employee.getName(),
                safeVersion(employee), employee.getCreatorId(), employee.getCreatorName(),
                employee.getCreateTime(), employee.getUpdaterId(), employee.getUpdateTime());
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
     * 取员工乐观锁版本号，空值按 0 处理。
     *
     * @param employee 员工主档
     * @return 版本号
     */
    private static int safeVersion(EmployeeData employee) {
        return employee.getVersion() == null ? 0 : employee.getVersion();
    }

    /**
     * 计算员工下一乐观锁版本号。
     *
     * @param employee 员工主档
     * @return 当前版本号加 1
     */
    private static int nextVersion(EmployeeData employee) {
        return safeVersion(employee) + 1;
    }

    /**
     * 校验请求版本号非空且与员工当前版本一致。
     *
     * @param requested 请求携带的版本号
     * @param employee 员工主档
     */
    private static void requireVersion(Integer requested, EmployeeData employee) {
        if (requested == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        if (requested != safeVersion(employee)) {
            throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
        }
    }

    /**
     * 取资料乐观锁版本号，空值按 0 处理。
     *
     * @param profile 敏感资料持久化对象
     * @return 版本号
     */
    private static int safeVersion(EmployeeProfileData profile) {
        return profile.getVersion() == null ? 0 : profile.getVersion();
    }
}
