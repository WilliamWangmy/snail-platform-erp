package com.snail.platform.iam.application.datapermission;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
import com.snail.platform.iam.infrastructure.convert.DataRuleConverter;
import com.snail.platform.iam.infrastructure.event.IamEventPublisher;
import com.snail.platform.iam.infrastructure.persistence.mapper.datarule.DataPermissionRuleMapper;
import com.snail.platform.iam.infrastructure.persistence.po.datarule.DataPermissionRulePo;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;

/**
 * 数据权限规则应用服务：规则维护、scope_ids 校验与变更事件发布（详细设计 §4.6）。
 */
@Component
public class DataPermissionRuleApplicationService {

    /** 模块级 Mapper 获取入口，所有 Mapper 经 IAM 专属 SqlSessionTemplate 代理访问。 */
    private final IamPersistence persistence;

    /** 范围裁决器（scope_ids 校验复用）。 */
    private final DataScopeResolver resolver;
    /** 事务模板。 */
    private final IamTransactions transactions;
    /** 租户上下文。 */
    private final IamTenantContext tenantContext;
    /** 事件发布。 */
    private final IamEventPublisher events;
    /** 规则 PO → 视图映射器。 */
    private final DataRuleConverter ruleConverter;
    /** 审计写入器。 */
    private final IamAuditWriter audit;

    /**
     * 创建规则应用服务。
     *
     * @param resolver 范围裁决器
     * @param transactions 事务模板
     * @param tenantContext 租户上下文
     * @param events 事件发布
     * @param ruleConverter 规则映射器
     * @param audit 审计写入器
     * @param persistence 模块级 Mapper 获取入口
     */
    public DataPermissionRuleApplicationService(IamPersistence persistence,
                        DataScopeResolver resolver,
                        IamTransactions transactions,
                        IamTenantContext tenantContext,
                        IamEventPublisher events,
                        DataRuleConverter ruleConverter,
                        IamAuditWriter audit) {
        this.persistence = persistence;
        this.resolver = resolver;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.events = events;
        this.ruleConverter = ruleConverter;
        this.audit = audit;
    }

    /**
     * 获取数据权限规则 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return DataPermissionRuleMapper 代理
     */
    private DataPermissionRuleMapper ruleMapper() {
        return persistence.mapper(DataPermissionRuleMapper.class);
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
            DataPermissionRulePo po = new DataPermissionRulePo();
            po.setTenantId(tenantId);
            po.setPrincipalType(request.principalType());
            po.setPrincipalId(request.principalId());
            po.setDomain(request.domain().trim());
            po.setResourceType(request.resourceType().trim());
            po.setScopeType(request.scopeType().name());
            po.setScopeIdsFromList(request.scopeIds());
            po.setPriority(request.priority() == null ? 100 : request.priority());
            po.setStatus("ENABLED");
            ruleMapper().insert(po);
            audit.writeTenantEvent("DATA_RULE_CREATED", null, null, null, "SUCCESS",
                    "{\"ruleId\":" + po.getId() + ",\"domain\":\"" + IamAuditJson.escape(po.getDomain())
                    + "\",\"resourceType\":\"" + IamAuditJson.escape(po.getResourceType())
                    + "\",\"principalType\":\"" + IamAuditJson.escape(po.getPrincipalType())
                    + "\",\"principalId\":" + po.getPrincipalId() + "}");
            publishChanged(tenantId, po);
            return ruleConverter.toView(po);
        });
    }

    /**
     * 更新规则。
     *
     * @param id 规则 ID
     * @param request 保存请求
     * @return 规则视图
     */
    public DataRuleView update(long id, DataRuleSaveRequest request) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.execute(() -> {
            validateScopes(request);
            DataPermissionRulePo po = requireRule(tenantId, id);
            po.setPrincipalType(request.principalType());
            po.setPrincipalId(request.principalId());
            po.setDomain(request.domain().trim());
            po.setResourceType(request.resourceType().trim());
            po.setScopeType(request.scopeType().name());
            po.setScopeIdsFromList(request.scopeIds());
            po.setPriority(request.priority());
            po.setVersion(request.version());
            if (ruleMapper().updateById(po) == 0) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            audit.writeTenantEvent("DATA_RULE_UPDATED", null, null, null, "SUCCESS",
                    "{\"ruleId\":" + id + ",\"domain\":\"" + IamAuditJson.escape(po.getDomain())
                    + "\",\"resourceType\":\"" + IamAuditJson.escape(po.getResourceType()) + "\"}");
            publishChanged(tenantId, requireRule(tenantId, id));
            return ruleConverter.toView(requireRule(tenantId, id));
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
        LambdaQueryWrapper<DataPermissionRulePo> wrapper = new LambdaQueryWrapper<DataPermissionRulePo>()
                .eq(DataPermissionRulePo::getTenantId, tenantId)
                .eq(DataPermissionRulePo::getDeleted, 0)
                .eq(domain != null && !domain.isBlank(), DataPermissionRulePo::getDomain, domain)
                .orderByAsc(DataPermissionRulePo::getPriority)
                .orderByAsc(DataPermissionRulePo::getId);
        IPage<DataPermissionRulePo> result = ruleMapper().selectPage(Page.of(page, size), wrapper);
        List<DataRuleView> items = result.getRecords().stream().map(ruleConverter::toView).toList();
        return com.snail.platform.framework.core.response.PageResult.of(items, result.getTotal(), page, size);
    }

    /**
     * 校验集合类范围 scope_ids：非空、去重、全为正整数；非集合类型必须为空。
     *
     * @param request 保存请求
     */
    private void validateScopes(DataRuleSaveRequest request) {
        boolean collection = request.scopeType() == DataScopeType.ORGANIZATIONS
                || request.scopeType() == DataScopeType.CUSTOMERS;
        if (!collection) {
            if (request.scopeIds() != null && !request.scopeIds().isEmpty()) {
                throw new BizException(IamErrorCode.DATA_RULE_INVALID);
            }
            return;
        }
        // 集合类必须非空去重且全为正整数
        if (request.scopeIds() == null || request.scopeIds().isEmpty()
                || request.scopeIds().stream().anyMatch(id -> id == null || id <= 0)
                || request.scopeIds().stream().distinct().count() != request.scopeIds().size()) {
            throw new BizException(IamErrorCode.DATA_RULE_INVALID);
        }
    }

    /**
     * 发布规则变更事件。
     *
     * @param tenantId 租户 ID
     * @param po 规则 PO
     */
    private void publishChanged(long tenantId, DataPermissionRulePo po) {
        events.publish(IamEventTypes.DATA_RULE_CHANGED, tenantId, po.getId(),
                new DataRuleChangedPayload(tenantId, po.getDomain(), po.getResourceType(),
                        po.getId(), po.getVersion() == null ? 1 : po.getVersion(), Instant.now()));
    }

    /**
     * 加载租户内规则。
     *
     * @param tenantId 租户 ID
     * @param id 规则 ID
     * @return 规则 PO
     */
    private DataPermissionRulePo requireRule(long tenantId, long id) {
        DataPermissionRulePo po = ruleMapper().selectOne(new LambdaQueryWrapper<DataPermissionRulePo>()
                .eq(DataPermissionRulePo::getTenantId, tenantId)
                .eq(DataPermissionRulePo::getId, id)
                .eq(DataPermissionRulePo::getDeleted, 0));
        if (po == null) {
            throw new BizException(IamErrorCode.DATA_RULE_NOT_FOUND);
        }
        return po;
    }

}
