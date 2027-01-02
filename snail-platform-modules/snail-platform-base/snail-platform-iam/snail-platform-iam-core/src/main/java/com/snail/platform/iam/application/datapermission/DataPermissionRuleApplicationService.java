package com.snail.platform.iam.application.datapermission;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.dto.datarule.DataRuleSaveRequest;
import com.snail.platform.iam.api.dto.datarule.DataRuleView;
import com.snail.platform.iam.api.enums.DataScopeType;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.api.event.DataRuleChangedPayload;
import com.snail.platform.iam.api.event.IamEventTypes;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.application.audit.IamAuditJson;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.config.IamTransactions;
import com.snail.platform.iam.domain.DataScopeResolver;
import com.snail.platform.iam.domain.model.DataPermissionRuleData;
import com.snail.platform.iam.infrastructure.event.IamEventPublisher;
import com.snail.platform.iam.domain.repository.DataPermissionRuleRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 数据权限规则应用服务：规则维护、scope_ids 校验与变更事件发布（详细设计 §4.6）。
 */
@Component
public class DataPermissionRuleApplicationService {

    /** 数据权限规则持久化仓库。 */
    private final DataPermissionRuleRepository ruleRepository;

    /** 范围裁决器（scope_ids 校验复用）。 */
    private final DataScopeResolver resolver;
    /** 事务模板。 */
    private final IamTransactions transactions;
    /** 租户上下文。 */
    private final IamTenantContext tenantContext;
    /** 事件发布。 */
    private final IamEventPublisher events;
    /** 审计写入器。 */
    private final IamAuditWriter audit;

    /**
     * 创建规则应用服务。
     *
     * @param resolver 范围裁决器
     * @param transactions 事务模板
     * @param tenantContext 租户上下文
     * @param events 事件发布
     * @param audit 审计写入器
     * @param ruleRepository 数据权限规则持久化仓库
     */
    public DataPermissionRuleApplicationService(DataPermissionRuleRepository ruleRepository,
                        DataScopeResolver resolver,
                        IamTransactions transactions,
                        IamTenantContext tenantContext,
                        IamEventPublisher events,
                        IamAuditWriter audit) {
        this.ruleRepository = ruleRepository;
        this.resolver = resolver;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.events = events;
        this.audit = audit;
    }

