package com.snail.platform.framework.remote.transport.http;

import com.snail.platform.framework.remote.RemoteInvocation;
import java.lang.reflect.Type;
import java.util.Objects;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * 直连模式的 JSON 编解码器，负责信封与业务 DTO 之间的转换。
 */
final class JacksonRemoteCodec {

    /** 框架统一的 Jackson 3 映射器。 */
    private final ObjectMapper mapper;

    /**
     * 创建编解码器。
     *
     * @param mapper JSON 映射器
     */
    JacksonRemoteCodec(ObjectMapper mapper) {
        this.mapper = Objects.requireNonNull(mapper, "mapper");
    }

    /**
     * 编码操作标识与参数为请求体。
     *
     * @param invocation 已校验调用
     * @return UTF-8 JSON 字节
     */
    byte[] encodeRequest(RemoteInvocation invocation) {
        RemoteRequest request = new RemoteRequest(
                invocation.binding().operationId(), invocation.arguments());
        try {
            return mapper.writeValueAsBytes(request);
        } catch (JacksonException exception) {
            throw new IllegalArgumentException("remote request serialization failed", exception);
        }
    }

    /**
     * 解码响应信封；字段缺失留给传输层按协议错误处理。
     *
     * @param body UTF-8 JSON 响应正文
     * @return 响应信封
     */
    RemoteResponse decodeResponse(byte[] body) {
        if (body == null || body.length == 0) {
            throw new IllegalArgumentException("remote response body is empty");
        }
        try {
            return mapper.readValue(body, RemoteResponse.class);
        } catch (JacksonException exception) {
            throw new IllegalArgumentException("remote response envelope cannot be decoded", exception);
        }
    }

    /**
     * 将成功响应中的业务数据转换为契约返回类型。
     *
     * @param data 已解析的业务数据
     * @param returnType Facade 方法的完整返回类型，包含泛型参数
     * @return 契约结果
     */
    Object decodeResult(Object data, Type returnType) {
        if (returnType == void.class || returnType == Void.class) {
            return null;
        }
        if (data == null) {
            if (returnType instanceof Class<?> rawType && rawType.isPrimitive()) {
                throw new IllegalArgumentException("remote primitive result must not be null");
            }
            return null;
        }
        try {
            return mapper.convertValue(data, mapper.constructType(returnType));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("remote result cannot be converted to contract return type", exception);
        }
    }
}
