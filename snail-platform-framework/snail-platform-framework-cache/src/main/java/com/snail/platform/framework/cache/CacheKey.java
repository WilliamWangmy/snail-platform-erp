package com.snail.platform.framework.cache;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 业务缓存 key，由调用方提供的逻辑段组成，不直接拼接未经编码的字符串。
 *
 * <p>物理编码使用 UTF-8 百分号编码，因此包含 {@code :} 或 {@code %} 的业务值
 * 不会伪造其它租户、版本或缓存段。段值本身不放密钥或个人敏感数据。</p>
 */
public final class CacheKey {

    /** 最大逻辑段数，防止恶意无界前缀放大内存和 Redis key。 */
    public static final int MAX_SEGMENTS = 16;
    /** 单段最大原始字符数。 */
    public static final int MAX_SEGMENT_LENGTH = 256;
    /** 编码后的逻辑段最大字节数；最终物理 key（含实例前缀与租户）仍须重新校验该上限。 */
    public static final int MAX_ENCODED_BYTES = 1024;

    /** 已去首尾空白并校验的不可变逻辑段。 */
    private final List<String> segments;
    /** 预计算的键身份；对编码段使用带长度的前缀编码，避免分隔符歧义。 */
    private final String identity;

    /** 仅允许工厂构造，确保所有段遵守相同规则且原始输入数组不被保留或修改。 */
    private CacheKey(List<String> segments, String identity) {
        this.segments = List.copyOf(segments);
        this.identity = identity;
    }

    /**
     * 从非空逻辑段创建 key。
     *
     * @param segments 一至十六个非空逻辑段，段内不得包含控制字符
     * @return 不可变缓存 key
     */
    public static CacheKey of(String... segments) {
        if (segments == null || segments.length == 0 || segments.length > MAX_SEGMENTS) {
            throw new IllegalArgumentException("cache key requires 1..16 segments");
        }
        List<String> normalized = new ArrayList<>(segments.length);
        List<String> encoded = new ArrayList<>(segments.length);
        int encodedBytes = 0;
        for (String segment : segments) {
            if (segment == null) {
                throw new IllegalArgumentException("cache key segment is null");
            }
            String trimmed = segment.trim();
            if (trimmed.isEmpty() || trimmed.length() > MAX_SEGMENT_LENGTH) {
                throw new IllegalArgumentException("invalid cache key segment length");
            }
            for (int offset = 0; offset < trimmed.length(); offset++) {
                if (Character.isISOControl(trimmed.charAt(offset))) {
                    throw new IllegalArgumentException("cache key contains control character");
                }
            }
            String encodedSegment = encodeSegment(trimmed);
            // 百分号编码结果只含 ASCII，因此字符串长度就是真实编码字节数；分隔符也计入上限。
            encodedBytes += encodedSegment.length() + (encoded.isEmpty() ? 0 : 1);
            if (encodedBytes > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("encoded cache key is too long");
            }
            normalized.add(trimmed);
            encoded.add(encodedSegment);
        }
        return new CacheKey(normalized, encodedIdentity(encoded));
    }

    /**
     * 用段数与每段长度组成无歧义身份；百分号编码结果不含冒号，长度前缀可防止拼接碰撞。
     *
     * @param encoded 已编码的非空段
     * @return 仅供相等判断与哈希使用的稳定身份
     */
    private static String encodedIdentity(List<String> encoded) {
        StringBuilder identity = new StringBuilder().append(encoded.size()).append(':');
        for (String segment : encoded) {
            identity.append(segment.length()).append(':').append(segment);
        }
        return identity.toString();
    }

    /** @return 不可变逻辑段，供内部编码使用 */
    public List<String> segments() {
        return segments;
    }

    /**
     * 编码单个段为不含结构分隔符的 ASCII 字节表示，内部使用。
     *
     * @param value 原始段
     * @return 百分号编码后的 UTF-8 文本
     */
    public static String encodeSegment(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        StringBuilder encoded = new StringBuilder(bytes.length * 3);
        for (byte item : bytes) {
            int unsigned = item & 0xff;
            if ((unsigned >= 'a' && unsigned <= 'z') || (unsigned >= 'A' && unsigned <= 'Z')
                    || (unsigned >= '0' && unsigned <= '9') || unsigned == '-' || unsigned == '_'
                    || unsigned == '.' || unsigned == '~') {
                encoded.append((char) unsigned);
            } else {
                encoded.append('%').append(String.format("%02X", unsigned));
            }
        }
        return encoded.toString();
    }

    /** 逻辑段身份用于日志之外的诊断；物理 key 另由缓存实例编码。 */
    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof CacheKey key && identity.equals(key.identity);
    }

    /** 与 equals 一致。 */
    @Override
    public int hashCode() {
        return identity.hashCode();
    }

    /** 不暴露原始业务段，避免日志误采集个人或凭据数据。 */
    @Override
    public String toString() {
        return "CacheKey[segments=" + segments.size() + "]";
    }
}
