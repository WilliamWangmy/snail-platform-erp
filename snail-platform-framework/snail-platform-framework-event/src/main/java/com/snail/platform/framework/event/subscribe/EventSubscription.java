package com.snail.platform.framework.event.subscribe;

import com.snail.platform.framework.event.EventEnvelope;

/**
 * 业务模块声明的本地事件订阅契约。
 *
 * @param <T> 订阅载荷 DTO 类型
 */
public interface EventSubscription<T> {

    /**
     * 消费者所属业务模块 id，用于绑定消费模块的数据源、事务与幂等表。
     *
     * @return 模块 id
     */
    String moduleId();

    /**
     * 部署内唯一且稳定的消费者名称，不能用实例、线程或类名替代。
     *
     * @return 消费者名称
     */
    String consumerName();

    /**
     * 精确匹配的稳定事件类型。
     *
     * @return 事件类型
     */
    String eventType();

    /**
     * 精确匹配的主版本。
     *
     * @return 正整数主版本
     */
    int version();

    /**
     * 载荷反序列化目标 DTO 类型。
     *
     * @return 载荷类型
     */
    Class<T> payloadType();

    /**
     * 处理一条本地事件；抛出异常表示消费失败。
     *
     * @param event 反序列化后的可信信封
     */
    void onEvent(EventEnvelope<T> event);
}
