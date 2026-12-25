package com.snail.platform.framework.cache;

import com.snail.platform.framework.core.error.SnailException;

/**
 * 缓存框架异常基类，沿用 core 的错误码模型。
 *
 * <p>异常参数仅包含可公开的数值或类别，不放 key、租户、值或凭据。</p>
 */
public class CacheException extends SnailException {

    /** 序列化版本标识。 */
    private static final long serialVersionUID = 1L;

    /**
     * 使用默认展示码创建缓存异常。
     *
     * @param errorCode 缓存错误码
     * @param args 可公开的错误参数
     */
    public CacheException(CacheErrorCode errorCode, Object... args) {
        super(errorCode, args);
    }

    /**
     * 创建保留底层原因的缓存异常；原因只用于诊断，不直接作为对外文案。
     *
     * @param errorCode 缓存错误码
     * @param cause 底层原因
     */
    public CacheException(CacheErrorCode errorCode, Throwable cause) {
        super(errorCode);
        initCause(cause);
    }

    /**
     * 读取本异常携带的缓存错误码，方便调用方按类别处理而不解析文案。
     *
     * @return 缓存错误码
     */
    public CacheErrorCode cacheErrorCode() {
        return (CacheErrorCode) getErrorCode();
    }
}
