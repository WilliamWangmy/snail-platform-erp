package com.snail.erp.common.api.error;

import com.snail.platform.framework.core.error.ErrorCode;

/**
 * common 模块稳定错误码契约。
 *
 * <p>每个枚举项的 javadoc 描述该码被抛出的业务场景，用户可见文案由
 * {@code classpath:i18n/common/messages*.properties} 按 locale 提供；
 * 消息 key 统一为 {@code snail.erp.common.error.<camelCase>}，由枚举名去掉
 * {@code COMMON_} 前缀后转 camelCase 自动派生。</p>
 */
public enum CommonErrorCode implements ErrorCode {

    /** 请求参数非法或未通过校验（通用兜底，具体字段约束失败时优先用专用码）。 */
    COMMON_VALIDATION_ERROR(400),

    /** 编号规则编码在租户内已存在。 */
    COMMON_ID_RULE_CODE_CONFLICT(409),

    /** 编号规则不存在或当前租户不可见。 */
    COMMON_ID_RULE_NOT_FOUND(404),

    /** 编号规则已停用，不允许取号或启用范围外的修改。 */
    COMMON_ID_RULE_DISABLED(409),

    /** 编号规则的格式字段（前缀、日期样式、序列位数）创建后不可修改。 */
    COMMON_ID_RULE_FORMAT_IMMUTABLE(409),

    /** 编号规则的格式定义非法（如序列位数、日期 token 不受支持）。 */
    COMMON_ID_INVALID_FORMAT(400),

    /** 单次批量取号数量超出配置上限。 */
    COMMON_ID_BATCH_LIMIT_EXCEEDED(400),

    /** 编号序列超出位数上限（含 LONG 溢出预检），无法继续生成。 */
    COMMON_ID_FORMAT_OVERFLOW(409),

    /** 号段分配等待超时，可重试（契约预留码，当前实现未直接抛出）。 */
    COMMON_ID_ALLOCATE_TIMEOUT(503),

    /** 号段分配失败（契约预留码，当前实现未直接抛出）。 */
    COMMON_ID_ALLOCATE_FAILED(503),

    /** 文件不存在或当前租户不可见。 */
    COMMON_FILE_NOT_FOUND(404),

    /** 文件当前状态不允许该操作（如已删除后再绑定）。 */
    COMMON_FILE_STATE_CONFLICT(409),

    /** 上传文件大小超过配置上限。 */
    COMMON_FILE_TOO_LARGE(413),

    /** 文件类型不在允许的 MIME 白名单内。 */
    COMMON_FILE_TYPE_NOT_ALLOWED(415),

    /** 文件实际内容（魔数探测）与声明的类型或摘要不一致。 */
    COMMON_FILE_CONTENT_MISMATCH(422),

    /** 当前用户无该文件的操作权限。 */
    COMMON_FILE_FORBIDDEN(403),

    /** 文件仍被业务对象绑定，禁止删除。 */
    COMMON_FILE_BOUND(409),

    /** 对象存储未配置或当前不可用。 */
    COMMON_FILE_STORAGE_UNAVAILABLE(503),

    /** 对象存储调用失败（SDK 异常等底层原因）。 */
    COMMON_FILE_STORAGE_ERROR(503),

    /** 通知模板不存在。 */
    COMMON_NOTIFY_TEMPLATE_NOT_FOUND(404),

    /** 通知模板未启用或缺少已发布激活版本，不能用于发送。 */
    COMMON_NOTIFY_TEMPLATE_NOT_ACTIVE(409),

    /** 通知模板编码在租户内已存在。 */
    COMMON_NOTIFY_TEMPLATE_CODE_CONFLICT(409),

    /** 通知模板版本发布并发冲突（乐观锁）。 */
    COMMON_NOTIFY_TEMPLATE_PUBLISH_CONFLICT(409),

    /** 模板版本已发布或退役，内容不可再修改。 */
    COMMON_NOTIFY_VERSION_IMMUTABLE(409),

    /** 模板变量缺失、类型不符或渲染失败。 */
    COMMON_NOTIFY_VARIABLE_INVALID(400),

    /** 收件人为空或全部被接收偏好过滤，消息未投递。 */
    COMMON_NOTIFY_RECIPIENTS_EMPTY(400),

    /** 单次发送收件人数量超出配置上限。 */
    COMMON_NOTIFY_RECIPIENT_LIMIT_EXCEEDED(400),

    /** 消息跳转链接不在允许的域名白名单内。 */
    COMMON_NOTIFY_LINK_NOT_ALLOWED(400),

    /** 消息不存在或不属于当前用户。 */
    COMMON_NOTIFY_MESSAGE_NOT_FOUND(404),

    /** 公告不存在。 */
    COMMON_NOTIFY_ANNOUNCEMENT_NOT_FOUND(404),

    /** 公告对当前用户不可见（未发布、已过期或不在受众内）。 */
    COMMON_NOTIFY_ANNOUNCEMENT_NOT_VISIBLE(404),

    /** 公告当前状态不允许该操作（如下线后再发布路径不合法）。 */
    COMMON_NOTIFY_ANNOUNCEMENT_STATE_CONFLICT(409),

    /** 公告编码在租户内已存在。 */
    COMMON_NOTIFY_ANNOUNCEMENT_CODE_CONFLICT(409),

    /** 公告受众为空，无法发布。 */
    COMMON_NOTIFY_ANNOUNCEMENT_AUDIENCE_EMPTY(400),

    /** 公告标题或正文非法（为空、超长或包含受限内容）。 */
    COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID(422),

    /** 公告附件数量超出上限或附件不可用。 */
    COMMON_NOTIFY_ANNOUNCEMENT_TOO_MANY_ATTACHMENTS(400),

    /** 接收偏好为强制通知分类，不允许关闭。 */
    COMMON_NOTIFY_PREFERENCE_IMMUTABLE(409),

    /** 投递记录不存在或不属于当前消息。 */
    COMMON_NOTIFY_DELIVERY_NOT_FOUND(404),

    /** 投递当前状态不在可重试集合内（含乐观锁重置失败）。 */
    COMMON_NOTIFY_DELIVERY_NOT_RETRYABLE(409),

    /** 未归类的系统内部错误。 */
    COMMON_INTERNAL_ERROR(500);

    /** 稳定错误码字符串，与枚举名一致。 */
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
