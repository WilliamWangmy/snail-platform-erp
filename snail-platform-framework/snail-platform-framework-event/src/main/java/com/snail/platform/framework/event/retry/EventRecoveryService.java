package com.snail.platform.framework.event.retry;

import com.snail.platform.framework.event.config.EventModuleResources;
import com.snail.platform.framework.event.config.EventModuleResourcesProvider;
import com.snail.platform.framework.event.EventContractException;
import com.snail.platform.framework.event.store.OutboxRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 受权限与审计保护的 DEAD 投递重放/跳过入口；没有授权器或审计出口时失败关闭。
 */
public final class EventRecoveryService {

    /** 启用模块事件资源。 */
    private final Map<String, EventModuleResources> resources;
    /** 可选授权器；缺失表示尚未接入权限模型，不能执行治理。 */
    private final EventRecoveryAuthorizer authorizer;
    /** 可选审计出口；缺失时不得执行状态变更。 */
    private final EventRecoveryAuditSink auditSink;
    /** 时钟。 */
    private final Clock clock;

    /**
     * 创建死信治理服务。
     *
     * @param provider 模块资源
     * @param authorizer 可选授权器
     * @param auditSink 可选审计出口
     * @param clock 时钟
     */
    public EventRecoveryService(
            EventModuleResourcesProvider provider,
            EventRecoveryAuthorizer authorizer,
            EventRecoveryAuditSink auditSink,
            Clock clock) {
        Objects.requireNonNull(provider, "provider");
        this.resources = provider.all().stream()
                .collect(Collectors.toUnmodifiableMap(EventModuleResources::moduleId, Function.identity()));
        this.authorizer = authorizer;
        this.auditSink = auditSink;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * 将指定 DEAD 投递重置为 PENDING，清零尝试次数并按当前时刻重新排队。
     *
     * @param producerModule 持有 Outbox 的生产者模块
     * @param consumerName 消费者名称
     * @param eventId 事件 id
     * @param reason 非空受控原因
     */
    public void requeue(String producerModule, String consumerName, String eventId, String reason) {
        change(producerModule, consumerName, eventId, reason, EventRecoveryAction.REQUEUE);
    }

    /**
     * 将指定 DEAD 投递显式标记为 SKIPPED，并保留原事件及消费幂等记录。
     *
     * @param producerModule 持有 Outbox 的生产者模块
     * @param consumerName 消费者名称
     * @param eventId 事件 id
     * @param reason 非空受控原因
     */
    public void skip(String producerModule, String consumerName, String eventId, String reason) {
        change(producerModule, consumerName, eventId, reason, EventRecoveryAction.SKIP);
    }

    private void change(
            String producerModule, String consumerName, String eventId, String reason, EventRecoveryAction action) {
        requireText(reason, "event recovery reason");
        EventModuleResources resource = resources.get(producerModule);
        if (resource == null) {
            throw new IllegalArgumentException("event recovery producer module is not enabled: " + producerModule);
        }
        if (authorizer == null || auditSink == null) {
            throw new SecurityException("event recovery requires an explicit authorizer and audit sink");
        }
        EventRecoveryActor actor = Objects.requireNonNull(
                authorizer.authorize(producerModule, consumerName, eventId, action, reason),
                "event recovery authorizer returned no actor");
        Instant now = Instant.now(clock);
        OutboxRepository repository = new OutboxRepository(resource.jdbcTemplate());
        TransactionTemplate transaction = new TransactionTemplate(resource.transactionManager());
        Boolean changed = transaction.execute(status -> {
            boolean updated = action == EventRecoveryAction.REQUEUE
                    ? repository.requeue(consumerName, eventId, now)
                    : repository.skip(consumerName, eventId, now);
            // 审计出口必须加入当前模块事务；写入失败时抛异常回滚本次状态迁移。
            auditSink.record(new EventRecoveryAuditEvent(
                    actor, producerModule, consumerName, eventId, action, reason, now, updated));
            return updated;
        });
        if (!Boolean.TRUE.equals(changed)) {
            throw new IllegalStateException("event delivery is not DEAD or does not exist");
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank() || value.length() > 512) {
            throw new EventContractException(field + " must be non-blank and at most 512 characters");
        }
    }
}
