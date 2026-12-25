package com.snail.platform.framework.event.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class OutboxRepositoryCleanupSqlTest {

    @Test
    void retentionDeletesAreSingleTableStatementsWithoutSubqueries() {
        for (String sql : List.of(
                OutboxRepository.DELETE_RETENTION_DELIVERIES_SQL,
                OutboxRepository.DELETE_RETENTION_EVENT_SQL)) {
            assertThat(sql.toLowerCase(Locale.ROOT)).doesNotContain("select");
        }
        assertThat(OutboxRepository.DELETE_RETENTION_DELIVERIES_SQL)
                .contains("DELETE FROM outbox_delivery", "status IN ('COMPLETED', 'SKIPPED')", "completed_at < ?");
        assertThat(OutboxRepository.DELETE_RETENTION_EVENT_SQL)
                .contains("DELETE FROM outbox_event", "created_at < ?");
    }
}
