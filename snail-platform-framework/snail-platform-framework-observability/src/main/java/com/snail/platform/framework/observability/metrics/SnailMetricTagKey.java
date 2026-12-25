package com.snail.platform.framework.observability.metrics;

/**
 * 允许写入框架指标的标签键白名单；traceId、租户、用户等标识不在此列，避免高基数与敏感信息进入标签。
 */
public enum SnailMetricTagKey {

    /** 模块标识，取值应是有限的模块名。 */
    MODULE("module"),

    /** 操作标识，取值应是有限的操作枚举，不使用原始路径或参数。 */
    OPERATION("operation"),

    /** 结果标识，如成功、失败或限流。 */
    RESULT("result"),

    /** 提供方标识，如 redis、rabbit。 */
    PROVIDER("provider");

    /** 写入 Micrometer 的稳定标签名。 */
    private final String tagName;

    /** 绑定稳定标签名。 */
    SnailMetricTagKey(String tagName) {
        this.tagName = tagName;
    }

    /** 返回写入 Micrometer 的稳定标签名。 */
    public String tagName() {
        return tagName;
    }
}
