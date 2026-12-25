package com.snail.platform.framework.cache;

/**
 * 缓存管理器或缓存实例关闭后仍被访问。
 */
public class CacheClosedException extends CacheException {

    /** 序列化版本标识。 */
    private static final long serialVersionUID = 1L;

    /** 创建已关闭异常。 */
    public CacheClosedException() {
        super(CacheErrorCode.CACHE_CLOSED);
    }
}
