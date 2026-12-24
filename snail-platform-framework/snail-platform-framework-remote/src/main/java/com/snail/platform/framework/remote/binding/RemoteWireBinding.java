package com.snail.platform.framework.remote.binding;

import java.net.URI;
import java.util.Objects;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;

/**
 * 业务契约到 HTTP 传输的显式映射，仅由适配层读取。
 *
 * @param method HTTP 方法
 * @param path 相对于服务基础地址的路径
 * @param contentType 请求媒体类型，必须兼容 JSON
 */
public record RemoteWireBinding(HttpMethod method, String path, MediaType contentType) {

    /**
     * 校验方法、路径与媒体类型，拒绝把业务参数变成任意 URL。
     */
    public RemoteWireBinding {
        Objects.requireNonNull(method, "method");
        if (!StringUtils.hasText(path) || !path.startsWith("/") || path.startsWith("//")
                || path.indexOf('?') >= 0 || path.indexOf('#') >= 0 || path.indexOf('\\') >= 0) {
            throw new IllegalArgumentException("remote wire path must be a relative absolute path without query or fragment");
        }
        URI address = URI.create(path);
        if (address.isAbsolute() || address.getRawQuery() != null || address.getRawFragment() != null) {
            throw new IllegalArgumentException("remote wire path must not carry authority, query or fragment");
        }
        Objects.requireNonNull(contentType, "contentType");
        if (!MediaType.APPLICATION_JSON.isCompatibleWith(contentType)) {
            throw new IllegalArgumentException("remote wire contentType must be compatible with application/json");
        }
    }

    /**
     * 创建 JSON POST 请求映射。
     *
     * @param path 服务内相对路径
     * @return 传输映射
     */
    public static RemoteWireBinding post(String path) {
        return new RemoteWireBinding(HttpMethod.POST, path, MediaType.APPLICATION_JSON);
    }
}
