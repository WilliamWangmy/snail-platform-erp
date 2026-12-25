package com.snail.platform.framework.cache;

/**
 * 缓存值的受控编码扩展点。
 *
 * <p>实现必须是有版本、可白名单校验的格式；禁止 Java 原生反序列化，
 * 解码必须防御畸形输入且不得执行任意代码。编码结果应独立于输入缓冲。</p>
 */
public interface CacheValueCodec {

    /**
     * 编码非空缓存值。
     *
     * @param value 调用方交付的非空不可变或已隔离值
     * @return 新的自有字节数组
     */
    byte[] encode(Object value);

    /**
     * 解码缓存值；载荷无效时抛出 {@link CacheCodecException}。
     *
     * @param payload 缓存保存的不可信字节
     * @return 解码后的独立值
     */
    Object decode(byte[] payload);
}
