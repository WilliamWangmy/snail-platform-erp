package com.snail.platform.iam.application.datapermission;

import com.snail.platform.framework.security.data.DataPermissionDecision;
import com.snail.platform.framework.security.data.DataPermissionProvider;
import com.snail.platform.framework.security.data.DataPermissionRequest;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.domain.DataScopeResolver;
import com.snail.platform.iam.domain.model.AccountRoleData;
import com.snail.platform.iam.domain.model.DataPermissionRuleData;
import com.snail.platform.iam.domain.model.RoleData;
import com.snail.platform.iam.domain.repository.AccountRoleRepository;
import com.snail.platform.iam.domain.repository.DataPermissionRuleRepository;
import com.snail.platform.iam.domain.repository.RoleRepository;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * IAM 数据权限提供者：按主体（账号/角色）与业务域命中规则，交给 DataScopeResolver 裁决（详细设计 §6.7）。
 *
 * <p>supports 判定稳定：仅当 domain 命中规则表已有配置时受理；未命中、冲突、异常一律默认拒绝，
 * 不抛异常给调用方；租户行过滤由 framework-data 独立叠加。</p>
 */
@Component
public class IamDataPermissionProvider implements DataPermissionProvider {

    /** 数据权限规则持久化仓库。 */
    private final DataPermissionRuleRepository ruleRepository;
    /** 账号角色授权仓库。 */
    private final AccountRoleRepository accountRoleRepository;
    /** 角色持久化仓库。 */
    private final RoleRepository roleRepository;

    /** 范围裁决器。 */
    private final DataScopeResolver resolver;
    /** 可信租户上下文。 */
    private final IamTenantContext tenantContext;

    /**
     * 创建提供者。
     *
     * @param resolver 范围裁决器
     * @param tenantContext 租户上下文
     * @param ruleRepository 数据权限规则持久化仓库
     * @param accountRoleRepository 账号角色授权仓库
     * @param roleRepository 角色持久化仓库
     */
    public IamDataPermissionProvider(DataPermissionRuleRepository ruleRepository,
                        AccountRoleRepository accountRoleRepository,
                        RoleRepository roleRepository,
                        DataScopeResolver resolver,
                        IamTenantContext tenantContext) {
        this.ruleRepository = ruleRepository;
        this.accountRoleRepository = accountRoleRepository;
        this.roleRepository = roleRepository;
        this.resolver = resolver;
        this.tenantContext = tenantContext;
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
        return ruleRepository.existsDomain(request.tenantId(), request.resource());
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
            List<DataPermissionRuleData> accountRules = ruleRepository.listEnabledByPrincipal(
                    tenantId, request.resource(), "ACCOUNT", accountId);
            if (!accountRules.isEmpty()) {
                return ruleRepository.resolve(resolver, highestPriority(accountRules), accountId);
            }
            // 2) 角色主体规则：principalId 为角色 ID
            List<Long> roleIds = activeRoleIds(tenantId, accountId);
            if (roleIds.isEmpty()) {
                return DataPermissionDecision.deny();
            }
            List<DataPermissionRuleData> roleRules = ruleRepository.listEnabledByRoles(
                    tenantId, request.resource(), roleIds);
            if (roleRules.isEmpty()) {
                // 未命中任何规则：失败关闭
                return DataPermissionDecision.deny();
            }
            return ruleRepository.resolve(resolver, highestPriority(roleRules), accountId);
        } catch (RuntimeException ex) {
            // 执行异常一律默认拒绝，不把失败转嫁给调用方
            return DataPermissionDecision.deny();
        }
    }

    /**
     * 取最高优先级规则组（优先级数值最小的一组）。
     *
     * @param rules 按 priority 升序的规则列表
     * @return 最高优先级组
     */
    private List<DataPermissionRuleData> highestPriority(List<DataPermissionRuleData> rules) {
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
        List<Long> granted = accountRoleRepository.listActiveGrants(tenantId, accountId, now)
                .stream().map(AccountRoleData::getRoleId).toList();
        if (granted.isEmpty()) {
            return List.of();
        }
        Set<Long> enabled = roleRepository.listEnabledByIds(tenantId, granted)
                .stream().map(RoleData::getId).collect(java.util.stream.Collectors.toSet());
        return granted.stream().filter(enabled::contains).distinct().toList();
    }
}
