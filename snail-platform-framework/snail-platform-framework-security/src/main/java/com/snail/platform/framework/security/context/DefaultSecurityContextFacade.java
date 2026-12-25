package com.snail.platform.framework.security.context;

import com.snail.platform.framework.security.principal.PlatformAuthentication;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.task.SnailIdentityHolder;
import java.util.Collection;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 默认只读安全上下文门面。
 *
 * <p>身份解析顺序：显式身份作用域绑定（线程级）→ 请求线程内已认证的
 * 平台认证结果。登录人、租户和法人只能来自已验证令牌或受控绑定上下文，
 * 不读取请求头、查询参数、MDC 或线程名作为身份来源。</p>
 */
public final class DefaultSecurityContextFacade implements SecurityContextFacade {

    @Override
    public Optional<PlatformPrincipal> currentPrincipal() {
        SnailIdentityHolder.Bound bound = SnailIdentityHolder.get();
        if (bound != null && bound.principal() != null) {
            return Optional.of(bound.principal());
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof PlatformAuthentication platform) {
            return Optional.of(platform.platformPrincipal());
        }
        return Optional.empty();
    }

    @Override
    public Optional<Long> currentTenantId() {
        SnailIdentityHolder.Bound bound = SnailIdentityHolder.get();
        if (bound != null && bound.tenantId() != null && bound.tenantId() > 0) {
            // 显式作用域绑定的租户优先（如受控跨租户执行）
            return Optional.of(bound.tenantId());
        }
        return currentPrincipal()
                .map(PlatformPrincipal::tenantId)
                .filter(tenantId -> tenantId != null && tenantId > 0);
    }

    @Override
    public Optional<Long> currentLegalEntityId() {
        return currentPrincipal()
                .map(PlatformPrincipal::legalEntityId)
                .filter(legalEntityId -> legalEntityId != null && legalEntityId > 0);
    }

    @Override
    public boolean hasPermission(String permissionCode) {
        return currentPrincipal()
                .map(principal -> principal.hasPermission(permissionCode))
                .orElse(false);
    }

    @Override
    public boolean hasAllPermissions(Collection<String> permissionCodes) {
        if (permissionCodes == null || permissionCodes.isEmpty()) {
            // 未声明所需权限码时不能视为已授权
            return false;
        }
        Optional<PlatformPrincipal> principal = currentPrincipal();
        if (principal.isEmpty()) {
            return false;
        }
        for (String code : permissionCodes) {
            if (!principal.get().hasPermission(code)) {
                return false;
            }
        }
        return true;
    }
}
