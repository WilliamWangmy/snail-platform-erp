package com.snail.platform.framework.remote.error;

import com.snail.platform.framework.core.error.SnailException;
import com.snail.platform.framework.core.error.SystemException;
import com.snail.platform.framework.remote.binding.RemoteBinding;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.TimeoutException;
import org.springframework.web.client.ResourceAccessException;

/**
 * 将传输异常归一为稳定的框架错误码，不把底层响应正文或堆栈暴露给业务调用方。
 */
public final class RemoteErrorMapper {

    /**
     * 将客户端异常映射为超时、不可用或协议错误。
     *
     * @param failure 调用中捕获的异常
     * @param binding 当前明确绑定的服务与操作
     * @return 对外统一的异常
     */
    public RuntimeException map(RuntimeException failure, RemoteBinding binding) {
        return map(failure, binding, null, null);
    }

    /**
     * 将客户端异常映射为超时、不可用或协议错误。
     *
     * @param failure 调用中捕获的异常
     * @param binding 当前明确绑定的服务与操作
     * @param elapsed 从发起调用到失败的实际耗时，未知时为空
     * @param deadline 本次调用的总截止时间，未知时为空
     * @return 对外统一的异常
     */
    public RuntimeException map(RuntimeException failure, RemoteBinding binding,
                                Duration elapsed, Duration deadline) {
        if (failure instanceof RemoteBusinessException || failure instanceof SnailException) {
            return failure;
        }
        String serviceId = binding.serviceId();
        String operationId = binding.operationId();
        if (isTimeout(failure)) {
            return timeout(serviceId, operationId);
        }
        boolean ioFailure = failure instanceof ResourceAccessException || hasCause(failure, IOException.class);
        // Spring 的响应截止通过关闭响应流触发 I/O 异常；到达总截止时按超时归类，而不是误报为不可用
        if (ioFailure && elapsed != null && deadline != null && elapsed.compareTo(deadline) >= 0) {
            return timeout(serviceId, operationId);
        }
        if (ioFailure) {
            return new SystemException(RemoteErrorCode.UNAVAILABLE, serviceId, operationId);
        }
        return protocol(serviceId, operationId);
    }

    /**
     * 构造表示连接、响应或总调用超时的框架错误。
     *
     * @param serviceId 服务标识
     * @param operationId 操作标识
     * @return 超时异常
     */
    public SystemException timeout(String serviceId, String operationId) {
        return new SystemException(RemoteErrorCode.TIMEOUT, serviceId, operationId);
    }

    /**
     * 构造表示响应结构或 HTTP 契约不符的协议错误。
     *
     * @param serviceId 服务标识
     * @param operationId 操作标识
     * @return 协议错误异常
     */
    public SystemException protocol(String serviceId, String operationId) {
        return new SystemException(RemoteErrorCode.PROTOCOL_ERROR, serviceId, operationId);
    }

    /**
     * 判断异常链是否包含连接或读响应超时。
     */
    private boolean isTimeout(Throwable failure) {
        return hasCause(failure, SocketTimeoutException.class)
                || hasCause(failure, HttpTimeoutException.class)
                || hasCause(failure, TimeoutException.class);
    }

    /**
     * 在原因链中查找指定类型，同时限制深度防止异常链畸形。
     */
    private boolean hasCause(Throwable failure, Class<? extends Throwable> type) {
        Throwable current = failure;
        for (int depth = 0; current != null && depth < 32; depth++) {
            if (type.isInstance(current)) {
                return true;
            }
            if (current.getCause() == current) {
                return false;
            }
            current = current.getCause();
        }
        return false;
    }
}
