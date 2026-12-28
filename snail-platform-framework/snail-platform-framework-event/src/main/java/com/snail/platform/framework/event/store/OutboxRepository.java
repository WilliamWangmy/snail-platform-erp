package com.snail.platform.framework.event.store;

import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventScope;
import com.snail.platform.framework.event.observe.EventBacklog;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Outbox 事件与投递任务的 JDBC 持久化入口。
 *
 * <p>所有时间都以 UTC 写入 DATETIME(6)，状态迁移通过 owner 和条件更新建立栅栏。</p>
 */
public final class OutboxRepository {

    /** 待领取投递任务及其事件快照。 */
    private static final String CANDIDATE_SQL = """
            SELECT d.event_id, d.consumer_name, d.aggregate_id, d.attempt_count,
                   e.producer_module, e.event_type, e.event_version, e.scope, e.tenant_id,
                   e.trace_id, e.locale, e.occurred_at, e.payload
              FROM outbox_delivery d
              JOIN outbox_event e ON e.event_id = d.event_id
              WHERE e.producer_module = ?
                AND ((d.status IN ('PENDING', 'RETRY_WAIT') AND d.next_attempt_at <= ?)
                    OR (d.status = 'PROCESSING' AND d.lease_until <= ?))
               AND NOT EXISTS (
                   SELECT 1 FROM outbox_delivery p
                    WHERE p.consumer_name = d.consumer_name
                      AND p.aggregate_id = d.aggregate_id
                      AND p.status IN ('PENDING', 'PROCESSING', 'RETRY_WAIT')
                      AND p.delivery_seq < d.delivery_seq)
             ORDER BY d.delivery_seq
             LIMIT ?
            """;

    /** 条件更新领取任务，只有仍到期且非终态的投递可成功。 */
    private static final String CLAIM_SQL = """
            UPDATE outbox_delivery
               SET status = 'PROCESSING', lease_owner = ?, lease_until = ?,
                   attempt_count = attempt_count + 1, updated_at = ?
             WHERE event_id = ? AND consumer_name = ?
               AND EXISTS (SELECT 1 FROM outbox_event e
                            WHERE e.event_id = outbox_delivery.event_id AND e.producer_module = ?)
               AND ((status IN ('PENDING', 'RETRY_WAIT') AND next_attempt_at <= ?)
                    OR (status = 'PROCESSING' AND lease_until <= ?))
            """;

    /** 清理已终结且超过保留期的投递行；单表条件删除以兼容 MySQL。 */
    static final String DELETE_RETENTION_DELIVERIES_SQL = """
            DELETE FROM outbox_delivery
             WHERE event_id = ? AND status IN ('COMPLETED', 'SKIPPED') AND completed_at < ?
            """;

    /** 在当前事务中删除已锁定的过期事件行。 */
    static final String DELETE_RETENTION_EVENT_SQL =
            "DELETE FROM outbox_event WHERE event_id = ? AND created_at < ?";

    /** 本模块逻辑数据源上的 JDBC 入口。 */
    private final JdbcTemplate jdbc;

    /**
     * 创建仓储。
     *
     * @param jdbc 模块绑定的 JdbcTemplate
     */
    public OutboxRepository(JdbcTemplate jdbc) {
        if (jdbc == null) {
            throw new NullPointerException("jdbc");
        }
        this.jdbc = jdbc;
    }

    /**
     * 启动时确认本模块已应用 Outbox 表脚本。
     *
     * @param moduleId 用于错误定位的模块 id
     * @throws IllegalStateException 表缺失或版本不匹配时
     */
    public void verifySchema(String moduleId) {
        try {
            jdbc.queryForList("""
                    SELECT event_id, producer_module, event_type, event_version, aggregate_id, scope, tenant_id,
                           trace_id, locale, occurred_at, payload, created_at
                      FROM outbox_event WHERE 1 = 0
                    """);
            jdbc.queryForList("""
                    SELECT event_id, consumer_name, aggregate_id, status, attempt_count, next_attempt_at,
                           lease_owner, lease_until, last_error, created_at, updated_at, completed_at, delivery_seq
                      FROM outbox_delivery WHERE 1 = 0
                    """);
        } catch (RuntimeException e) {
            throw new IllegalStateException("framework-event outbox schema is missing or outdated for module "
                    + moduleId + "; apply META-INF/snail-event/outbox-mysql.sql through module Flyway migrations", e);
        }
    }

