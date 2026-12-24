package com.snail.platform.framework.event.serial;

import com.snail.platform.framework.event.EventContractException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * 事件载荷 JSON 编解码器；载荷在发布事务内冻结为 JSON。
 */
public class EventJsonCodec {

    /** 共享 Jackson 3 映射器。 */
    private final ObjectMapper mapper;

    /**
     * 使用默认 Jackson 配置创建编解码器。
     */
    public EventJsonCodec() {
        this(JsonMapper.builder().build());
    }

    /**
     * 使用指定映射器创建编解码器，供宿主统一 JSON 配置时使用。
     *
     * @param mapper Jackson 映射器
     */
    public EventJsonCodec(ObjectMapper mapper) {
        if (mapper == null) {
            throw new NullPointerException("mapper");
        }
        this.mapper = mapper;
    }

    /**
     * 将载荷序列化为 JSON。
     *
     * @param payload 事件载荷
     * @return JSON 文本
     * @throws EventContractException 载荷不可序列化或结果为空时
     */
    public String encode(Object payload) {
        try {
            String json = mapper.writeValueAsString(payload);
            if (json == null) {
                throw new EventContractException("event payload serialized to null");
            }
            return json;
        } catch (JacksonException e) {
            // 异常消息可能包含业务数据，仅报告契约错误类别。
            throw new EventContractException("event payload is not serializable", e);
        }
    }

    /**
     * 将持久化 JSON 解码为订阅声明的载荷类型。
     *
     * @param json JSON 文本
     * @param payloadType 目标载荷类型
     * @return 载荷实例
     * @throws EventContractException JSON 非法或类型无法绑定到目标 DTO 时
     */
    public Object decode(String json, Class<?> payloadType) {
        try {
            Object payload = mapper.readValue(json, payloadType);
            if (payload == null) {
                throw new EventContractException("event payload decoded to null");
            }
            return payload;
        } catch (JacksonException e) {
            // 不将底层载荷内容或解析片段拼入异常。
            throw new EventContractException("event payload cannot be decoded as " + payloadType.getSimpleName());
        }
    }
}
