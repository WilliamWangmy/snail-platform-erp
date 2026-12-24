package com.snail.platform.framework.event.subscribe;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 消费者模块本地事务内的 Inbox 幂等记录入口。
 */
public final class InboxRepository {

    /** 消费模块自己的逻辑 JdbcTemplate。 */
    private final JdbcTemplate jdbc;

    /**
     * 创建 Inbox 仓储。
     *
     * @param jdbc 消费模块的逻辑 JdbcTemplate
     */
    public InboxRepository(JdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    }

    /**
     * 启动时验证消费模块已应用 Inbox 脚本。
     *
     * @param moduleId 消费模块
     */
    public void verifySchema(String moduleId) {
        try {
            jdbc.queryForList("SELECT consumer_name, event_id, processed_at FROM event_inbox WHERE 1 = 0");
        } catch (RuntimeException e) {
            throw new IllegalStateException("framework-event inbox schema is missing or outdated for module "
                    + moduleId + "; apply META-INF/snail-event/inbox-mysql.sql through module Flyway migrations", e);
        }
    }

    /**
     * 尝试登记消费；唯一键冲突表示该事件已经被成功处理过。
     *
     * @param consumerName 稳定消费者名称
     * @param eventId 事件 id
     * @param now 当前 UTC 时刻
     * @return 首次登记为 true，重复投递为 false
     */
    public boolean tryStart(String consumerName, String eventId, Instant now) {
        try {
            jdbc.update("INSERT INTO event_inbox (consumer_name, event_id, processed_at) VALUES (?, ?, ?)",
                    consumerName, eventId, LocalDateTime.ofInstant(now, ZoneOffset.UTC));
            return true;
        } catch (DuplicateKeyException duplicate) {
            return false;
        }
    }
}
