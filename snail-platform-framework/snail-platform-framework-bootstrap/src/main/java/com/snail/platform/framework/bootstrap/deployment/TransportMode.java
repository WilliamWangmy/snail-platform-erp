package com.snail.platform.framework.bootstrap.deployment;

/**
 * 服务间调用模式。
 */
public enum TransportMode {

    /** 单体组合内的进程内本地调用。 */
    LOCAL("local"),

    /** 按配置地址直连的远程调用。 */
    DIRECT("direct"),

    /** 基于 Nacos 服务发现的远程调用。 */
    NACOS("nacos");

    /** 配置值。 */
    private final String value;

    TransportMode(String value) {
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
     * 按配置值解析调用模式。
     *
     * @param value 配置值
     * @return 匹配的枚举；无匹配返回 null
     */
    public static TransportMode fromValue(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        for (TransportMode mode : values()) {
            if (mode.value.equals(normalized)) {
                return mode;
            }
        }
        return null;
    }
}
