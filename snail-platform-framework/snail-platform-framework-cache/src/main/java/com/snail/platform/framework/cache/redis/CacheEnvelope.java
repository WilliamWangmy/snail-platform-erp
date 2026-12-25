package com.snail.platform.framework.cache.redis;

import com.snail.platform.framework.cache.CacheCodecException;
import com.snail.platform.framework.cache.internal.CacheEntry;
import java.util.Arrays;
import java.util.Objects;

/**
 * Redis 原始字节信封：魔数、版本、标志位和长度前缀组成的最小受控容器。
 *
 * <p>信封只区分非空编码载荷与空值哨兵，不允许载荷中的类名或序列化流参与解码。</p>
 */
final class CacheEnvelope {

    /** 版本化魔数。 */
    private static final byte[] MAGIC = {'S', 'N', 'C', 'E', 1};
    /** 非空值标志。 */
    private static final byte VALUE = 1;
    /** 单个业务载荷的字节上限，与默认白名单 codec 保持一致，防止超大值写入 Redis。 */
    private static final int MAX_PAYLOAD_BYTES = 1024 * 1024;
    /** 信封最大长度：载荷上限加定长头；空值哨兵仅使用魔数长度。 */
    private static final int MAX_BYTES = MAX_PAYLOAD_BYTES + 32;

    /** 工具类不实例化。 */
    private CacheEnvelope() {
    }

    /** 写入魔数、标志和边界校验后的载荷。 */
    static byte[] encode(CacheEntry entry) {
        Objects.requireNonNull(entry, "entry");
        if (entry.nullValue()) {
            return MAGIC.clone();
        }
        byte[] payload = entry.payload();
        if (payload.length == 0) {
            throw new IllegalArgumentException("value payload must not be empty");
        }
        if (payload.length > MAX_PAYLOAD_BYTES) {
            // 自定义 codec 也必须受限，避免把 Redis 可写边界扩大到解码时拒绝的长度。
            throw new CacheCodecException(null);
        }
        byte[] encoded = new byte[MAGIC.length + 1 + Integer.BYTES + payload.length];
        System.arraycopy(MAGIC, 0, encoded, 0, MAGIC.length);
        encoded[MAGIC.length] = VALUE;
        int lengthOffset = MAGIC.length + 1;
        encoded[lengthOffset] = (byte) (payload.length >>> 24);
        encoded[lengthOffset + 1] = (byte) (payload.length >>> 16);
        encoded[lengthOffset + 2] = (byte) (payload.length >>> 8);
        encoded[lengthOffset + 3] = (byte) payload.length;
        System.arraycopy(payload, 0, encoded, lengthOffset + Integer.BYTES, payload.length);
        return encoded;
    }

    /** 解码并拒绝版本错误、多段孤儿字节、负长度和越界载荷。 */
    static CacheEntry decode(byte[] envelope) {
        if (envelope == null || envelope.length < MAGIC.length || envelope.length > MAX_BYTES) {
            throw new CacheCodecException(null);
        }
        for (int index = 0; index < MAGIC.length; index++) {
            if (envelope[index] != MAGIC[index]) {
                throw new CacheCodecException(null);
            }
        }
        if (envelope.length == MAGIC.length) {
            return CacheEntry.nullSentinel();
        }
        if (envelope.length < MAGIC.length + 1 + Integer.BYTES || envelope[MAGIC.length] != VALUE) {
            throw new CacheCodecException(null);
        }
        int lengthOffset = MAGIC.length + 1;
        long length = ((long) (envelope[lengthOffset] & 0xff) << 24)
                | ((long) (envelope[lengthOffset + 1] & 0xff) << 16)
                | ((long) (envelope[lengthOffset + 2] & 0xff) << 8)
                | (long) (envelope[lengthOffset + 3] & 0xff);
        int payloadStart = lengthOffset + Integer.BYTES;
        if (length <= 0 || length > MAX_PAYLOAD_BYTES || length != envelope.length - payloadStart) {
            throw new CacheCodecException(null);
        }
        return CacheEntry.value(Arrays.copyOfRange(envelope, payloadStart, envelope.length));
    }
}
