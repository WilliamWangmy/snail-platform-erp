package com.snail.platform.framework.remote;

/**
 * 远程传输扩展点，接口只依赖框架调用模型，不暴露具体 HTTP 客户端。
 */
@FunctionalInterface
public interface RemoteTransport {

    /**
     * 执行一次已校验的远程调用。
     *
     * @param invocation 绑定、参数和调用上下文的不可变快照
     * @return 按契约方法返回类型解码后的结果
     */
    Object invoke(RemoteInvocation invocation);
}
