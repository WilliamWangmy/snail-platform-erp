package com.snail.platform.framework.remote.transport.http;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 最小直连请求信封，调用目标由已登记的绑定决定而不由参数提供。
 *
 * @param operationId 服务契约内的操作标识
 * @param arguments 按 Facade 方法签名的调用参数
 */
public record RemoteRequest(String operationId, List<Object> arguments) {

    /**
     * 冻结参数快照，允许业务参数为空值。
     */
    public RemoteRequest {
        operationId = Objects.requireNonNull(operationId, "operationId");
        arguments = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(arguments, "arguments")));
    }
}
