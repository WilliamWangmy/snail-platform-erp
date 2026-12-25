package com.snail.platform.framework.cache;

/**
 * 缓存值受控编码、解码或白名单校验失败。
 */
public class CacheCodecException extends CacheException {

    /** 序列化版本标识。 */
    private static final long serialVersionUID = 1L;

    /**
     * 创建编解码异常；受控说明不得回显原始载荷或任意类名。
     *
     * @param cause 底层异常；没有独立原因时可传 {@code null}
     */
    public CacheCodecException(Throwable cause) {
        super(CacheErrorCode.CACHE_CODEC_ERROR, cause);
    }
}
