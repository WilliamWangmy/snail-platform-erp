package com.snail.platform.framework.cache.internal;

/**
 * 后端持久化的逻辑条目，空值以独立标记而不是空字节数组表达。
 *
 * @param nullValue 是否为空值哨兵
 * @param payload 受控编码载荷
 */
public record CacheEntry(boolean nullValue, byte[] payload) {

    /** 校验并防御性复制输入，避免调用方随后改写缓冲区。 */
    public CacheEntry {
        if (payload == null) {
            throw new IllegalArgumentException("payload is required");
        }
        if (nullValue && payload.length != 0) {
            throw new IllegalArgumentException("null sentinel cannot carry payload");
        }
        payload = payload.clone();
    }

    /** @return 独立载荷副本 */
    @Override
    public byte[] payload() {
        return payload.clone();
    }

    /**
     * 创建非空值条目。
     *
     * @param payload 非空编码载荷
     * @return 条目
     */
    public static CacheEntry value(byte[] payload) {
        if (payload == null || payload.length == 0) {
            throw new IllegalArgumentException("value payload must not be empty");
        }
        return new CacheEntry(false, payload);
    }

    /**
     * 创建空值哨兵。
     *
     * @return 空值条目
     */
    public static CacheEntry nullSentinel() {
        return new CacheEntry(true, new byte[0]);
    }
}
