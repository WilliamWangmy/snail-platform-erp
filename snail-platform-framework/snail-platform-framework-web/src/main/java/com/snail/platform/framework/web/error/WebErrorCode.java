package com.snail.platform.framework.web.error;

import com.snail.platform.framework.core.error.ErrorCode;

/**
 * Web 框架级错误码。
 *
 * <p>覆盖 framework-core 通用错误码之外的 Servlet MVC 框架异常场景；
 * 消息 key 与错误码保持一致，文案由本模块自带的 {@code classpath:i18n/web/messages}
 * 资源包提供（经 {@link com.snail.platform.framework.web.i18n.WebMessageBasenameContributor}
 * 自动并入项目 MessageSource）。</p>
 */
public enum WebErrorCode implements ErrorCode {

    /** 请求参数缺失、类型不匹配或请求体无法解析。 */
    MALFORMED_REQUEST("snail.web.error.malformed-request", "snail.web.error.malformed-request", 400),

    /** 不支持的请求方法。 */
    METHOD_NOT_ALLOWED("snail.web.error.method-not-allowed", "snail.web.error.method-not-allowed", 405),

    /** 无法产生可接受的响应。 */
    NOT_ACCEPTABLE("snail.web.error.not-acceptable", "snail.web.error.not-acceptable", 406),

    /** 上传内容超过大小限制。 */
    PAYLOAD_TOO_LARGE("snail.web.error.payload-too-large", "snail.web.error.payload-too-large", 413),

    /** 不支持的媒体类型。 */
    UNSUPPORTED_MEDIA_TYPE("snail.web.error.unsupported-media-type", "snail.web.error.unsupported-media-type", 415);

    private final String code;

    private final String messageKey;

    private final int defaultHttpStatus;

    WebErrorCode(String code, String messageKey, int defaultHttpStatus) {
        this.code = code;
        this.messageKey = messageKey;
        this.defaultHttpStatus = defaultHttpStatus;
    }

    /**
     * 获取错误码。
     *
     * @return 错误码字符串
     */
    @Override
    public String code() {
        return code;
    }

    /**
     * 获取国际化消息 key。
     *
     * @return 消息 key
     */
    @Override
    public String messageKey() {
        return messageKey;
    }

    /**
     * 获取默认 HTTP 状态码。
     *
     * @return HTTP 状态码
     */
    @Override
    public int defaultHttpStatus() {
        return defaultHttpStatus;
    }
}
