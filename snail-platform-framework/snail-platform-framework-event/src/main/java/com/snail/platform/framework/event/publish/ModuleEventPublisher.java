package com.snail.platform.framework.event.publish;

import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.event.EventContractException;
import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventPublisher;
import com.snail.platform.framework.event.EventScope;
import com.snail.platform.framework.event.EventTypes;
import com.snail.platform.framework.event.config.EventModuleResources;
import com.snail.platform.framework.event.config.SnailEventProperties;
import com.snail.platform.framework.event.context.EventLocaleContext;
import com.snail.platform.framework.event.context.EventTenantContext;
import com.snail.platform.framework.event.serial.EventJsonCodec;
import com.snail.platform.framework.event.store.OutboxRepository;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import com.snail.platform.framework.event.subscribe.EventSubscriptionRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 绑定单个业务模块的事务性事件发布器。
 *
 * <p>事件写入和业务写入必须使用同一模块数据源上的活动事务；发布器不直接调用订阅者。</p>
 */
public final class ModuleEventPublisher implements EventPublisher {

    /** 所属模块的数据源与事务资源。 */
    private final EventModuleResources resources;
    /** 启动时冻结的本地订阅关系。 */
    private final EventSubscriptionRegistry subscriptions;
    /** 事件契约编解码器。 */
    private final EventJsonCodec codec;
    /** 发布配置。 */
    private final SnailEventProperties properties;
    /** 可信租户上下文，缺失时拒绝 TENANT 事件。 */
    private final EventTenantContext tenantContext;
    /** Locale 适配，可为空。 */
    private final EventLocaleContext localeContext;
    /** 可替换时钟，便于验证过期与重试策略。 */
    private final Clock clock;
    /** Outbox 仓储。 */
    private final OutboxRepository repository;

    /**
     * 创建模块发布器。
     *
     * @param resources 模块数据资源
     * @param subscriptions 本地订阅注册表
     * @param codec JSON 编解码器
     * @param properties 事件配置
     * @param tenantContext 可信租户上下文
     * @param localeContext 可选 Locale 适配
     * @param clock 时钟
     */
    public ModuleEventPublisher(
            EventModuleResources resources,
            EventSubscriptionRegistry subscriptions,
            EventJsonCodec codec,
            SnailEventProperties properties,
            EventTenantContext tenantContext,
            EventLocaleContext localeContext,
            Clock clock) {
        this.resources = Objects.requireNonNull(resources, "resources");
        this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
        this.codec = Objects.requireNonNull(codec, "codec");
        this.properties = Objects.requireNonNull(properties, "properties");
        this.tenantContext = tenantContext;
        this.localeContext = localeContext;
        this.clock = Objects.requireNonNull(clock, "clock");
        this.repository = new OutboxRepository(resources.jdbcTemplate());
    }

    @Override
    public void publish(EventEnvelope<?> event) {
        Objects.requireNonNull(event, "event");
        EventTypes.requireValid(event.eventType(), event.version());
        if (!properties.isEnabled()) {
            throw new IllegalStateException("framework-event is disabled");
        }
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.getResource(resources.dataSource()) == null
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw new IllegalStateException(
                    "event publication requires an active transaction that is read-write and bound to module "
                            + resources.moduleId());
        }
        if (event.scope() == EventScope.TENANT) {
            long trusted = trustedTenantId();
            if (!Long.valueOf(trusted).equals(event.tenantId())) {
                throw new EventContractException("TENANT event tenantId does not match the trusted tenant context");
            }
        }
        // traceId 与 Locale 只取当前可信上下文，不接受调用方在信封中自报的值。
        String traceId = TraceContext.capture();
        String locale = null;
        if (localeContext != null) {
            String currentLocale = localeContext.currentLocale();
            if (currentLocale != null) {
                locale = localeContext.resolve(currentLocale);
            }
        }
        EventEnvelope<?> normalized = new EventEnvelope<>(
                event.eventId(), event.eventType(), event.version(), event.occurredAt(), event.scope(),
                event.tenantId(), traceId, locale, event.aggregateId(), event.payload());
        String payload = codec.encode(normalized.payload());
        if (payload.getBytes(StandardCharsets.UTF_8).length > properties.getMaxPayloadBytes()) {
            throw new EventContractException("event payload exceeds snail.event.max-payload-bytes");
        }
        List<String> consumers = subscriptions.matching(normalized.eventType(), normalized.version()).stream()
                .map(EventSubscription::consumerName)
                .toList();
        repository.insert(resources.moduleId(), normalized, payload, Instant.now(clock), consumers);
    }

    private long trustedTenantId() {
        if (tenantContext == null) {
            throw new EventContractException("TENANT event requires a trusted tenant context adapter");
        }
        return tenantContext.currentTenantId()
                .filter(id -> id > 0)
                .orElseThrow(() -> new EventContractException("trusted tenant context is missing"));
    }
}