    /**
     * 在当前业务事务写入事件及匹配消费者的投递任务。
     *
     * @param moduleId 发布模块
     * @param event 已规范化的不可变信封
     * @param payloadJson 已冻结的载荷 JSON
     * @param now 本次发布 UTC 时刻
     * @param consumerNames 发布时匹配的本地消费者名称
     */
    public void insert(
            String moduleId,
            EventEnvelope<?> event,
            String payloadJson,
            Instant now,
            List<String> consumerNames) {
        jdbc.update("""
                INSERT INTO outbox_event
                    (event_id, producer_module, event_type, event_version, aggregate_id, scope,
                     tenant_id, trace_id, locale, occurred_at, payload, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                event.eventId(), moduleId, event.eventType(), event.version(), event.aggregateId(),
                event.scope().name(), event.tenantId(), event.traceId(), event.locale(),
                utc(event.occurredAt()), payloadJson, utc(now));
        for (String consumerName : consumerNames) {
            jdbc.update("""
                    INSERT INTO outbox_delivery
                        (event_id, consumer_name, aggregate_id, status, attempt_count, next_attempt_at,
                         lease_owner, lease_until, last_error, created_at, updated_at, completed_at)
                    VALUES (?, ?, ?, 'PENDING', 0, ?, NULL, NULL, NULL, ?, ?, NULL)
                    """,
                    event.eventId(), consumerName, event.aggregateId(), utc(now), utc(now), utc(now));
        }
    }

    /**
     * 领取一批到期任务；多实例并发时依赖条件更新保证同一任务仅一个 owner 成功。
     *
     * @param producerModule 当前中继实例负责扫描的生产者模块
     * @param now 当前 UTC 时刻
     * @param leaseDuration 新租约时长
     * @param limit 最多领取数量
     * @return 已成功领取的任务
     */
    public List<ClaimedDelivery> claimBatch(
            String producerModule, Instant now, java.time.Duration leaseDuration, int limit) {
        if (producerModule == null || producerModule.isBlank()) {
            throw new IllegalArgumentException("producerModule is required");
        }
        if (limit < 1) {
            return List.of();
        }
        List<ClaimedDelivery> candidates = jdbc.query(CANDIDATE_SQL,
                (rs, rowNum) -> mapCandidate(rs), producerModule, utc(now), utc(now), limit);
        List<ClaimedDelivery> claimed = new ArrayList<>();
        Instant leaseUntil = now.plus(leaseDuration);
        for (ClaimedDelivery candidate : candidates) {
            String owner = UUID.randomUUID().toString();
            int updated = jdbc.update(CLAIM_SQL, owner, utc(leaseUntil), utc(now),
                    candidate.eventId(), candidate.consumerName(), producerModule, utc(now), utc(now));
            if (updated == 1) {
                claimed.add(new ClaimedDelivery(
                        candidate.eventId(), candidate.consumerName(), candidate.aggregateId(),
                        candidate.attemptCount() + 1, owner, leaseUntil,
                        candidate.producerModule(), candidate.eventType(), candidate.eventVersion(),
                        candidate.scope(), candidate.tenantId(), candidate.traceId(), candidate.locale(),
                        candidate.occurredAt(), candidate.payloadJson()));
            }
        }
        return claimed;
    }

    /**
     * 带 owner 栅栏地标记投递完成。
     *
     * @param claimed 已领取任务
     * @param now 完成时刻
     * @return 当前 owner 仍有效并更新成功时 true
     */
    public boolean complete(ClaimedDelivery claimed, Instant now) {
        return jdbc.update("""
                UPDATE outbox_delivery
                   SET status = 'COMPLETED', lease_owner = NULL, lease_until = NULL, last_error = NULL,
                       completed_at = ?, updated_at = ?
                 WHERE event_id = ? AND consumer_name = ? AND status = 'PROCESSING' AND lease_owner = ?
                   AND lease_until > ?
                """, utc(now), utc(now), claimed.eventId(), claimed.consumerName(), claimed.leaseOwner(),
                utc(now)) == 1;
    }

    /**
     * 带 owner 栅栏地安排下一次重试。
     *
     * @param claimed 已领取任务
     * @param now 当前时刻
     * @param nextAttemptAt 下次可领取时刻
     * @param error 受控错误摘要
     * @return 当前 owner 仍有效并更新成功时 true
     */
    public boolean retry(ClaimedDelivery claimed, Instant now, Instant nextAttemptAt, String error) {
        return jdbc.update("""
                UPDATE outbox_delivery
                   SET status = 'RETRY_WAIT', next_attempt_at = ?, lease_owner = NULL, lease_until = NULL,
                       last_error = ?, updated_at = ?
                 WHERE event_id = ? AND consumer_name = ? AND status = 'PROCESSING' AND lease_owner = ?
                   AND lease_until > ?
                """, utc(nextAttemptAt), error, utc(now), claimed.eventId(), claimed.consumerName(),
                claimed.leaseOwner(), utc(now)) == 1;
    }

    /**
     * 带 owner 栅栏地标记永久死信。
     *
     * @param claimed 已领取任务
     * @param now 当前时刻
     * @param error 受控错误摘要
     * @return 当前 owner 仍有效并更新成功时 true
     */
    public boolean dead(ClaimedDelivery claimed, Instant now, String error) {
        return jdbc.update("""
                UPDATE outbox_delivery
                   SET status = 'DEAD', lease_owner = NULL, lease_until = NULL, last_error = ?, updated_at = ?
                 WHERE event_id = ? AND consumer_name = ? AND status = 'PROCESSING' AND lease_owner = ?
                   AND lease_until > ?
                """, error, utc(now), claimed.eventId(), claimed.consumerName(), claimed.leaseOwner(),
                utc(now)) == 1;
    }

    /**
     * 带 owner 栅栏地续期当前处理中任务的租约，避免长任务处理期间被其他 worker 重领。
     *
     * @param claimed 已领取任务
     * @param now 当前 UTC 时刻
     * @param leaseDuration 续期后的租约时长
     * @return 当前 owner 仍持有有效租约并续期成功时 true
     */
    public boolean renewLease(ClaimedDelivery claimed, Instant now, java.time.Duration leaseDuration) {
        return jdbc.update("""
                UPDATE outbox_delivery
                   SET lease_until = ?, updated_at = ?
                 WHERE event_id = ? AND consumer_name = ? AND status = 'PROCESSING' AND lease_owner = ?
                   AND lease_until > ?
                """, utc(now.plus(leaseDuration)), utc(now), claimed.eventId(), claimed.consumerName(),
                claimed.leaseOwner(), utc(now)) == 1;
    }

    /**
     * 受权运维入口：将 DEAD 任务重置为可重试。
     *
     * @param consumerName 消费者名称
     * @param eventId 事件 id
     * @param now 当前时刻
     * @return 状态实际变更时 true
     */
    public boolean requeue(String consumerName, String eventId, Instant now) {
        return jdbc.update("""
                UPDATE outbox_delivery
                   SET status = 'PENDING', attempt_count = 0, next_attempt_at = ?, lease_owner = NULL,
                       lease_until = NULL, last_error = NULL, completed_at = NULL, updated_at = ?
                 WHERE event_id = ? AND consumer_name = ? AND status = 'DEAD'
                """, utc(now), utc(now), eventId, consumerName) == 1;
    }

    /**
     * 受权运维入口：将 DEAD 任务显式终止为 SKIPPED。
     *
     * @param consumerName 消费者名称
     * @param eventId 事件 id
     * @param now 当前时刻
     * @return 状态实际变更时 true
     */
    public boolean skip(String consumerName, String eventId, Instant now) {
        return jdbc.update("""
                UPDATE outbox_delivery
                   SET status = 'SKIPPED', lease_owner = NULL, lease_until = NULL,
                       completed_at = ?, updated_at = ?
                 WHERE event_id = ? AND consumer_name = ? AND status = 'DEAD'
                """, utc(now), utc(now), eventId, consumerName) == 1;
    }

    /**
     * 找出所有投递均终态并已超过保留期的事件。
     *
     * @param cutoff 保留期截止时刻
     * @param limit 单批数量
     * @return 可删除事件 id
     */
    public List<String> findCleanupEvents(Instant cutoff, int limit) {
        return jdbc.query("""
                SELECT e.event_id
                  FROM outbox_event e
                  LEFT JOIN outbox_delivery d ON d.event_id = e.event_id
                 GROUP BY e.event_id, e.created_at
                HAVING SUM(CASE WHEN d.status IN ('PENDING', 'PROCESSING', 'RETRY_WAIT', 'DEAD') THEN 1 ELSE 0 END) = 0
                   AND ((COUNT(d.event_id) = 0 AND e.created_at < ?)
                        OR (COUNT(d.event_id) > 0 AND MAX(d.completed_at) < ?))
                 ORDER BY e.created_at
                 LIMIT ?
                """, (rs, rowNum) -> rs.getString(1), utc(cutoff), utc(cutoff), limit);
    }

    /**
     * 删除一个已终态且超过保留期的事件及全部投递记录。
     *
     * <p>在独立或已加入的本地事务中先锁定事件和全部投递，再按保留期条件分步删除；
     * 任一行状态或时间不满足时保持整条事件不变，不使用 MySQL 不支持的同表子查询删除。</p>
     *
     * @param eventId 事件 id
     * @param cutoff 保留期截止时刻
     * @return 删除事件数
     */
    public int deleteEvent(String eventId, Instant cutoff) {
        if (jdbc.getDataSource() == null) {
            throw new IllegalStateException("cleanup requires a module DataSource");
        }
        TransactionTemplate transaction =
                new TransactionTemplate(new DataSourceTransactionManager(jdbc.getDataSource()));
        Integer deleted = transaction.execute(status -> deleteEventLocked(eventId, cutoff));
        return deleted == null ? 0 : deleted;
    }

    /** 在事务内先锁事件与子行，再按状态和保留期删除，避免清理与状态迁移并发误删。 */
    private int deleteEventLocked(String eventId, Instant cutoff) {
        LocalDateTime cutoffUtc = utc(cutoff);
        LocalDateTime createdAt = jdbc.query("""
                SELECT created_at FROM outbox_event WHERE event_id = ? FOR UPDATE
                """, rs -> rs.next() ? rs.getObject("created_at", LocalDateTime.class) : null, eventId);
        if (createdAt == null || !createdAt.isBefore(cutoffUtc)) {
            return 0;
        }
        List<DeliveryRetention> deliveries = jdbc.query("""
                SELECT status, completed_at FROM outbox_delivery WHERE event_id = ? FOR UPDATE
                """, (rs, rowNum) -> new DeliveryRetention(
                rs.getString("status"), rs.getObject("completed_at", LocalDateTime.class)), eventId);
        for (DeliveryRetention delivery : deliveries) {
            if (!("COMPLETED".equals(delivery.status()) || "SKIPPED".equals(delivery.status()))
                    || delivery.completedAt() == null
                    || !delivery.completedAt().isBefore(cutoffUtc)) {
                return 0;
            }
        }
        int deletedDeliveries = jdbc.update(DELETE_RETENTION_DELIVERIES_SQL, eventId, cutoffUtc);
        if (deletedDeliveries != deliveries.size()) {
            throw new IllegalStateException("outbox cleanup delivery count changed under row lock");
        }
        int deletedEvents = jdbc.update(DELETE_RETENTION_EVENT_SQL, eventId, cutoffUtc);
        if (deletedEvents != 1) {
            throw new IllegalStateException("outbox cleanup event changed under row lock");
        }
        return deletedEvents;
    }

    /** 清理前读取的最小投递保留期属性。 */
    private record DeliveryRetention(String status, LocalDateTime completedAt) { }

    /**
     * 查找并删除一批过期 Inbox 幂等记录。
     *
     * @param jdbc 消费模块 JdbcTemplate
     * @param cutoff 保留期截止时刻
     * @param limit 单批数量
     * @return 删除记录数
     */
    public static int cleanupInbox(JdbcTemplate jdbc, Instant cutoff, int limit) {
        List<String[]> rows = jdbc.query("""
                SELECT consumer_name, event_id FROM event_inbox
                 WHERE processed_at < ? ORDER BY processed_at LIMIT ?
                """, (rs, rowNum) -> new String[]{rs.getString(1), rs.getString(2)}, utc(cutoff), limit);
        int deleted = 0;
        for (String[] row : rows) {
            deleted += jdbc.update(
                    "DELETE FROM event_inbox WHERE consumer_name = ? AND event_id = ? AND processed_at < ?",
                    row[0], row[1], utc(cutoff));
        }
        return deleted;
    }

    /**
     * 读取本模块投递任务的状态计数及最老待处理时间，供受控观测组件按模块汇总。
     *
     * @param producerModule 生产者模块 id
     * @return 当前投递积压快照
     */
    public EventBacklog backlog(String producerModule) {
        if (producerModule == null || producerModule.isBlank()) {
            throw new IllegalArgumentException("producerModule is required");
        }
        return jdbc.query("""
                SELECT COALESCE(SUM(CASE WHEN d.status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending,
                       COALESCE(SUM(CASE WHEN d.status = 'RETRY_WAIT' THEN 1 ELSE 0 END), 0) AS retry_wait,
                       COALESCE(SUM(CASE WHEN d.status = 'PROCESSING' THEN 1 ELSE 0 END), 0) AS processing,
                       COALESCE(SUM(CASE WHEN d.status = 'DEAD' THEN 1 ELSE 0 END), 0) AS dead,
                       COALESCE(SUM(CASE WHEN d.status = 'SKIPPED' THEN 1 ELSE 0 END), 0) AS skipped,
                       MIN(CASE WHEN d.status IN ('PENDING', 'RETRY_WAIT') THEN d.created_at END) AS oldest_pending_at,
                       MIN(CASE WHEN d.status = 'PROCESSING' THEN d.created_at END) AS oldest_processing_at
                  FROM outbox_delivery d
                  JOIN outbox_event e ON e.event_id = d.event_id
                 WHERE e.producer_module = ?
                """, rs -> {
                    if (!rs.next()) {
                        return EventBacklog.empty(producerModule);
                    }
                    return new EventBacklog(
                            producerModule,
                            rs.getLong("pending"),
                            rs.getLong("retry_wait"),
                            rs.getLong("processing"),
                            rs.getLong("dead"),
                            rs.getLong("skipped"),
                            utc(rs.getObject("oldest_pending_at", LocalDateTime.class)),
                            utc(rs.getObject("oldest_processing_at", LocalDateTime.class)));
                }, producerModule);
    }

    private static Instant utc(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    private static ClaimedDelivery mapCandidate(ResultSet rs) throws SQLException {
        return new ClaimedDelivery(
                rs.getString("event_id"),
                rs.getString("consumer_name"),
                rs.getString("aggregate_id"),
                rs.getInt("attempt_count"),
                null,
                null,
                rs.getString("producer_module"),
                rs.getString("event_type"),
                rs.getInt("event_version"),
                EventScope.valueOf(rs.getString("scope")),
                nullableLong(rs, "tenant_id"),
                rs.getString("trace_id"),
                rs.getString("locale"),
                rs.getObject("occurred_at", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                rs.getString("payload"));
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
