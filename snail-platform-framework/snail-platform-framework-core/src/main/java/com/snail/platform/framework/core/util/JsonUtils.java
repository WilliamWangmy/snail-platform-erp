package com.snail.platform.framework.core.util;

import java.util.List;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * JSON 序列化/反序列化工具。
 *
 * <p>统一 Jackson 配置，封装异常处理，供框架模块与业务模块复用；不提供 BeanUtils 反射拷贝。</p>
 */
public final class JsonUtils {

    /** 共享 ObjectMapper，Jackson 3 内置 Java Time 支持。 */
    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    private JsonUtils() {
    }

    /**
     * 对象转 JSON 字符串。
     *
     * @param value 待序列化对象
     * @return JSON 字符串
     */
    public static String toJson(Object value) {
        try {
            // 委托 Jackson 完成序列化
            return MAPPER.writeValueAsString(value);
        } catch (JacksonException e) {
            // 序列化失败属于调用数据问题，包装为明确的运行时异常
            throw new IllegalArgumentException("JSON serialization failed", e);
        }
    }

    /**
     * JSON 字符串转指定类型对象。
     *
     * @param json JSON 字符串
     * @param type 目标类型
     * @param <T> 目标类型泛型
     * @return 反序列化对象
     */
    public static <T> T fromJson(String json, Class<T> type) {
        try {
            // 使用 Class 直接反序列化
            return MAPPER.readValue(json, type);
        } catch (JacksonException e) {
            // 解析失败抛出非法参数异常，便于调用方区分
            throw new IllegalArgumentException("JSON deserialization failed", e);
        }
    }

    /**
     * JSON 字符串转泛型对象。
     *
     * @param json JSON 字符串
     * @param type 泛型类型引用
     * @param <T> 目标类型泛型
     * @return 反序列化对象
     */
    public static <T> T fromJson(String json, TypeReference<T> type) {
        try {
            // 使用 TypeReference 保留泛型信息
            return MAPPER.readValue(json, type);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("JSON deserialization failed", e);
        }
    }

    /**
     * JSON 数组字符串转列表。
     *
     * @param json JSON 数组字符串
     * @param elementType 元素类型
     * @param <T> 元素类型泛型
     * @return 元素列表
     */
    public static <T> List<T> fromJsonList(String json, Class<T> elementType) {
        try {
            // 动态构造 List<elementType> 类型
            JavaType listType = MAPPER.getTypeFactory().constructCollectionType(List.class, elementType);
            return MAPPER.readValue(json, listType);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("JSON list deserialization failed", e);
        }
    }

    /**
     * 对象类型转换（序列化再反序列化的等价转换）。
     *
     * @param value 源对象
     * @param type 目标类型
     * @param <T> 目标类型泛型
     * @return 转换后的对象
     */
    public static <T> T convert(Object value, Class<T> type) {
        // Jackson 内部完成字段映射
        return MAPPER.convertValue(value, type);
    }
}
