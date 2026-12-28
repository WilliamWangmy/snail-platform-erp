package com.snail.platform.iam.application.datapermission;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.framework.security.data.DataPermissionDecision;
import com.snail.platform.framework.security.data.DataPermissionProvider;
import com.snail.platform.framework.security.data.DataPermissionRequest;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.domain.DataScopeResolver;
import com.snail.platform.iam.infrastructure.persistence.mapper.datarule.DataPermissionRuleMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.AccountRoleMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.RoleMapper;
import com.snail.platform.iam.infrastructure.persistence.po.datarule.DataPermissionRulePo;
import com.snail.platform.iam.infrastructure.persistence.po.role.AccountRolePo;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePo;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;

/**
 * IAM 数据权限提供者：按主体（账号/角色）与业务域命中规则，交给 DataScopeResolver 裁决（详细设计 §6.7）。
 *
 * <p>supports 判定稳定：仅当 domain 命中规则表已有配置时受理；未命中、冲突、异常一律默认拒绝，
 * 不抛异常给调用方；租户行过滤由 framework-data 独立叠加。</p>
 */
@Component
public class IamDataPermissionProvider implements DataPermissionProvider {

    /** 模块级 Mapper 获取入口，所有 Mapper 经 IAM 专属 SqlSessionTemplate 代理访问。 */
    private final IamPersistence persistence;

    /** 范围裁决器。 */
    private final DataScopeResolver resolver;
    /** 可信租户上下文。 */
    private final IamTenantContext tenantContext;

