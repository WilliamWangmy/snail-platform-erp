package com.snail.platform.framework.cache.codec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.cache.CacheCodecException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 白名单 codec 的往返兼容、不可变副本与畸形载荷拒绝测试，不启动 Spring 或 Redis。
 */
class WhitelistValueCodecTest {

    /** 本文格式的魔数，用于构造越过公开编码器的恶意载荷。 */
    private static final byte[] MAGIC = {'S', 'N', 'C', 1};
    /** 被测的无状态 codec。 */
    private final WhitelistValueCodec codec = new WhitelistValueCodec();

    /** 全部标量类型、空字符串与 Unicode 均能无损往返，且不改变 BigDecimal 精度表现。 */
    @Test
    void roundTripsEveryWhitelistedScalar() {
        List<Object> values = List.of("", "蜗牛-中文-🚀", Integer.MIN_VALUE, Integer.MAX_VALUE, Long.MIN_VALUE,
                1.5d, -0.25f, true, false, BigDecimal.valueOf(12345, 3), new BigInteger("12345678901234567890"),
                UUID.fromString("123e4567-e89b-12d3-a456-426614174000"), Instant.parse("2026-06-07T08:09:10.123456789Z"),
                LocalDate.of(2026, 6, 7), LocalTime.of(23, 59, 59, 999_999_999),
                LocalDateTime.of(2026, 6, 7, 8, 9, 10, 11), OffsetDateTime.of(2026, 6, 7, 8, 9, 10, 12,
                        ZoneOffset.ofHoursMinutes(5, 30)), Duration.ofSeconds(-5, 123), Period.of(-1, 2, 3),
                (byte) -7, (short) 32000, '中');

        for (Object value : values) {
            assertThat(codec.decode(codec.encode(value))).as("round trip %s", value).isEqualTo(value);
        }
    }

