package com.snail.platform.framework.cache;

/**
 * 租户隔离缓存缺少可解析的租户上下文。
 */
public class CacheTenantRequiredException extends CacheException {

    /** 序列化版本标识。 */
    private static final long serialVersionUID = 1L;

    /** 创建缺失租户异常，不携带业务租户值。 */
    public CacheTenantRequiredException() {
        super(CacheErrorCode.CACHE_TENANT_REQUIRED);
    }
}
