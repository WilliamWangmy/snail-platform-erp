package com.snail.platform.framework.security.task;

import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.principal.PrincipalType;

/**
 * 显式身份绑定作用域。
 *
 * <p>供 try-with-resources 或回调模板使用：打开时显式传入已认证主体及
 * 当前租户，关闭时在 finally 语义下恢复进入前的完整上下文。正常返回、
 * 异常退出、嵌套打开和线程复用都必须正确恢复；作用域对象不得跨线程传递
 * 或在错误线程关闭。</p>
 *
 * <p>租户绑定按主体类型收窄：user 主体只能绑定自身租户或 IAM 签发在
 * authorized_tenant_ids 中的租户；client 主体只能绑定其令牌所属租户；
 * system 主体只能经 {@link SystemIdentityManager} 绑定到显式配置的可信租户
 * 或全局范围，不能直接经本类的公共入口打开。</p>
 */
public final class IdentityScope implements AutoCloseable {

    /** 打开前的线程绑定状态，关闭时精确恢复；可能为 null（此前无绑定）。 */
    private final SnailIdentityHolder.Bound previous;

    /** 打开线程引用，用于检测作用域被跨线程关闭。 */
    private final Thread ownerThread;

    /** 是否已关闭；防止重复关闭破坏嵌套状态。 */
    private boolean closed;

    private IdentityScope(SnailIdentityHolder.Bound previous, Thread ownerThread) {
        this.previous = previous;
        this.ownerThread = ownerThread;
    }

    /**
     * 在当前线程打开显式身份作用域。
     *
     * @param principal 已认证主体，不得为 null
     * @param tenantId 显式租户绑定，可为空（为空时使用主体自身租户）；
     *                 user 主体只允许自身租户或 authorized_tenant_ids 内的租户，
     *                 client 主体只允许自身租户
     * @return 作用域句柄
     * @throws IllegalArgumentException 主体为空、主体类型不允许直接绑定或租户越权时抛出
     */
    public static IdentityScope open(PlatformPrincipal principal, Long tenantId) {
        if (principal == null) {
            throw new IllegalArgumentException("principal must not be null");
        }
        return switch (principal.principalType()) {
            case USER -> {
                if (tenantId != null && !tenantId.equals(principal.tenantId())
                        && !principal.authorizedTenantIds().contains(tenantId)) {
                    // 仅允许当前租户或 IAM 签发的受控跨租户授权集合
                    throw new IllegalArgumentException(
                            "user principal is not allowed to bind tenant " + tenantId);
                }
                yield bindAndCapture(principal, tenantId);
            }
            case CLIENT -> {
                if (tenantId != null && !tenantId.equals(principal.tenantId())) {
                    // client 主体无用户身份，不得借显式作用域跨租户
                    throw new IllegalArgumentException("client principal is only allowed to bind its own tenant");
                }
                yield bindAndCapture(principal, tenantId);
            }
            case SYSTEM -> throw new IllegalArgumentException(
                    "system principal must be bound through SystemIdentityManager");
        };
    }

    /**
     * 在当前线程打开显式身份作用域，租户取主体自身当前租户。
     *
     * @param principal 已认证主体，不得为 null
     * @return 作用域句柄
     */
    public static IdentityScope open(PlatformPrincipal principal) {
        return open(principal, null);
    }

    /**
     * 打开系统主体身份作用域，仅供 {@link SystemIdentityManager} 在完成可信配置校验后调用。
     *
     * @param principal 由系统主体配置构造的系统主体
     * @param tenantId 目标租户；为空表示全局范围
     * @param allTenants 是否配置了允许的全局范围
     * @return 作用域句柄
     */
    static IdentityScope openSystem(PlatformPrincipal principal, Long tenantId, boolean allTenants) {
        if (principal == null || principal.principalType() != PrincipalType.SYSTEM) {
            throw new IllegalArgumentException("system identity scope requires a system principal");
        }
        if (tenantId == null) {
            if (!allTenants) {
                throw new IllegalArgumentException("system principal is not allowed to bind the global scope");
            }
        } else if (tenantId <= 0 || (!allTenants && !principal.authorizedTenantIds().contains(tenantId))) {
            throw new IllegalArgumentException(
                    "system principal is not allowed to bind tenant " + tenantId);
        }
        return bindAndCapture(principal, tenantId);
    }

    private static IdentityScope bindAndCapture(PlatformPrincipal principal, Long tenantId) {
        // 先捕获进入前的完整状态，再绑定新身份
        SnailIdentityHolder.Bound previous = SnailIdentityHolder.get();
        SnailIdentityHolder.bind(principal, tenantId);
        return new IdentityScope(previous, Thread.currentThread());
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        if (Thread.currentThread() != ownerThread) {
            // 作用域对象不得跨线程传递或在错误线程关闭；失败时不得破坏原线程的关闭状态
            throw new IllegalStateException("identity scope must be closed on the thread that opened it");
        }
        closed = true;
        SnailIdentityHolder.unbind();
        if (previous != null) {
            // 恢复进入前的完整绑定；此前无绑定则保持清空，避免线程复用残留
            SnailIdentityHolder.bind(previous.principal(), previous.tenantId());
        }
    }
}
