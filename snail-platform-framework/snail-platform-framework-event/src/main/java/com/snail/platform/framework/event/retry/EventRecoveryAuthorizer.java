package com.snail.platform.framework.event.retry;

/**
 * 死信重放与跳过的授权端口，由应用按自身权限模型实现。
 */
@FunctionalInterface
public interface EventRecoveryAuthorizer {

    /**
     * 校验当前调用者是否允许操作指定投递，并返回可信操作者。
     *
     * @param producerModule 持有 Outbox 的生产者模块
     * @param consumerName 消费者名称
     * @param eventId 事件 id
     * @param action 重放或跳过
     * @param reason 申请原因
     * @return 已授权的操作者
     * @throws SecurityException 无权限时
     */
    EventRecoveryActor authorize(
            String producerModule, String consumerName, String eventId, EventRecoveryAction action, String reason);
}
