package com.snail.platform.framework.core.context;

/**
 * 上下文快照扩展接口。
 *
 * <p>core 只定义通用传播契约，不关心登录人、租户、Locale 等具体字段；由 security、i18n 等模块实现接入。</p>
 */
public interface ContextSnapshotProvider {

    /**
     * 获取提供者名称，用于日志与排查。
     *
     * @return 提供者名称
     */
    String name();

    /**
     * 捕获当前线程上下文快照。
     *
     * @return 上下文快照，可为空
     */
    Object capture();

    /**
     * 在目标线程恢复快照。
     *
     * @param snapshot 捕获的快照
     */
    void restore(Object snapshot);

    /**
     * 清理当前线程上下文。
     */
    void clear();
}
