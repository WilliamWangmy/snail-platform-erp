package com.snail.platform.framework.cache.codec;

import com.snail.platform.framework.cache.CacheCodecException;
import com.snail.platform.framework.cache.CacheValueCodec;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 缓存内置版本化白名单编解码器，只处理不可变或已深复制的 JDK 值类型。
 *
 * <p>格式由魔数、类型标签和定长/带边界字段组成，不使用 Java 原生反序列化，
 * 不根据载荷中的类名加载类。集合在编码和解码时都设定深度、元素数、字节数上限，
 * 防止恶意载荷导致无限递归或大内存分配。每次解码均产生独立对象，写入与读取互不共享引用。</p>
 */
public final class WhitelistValueCodec implements CacheValueCodec {

    /** 格式魔数，破坏版本或非本格式载荷会被直接拒绝。 */
    private static final byte[] MAGIC = {'S', 'N', 'C', 1};
    /** 最大载荷字节数。 */
    public static final int MAX_PAYLOAD_BYTES = 1024 * 1024;
    /** 最大容器嵌套深度。 */
    public static final int MAX_DEPTH = 16;
    /** 单值最多包含的业务元素数（含 map 的值和嵌套元素）。 */
    public static final int MAX_ELEMENTS = 10_000;

    /** 类型标签，与写入和读取分支一一对应。 */
    private static final int STRING = 0;
    /** 类型标签：Integer。 */
    private static final int INTEGER = 1;
    /** 类型标签：Long。 */
    private static final int LONG = 2;
    /** 类型标签：Double。 */
    private static final int DOUBLE = 3;
    /** 类型标签：Float。 */
    private static final int FLOAT = 4;
    /** 类型标签：Boolean。 */
    private static final int BOOLEAN = 5;
    /** 类型标签：BigDecimal。 */
    private static final int BIG_DECIMAL = 6;
    /** 类型标签：BigInteger。 */
    private static final int BIG_INTEGER = 7;
    /** 类型标签：UUID。 */
    private static final int UUID_TAG = 8;
    /** 类型标签：Instant。 */
    private static final int INSTANT = 9;
    /** 类型标签：LocalDate。 */
    private static final int LOCAL_DATE = 10;
    /** 类型标签：LocalTime。 */
    private static final int LOCAL_TIME = 11;
    /** 类型标签：LocalDateTime。 */
    private static final int LOCAL_DATE_TIME = 12;
    /** 类型标签：OffsetDateTime。 */
    private static final int OFFSET_DATE_TIME = 13;
    /** 类型标签：Duration。 */
    private static final int DURATION = 14;
    /** 类型标签：Period。 */
    private static final int PERIOD = 15;
    /** 类型标签：List。 */
    private static final int LIST = 16;
    /** 类型标签：Set。 */
    private static final int SET = 17;
    /** 类型标签：Map。 */
    private static final int MAP = 18;
    /** 类型标签：Byte。 */
    private static final int BYTE = 19;
    /** 类型标签：Short。 */
    private static final int SHORT = 20;
    /** 类型标签：Character。 */
    private static final int CHARACTER = 21;

    /**
     * 编码白名单值。
     *
     * @param value 非空业务值
     * @return 独立字节数组
     * @throws CacheCodecException 类型不支持、含空元素或超出格式上限
     */
    @Override
    public byte[] encode(Object value) {
        if (value == null) {
            throw new CacheCodecException(null);
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream output = new DataOutputStream(bytes);
            output.write(MAGIC);
            new Encoder(output).write(value, 0);
            output.flush();
            if (bytes.size() > MAX_PAYLOAD_BYTES) {
                throw new CacheCodecException(null);
            }
            return bytes.toByteArray();
        } catch (CacheCodecException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new CacheCodecException(ex);
        }
    }

    /**
     * 解码并完整校验载荷，拒绝尾部附加数据、格式版本不符与越界值。
     *
     * @param payload 不可信缓存字节
     * @return 独立白名单值
     * @throws CacheCodecException 载荷无效或包含非白名单值
     */
    @Override
    public Object decode(byte[] payload) {
        if (payload == null || payload.length < MAGIC.length + 1 || payload.length > MAX_PAYLOAD_BYTES) {
            throw new CacheCodecException(null);
        }
        for (int index = 0; index < MAGIC.length; index++) {
            if (payload[index] != MAGIC[index]) {
                throw new CacheCodecException(null);
            }
        }
        try {
            Decoder decoder = new Decoder(payload);
            Object value = decoder.read(0);
            if (decoder.remaining() != 0) {
                throw new CacheCodecException(null);
            }
            return value;
        } catch (CacheCodecException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new CacheCodecException(ex);
        }
    }

    /** 有界单值编码器；每次 encode 新建，非线程共享。 */
    private static final class Encoder {
        /** 字节输出。 */
        private final DataOutputStream output;
        /** 已写元素数量，用于全值范围配额。 */
        private int elements;

