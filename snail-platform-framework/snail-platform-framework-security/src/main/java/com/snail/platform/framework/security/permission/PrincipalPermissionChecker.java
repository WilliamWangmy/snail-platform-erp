package com.snail.platform.framework.security.permission;

import com.snail.platform.framework.security.context.SecurityContextFacade;
import java.util.Collection;
import java.util.Objects;

/**
 * 基于只读安全上下文的权限检查器默认实现。
 */
public final class PrincipalPermissionChecker implements PermissionChecker {

    /** 只读安全上下文门面。 */
    private final SecurityContextFacade securityContextFacade;

    /**
     * 创建权限检查器。
     *
     * @param securityContextFacade 安全上下文门面
     */
    public PrincipalPermissionChecker(SecurityContextFacade securityContextFacade) {
        this.securityContextFacade = Objects.requireNonNull(securityContextFacade, "securityContextFacade");
    }

    @Override
    public boolean hasPermission(String permissionCode) {
        return securityContextFacade.hasPermission(permissionCode);
    }

    @Override
    public boolean hasAllPermissions(Collection<String> permissionCodes) {
        return securityContextFacade.hasAllPermissions(permissionCodes);
    }
}
