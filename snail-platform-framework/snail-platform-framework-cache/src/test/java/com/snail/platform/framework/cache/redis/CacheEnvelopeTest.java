package com.snail.platform.framework.cache.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.cache.CacheCodecException;
import com.snail.platform.framework.cache.internal.CacheEntry;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * Redis 原始字节信封测试：验证受控格式、不可变副本和越界帧拒绝，不连接 Redis。
 */
class CacheEnvelopeTest {

    /** 与生产格式一致的魔数，仅用于构造被篡改的帧。 */
    private static final byte[] MAGIC = {'S', 'N', 'C', 'E', 1};
    /** 与生产限制一致的业务载荷上限。 */
    private static final int MAX_PAYLOAD_BYTES = 1024 * 1024;
    /** 空值哨兵固定为 5 字节魔数。 */
    private static final int MAGIC_LENGTH = MAGIC.length;
    /** 非空值依次包含魔数、标志、四字节长度与载荷。 */
    private static final int HEADER_LENGTH = MAGIC_LENGTH + 1 + Integer.BYTES;

    /** 空值哨兵无业务载荷并无损往返。 */
    @Test
    void encodesAndDecodesNullSentinel() {
        byte[] encoded = CacheEnvelope.encode(CacheEntry.nullSentinel());

        assertThat(encoded).containsExactly('S', 'N', 'C', 'E', 1);
        CacheEntry decoded = CacheEnvelope.decode(encoded);
        assertThat(decoded.nullValue()).isTrue();
        assertThat(decoded.payload()).isEmpty();
    }

    /** 非空值长度和大端内容正确，编码与解码均不暴露内部数组引用。 */
    @Test
    void roundTripsValueWithDefensiveCopies() {
        byte[] payload = {0, 1, 2, (byte) 0xff};
        byte[] encoded = CacheEnvelope.encode(CacheEntry.value(payload));
        assertThat(encoded).hasSize(HEADER_LENGTH + payload.length);
        assertThat(encoded[4]).isEqualTo((byte) 1);
        assertThat(Arrays.copyOfRange(encoded, MAGIC_LENGTH + 1, HEADER_LENGTH))
                .containsExactly(0, 0, 0, 4);
        assertThat(Arrays.copyOfRange(encoded, HEADER_LENGTH, encoded.length)).containsExactly(payload);

        payload[0] = 99;
        CacheEntry decoded = CacheEnvelope.decode(encoded);
        assertThat(decoded.nullValue()).isFalse();
        assertThat(decoded.payload()).containsExactly(0, 1, 2, (byte) 0xff);
        byte[] first = decoded.payload();
        first[1] = 42;
        assertThat(decoded.payload()).containsExactly(0, 1, 2, (byte) 0xff);
    }

    /** 空业务载荷不被误当作空值；恰好一兆字节可写，超过一字节即拒绝。 */
    @Test
    void enforcesPayloadBoundaries() {
        assertThatThrownBy(() -> CacheEnvelope.encode(CacheEntry.value(new byte[0])))
                .isInstanceOf(IllegalArgumentException.class);

        byte[] maximum = new byte[MAX_PAYLOAD_BYTES];
        byte[] encoded = CacheEnvelope.encode(CacheEntry.value(maximum));
        assertThat(CacheEnvelope.decode(encoded).payload()).hasSize(MAX_PAYLOAD_BYTES);

        assertThatThrownBy(() -> CacheEnvelope.encode(CacheEntry.value(new byte[MAX_PAYLOAD_BYTES + 1])))
                .isInstanceOf(CacheCodecException.class);
        assertThatThrownBy(() -> CacheEnvelope.encode(null)).isInstanceOf(NullPointerException.class);
    }

    /** null、过短、错误魔数、错误标志及未带头部的残帧均按无效编码拒绝。 */
    @Test
    void rejectsInvalidHeadersAndTruncatedFrames() {
        byte[] valid = CacheEnvelope.encode(CacheEntry.value(new byte[] {1, 2, 3}));
        byte[] badMagic = valid.clone();
        badMagic[0] = 'X';
        byte[] badVersion = valid.clone();
        badVersion[4] = 2;
        byte[] badFlag = valid.clone();
        badFlag[MAGIC_LENGTH] = 2;
        byte[] shortValue = Arrays.copyOf(valid, HEADER_LENGTH - 1);
        byte[] sentinelWithTail = new byte[MAGIC_LENGTH + 1];
        System.arraycopy(MAGIC, 0, sentinelWithTail, 0, MAGIC_LENGTH);
        sentinelWithTail[MAGIC_LENGTH] = 1;

        for (byte[] payload : new byte[][] {null, new byte[0], new byte[MAGIC_LENGTH - 1],
                new byte[] {'S', 'N', 'C', 'E'}, badMagic, badVersion, badFlag, shortValue, sentinelWithTail}) {
            assertThatThrownBy(() -> CacheEnvelope.decode(payload)).isInstanceOf(CacheCodecException.class);
        }
    }

    /** 长度为零、负数、超上限、与实际载荷不符或带尾部孤儿字节的帧必须拒绝。 */
    @Test
    void rejectsInvalidLengthsAndTrailingBytes() {
        byte[] valid = CacheEnvelope.encode(CacheEntry.value(new byte[] {1, 2, 3}));
        byte[] zeroLength = valid.clone();
        putLength(zeroLength, 0);
        byte[] negativeLength = valid.clone();
        putLength(negativeLength, -1);
        byte[] tooLarge = valid.clone();
        putLength(tooLarge, MAX_PAYLOAD_BYTES + 1);
        byte[] mismatched = valid.clone();
        putLength(mismatched, 2);
        byte[] trailing = Arrays.copyOf(valid, valid.length + 1);
        byte[] oversizedRaw = new byte[MAX_PAYLOAD_BYTES + HEADER_LENGTH + 33];
        System.arraycopy(MAGIC, 0, oversizedRaw, 0, MAGIC_LENGTH);
        byte[] declaredMaximumButShort = new byte[HEADER_LENGTH + 1];
        System.arraycopy(MAGIC, 0, declaredMaximumButShort, 0, MAGIC_LENGTH);
        declaredMaximumButShort[MAGIC_LENGTH] = 1;
        putLength(declaredMaximumButShort, MAX_PAYLOAD_BYTES);

        for (byte[] payload : new byte[][] {zeroLength, negativeLength, tooLarge, mismatched, trailing,
                oversizedRaw, declaredMaximumButShort}) {
            assertThatThrownBy(() -> CacheEnvelope.decode(payload)).isInstanceOf(CacheCodecException.class);
        }
    }

    /** 在固定头位置写入大端 32 位长度，模拟远端字节被篡改。 */
    private static void putLength(byte[] envelope, int length) {
        int offset = MAGIC_LENGTH + 1;
        envelope[offset] = (byte) (length >>> 24);
        envelope[offset + 1] = (byte) (length >>> 16);
        envelope[offset + 2] = (byte) (length >>> 8);
        envelope[offset + 3] = (byte) length;
    }
}
