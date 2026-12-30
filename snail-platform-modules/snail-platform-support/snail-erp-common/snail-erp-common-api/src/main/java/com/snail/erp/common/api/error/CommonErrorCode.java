package com.snail.erp.common.api.error;

import com.snail.platform.framework.core.error.ErrorCode;

/**
 * common 模块稳定错误码；消息 key 统一为 {@code snail.erp.common.error.<camelCase>}。
 */
public enum CommonErrorCode implements ErrorCode {
    COMMON_VALIDATION_ERROR(400),
    COMMON_ID_RULE_CODE_CONFLICT(409),
    COMMON_ID_RULE_NOT_FOUND(404),
    COMMON_ID_RULE_DISABLED(409),
    COMMON_ID_RULE_FORMAT_IMMUTABLE(409),
    COMMON_ID_INVALID_FORMAT(400),
    COMMON_ID_BATCH_LIMIT_EXCEEDED(400),
    COMMON_ID_FORMAT_OVERFLOW(409),
    COMMON_ID_ALLOCATE_TIMEOUT(503),
    COMMON_ID_ALLOCATE_FAILED(503),
    COMMON_FILE_NOT_FOUND(404),
    COMMON_FILE_STATE_CONFLICT(409),
    COMMON_FILE_TOO_LARGE(413),
    COMMON_FILE_TYPE_NOT_ALLOWED(415),
    COMMON_FILE_CONTENT_MISMATCH(422),
    COMMON_FILE_FORBIDDEN(403),
    COMMON_FILE_BOUND(409),
    COMMON_FILE_STORAGE_UNAVAILABLE(503),
    COMMON_FILE_STORAGE_ERROR(503),
    COMMON_NOTIFY_TEMPLATE_NOT_FOUND(404),
    COMMON_NOTIFY_TEMPLATE_NOT_ACTIVE(409),
    COMMON_NOTIFY_TEMPLATE_CODE_CONFLICT(409),
    COMMON_NOTIFY_TEMPLATE_PUBLISH_CONFLICT(409),
    COMMON_NOTIFY_VERSION_IMMUTABLE(409),
    COMMON_NOTIFY_VARIABLE_INVALID(400),
    COMMON_NOTIFY_RECIPIENTS_EMPTY(400),
    COMMON_NOTIFY_RECIPIENT_LIMIT_EXCEEDED(400),
    COMMON_NOTIFY_LINK_NOT_ALLOWED(400),
    COMMON_NOTIFY_MESSAGE_NOT_FOUND(404),
    COMMON_NOTIFY_ANNOUNCEMENT_NOT_FOUND(404),
    COMMON_NOTIFY_ANNOUNCEMENT_NOT_VISIBLE(404),
    COMMON_NOTIFY_ANNOUNCEMENT_STATE_CONFLICT(409),
    COMMON_NOTIFY_ANNOUNCEMENT_CODE_CONFLICT(409),
    COMMON_NOTIFY_ANNOUNCEMENT_AUDIENCE_EMPTY(400),
    COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID(422),
    COMMON_NOTIFY_ANNOUNCEMENT_TOO_MANY_ATTACHMENTS(400),
    COMMON_NOTIFY_PREFERENCE_IMMUTABLE(409),
    COMMON_NOTIFY_DELIVERY_NOT_FOUND(404),
    COMMON_NOTIFY_DELIVERY_NOT_RETRYABLE(409),
    COMMON_INTERNAL_ERROR(500);

    /** 稳定错误码字符串。 */
    private final String code;
    /** 国际化消息 key。 */
    private final String messageKey;
    /** 默认 HTTP 状态码。 */
    private final int status;

    /**
     * 由枚举名推导错误码与消息 key。
     *
     * @param status 默认 HTTP 状态码
     */
    CommonErrorCode(int status) {
        this.code = name();
        // 去掉模块前缀 COMMON_，与设计示例 snail.erp.common.error.idRuleDisabled 保持一致
        String suffix = name().startsWith("COMMON_") ? name().substring("COMMON_".length()) : name();
        this.messageKey = "snail.erp.common.error." + camel(suffix);
        this.status = status;
    }

    /**
     * 将大写下划线错误码转换为消息 key 的 camelCase 片段。
     *
     * @param upper 大写下划线名称
     * @return 首段小写、其余段首字母大写的名称
     */
    private static String camel(String upper) {
        StringBuilder out = new StringBuilder();
        for (String part : upper.split("_")) {
            if (out.isEmpty()) {
                out.append(part.toLowerCase(java.util.Locale.ROOT));
            } else {
                out.append(part.charAt(0)).append(part.substring(1).toLowerCase(java.util.Locale.ROOT));
            }
        }
        return out.toString();
    }

    /** @return 稳定错误码 */
    @Override
    public String code() {
        return code;
    }

    /** @return 国际化消息 key */
    @Override
    public String messageKey() {
        return messageKey;
    }

    /** @return 默认 HTTP 状态码 */
    @Override
    public int defaultHttpStatus() {
        return status;
    }
}