        /** 创建单值编码器。 */
        private Encoder(DataOutputStream output) {
            this.output = output;
        }

        /** 按运行时白名单类型写入；depth 检查防止集合无限嵌套。 */
        private void write(Object value, int depth) throws IOException {
            if (depth > MAX_DEPTH || value == null) {
                throw new CacheCodecException(null);
            }
            if (value instanceof String text) {
                output.writeByte(STRING);
                writeString(text);
            } else if (value instanceof Integer number) {
                output.writeByte(INTEGER);
                output.writeInt(number);
            } else if (value instanceof Long number) {
                output.writeByte(LONG);
                output.writeLong(number);
            } else if (value instanceof Double number) {
                output.writeByte(DOUBLE);
                output.writeDouble(number);
            } else if (value instanceof Float number) {
                output.writeByte(FLOAT);
                output.writeFloat(number);
            } else if (value instanceof Boolean flag) {
                output.writeByte(BOOLEAN);
                output.writeBoolean(flag);
            } else if (value instanceof Byte number) {
                output.writeByte(BYTE);
                output.writeByte(number);
            } else if (value instanceof Short number) {
                output.writeByte(SHORT);
                output.writeShort(number);
            } else if (value instanceof Character character) {
                output.writeByte(CHARACTER);
                output.writeChar(character);
            } else if (value instanceof BigDecimal number) {
                output.writeByte(BIG_DECIMAL);
                writeString(number.toString());
            } else if (value instanceof BigInteger number) {
                output.writeByte(BIG_INTEGER);
                writeString(number.toString());
            } else if (value instanceof UUID uuid) {
                output.writeByte(UUID_TAG);
                output.writeLong(uuid.getMostSignificantBits());
                output.writeLong(uuid.getLeastSignificantBits());
            } else if (value instanceof Instant instant) {
                output.writeByte(INSTANT);
                output.writeLong(instant.getEpochSecond());
                output.writeInt(instant.getNano());
            } else if (value instanceof LocalDate date) {
                output.writeByte(LOCAL_DATE);
                output.writeLong(date.toEpochDay());
            } else if (value instanceof LocalTime time) {
                output.writeByte(LOCAL_TIME);
                output.writeLong(time.toNanoOfDay());
            } else if (value instanceof LocalDateTime dateTime) {
                output.writeByte(LOCAL_DATE_TIME);
                output.writeLong(dateTime.toLocalDate().toEpochDay());
                output.writeLong(dateTime.toLocalTime().toNanoOfDay());
            } else if (value instanceof OffsetDateTime dateTime) {
                output.writeByte(OFFSET_DATE_TIME);
                output.writeLong(dateTime.toInstant().getEpochSecond());
                output.writeInt(dateTime.toInstant().getNano());
                output.writeInt(dateTime.getOffset().getTotalSeconds());
            } else if (value instanceof Duration duration) {
                output.writeByte(DURATION);
                output.writeLong(duration.getSeconds());
                output.writeInt(duration.getNano());
            } else if (value instanceof Period period) {
                output.writeByte(PERIOD);
                output.writeInt(period.getYears());
                output.writeInt(period.getMonths());
                output.writeInt(period.getDays());
            } else if (value instanceof List<?> list) {
                writeCollection(LIST, list, depth);
            } else if (value instanceof Set<?> set) {
                writeCollection(SET, set, depth);
            } else if (value instanceof Map<?, ?> map) {
                output.writeByte(MAP);
                output.writeInt(checkedCount(map.size(), depth));
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    write(entry.getKey(), depth + 1);
                    write(entry.getValue(), depth + 1);
                }
            } else {
                throw new CacheCodecException(null);
            }
            if (elements > MAX_ELEMENTS) {
                throw new CacheCodecException(null);
            }
        }

        /** 写入 List 或 Set 的元素数及逐项编码。 */
        private void writeCollection(int tag, java.util.Collection<?> collection, int depth) throws IOException {
            output.writeByte(tag);
            output.writeInt(checkedCount(collection.size(), depth));
            for (Object item : collection) {
                write(item, depth + 1);
            }
        }

        /** 原子增加元素配额并检查嵌套深度，避免写入无界集合。 */
        private int checkedCount(int count, int depth) {
            if (depth >= MAX_DEPTH || count < 0 || count > MAX_ELEMENTS - elements) {
                throw new CacheCodecException(null);
            }
            elements += count;
            return count;
        }

