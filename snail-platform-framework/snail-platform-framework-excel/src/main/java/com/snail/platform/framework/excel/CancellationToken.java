package com.snail.platform.framework.excel;

/**
 * 导入导出任务的协作式取消信号。
 *
 * <p>框架在逐行处理、分页读取、流复制与预检的检查点轮询该信号；业务线程可通过共享状态安全触发。</p>
 */
@FunctionalInterface
public interface CancellationToken {

    /**
     * 判断任务是否已请求取消。
     *
     * @return true 表示应立即终止并清理资源
     */
    boolean isCancelled();

    /**
     * 永不取消的默认信号。
     *
     * @return 恒返回 false 的单例信号
     */
    static CancellationToken never() {
        return () -> false;
    }
}