    /**
     * 创建规则：校验 scope_ids 与同优先级冲突后入库。
     *
     * @param request 保存请求
     * @return 规则视图
     */
    public DataRuleView create(DataRuleSaveRequest request) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.execute(() -> {
            validateScopes(request);
            DataPermissionRuleData po = new DataPermissionRuleData();
            po.setTenantId(tenantId);
            po.setPrincipalType(request.principalType());
            po.setPrincipalId(request.principalId());
            po.setDomain(request.domain().trim());
            po.setResourceType(request.resourceType().trim());
            po.setScopeType(request.scopeType().name());
            po.setScopeIdsFromList(request.scopeIds());
            po.setPriority(request.priority() == null ? 100 : request.priority());
            po.setStatus("ENABLED");
            DataPermissionRuleData created = ruleRepository.insert(po);
            audit.writeTenantEvent("DATA_RULE_CREATED", null, null, null, "SUCCESS",
                    "{\"ruleId\":" + created.getId() + ",\"domain\":\"" + IamAuditJson.escape(created.getDomain())
                    + "\",\"resourceType\":\"" + IamAuditJson.escape(created.getResourceType())
                    + "\",\"principalType\":\"" + IamAuditJson.escape(created.getPrincipalType())
                    + "\",\"principalId\":" + created.getPrincipalId() + "}");
            publishChanged(tenantId, created);
            return ruleRepository.toView(created);
        });
    }

    /**
     * 更新规则：必须携带读取时的乐观锁版本（缺失返回 400，冲突返回 409）；
     * priority 缺省时保留原值。
     *
     * @param id 规则 ID
     * @param request 保存请求
     * @return 规则视图
     */
    public DataRuleView update(long id, DataRuleSaveRequest request) {
        long tenantId = tenantContext.requireTenantId();
        // PATCH 复用保存 DTO（创建时 version 可空），更新路径必须显式校验，避免拆箱 NPE
        Integer expectedVersion = request.version();
        if (expectedVersion == null) {
            throw new BizException(IamErrorCode.REQUEST_INVALID);
        }
        return transactions.execute(() -> {
            validateScopes(request);
            DataPermissionRuleData po = requireRule(tenantId, id);
            po.setPrincipalType(request.principalType());
            po.setPrincipalId(request.principalId());
            po.setDomain(request.domain().trim());
            po.setResourceType(request.resourceType().trim());
            po.setScopeType(request.scopeType().name());
            po.setScopeIdsFromList(request.scopeIds());
            if (request.priority() != null) {
                po.setPriority(request.priority());
            }
            po.setVersion(expectedVersion);
            if (!ruleRepository.updateOptimistic(po, expectedVersion)) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            audit.writeTenantEvent("DATA_RULE_UPDATED", null, null, null, "SUCCESS",
                    "{\"ruleId\":" + id + ",\"domain\":\"" + IamAuditJson.escape(po.getDomain())
                    + "\",\"resourceType\":\"" + IamAuditJson.escape(po.getResourceType()) + "\"}");
            publishChanged(tenantId, requireRule(tenantId, id));
            return ruleRepository.toView(requireRule(tenantId, id));
        });
    }

    /**
     * 分页查询规则列表。
     *
     * @param page 页码
     * @param size 每页条数
     * @param domain 业务域过滤，可空
     * @return 规则视图分页
     */
    public com.snail.platform.framework.core.response.PageResult<DataRuleView> list(int page, int size, String domain) {
        long tenantId = tenantContext.requireTenantId();
        return ruleRepository.page(tenantId, page, size, domain);
    }

    /**
     * 校验范围参数：集合类（ORGANIZATIONS/CUSTOMERS）scope_ids 非空、去重、全为正整数；
     * 部门类（DEPARTMENT/DEPARTMENT_WITH_CHILDREN）scope_ids 可空，非空时必须恰好一个正整数部门 ID
     * （与 DataScopeResolver 取 scope_ids 首元素为部门 ID 的契约一致）；
     * ALL/SELF 必须为空。
     *
     * @param request 保存请求
     */
    private void validateScopes(DataRuleSaveRequest request) {
        DataScopeType type = request.scopeType();
        List<Long> scopeIds = request.scopeIds();
        if (type == DataScopeType.ORGANIZATIONS || type == DataScopeType.CUSTOMERS) {
            // 集合类必须非空去重且全为正整数
            if (scopeIds == null || scopeIds.isEmpty()
                    || scopeIds.stream().anyMatch(id -> id == null || id <= 0)
                    || scopeIds.stream().distinct().count() != scopeIds.size()) {
                throw new BizException(IamErrorCode.DATA_RULE_INVALID);
            }
            return;
        }
        if (type == DataScopeType.DEPARTMENT || type == DataScopeType.DEPARTMENT_WITH_CHILDREN) {
            // 部门类：允许携带单个部门 ID（裁决器以 scope_ids 首元素为部门 ID）；空集留给后续按账号部门动态解析
            if (scopeIds != null && !scopeIds.isEmpty()) {
                if (scopeIds.size() != 1 || scopeIds.get(0) == null || scopeIds.get(0) <= 0) {
                    throw new BizException(IamErrorCode.DATA_RULE_INVALID);
                }
            }
            return;
        }
        // ALL/SELF 不得携带 scope_ids
        if (scopeIds != null && !scopeIds.isEmpty()) {
            throw new BizException(IamErrorCode.DATA_RULE_INVALID);
        }
    }

    /**
     * 发布规则变更事件。
     *
     * @param tenantId 租户 ID
     * @param po 规则 PO
     */
    private void publishChanged(long tenantId, DataPermissionRuleData po) {
        events.publish(IamEventTypes.DATA_RULE_CHANGED, tenantId, po.getId(),
                new DataRuleChangedPayload(tenantId, po.getDomain(), po.getResourceType(),
                        po.getId(), po.getVersion() == null ? 1 : po.getVersion(), Instant.now()));
    }

    /**
     * 加载租户内规则。
     *
     * @param tenantId 租户 ID
     * @param id 规则 ID
     * @return 规则数据
     */
    private DataPermissionRuleData requireRule(long tenantId, long id) {
        DataPermissionRuleData po = ruleRepository.findInTenant(tenantId, id);
        if (po == null) {
            throw new BizException(IamErrorCode.DATA_RULE_NOT_FOUND);
        }
        return po;
    }

}
