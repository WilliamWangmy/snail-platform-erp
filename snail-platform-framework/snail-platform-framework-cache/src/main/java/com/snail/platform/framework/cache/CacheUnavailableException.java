package com.snail.platform.framework.cache;

/**
 * 缓存提供者调用失败或返回了不可信响应。
 */
public class CacheUnavailableException extends CacheException {

    /** 序列化版本标识。 */
    private static final long serialVersionUID = 1L;

    /**
     * 创建不可用异常。
     *
     * @param cause 底层提供者异常，不能包含需要展示给业务的敏感载荷
     */
    public CacheUnavailableException(Throwable cause) {
        super(CacheErrorCode.CACHE_UNAVAILABLE, cause);
    }
}