    /**
     * 创建提供者。
     *
     * @param resolver 范围裁决器
     * @param tenantContext 租户上下文
     * @param persistence 模块级 Mapper 获取入口
     */
    public IamDataPermissionProvider(IamPersistence persistence,
                        DataScopeResolver resolver,
                        IamTenantContext tenantContext) {
        this.persistence = persistence;
        this.resolver = resolver;
        this.tenantContext = tenantContext;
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
     * 获取账号角色 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return AccountRoleMapper 代理
     */
    private AccountRoleMapper accountRoleMapper() {
        return persistence.mapper(AccountRoleMapper.class);
    }

    /**
     * 获取角色 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return RoleMapper 代理
     */
    private RoleMapper roleMapper() {
        return persistence.mapper(RoleMapper.class);
    }

    /**
     * 受理判定：domain 已存在任一规则时受理，保证同一请求判定结果稳定。
     *
     * @param request 数据权限请求
     * @return 受理返回 true
     */
    @Override
    public boolean supports(DataPermissionRequest request) {
        // 以规则表是否有该域配置为准，不依赖请求参数
        Long count = ruleMapper().selectCount(new LambdaQueryWrapper<DataPermissionRulePo>()
                .eq(DataPermissionRulePo::getTenantId, request.tenantId())
                .eq(DataPermissionRulePo::getDeleted, 0)
                .eq(DataPermissionRulePo::getDomain, request.resource()));
        return count != null && count > 0;
    }

    /**
     * 裁决：合并账号主体与角色主体的最高优先级规则，交由 DataScopeResolver 输出结构化范围。
     *
     * @param request 数据权限请求
     * @return 允许（携带范围）或默认拒绝
     */
    @Override
    public DataPermissionDecision decide(DataPermissionRequest request) {
        try {
            long tenantId = tenantContext.requireTenantId();
            long accountId = request.principal().userId() == null ? -1 : request.principal().userId();
            // 1) 账号主体规则优先：命中即裁决，不再叠加角色规则
            List<DataPermissionRulePo> accountRules = selectRules(tenantId, request.resource(), "ACCOUNT", accountId);
            if (!accountRules.isEmpty()) {
                return resolver.resolve(highestPriority(accountRules), accountId);
            }
            // 2) 角色主体规则：principalId 为角色 ID
            List<Long> roleIds = activeRoleIds(tenantId, accountId);
            if (roleIds.isEmpty()) {
                return DataPermissionDecision.deny();
            }
            List<DataPermissionRulePo> roleRules = ruleMapper().selectList(new LambdaQueryWrapper<DataPermissionRulePo>()
                    .eq(DataPermissionRulePo::getTenantId, tenantId)
                    .eq(DataPermissionRulePo::getDeleted, 0)
                    .eq(DataPermissionRulePo::getStatus, "ENABLED")
                    .eq(DataPermissionRulePo::getDomain, request.resource())
                    .eq(DataPermissionRulePo::getPrincipalType, "ROLE")
                    .in(DataPermissionRulePo::getPrincipalId, roleIds)
                    .orderByAsc(DataPermissionRulePo::getPriority));
            if (roleRules.isEmpty()) {
                // 未命中任何规则：失败关闭
                return DataPermissionDecision.deny();
            }
            return resolver.resolve(highestPriority(roleRules), accountId);
        } catch (RuntimeException ex) {
            // 执行异常一律默认拒绝，不把失败转嫁给调用方
            return DataPermissionDecision.deny();
        }
    }

    /**
     * 查询指定主体的启用规则（按优先级升序）。
     *
     * @param tenantId 租户 ID
     * @param domain 业务域
     * @param principalType 主体类型
     * @param principalId 主体 ID
     * @return 规则列表
     */
    private List<DataPermissionRulePo> selectRules(long tenantId, String domain, String principalType, long principalId) {
        return ruleMapper().selectList(new LambdaQueryWrapper<DataPermissionRulePo>()
                .eq(DataPermissionRulePo::getTenantId, tenantId)
                .eq(DataPermissionRulePo::getDeleted, 0)
                .eq(DataPermissionRulePo::getStatus, "ENABLED")
                .eq(DataPermissionRulePo::getDomain, domain)
                .eq(DataPermissionRulePo::getPrincipalType, principalType)
                .eq(DataPermissionRulePo::getPrincipalId, principalId)
                .orderByAsc(DataPermissionRulePo::getPriority));
    }

    /**
     * 取最高优先级规则组（优先级数值最小的一组）。
     *
     * @param rules 按 priority 升序的规则列表
     * @return 最高优先级组
     */
    private List<DataPermissionRulePo> highestPriority(List<DataPermissionRulePo> rules) {
        int top = rules.get(0).getPriority() == null ? Integer.MAX_VALUE : rules.get(0).getPriority();
        return rules.stream().filter(r -> r.getPriority() != null && r.getPriority() == top).toList();
    }

    /**
     * 查询账号当前有效授权的角色 ID 集合。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 角色 ID 列表
     */
    private List<Long> activeRoleIds(long tenantId, long accountId) {
        Instant now = Instant.now();
        List<Long> granted = accountRoleMapper().selectList(new LambdaQueryWrapper<AccountRolePo>()
                .eq(AccountRolePo::getTenantId, tenantId)
                .eq(AccountRolePo::getAccountId, accountId)
                .eq(AccountRolePo::getStatus, "ACTIVE")
                .and(w -> w.isNull(AccountRolePo::getValidFrom).or().le(AccountRolePo::getValidFrom, now))
                .and(w -> w.isNull(AccountRolePo::getValidTo).or().gt(AccountRolePo::getValidTo, now)))
                .stream().map(AccountRolePo::getRoleId).toList();
        if (granted.isEmpty()) {
            return List.of();
        }
        Set<Long> enabled = roleMapper().selectList(new LambdaQueryWrapper<RolePo>()
                        .eq(RolePo::getTenantId, tenantId)
                        .eq(RolePo::getStatus, "ENABLED")
                        .in(RolePo::getId, granted)
                        .eq(RolePo::getDeleted, 0))
                .stream().map(RolePo::getId).collect(java.util.stream.Collectors.toSet());
        return granted.stream().filter(enabled::contains).distinct().toList();
    }
}
