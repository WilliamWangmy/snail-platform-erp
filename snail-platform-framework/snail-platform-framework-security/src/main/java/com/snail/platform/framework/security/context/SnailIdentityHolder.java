package com.snail.platform.framework.security.context;

import com.snail.platform.framework.security.principal.PlatformPrincipal;

/**
 * 显式身份绑定的线程级持有器。
 *
 * <p>仅在显式身份作用域（{@code IdentityScope}）内生效；禁止通过
 * InheritableThreadLocal 或通用上下文快照自动传播安全身份，
 * 防止线程池复用、嵌套绑定和异常退出造成身份或租户串用。</p>
 */
public final class SnailIdentityHolder {

    /** 当前线程绑定的身份与租户；未绑定时为 null。 */
    private static final ThreadLocal<Bound> CURRENT = new ThreadLocal<>();

    /** 绑定状态。 */
    public record Bound(PlatformPrincipal principal, Long tenantId) {
    }

    private SnailIdentityHolder() {
    }

    /**
     * 在当前线程绑定身份与可选租户覆盖。
     *
     * @param principal 可信主体，不得为 null
     * @param tenantId 显式租户绑定，可为空（为空时使用主体自身租户）
     * @throws IllegalArgumentException 主体为空时抛出
     */
    public static void bind(PlatformPrincipal principal, Long tenantId) {
        if (principal == null) {
            throw new IllegalArgumentException("principal must not be null");
        }
        if (tenantId != null && tenantId <= 0) {
            throw new IllegalArgumentException("tenantId must be positive when bound");
        }
        CURRENT.set(new Bound(principal, tenantId));
    }

    /**
     * 获取当前线程绑定状态。
     *
     * @return 绑定状态，未绑定时为 null
     */
    public static Bound get() {
        return CURRENT.get();
    }

    /**
     * 解除当前线程绑定并返回原状态，供作用域恢复使用。
     *
     * @return 解绑前的状态，未绑定时为 null
     */
    public static Bound unbind() {
        Bound previous = CURRENT.get();
        CURRENT.remove();
        return previous;
    }

    /**
     * 无条件清理当前线程绑定；请求结束兜底清理使用。
     */
    public static void clear() {
        CURRENT.remove();
    }
}
