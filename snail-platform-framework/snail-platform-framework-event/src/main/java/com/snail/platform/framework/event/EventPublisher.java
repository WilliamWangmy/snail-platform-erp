package com.snail.platform.framework.event;

/**
 * 事件发布端口；具体使用本地事件或 MQ 由部署配置决定。
 */
public interface EventPublisher {

    void publish(EventEnvelope<?> event);
}
