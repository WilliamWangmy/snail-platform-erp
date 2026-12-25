package com.snail.platform.framework.cache;

/**
 * 提供者调用或 single-flight 回源等待超出显式超时边界。
 */
public class CacheTimeoutException extends CacheException {

    /** 序列化版本标识。 */
    private static final long serialVersionUID = 1L;

    /**
     * 创建超时异常。
     *
     * @param cause 原始超时；等待者超时没有独立原因时可传 {@code null}
     */
    public CacheTimeoutException(Throwable cause) {
        super(CacheErrorCode.CACHE_TIMEOUT, cause);
    }
}
