package com.snail.platform.framework.security.task;

import com.snail.platform.framework.security.context.SnailIdentityHolder;
import com.snail.platform.framework.security.principal.PlatformPrincipal;

/**
 * 显式身份绑定作用域。
 *
 * <p>供 try-with-resources 或回调模板使用：打开时显式传入已认证主体及
 * 当前租户，关闭时在 finally 语义下恢复进入前的完整上下文。正常返回、
 * 异常退出、嵌套打开和线程复用都必须正确恢复；作用域对象不得跨线程传递
 * 或在错误线程关闭。</p>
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
     * @param principal 可信主体，不得为 null
     * @param tenantId 显式租户绑定，可为空（为空时使用主体自身租户）
     * @return 作用域句柄
     */
    public static IdentityScope open(PlatformPrincipal principal, Long tenantId) {
        // 先捕获进入前的完整状态，再绑定新身份
        SnailIdentityHolder.Bound previous = SnailIdentityHolder.get();
        SnailIdentityHolder.bind(principal, tenantId);
        return new IdentityScope(previous, Thread.currentThread());
    }

    /**
     * 在当前线程打开显式身份作用域，租户取主体自身当前租户。
     *
     * @param principal 可信主体，不得为 null
     * @return 作用域句柄
     */
    public static IdentityScope open(PlatformPrincipal principal) {
        return open(principal, null);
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
