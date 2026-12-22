package com.snail.platform.framework.web.error;

/**
 * 参数校验失败的字段级错误明细项。
 *
 * <p>仅包含字段路径、稳定错误码与本地化消息，不回传敏感的被拒绝值。</p>
 *
 * @param field 字段路径（嵌套字段含完整路径）
 * @param code 稳定错误码：优先使用注解消息 key，否则为约束短名（如 NotBlank）
 * @param message 本地化错误消息
 */
public record FieldErrorItem(
        String field,
        String code,
        String message) {

    /**
     * 紧凑构造器：规范空值，保证序列化契约稳定。
     */
    public FieldErrorItem {
        field = field == null ? "" : field;
        code = code == null ? "" : code;
        message = message == null ? "" : message;
    }
}
