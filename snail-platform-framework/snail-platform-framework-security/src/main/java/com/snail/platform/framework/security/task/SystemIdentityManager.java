package com.snail.platform.framework.security.task;

import com.snail.platform.framework.security.config.SnailSecurityProperties;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.principal.PrincipalType;
import java.util.Objects;
import java.util.Set;

/**
 * 无用户系统任务的显式系统主体管理器。
 *
 * <p>系统主体必须使用应用显式配置并装配的 {@code snail.security.system-principal}，
 * 具有独立主体类型、正整数操作者 ID 和非空且不超过 64 字符的显示名；
 * 系统主体不得冒用任意用户，只能绑定任务所属的可信租户或允许的全局范围。
 * 未配置系统主体或缺少任务租户元数据时，不得以匿名身份执行需要登录审计
 * 或受保护租户数据的任务。</p>
 */
public final class SystemIdentityManager {

    /** 安全配置。 */
    private final SnailSecurityProperties properties;

    /**
     * 创建系统主体管理器。
     *
     * @param properties 安全配置
     */
    public SystemIdentityManager(SnailSecurityProperties properties) {
        this.properties = Objects.requireNonNull(properties, "properties");
    }

    /**
     * 判断系统主体是否已配置。
     *
     * @return 已配置返回 true
     */
    public boolean isConfigured() {
        return properties.getSystemPrincipal() != null;
    }

    /**
     * 获取配置的系统主体本地快照。
     *
     * @return 系统主体
     * @throws IllegalStateException 未配置系统主体时抛出，调用方必须拒绝执行任务
     */
    public PlatformPrincipal systemPrincipal() {
        SnailSecurityProperties.SystemPrincipalProperties config = requireConfigured();
        return new PlatformPrincipal(
                PrincipalType.SYSTEM,
                config.getOperatorId(),
                "system-principal",
                "local",
                config.getDisplayName().trim(),
                null,
                null,
                "system",
                null,
                Set.of(),
                config.isAllTenants() ? Set.of() : Set.copyOf(config.getTenantIds()));
    }

    /**
     * 为指定目标租户打开系统主体身份作用域；租户绑定与恢复由作用域完成，
     * 实际数据访问仍必须经 framework-data 受控入口逐租户执行。
     *
     * @param tenantId 目标租户 ID，必须为正整数
     * @return 作用域句柄
     * @throws IllegalStateException 未配置系统主体时抛出
     * @throws IllegalArgumentException 租户非法或不在允许范围内时抛出
     */
    public IdentityScope openForTenant(long tenantId) {
        SnailSecurityProperties.SystemPrincipalProperties config = requireConfigured();
        if (tenantId <= 0) {
            throw new IllegalArgumentException("tenantId must be positive");
        }
        if (!canOperateTenant(tenantId)) {
            // 未在允许范围内的租户一律拒绝，防止任务越权访问其他租户
            throw new IllegalArgumentException("system principal is not allowed to operate tenant " + tenantId);
        }
        return IdentityScope.openSystem(systemPrincipal(), tenantId, config.isAllTenants());
    }

    /**
     * 判断系统主体是否配置了全局范围（all-tenants）；仅全局范围允许调用 {@link #openGlobal()}。
     *
     * @return 允许返回 true
     */
    public boolean isGlobalScopeAllowed() {
        SnailSecurityProperties.SystemPrincipalProperties config = properties.getSystemPrincipal();
        return config != null && config.isAllTenants();
    }

    /**
     * 打开系统主体的全局作用域；仅全局范围配置（all-tenants）允许调用，
     * 受保护租户数据访问仍必须由数据层受控入口显式绑定租户。
     *
     * @return 作用域句柄
     * @throws IllegalStateException 未配置系统主体或未开启全局范围时抛出
     */
    public IdentityScope openGlobal() {
        SnailSecurityProperties.SystemPrincipalProperties config = requireConfigured();
        if (!config.isAllTenants()) {
            throw new IllegalStateException(
                    "system principal is not configured with all-tenants scope; bind a trusted tenant instead");
        }
        return IdentityScope.openSystem(systemPrincipal(), null, true);
    }

    /**
     * 判断系统主体是否允许操作指定租户；全局范围配置放行任意正整数租户，
     * 否则仅允许配置的租户集合。
     *
     * @param tenantId 目标租户 ID
     * @return 允许返回 true
     */
    public boolean canOperateTenant(long tenantId) {
        SnailSecurityProperties.SystemPrincipalProperties config = properties.getSystemPrincipal();
        if (config == null || tenantId <= 0) {
            return false;
        }
        return config.isAllTenants() || config.getTenantIds().contains(tenantId);
    }

    /**
     * 判断给定系统主体是否与当前配置一致且允许操作指定租户。
     *
     * @param principal 待校验的系统主体
     * @param tenantId 目标租户 ID
     * @return 允许返回 true
     */
    public boolean canOperateTenant(PlatformPrincipal principal, long tenantId) {
        if (principal == null || principal.principalType() != PrincipalType.SYSTEM) {
            return false;
        }
        SnailSecurityProperties.SystemPrincipalProperties config = properties.getSystemPrincipal();
        if (config == null || !Objects.equals(principal.userId(), config.getOperatorId())) {
            // 主体必须与当前配置的系统主体一致，防止作用域外冒用
            return false;
        }
        return canOperateTenant(tenantId);
    }

    private SnailSecurityProperties.SystemPrincipalProperties requireConfigured() {
        SnailSecurityProperties.SystemPrincipalProperties config = properties.getSystemPrincipal();
        if (config == null) {
            throw new IllegalStateException(
                    "system principal is not configured; configure snail.security.system-principal or reject the task");
        }
        return config;
    }
}
