package com.snail.platform.framework.core.constant;

/**
 * 日志 MDC 键统一常量。
 */
public final class SnailMdcKeys {

    /** 链路追踪标识键。 */
    public static final String TRACE_ID = "traceId";

    /** 逻辑服务名键。 */
    public static final String LOGICAL_SERVICE = "logicalService";

    /** 模块名键。 */
    public static final String MODULE = "module";

    /** 租户标识键。 */
    public static final String TENANT_ID = "tenantId";

    /** 法人标识键。 */
    public static final String LEGAL_ENTITY_ID = "legalEntityId";

    private SnailMdcKeys() {
    }
}
