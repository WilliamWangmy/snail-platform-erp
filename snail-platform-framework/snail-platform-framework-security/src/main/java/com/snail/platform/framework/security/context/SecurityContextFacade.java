package com.snail.platform.framework.security.context;

import com.snail.platform.framework.security.principal.PlatformPrincipal;
import java.util.Collection;
import java.util.Optional;

/**
 * 只读安全上下文门面。
 *
 * <p>仅提供读取当前主体、当前租户、当前法人及权限判断结果的方法，
 * 不暴露可修改的 SecurityContext、认证集合或租户字段；
 * 上下文缺失时返回空结果，由调用方失败关闭。</p>
 */
public interface SecurityContextFacade {

    /**
     * 获取当前可信主体。
     *
     * @return 平台主体；上下文缺失时为空
     */
    Optional<PlatformPrincipal> currentPrincipal();

    /**
     * 获取当前租户 ID；优先显式作用域绑定，其次主体自身租户。
     *
     * @return 正整数租户 ID；上下文缺失时为空
     */
    Optional<Long> currentTenantId();

    /**
     * 获取当前法人 ID。
     *
     * @return 正整数法人 ID；上下文缺失时为空
     */
    Optional<Long> currentLegalEntityId();

    /**
     * 判断当前主体是否持有指定权限码；空白码一律视为不持有。
     *
     * @param permissionCode 权限码
     * @return 持有返回 true
     */
    boolean hasPermission(String permissionCode);

    /**
     * 判断当前主体是否持有全部权限码；要求集合为空、权限缺失或上下文缺失时拒绝。
     *
     * @param permissionCodes 所需权限码集合
     * @return 全部持有返回 true
     */
    boolean hasAllPermissions(Collection<String> permissionCodes);
}
