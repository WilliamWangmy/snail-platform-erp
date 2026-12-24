package com.snail.platform.framework.event.relay;

import com.snail.platform.framework.event.config.EventModuleResources;
import com.snail.platform.framework.event.config.SnailEventProperties;
import com.snail.platform.framework.event.store.OutboxRepository;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import com.snail.platform.framework.event.subscribe.EventSubscriptionRegistry;
import com.snail.platform.framework.event.subscribe.InboxRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 清理已终态 Outbox 与过期 Inbox 数据；只删除满足保留期且不存在未完成投递的记录。
 */
public final class EventCleanup {

    /** 各模块资源。 */
    private final Map<String, EventModuleResources> resources;
    /** 订阅注册表。 */
    private final EventSubscriptionRegistry subscriptions;
    /** 清理配置。 */
    private final SnailEventProperties properties;
    /** 时钟。 */
    private final Clock clock;

    /**
     * 创建清理任务。
     *
     * @param resources 模块资源
     * @param subscriptions 订阅注册表
     * @param properties 事件配置
     * @param clock 时钟
     */
    public EventCleanup(
            Collection<EventModuleResources> resources,
            EventSubscriptionRegistry subscriptions,
            SnailEventProperties properties,
            Clock clock) {
        this.resources = Map.copyOf(Objects.requireNonNull(resources, "resources").stream()
                .collect(java.util.stream.Collectors.toMap(EventModuleResources::moduleId, r -> r)));
        this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
        this.properties = Objects.requireNonNull(properties, "properties");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * 按配置分批清理一轮。
     *
     * @return 删除的 Outbox 事件与 Inbox 记录总数
     */
    public int cleanupOnce() {
        if (!properties.isEnabled() || !properties.getCleanup().isEnabled()) {
            return 0;
        }
        Instant now = Instant.now(clock);
        SnailEventProperties.Cleanup config = properties.getCleanup();
        int deleted = 0;
        Instant terminalCutoff = now.minus(config.getTerminalRetention());
        for (EventModuleResources resource : resources.values()) {
            deleted += cleanupOutbox(resource, terminalCutoff, config.getBatchSize());
        }
        Instant inboxCutoff = now.minus(config.getInboxRetention());
        Set<String> consumerModules = new LinkedHashSet<>();
        for (EventSubscription<?> subscription : subscriptions.all()) {
            consumerModules.add(subscription.moduleId());
        }
        for (String moduleId : consumerModules) {
            EventModuleResources resource = resources.get(moduleId);
            if (resource != null) {
                deleted += cleanupInbox(resource, inboxCutoff, config.getBatchSize());
            }
        }
        return deleted;
    }

    /** 单个模块的一批 Outbox 清理在同一事务内执行，逐条删除仍保留终态与保留期条件。 */
    private static int cleanupOutbox(EventModuleResources resource, Instant cutoff, int limit) {
        TransactionTemplate transaction = new TransactionTemplate(resource.transactionManager());
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Integer deleted = transaction.execute(status -> {
            OutboxRepository repository = new OutboxRepository(resource.jdbcTemplate());
            int count = 0;
            for (String eventId : repository.findCleanupEvents(cutoff, limit)) {
                count += repository.deleteEvent(eventId, cutoff);
            }
            return count;
        });
        return deleted == null ? 0 : deleted;
    }

    /** 单个模块的一批 Inbox 清理在同一事务内执行，条件删除避免误删并发到达的新记录。 */
    private static int cleanupInbox(EventModuleResources resource, Instant cutoff, int limit) {
        TransactionTemplate transaction = new TransactionTemplate(resource.transactionManager());
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Integer deleted = transaction.execute(status ->
                OutboxRepository.cleanupInbox(resource.jdbcTemplate(), cutoff, limit));
        return deleted == null ? 0 : deleted;
    }
}
