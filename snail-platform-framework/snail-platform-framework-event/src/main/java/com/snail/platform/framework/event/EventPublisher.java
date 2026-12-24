package com.snail.platform.framework.event;

/**
 * 事务性事件发布端口。
 *
 * <p>调用方必须在发布模块的本地事务中调用；事件与投递任务随业务数据原子提交或回滚。
 * 发布不在业务线程直接调用订阅者，也不直接发送外部 MQ 消息。</p>
 */
public interface EventPublisher {

    /**
     * 在当前模块本地事务中持久化事件及匹配的本地投递任务。
     *
     * @param event 待发布事件
     * @throws IllegalStateException 调用线程没有绑定本模块事务时
     * @throws EventContractException 事件契约或序列化校验失败时
     */
    void publish(EventEnvelope<?> event);
}
