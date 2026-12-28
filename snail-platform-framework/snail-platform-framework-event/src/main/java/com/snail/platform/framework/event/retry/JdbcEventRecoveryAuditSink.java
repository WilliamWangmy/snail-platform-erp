package com.snail.platform.framework.event.retry;

import com.snail.platform.framework.event.config.EventModuleResources;
import com.snail.platform.framework.event.config.EventModuleResourcesProvider;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 默认的 JDBC 死信治理审计出口：把审计记录写入事件生产者模块事务绑定的
 * {@code event_recovery_audit} 表，与投递状态迁移同提交或同回滚。
 */
public final class JdbcEventRecoveryAuditSink implements EventRecoveryAuditSink {

    /** 按模块 ID 索引的已启用模块资源，用于定位生产者模块的数据源与事务绑定。 */
    private final Map<String, EventModuleResources> resources;

    /**
     * 创建默认审计出口。
     *
     * @param provider 已启用模块资源提供者
     */
    public JdbcEventRecoveryAuditSink(EventModuleResourcesProvider provider) {
        Objects.requireNonNull(provider, "provider");
        this.resources = provider.all().stream()
                .collect(Collectors.toUnmodifiableMap(EventModuleResources::moduleId, Function.identity()));
    }

    @Override
    public void record(EventRecoveryAuditEvent event) {
        Objects.requireNonNull(event, "event");
        EventModuleResources resource = resources.get(event.producerModule());
        if (resource == null) {
            throw new IllegalStateException(
                    "event recovery audit producer module is not enabled: " + event.producerModule());
        }
        // 审计必须加入生产者模块当前读写事务，禁止自建事务或写入其他模块数据源。
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()
                || TransactionSynchronizationManager.getResource(resource.dataSource()) == null) {
            throw new IllegalStateException(
                    "event recovery audit requires an active read-write transaction bound to module "
                            + resource.moduleId());
        }
        int inserted = resource.jdbcTemplate().update("""
                INSERT INTO event_recovery_audit
                    (actor_id, actor_display_name, producer_module, consumer_name, event_id, action, reason,
                     occurred_at, succeeded)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                event.actor().id(),
                event.actor().displayName(),
                event.producerModule(),
                event.consumerName(),
                event.eventId(),
                event.action().name(),
                event.reason(),
                event.occurredAt().atOffset(ZoneOffset.UTC).toLocalDateTime(),
                event.succeeded());
        if (inserted != 1) {
            throw new IllegalStateException("event recovery audit insert did not affect exactly one row");
        }
    }
}
