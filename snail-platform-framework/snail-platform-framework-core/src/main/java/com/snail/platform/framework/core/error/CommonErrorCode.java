package com.snail.platform.framework.core.error;

/**
 * 通用错误码枚举。
 */
public enum CommonErrorCode implements ErrorCode {

    /** 请求参数或操作被拒绝。 */
    BAD_REQUEST("snail.common.error.bad-request", "snail.common.error.bad-request", 400),

    /** 参数校验失败。 */
    VALIDATION_ERROR("snail.common.error.validation", "snail.common.error.validation", 400),

    /** 未认证或凭证失效。 */
    UNAUTHORIZED("snail.common.error.unauthorized", "snail.common.error.unauthorized", 401),

    /** 已认证但无权限。 */
    FORBIDDEN("snail.common.error.forbidden", "snail.common.error.forbidden", 403),

    /** 请求资源不存在。 */
    NOT_FOUND("snail.common.error.not-found", "snail.common.error.not-found", 404),

    /** 资源状态冲突或重复操作。 */
    CONFLICT("snail.common.error.conflict", "snail.common.error.conflict", 409),

    /** 请求过于频繁。 */
    TOO_MANY_REQUESTS("snail.common.error.too-many-requests", "snail.common.error.too-many-requests", 429),

    /** 系统内部错误。 */
    INTERNAL_ERROR("snail.common.error.internal", "snail.common.error.internal", 500),

    /** 服务暂不可用。 */
    SERVICE_UNAVAILABLE("snail.common.error.service-unavailable", "snail.common.error.service-unavailable", 503);

    private final String code;
    private final String messageKey;
    private final int defaultHttpStatus;

    CommonErrorCode(String code, String messageKey, int defaultHttpStatus) {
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