        /** 长度前缀字符串，避免使用有平台差异的 writeUTF。 */
        private void writeString(String text) throws IOException {
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            output.writeInt(bytes.length);
            output.write(bytes);
        }
    }

    /** 读取不可信字节的有界解码器；所有长度在分配前与剩余字节比较。 */
    private static final class Decoder {
        /** 原始不可变输入。 */
        private final byte[] payload;
        /** 当前读取位置。 */
        private final ByteBuffer input;
        /** 已解码元素数。 */
        private int elements;

        /** 校验魔数后将读指针放到首个类型标签。 */
        private Decoder(byte[] payload) {
            this.payload = payload;
            this.input = ByteBuffer.wrap(payload);
            this.input.position(MAGIC.length);
        }

        /** 剩余字节数。 */
        private int remaining() {
            return input.remaining();
        }

        /** 按标签读取一个值并校验数值合法范围。 */
        private Object read(int depth) throws IOException {
            if (depth > MAX_DEPTH) {
                throw new CacheCodecException(null);
            }
            int tag = input.get() & 0xff;
            switch (tag) {
                case STRING: return readString();
                case INTEGER: return input.getInt();
                case LONG: return input.getLong();
                case DOUBLE: return input.getDouble();
                case FLOAT: return input.getFloat();
                case BOOLEAN: return readBoolean();
                case BYTE: return input.get();
                case SHORT: return input.getShort();
                case CHARACTER: return input.getChar();
                case BIG_DECIMAL: return new BigDecimal(readString());
                case BIG_INTEGER: return new BigInteger(readString());
                case UUID_TAG: return new UUID(input.getLong(), input.getLong());
                case INSTANT: return Instant.ofEpochSecond(input.getLong(), checkedNano());
                case LOCAL_DATE: return LocalDate.ofEpochDay(input.getLong());
                case LOCAL_TIME: return LocalTime.ofNanoOfDay(checkedNanoOfDay());
                case LOCAL_DATE_TIME: return LocalDateTime.of(
                        LocalDate.ofEpochDay(input.getLong()), LocalTime.ofNanoOfDay(checkedNanoOfDay()));
                case OFFSET_DATE_TIME: {
                    long second = input.getLong();
                    int nano = checkedNano();
                    int offset = input.getInt();
                    return OffsetDateTime.ofInstant(Instant.ofEpochSecond(second, nano),
                            ZoneOffset.ofTotalSeconds(offset));
                }
                case DURATION: return Duration.ofSeconds(input.getLong(), checkedNano());
                case PERIOD: return Period.of(input.getInt(), input.getInt(), input.getInt());
                case LIST: return readCollection(depth, false);
                case SET: return readCollection(depth, true);
                case MAP: return readMap(depth);
                default: throw new CacheCodecException(null);
            }
        }

        /** 仅接受 0/1，拒绝伪造的布尔载荷。 */
        private boolean readBoolean() {
            byte value = input.get();
            if (value != 0 && value != 1) {
                throw new CacheCodecException(null);
            }
            return value == 1;
        }

        /** 读取有效纳秒并检查范围。 */
        private int checkedNano() {
            int nano = input.getInt();
            if (nano < 0 || nano > 999_999_999) {
                throw new CacheCodecException(null);
            }
            return nano;
        }

        /** 读取一天内纳秒并拒绝无效 LocalTime。 */
        private long checkedNanoOfDay() {
            long value = input.getLong();
            if (value < 0 || value >= 86_400_000_000_000L) {
                throw new CacheCodecException(null);
            }
            return value;
        }

        /** 读取带长度前缀的合法 UTF-8 字符串；遇到非法字节不替换。 */
        private String readString() throws CharacterCodingException {
            int length = input.getInt();
            if (length < 0 || length > input.remaining()) {
                throw new CacheCodecException(null);
            }
            byte[] bytes = new byte[length];
            input.get(bytes);
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        }

        /** 读取有界集合，返回不可变副本且不保留输入对象引用。 */
        private Object readCollection(int depth, boolean asSet) throws IOException {
            int count = checkedCount(depth);
            List<Object> values = new ArrayList<>(count);
            for (int index = 0; index < count; index++) {
                values.add(read(depth + 1));
            }
            if (!asSet) {
                return List.copyOf(values);
            }
            Set<Object> set = new LinkedHashSet<>();
            for (Object value : values) {
                if (!set.add(value)) {
                    throw new CacheCodecException(null);
                }
            }
            return Set.copyOf(set);
        }

        /** 读取有界 map；拒绝重复 key 与空 key，输出不可变副本。 */
        private Map<Object, Object> readMap(int depth) throws IOException {
            int count = checkedCount(depth);
            Map<Object, Object> values = new LinkedHashMap<>();
            for (int index = 0; index < count; index++) {
                Object key = read(depth + 1);
                Object value = read(depth + 1);
                if (values.put(key, value) != null) {
                    throw new CacheCodecException(null);
                }
            }
            return Map.copyOf(values);
        }

        /** 每个容器元素至少占一字节，同时限制元素配额与声明长度。 */
        private int checkedCount(int depth) {
            if (depth >= MAX_DEPTH) {
                throw new CacheCodecException(null);
            }
            int count = input.getInt();
            if (count < 0 || count > MAX_ELEMENTS - elements || count > input.remaining()) {
                throw new CacheCodecException(null);
            }
            elements += count;
            return count;
        }
    }
}
