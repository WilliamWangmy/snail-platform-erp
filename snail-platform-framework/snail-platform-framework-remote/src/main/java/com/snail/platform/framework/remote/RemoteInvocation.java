package com.snail.platform.framework.remote;

import com.snail.platform.framework.remote.binding.RemoteBinding;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 单次已校验调用携带的不可变上下文与参数快照。
 *
 * @param binding 方法与服务操作绑定
 * @param arguments 调用参数，允许业务空值
 * @param traceId 发起调用时的链路标识
 * @param acceptLanguage 发起调用时的规范化语言标签
 * @param connectTimeout 有效计划中的连接超时
 * @param responseTimeout 本次调用的响应超时
 * @param baseUri 端点解析器按有效计划解析出的基础地址
 */
public record RemoteInvocation(
        RemoteBinding binding,
        List<Object> arguments,
        String traceId,
        String acceptLanguage,
        Duration connectTimeout,
        Duration responseTimeout,
        URI baseUri) {

    /**
     * 防止参数数组或列表后续被修改而改变已校验调用。
     */
    public RemoteInvocation {
        binding = Objects.requireNonNull(binding, "binding");
        arguments = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(arguments, "arguments")));
        connectTimeout = Objects.requireNonNull(connectTimeout, "connectTimeout");
        responseTimeout = Objects.requireNonNull(responseTimeout, "responseTimeout");
        baseUri = Objects.requireNonNull(baseUri, "baseUri");
    }
}
