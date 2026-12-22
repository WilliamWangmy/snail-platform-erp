package com.snail.platform.framework.bootstrap.deployment;

/**
 * 接入网关形态。
 */
public enum GatewayProvider {

    /** Nginx 轻量网关。 */
    NGINX("nginx"),

    /** APISIX 完整网关。 */
    APISIX("apisix"),

    /** 无网关直连（开发或内网场景）。 */
    NONE("none");

    /** 配置值。 */
    private final String value;

    GatewayProvider(String value) {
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
     * 按配置值解析网关形态。
     *
     * @param value 配置值
     * @return 匹配的枚举；无匹配返回 null
     */
    public static GatewayProvider fromValue(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        for (GatewayProvider provider : values()) {
            if (provider.value.equals(normalized)) {
                return provider;
            }
        }
        return null;
    }
}