    /** 嵌套容器解码为不可变副本，源对象在编码后继续修改不会污染已编码字节。 */
    @Test
    @SuppressWarnings("unchecked")
    void roundTripsContainersAsIndependentImmutableCopies() {
        List<Object> nested = new ArrayList<>(List.of("inner"));
        Map<String, Object> sourceMap = new LinkedHashMap<>();
        sourceMap.put("numbers", List.of(1, 2));
        sourceMap.put("set", Set.of("a", "b"));
        List<Object> source = new ArrayList<>();
        source.add(nested);
        source.add(sourceMap);

        byte[] encoded = codec.encode(source);
        nested.add("mutated-after-encode");
        sourceMap.put("extra", true);
        List<Object> decoded = (List<Object>) codec.decode(encoded);

        assertThat(decoded).containsExactly(List.of("inner"),
                Map.of("numbers", List.of(1, 2), "set", Set.of("a", "b")));
        assertThatThrownBy(() -> decoded.add("new")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> ((List<Object>) decoded.get(0)).add("new"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> ((Map<Object, Object>) decoded.get(1)).put("new", 1))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    /** 空容器也是合法的白名单值，不被误判为 null 载荷。 */
    @Test
    void roundTripsEmptyContainers() {
        assertThat(codec.decode(codec.encode(List.of()))).isEqualTo(List.of());
        assertThat(codec.decode(codec.encode(Set.of()))).isEqualTo(Set.of());
        assertThat(codec.decode(codec.encode(Map.of()))).isEqualTo(Map.of());
        assertThat(codec.decode(codec.encode(new ArrayList<>()))).isEqualTo(List.of());
    }

    /** 未列入白名单的类型、null 值及容器中的 null 元素必须在编码期被拒绝。 */
    @Test
    void rejectsUnsupportedTypesAndNulls() {
        Map<String, Object> withNullValue = new LinkedHashMap<>();
        withNullValue.put("key", null);
        assertThatThrownBy(() -> codec.encode(null)).isInstanceOf(CacheCodecException.class);
        assertThatThrownBy(() -> codec.encode(new Object())).isInstanceOf(CacheCodecException.class);
        assertThatThrownBy(() -> codec.encode(DayOfWeek.MONDAY)).isInstanceOf(CacheCodecException.class);
        assertThatThrownBy(() -> codec.encode(new Date())).isInstanceOf(CacheCodecException.class);
        assertThatThrownBy(() -> codec.encode(withNullValue)).isInstanceOf(CacheCodecException.class);
        List<Object> withNullElement = new ArrayList<>();
        withNullElement.add("a");
        withNullElement.add(null);
        assertThatThrownBy(() -> codec.encode(withNullElement)).isInstanceOf(CacheCodecException.class);
    }

    /** 魔数、版本、标志、长度边界、附加尾部和非法 UTF-8 都不得进入解码分支。 */
    @Test
    void rejectsMalformedHeadersAndFrames() {
        byte[] valid = codec.encode("snail");
        byte[] wrongMagic = valid.clone();
        wrongMagic[0] = 'X';
        byte[] unknownTag = valid.clone();
        unknownTag[4] = 99;
        byte[] tooLong = Arrays.copyOf(valid, valid.length + 1);
        byte[] truncated = Arrays.copyOf(valid, valid.length - 1);
        byte[] oversized = new byte[WhitelistValueCodec.MAX_PAYLOAD_BYTES + 1];
        byte[] badUtf8 = codec.encode("a");
        badUtf8[badUtf8.length - 1] = (byte) 0xff;
        byte[] badUtf8Length = codec.encode("a");
        ByteBuffer.wrap(badUtf8Length).putInt(5, 2);

        for (byte[] payload : new byte[][] {null, new byte[0], new byte[] {'S', 'N', 'C'}, wrongMagic, unknownTag,
                tooLong, truncated, oversized, badUtf8, badUtf8Length}) {
            assertThatThrownBy(() -> codec.decode(payload)).isInstanceOf(CacheCodecException.class);
        }
    }

    /** 布尔、纳秒、时区、集合重复元素即使绕过编码器也要在解码时拒绝。 */
    @Test
    void rejectsInvalidTypedValues() {
        byte[] badBoolean = codec.encode(true);
        badBoolean[5] = 2;
        byte[] badInstantNano = codec.encode(Instant.ofEpochSecond(1));
        ByteBuffer.wrap(badInstantNano).putInt(badInstantNano.length - 4, 1_000_000_000);
        byte[] badLocalTime = codec.encode(LocalTime.MIDNIGHT);
        ByteBuffer.wrap(badLocalTime).putLong(badLocalTime.length - 8, 86_400_000_000_000L);
        byte[] invalidOffset = codec.encode(OffsetDateTime.ofInstant(Instant.EPOCH, ZoneOffset.UTC));
        // 04:00 魔数 + 01:00 类型标签 + 08:00 秒 + 04:00 纳秒之后是 4 字节 offset。
        ByteBuffer.wrap(invalidOffset).putInt(invalidOffset.length - 4, 19 * 3600);
        byte[] duplicateSet = container(17, bodyOf(codec.encode("a")), bodyOf(codec.encode("a")));
        byte[] duplicateMap = container(18, bodyOf(codec.encode("a")), bodyOf(codec.encode(1)),
                bodyOf(codec.encode("a")), bodyOf(codec.encode(2)));
        byte[] negativeOffsetLong = codec.encode(LocalDate.EPOCH);
        ByteBuffer.wrap(negativeOffsetLong).putLong(5, Long.MAX_VALUE);
        byte[] badStringLength = codec.encode("x");
        ByteBuffer.wrap(badStringLength).putInt(5, Integer.MAX_VALUE);

        for (byte[] payload : new byte[][] {badBoolean, badInstantNano, badLocalTime, invalidOffset, duplicateSet,
                duplicateMap, negativeOffsetLong, badStringLength}) {
            assertThatThrownBy(() -> codec.decode(payload)).isInstanceOf(CacheCodecException.class);
        }
    }

    /** 声明元素数越过全局配额或可用字节数时在分配集合前拒绝。 */
    @Test
    void rejectsOversizedDeclaredCounts() {
        byte[] headerOnly = new byte[9];
        System.arraycopy(MAGIC, 0, headerOnly, 0, MAGIC.length);
        headerOnly[4] = 16;
        ByteBuffer.wrap(headerOnly).putInt(5, WhitelistValueCodec.MAX_ELEMENTS + 1);
        byte[] moreThanBytes = new byte[9];
        System.arraycopy(MAGIC, 0, moreThanBytes, 0, MAGIC.length);
        moreThanBytes[4] = 16;
        ByteBuffer.wrap(moreThanBytes).putInt(5, 5);
        byte[] negative = new byte[9];
        System.arraycopy(MAGIC, 0, negative, 0, MAGIC.length);
        negative[4] = 18;
        ByteBuffer.wrap(negative).putInt(5, -1);

        assertThatThrownBy(() -> codec.decode(headerOnly)).isInstanceOf(CacheCodecException.class);
        assertThatThrownBy(() -> codec.decode(moreThanBytes)).isInstanceOf(CacheCodecException.class);
        assertThatThrownBy(() -> codec.decode(negative)).isInstanceOf(CacheCodecException.class);
    }

    /** 元素数、嵌套深度和字节数上限均在写入前/写入后生效，边界内仍可使用。 */
    @Test
    void enforcesEncodingBudgets() {
        Object depthSixteen = "leaf";
        for (int index = 0; index < 16; index++) {
            depthSixteen = new ArrayList<>(List.of(depthSixteen));
        }
        Object depthSeventeen = new ArrayList<>(List.of(depthSixteen));

        assertThat(codec.decode(codec.encode(depthSixteen))).isNotNull();
        assertThatThrownBy(() -> codec.encode(depthSeventeen)).isInstanceOf(CacheCodecException.class);
        assertThatThrownBy(() -> codec.encode(java.util.Collections.nCopies(WhitelistValueCodec.MAX_ELEMENTS + 1, "x")))
                .isInstanceOf(CacheCodecException.class);
        assertThatThrownBy(() -> codec.encode("x".repeat(WhitelistValueCodec.MAX_PAYLOAD_BYTES)))
                .isInstanceOf(CacheCodecException.class);
    }

    /** 取已编码值的魔数后主体，用于拼接违背正常编码路径的恶意结构。 */
    private static byte[] bodyOf(byte[] encoded) {
        return Arrays.copyOfRange(encoded, MAGIC.length, encoded.length);
    }

    /** 拼接带指定类型标签与元素数量的容器主体，不校验业务合法性以测试解码防线。 */
    private static byte[] container(int tag, byte[]... bodies) {
        int length = MAGIC.length + 1 + Integer.BYTES;
        for (byte[] body : bodies) {
            length += body.length;
        }
        byte[] payload = new byte[length];
        ByteBuffer buffer = ByteBuffer.wrap(payload);
        buffer.put(MAGIC).put((byte) tag).putInt(bodies.length);
        for (byte[] body : bodies) {
            buffer.put(body);
        }
        return payload;
    }

}
