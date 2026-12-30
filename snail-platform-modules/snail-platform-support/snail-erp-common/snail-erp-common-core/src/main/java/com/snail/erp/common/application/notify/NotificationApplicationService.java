package com.snail.erp.common.application.notify;

import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.notify.MessageDispatchPayload;
import com.snail.erp.common.api.notify.MessageRef;
import com.snail.erp.common.api.notify.SendNotificationCommand;
import com.snail.erp.common.api.notify.SendNotificationResult;
import com.snail.erp.common.application.notify.TemplateRenderer.RenderedTemplate;
import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonPersistence;
import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.config.CommonTransactions;
import com.snail.erp.common.infrastructure.event.CommonEventPublisher;
import com.snail.erp.common.infrastructure.event.CommonEventTypes;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyDeliveryMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyMessageMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyPreferenceMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyTemplateI18nMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyTemplateMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyTemplateVersionMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyDeliveryPo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyMessagePo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyTemplateI18nPo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyTemplatePo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyTemplateVersionPo;
import com.snail.platform.framework.core.error.BizException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 通知发送应用服务：模板校验、渲染、链接与偏好过滤、幂等创建消息与投递记录，并在事务内发布分发事件。
 */
@Service
public class NotificationApplicationService {

    /** P0 唯一支持的通道。 */
    private static final String CHANNEL_IN_APP = "IN_APP";
    /** 模板启用状态。 */
    private static final String TEMPLATE_ENABLED = "ENABLED";
    /** 版本已发布状态。 */
    private static final String VERSION_PUBLISHED = "PUBLISHED";
    /** 强制通知分类：不受偏好开关影响。 */
    private static final Set<String> MANDATORY_CATEGORIES = Set.of("SYSTEM", "SECURITY");
    /** 消息优先级白名单。 */
    private static final Set<String> PRIORITIES = Set.of("LOW", "NORMAL", "HIGH", "URGENT");
    /** 默认优先级。 */
    private static final String DEFAULT_PRIORITY = "NORMAL";
    /** 消息状态：待分发。 */
    private static final String MSG_PENDING = "PENDING";
    /** 消息状态：已排期。 */
    private static final String MSG_SCHEDULED = "SCHEDULED";
    /** 投递状态：待分发。 */
    private static final String DELIVERY_PENDING = "PENDING";
    /** 业务类型最大长度。 */
    private static final int MAX_BIZ_LENGTH = 64;
    /** 幂等键最大长度。 */
    private static final int MAX_DEDUPE_LENGTH = 128;

    /** 持久化入口。 */
    private final CommonPersistence persistence;
    /** 模块事务模板。 */
    private final CommonTransactions transactions;
    /** 可信上下文。 */
    private final CommonContext context;
    /** 通知配置。 */
    private final CommonProperties properties;
    /** 模板渲染器。 */
    private final TemplateRenderer renderer;
    /** 链接校验器。 */
    private final NotifyLinkValidator linkValidator;
    /** 事件发布适配器（事务内写 Outbox）。 */
    private final CommonEventPublisher eventPublisher;

