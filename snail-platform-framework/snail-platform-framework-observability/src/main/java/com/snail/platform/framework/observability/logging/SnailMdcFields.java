package com.snail.platform.framework.observability.logging;

import com.snail.platform.framework.core.constant.SnailMdcKeys;

/**
 * 稳定 MDC 字段约定：复用 core 的键名，只补充 core 未约定的 spanId 与阶段字段。
 */
public final class SnailMdcFields {

    /** 链路标识，复用 core 常量，保证日志、响应头与持久化字段同名。 */
    public static final String TRACE_ID = SnailMdcKeys.TRACE_ID;

    /** 官方 Span 标识；没有官方 Span 时省略，不填造值。 */
    public static final String SPAN_ID = "spanId";

    /** 模块标识，复用 core 常量。 */
    public static final String MODULE = SnailMdcKeys.MODULE;

    /** 租户标识，仅在允许记录时使用，复用 core 常量。 */
    public static final String TENANT_ID = SnailMdcKeys.TENANT_ID;

    /** 逻辑服务名字段，复用 core 常量，值来自已校验的 service-name。 */
    public static final String LOGICAL_SERVICE = SnailMdcKeys.LOGICAL_SERVICE;

    /** 业务阶段标识，只取有限阶段名，不写入请求参数。 */
    public static final String STAGE = "stage";

    /** 工具类不允许实例化。 */
    private SnailMdcFields() {
    }
}
