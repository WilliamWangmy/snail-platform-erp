package com.snail.platform.framework.cache;

/**
 * 缓存配置不合法，或同一缓存标识被不同配置重复声明。
 */
public class CacheConfigurationException extends CacheException {

    /** 序列化版本标识。 */
    private static final long serialVersionUID = 1L;

    /**
     * 创建配置异常。
     *
     * @param cause 保留的底层配置或装配异常
     */
    public CacheConfigurationException(Throwable cause) {
        super(CacheErrorCode.CACHE_CONFIGURATION_ERROR, cause);
    }
}
