package com.snail.platform.framework.event;

import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 领域事件信封，字段口径与 framework-event 详细设计 9.4 节保持一致。
 *
 * <p>信封在构造时冻结契约；重试和持久化不得改写事件标识、发生时刻或载荷。</p>
 */
public record EventEnvelope<T>(
        String eventId,
        String eventType,
        int version,
        Instant occurredAt,
        EventScope scope,
        Long tenantId,
        String traceId,
        String locale,
        String aggregateId,
        T payload) {

    /** 规范小写 UUID 字符串。 */
    private static final Pattern EVENT_ID = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    /** 受支持的规范化 BCP 47 语言标记，长度由数据库列约束。 */
    private static final Pattern LOCALE_TAG = Pattern.compile("[A-Za-z]{2,8}(?:-[A-Za-z0-9]{1,8})*");

    /**
     * 校验事件契约并创建不可变信封。
     *
     * @throws EventContractException 任一字段缺失、格式非法或字段组合不一致时
     */
    public EventEnvelope {
        if (eventId == null || !EVENT_ID.matcher(eventId).matches()) {
            throw new EventContractException("eventId must be a canonical lowercase UUID");
        }
        EventTypes.requireValid(eventType, version);
        if (occurredAt == null) {
            throw new EventContractException("occurredAt is required");
        }
        if (scope == null) {
            throw new EventContractException("scope is required");
        }
        if (scope == EventScope.TENANT && (tenantId == null || tenantId <= 0)) {
            throw new EventContractException("TENANT event requires a positive tenantId");
        }
        if (scope == EventScope.GLOBAL && tenantId != null) {
            throw new EventContractException("GLOBAL event must not carry tenantId");
        }
        if (traceId != null && !com.snail.platform.framework.core.context.TraceIdGenerator.isValid(traceId)) {
            throw new EventContractException("traceId is invalid");
        }
        if (locale != null && !isCanonicalLocale(locale)) {
            throw new EventContractException("locale must be a canonical BCP 47 tag within 35 characters");
        }
        if (aggregateId == null || aggregateId.isBlank() || aggregateId.length() > 128) {
            throw new EventContractException("aggregateId must be non-blank and at most 128 characters");
        }
        if (payload == null) {
            throw new EventContractException("payload is required");
        }
    }

    /** locale 必须能规范化回读，且拒绝无语言或特殊非语言标记。 */
    private static boolean isCanonicalLocale(String locale) {
        if (locale.isBlank() || locale.length() > 35 || !LOCALE_TAG.matcher(locale).matches()
                || "und".equalsIgnoreCase(locale) || "root".equalsIgnoreCase(locale)) {
            return false;
        }
        Locale parsed = Locale.forLanguageTag(locale);
        return !parsed.getLanguage().isEmpty() && parsed.toLanguageTag().equals(locale);
    }
}
