package com.snail.platform.framework.remote.error;

import com.snail.platform.framework.core.error.ErrorCode;

/**
 * 远程传输自身产生的稳定框架错误码，不承载远端业务错误。
 */
public enum RemoteErrorCode implements ErrorCode {

    /** 服务不可达、连接失败或服务发现不可用。 */
    UNAVAILABLE("snail.framework.remote.unavailable", "error.snail.remote.unavailable", 503),

    /** 连接或响应超时；远端命令可能已经执行。 */
    TIMEOUT("snail.framework.remote.timeout", "error.snail.remote.timeout", 504),

    /** HTTP、内容类型、消息结构或解码不符合调用契约。 */
    PROTOCOL_ERROR("snail.framework.remote.protocol-error", "error.snail.remote.protocol_error", 502);

    /** 对外稳定的错误码。 */
    private final String code;

    /** 国际化消息键。 */
    private final String messageKey;

    /** 默认 HTTP 状态。 */
    private final int defaultHttpStatus;

    RemoteErrorCode(String code, String messageKey, int defaultHttpStatus) {
        this.code = code;
        this.messageKey = messageKey;
        this.defaultHttpStatus = defaultHttpStatus;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return messageKey;
    }

    @Override
    public int defaultHttpStatus() {
        return defaultHttpStatus;
    }
}
