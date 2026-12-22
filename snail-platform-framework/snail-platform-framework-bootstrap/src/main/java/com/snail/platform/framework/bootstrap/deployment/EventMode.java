package com.snail.platform.framework.bootstrap.deployment;

/**
 * 领域事件运行模式。
 */
public enum EventMode {

    /** 本地事件 + Outbox 中继。 */
    OUTBOX_LOCAL("outbox-local"),

    /** 消息中间件模式（RabbitMQ/RocketMQ 适配器）。 */
    MQ("mq");

    /** 配置值。 */
    private final String value;

    EventMode(String value) {
        this.value = value;
    }

    /**
     * 获取配置值。
     *
     * @return 配置字符串
     */
    public String value() {
        return value;
    }

    /**
     * 按配置值解析事件模式。
     *
     * @param value 配置值
     * @return 匹配的枚举；无匹配返回 null
     */
    public static EventMode fromValue(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        for (EventMode mode : values()) {
            if (mode.value.equals(normalized)) {
                return mode;
            }
        }
        return null;
    }
}