    /**
     * 创建通知发送应用服务。
     *
     * @param persistence 持久化入口
     * @param transactions 模块事务模板
     * @param context 可信上下文
     * @param properties 配置属性
     * @param renderer 模板渲染器
     * @param linkValidator 链接校验器
     * @param eventPublisher 事件发布适配器
     */
    public NotificationApplicationService(CommonPersistence persistence, CommonTransactions transactions,
                                          CommonContext context, CommonProperties properties,
                                          TemplateRenderer renderer, NotifyLinkValidator linkValidator,
                                          CommonEventPublisher eventPublisher) {
        this.persistence = persistence;
        this.transactions = transactions;
        this.context = context;
        this.properties = properties;
        this.renderer = renderer;
        this.linkValidator = linkValidator;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 同步创建通知消息与投递记录（站内信实际入箱由 Outbox 事件异步分发）。
     *
     * @param command 发送命令
     * @return 每条消息的引用（立即发送为 PENDING，定时为 SCHEDULED，幂等命中返回已有消息）
     */
    public SendNotificationResult send(SendNotificationCommand command) {
        if (command == null) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                    "command");
        }
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        CommonProperties.Notify cfg = properties.getNotify();
        String templateCode = command.templateCode() == null ? "" : command.templateCode().trim();
        if (templateCode.isEmpty()) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                    "templateCode");
        }
        String channel = command.channel() == null || command.channel().isBlank()
                ? CHANNEL_IN_APP : command.channel().trim();
        if (!CHANNEL_IN_APP.equals(channel)) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                    "channel");
        }
        List<Long> recipients = validateRecipients(command.recipientUserIds(), cfg);
        String priority = command.priority() == null || command.priority().isBlank()
                ? DEFAULT_PRIORITY : command.priority().trim();
        if (!PRIORITIES.contains(priority)) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                    "priority");
        }
        validateBizField(command.bizType(), "bizType");
        validateBizField(command.bizId(), "bizId");
        String dedupeKey = command.dedupeKey() == null || command.dedupeKey().isBlank()
                ? null : command.dedupeKey().trim();
        if (dedupeKey != null && dedupeKey.length() > MAX_DEDUPE_LENGTH) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                    "dedupeKey");
        }
        boolean scheduled = command.scheduledAt() != null && command.scheduledAt().isAfter(now);
        Instant effectiveExpire = command.expireAt();
        if (effectiveExpire != null) {
            Instant base = scheduled ? command.scheduledAt() : now;
            if (!effectiveExpire.isAfter(base)) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                        "expireAt");
            }
        }

        // 1. 模板头启用且 active_version 指向 PUBLISHED 版本
        NotifyTemplatePo template = templateMapper().selectByCodeAndChannel(tenantId, templateCode, channel);
        if (template == null) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_FOUND);
        }
        if (!TEMPLATE_ENABLED.equals(template.status) || template.activeVersion == null) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_ACTIVE);
        }
        NotifyTemplateVersionPo version = versionMapper().selectByTemplateAndNo(tenantId, template.id,
                template.activeVersion);
        if (version == null || !VERSION_PUBLISHED.equals(version.status)) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_ACTIVE);
        }
        List<NotifyTemplateI18nPo> contents = i18nMapper().selectByVersion(tenantId, version.id);
        List<String> availableLocales = contents.stream().map(c -> c.locale).toList();
        String requestedLocale = NotifyLocaleSupport.resolveRequestLocale(command.locale(), cfg);
        String contentLocale = NotifyLocaleSupport.resolveContentLocale(availableLocales, requestedLocale,
                cfg.getDefaultLocale());
        if (contentLocale == null) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                    "locale");
        }
        NotifyTemplateI18nPo content = contents.stream()
                .filter(c -> c.locale.equalsIgnoreCase(contentLocale)).findFirst().orElseThrow();

        // 2. 幂等查重：命中已有消息直接返回其状态，不重渲染、不重复创建投递
        if (dedupeKey != null) {
            NotifyMessagePo existing = messageMapper().selectByDedupe(tenantId, channel, dedupeKey,
                    content.locale);
            if (existing != null) {
                return new SendNotificationResult(List.of(new MessageRef(existing.id, existing.channel,
                        existing.locale, existing.status)));
            }
        }

        // 3. 渲染（严格白名单/类型/输出长度校验）
        Map<String, Object> variables = command.variables() == null ? Map.of() : command.variables();
        RenderedTemplate rendered = renderer.render(content.subject, content.content, version.variableSchema,
                variables);

        // 4. 链接校验
        linkValidator.validate(command.linkUrl());
        String linkUrl = command.linkUrl() == null || command.linkUrl().isBlank()
                ? null : command.linkUrl().trim();

        // 5. 偏好过滤：强制类别 SYSTEM/SECURITY 不过滤
        List<Long> effectiveRecipients = filterByPreference(tenantId, template.category, recipients);
        if (effectiveRecipients.isEmpty()) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_RECIPIENTS_EMPTY);
        }

        String status = scheduled ? MSG_SCHEDULED : MSG_PENDING;
        String finalDedupeKey = dedupeKey;
        Instant finalLinkUrlExpire = effectiveExpire;
        return transactions.execute(() -> {
            // 事务内再次查重，配合唯一键兜底并发的重复请求
            if (finalDedupeKey != null) {
                NotifyMessagePo existing = messageMapper().selectByDedupe(tenantId, channel, finalDedupeKey,
                        content.locale);
                if (existing != null) {
                    return new SendNotificationResult(List.of(new MessageRef(existing.id, existing.channel,
                            existing.locale, existing.status)));
                }
            }
            NotifyMessagePo message = new NotifyMessagePo();
            message.tenantId = tenantId;
            message.templateCode = template.templateCode;
            message.templateVersion = version.versionNo;
            message.channel = channel;
            message.category = template.category;
            message.locale = content.locale;
            message.subject = rendered.subject();
            message.content = rendered.content();
            message.linkUrl = linkUrl;
            message.priority = priority;
            message.bizType = command.bizType() == null || command.bizType().isBlank()
                    ? null : command.bizType().trim();
            message.bizId = command.bizId() == null || command.bizId().isBlank()
                    ? null : command.bizId().trim();
            message.dedupeKey = finalDedupeKey;
            message.scheduledAt = scheduled ? command.scheduledAt() : null;
            message.expireAt = finalLinkUrlExpire;
            message.status = status;
            message.creatorId = context.actorId();
            message.createTime = now;
            message.updateTime = now;
            message.version = 0;
            try {
                messageMapper().insert(message);
            } catch (DuplicateKeyException ex) {
                // 并发同幂等键：回查已创建消息并返回其真实状态
                if (finalDedupeKey != null) {
                    NotifyMessagePo existing = messageMapper().selectByDedupe(tenantId, channel, finalDedupeKey,
                            content.locale);
                    if (existing != null) {
                        return new SendNotificationResult(List.of(new MessageRef(existing.id, existing.channel,
                                existing.locale, existing.status)));
                    }
                }
                throw ex;
            }
            for (Long recipientUserId : effectiveRecipients) {
                NotifyDeliveryPo delivery = new NotifyDeliveryPo();
                delivery.tenantId = tenantId;
                delivery.messageId = message.id;
                delivery.recipientUserId = recipientUserId;
                delivery.channel = channel;
                delivery.status = DELIVERY_PENDING;
                delivery.attemptCount = 0;
                delivery.createTime = now;
                delivery.updateTime = now;
                delivery.version = 0;
                deliveryMapper().insert(delivery);
            }
            // 立即发送才发布分发事件；定时消息由调度器到点置 PENDING 后再发布
            if (!scheduled) {
                eventPublisher.publish(CommonEventTypes.MESSAGE_DISPATCH, tenantId, message.id,
                        new MessageDispatchPayload(message.id, channel));
            }
            return new SendNotificationResult(List.of(new MessageRef(message.id, channel, content.locale,
                    status)));
        });
    }

    /**
     * 校验收件人：非空、均为正整数、去重保序且不超过单次上限。
     *
     * @param raw 原始收件人列表
     * @param cfg 通知配置
     * @return 去重后的收件人列表
     */
    private List<Long> validateRecipients(List<Long> raw, CommonProperties.Notify cfg) {
        if (raw == null || raw.isEmpty()) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_RECIPIENTS_EMPTY);
        }
        Set<Long> unique = new HashSet<>();
        List<Long> ordered = new ArrayList<>();
        for (Long userId : raw) {
            if (userId == null || userId <= 0) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                        "recipientUserIds");
            }
            if (unique.add(userId)) {
                ordered.add(userId);
            }
        }
        if (ordered.size() > cfg.getMaxRecipientsPerRequest()) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_RECIPIENT_LIMIT_EXCEEDED);
        }
        return ordered;
    }

    /**
     * 校验业务类型/业务 ID 字段长度。
     *
     * @param value 字段值
     * @param field 字段名
     */
    private void validateBizField(String value, String field) {
        if (value != null && value.trim().length() > MAX_BIZ_LENGTH) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                    field);
        }
    }

    /**
     * 按用户偏好过滤收件人：强制类别不过滤，其余类别剔除已关闭站内信的用户。
     *
     * @param tenantId 租户 ID
     * @param category 通知分类
     * @param recipients 去重后的收件人
     * @return 过滤后的收件人
     */
    private List<Long> filterByPreference(long tenantId, String category, List<Long> recipients) {
        if (MANDATORY_CATEGORIES.contains(category)) {
            return recipients;
        }
        List<Long> disabled = preferenceMapper().selectDisabledUserIds(tenantId,
                category == null ? "" : category.toUpperCase(Locale.ROOT));
        if (disabled == null || disabled.isEmpty()) {
            return recipients;
        }
        Set<Long> disabledSet = new HashSet<>(disabled);
        return recipients.stream().filter(id -> !disabledSet.contains(id)).toList();
    }

    /** @return 模板头 Mapper */
    private NotifyTemplateMapper templateMapper() {
        return persistence.mapper(NotifyTemplateMapper.class);
    }

    /** @return 模板版本 Mapper */
    private NotifyTemplateVersionMapper versionMapper() {
        return persistence.mapper(NotifyTemplateVersionMapper.class);
    }

    /** @return 模板多语言 Mapper */
    private NotifyTemplateI18nMapper i18nMapper() {
        return persistence.mapper(NotifyTemplateI18nMapper.class);
    }

    /** @return 通知消息 Mapper */
    private NotifyMessageMapper messageMapper() {
        return persistence.mapper(NotifyMessageMapper.class);
    }

    /** @return 通知投递 Mapper */
    private NotifyDeliveryMapper deliveryMapper() {
        return persistence.mapper(NotifyDeliveryMapper.class);
    }

    /** @return 用户通知偏好 Mapper */
    private NotifyPreferenceMapper preferenceMapper() {
        return persistence.mapper(NotifyPreferenceMapper.class);
    }
}
