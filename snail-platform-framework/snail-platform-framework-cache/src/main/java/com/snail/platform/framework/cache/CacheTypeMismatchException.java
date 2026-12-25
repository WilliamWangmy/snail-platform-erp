package com.snail.platform.framework.cache;

/**
 * 同一逻辑 key 被以不兼容值类型读取；这是调用方契约错误，不按提供者故障降级。
 */
public class CacheTypeMismatchException extends CacheException {

    /** 序列化版本标识。 */
    private static final long serialVersionUID = 1L;

    /**
     * 创建类型不匹配异常，不携带实际缓存值。
     *
     * @param expectedType 调用方请求的类型
     */
    public CacheTypeMismatchException(Class<?> expectedType) {
        super(CacheErrorCode.CACHE_TYPE_MISMATCH, expectedType.getSimpleName());
    }
}
