package com.snail.platform.framework.security.principal;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;

/**
 * 携带不可变平台主体的认证结果。
 *
 * <p>仅作为 Spring Security 过滤链内部的载体；业务代码应通过平台模型和
 * {@code SecurityContextFacade} 读取身份，不直接依赖本类或 SecurityContextHolder。</p>
 */
public final class PlatformAuthentication extends AbstractAuthenticationToken {

    /** 已验签主体，不可变。 */
    private final PlatformPrincipal principal;

    /**
     * 创建已认证的平台认证结果；权限判定不依赖 GrantedAuthorities，
     * 由 {@code PermissionChecker} 按主体权限码集合精确匹配。
     *
     * @param principal 不可变平台主体
     */
    public PlatformAuthentication(PlatformPrincipal principal) {
        super(List.of());
        this.principal = principal;
        // 已由资源服务器完成验签与声明校验，此处直接标记为已认证
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        // 令牌材料不进入认证对象，避免散落与泄漏
        return null;
    }

    @Override
    public Object getPrincipal() {
        return principal;
    }

    /**
     * 获取不可变平台主体。
     *
     * @return 平台主体
     */
    public PlatformPrincipal platformPrincipal() {
        return principal;
    }

    @Override
    public String getName() {
        // 优先显示名，其次稳定主体索引
        return principal.displayName() != null ? principal.displayName() : principal.subject();
    }
}
