package com.snail.platform.framework.event;

/**
 * 事件契约或事件载荷编解码不合法。
 */
public class EventContractException extends RuntimeException {

    /**
     * 创建契约异常。
     *
     * @param message 面向调用方的受控错误说明
     */
    public EventContractException(String message) {
        super(message);
    }

    /**
     * 创建契约异常并保留底层原因。
     *
     * @param message 受控错误说明
     * @param cause 底层原因
     */
    public EventContractException(String message, Throwable cause) {
        super(message, cause);
    }
}
