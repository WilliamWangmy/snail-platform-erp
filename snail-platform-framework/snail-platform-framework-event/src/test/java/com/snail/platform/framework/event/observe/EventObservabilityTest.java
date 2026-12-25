package com.snail.platform.framework.event.observe;

import static org.assertj.core.api.Assertions.assertThat;

import com.snail.platform.framework.event.config.EventModuleResources;
import com.snail.platform.framework.event.config.EventModuleResourcesProvider;
import com.snail.platform.framework.event.config.SnailEventProperties;
import com.snail.platform.framework.event.relay.OutboxRelay;
import com.snail.platform.framework.event.relay.OutboxRelayWorker;
import com.snail.platform.framework.event.serial.EventJsonCodec;
import com.snail.platform.framework.event.store.OutboxRepository;
import com.snail.platform.framework.event.subscribe.EventSubscriptionRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.sql.Connection;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

class EventObservabilityTest {

    private static final Instant START = Instant.parse("2026-12-24T00:00:00Z");
    private static final String EVENT_ID = "00000000-0000-0000-0000-000000000001";
    private DataSource dataSource;
    private JdbcTemplate jdbc;
    private Clock clock;
    private EventModuleResourcesProvider provider;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:event_observe_" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("event-test-schema.sql"));
        }
        clock = new FixedClock(START);
        EventModuleResources orders = new EventModuleResources(
                "orders", dataSource, jdbc, new DataSourceTransactionManager(dataSource));
        provider = new EventModuleResourcesProvider(List.of(orders));
        insertDeliveries();
    }

    @Test
    void repositoryReportsStatusCountsAndOldestAges() {
        EventBacklog backlog = new OutboxRepository(jdbc).backlog("orders");

        assertThat(backlog.pending()).isEqualTo(1);
        assertThat(backlog.retryWait()).isEqualTo(1);
        assertThat(backlog.processing()).isEqualTo(1);
        assertThat(backlog.dead()).isEqualTo(1);
        assertThat(backlog.skipped()).isEqualTo(1);
        assertThat(backlog.oldestPendingAt()).isEqualTo(START.minusSeconds(300));
        assertThat(backlog.oldestProcessingAt()).isEqualTo(START.minusSeconds(240));
        assertThat(new OutboxRepository(jdbc).backlog("missing").pending()).isZero();
    }

    @Test
    void binderExposesBoundedModuleAndStateTagsOnly() {
        EventBacklogMonitor monitor = new EventBacklogMonitor(provider, clock);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        new SnailEventMetricsBinder(monitor).bindTo(registry);

        assertThat(registry.get("snail.event.deliveries")
                .tags("module", "orders", "state", "PENDING").gauge().value()).isEqualTo(1d);
        assertThat(registry.get("snail.event.deliveries")
                .tags("module", "orders", "state", "RETRY_WAIT").gauge().value()).isEqualTo(1d);
        assertThat(registry.get("snail.event.deliveries")
                .tags("module", "orders", "state", "PROCESSING").gauge().value()).isEqualTo(1d);
        assertThat(registry.get("snail.event.deliveries")
                .tags("module", "orders", "state", "DEAD").gauge().value()).isEqualTo(1d);
        assertThat(registry.get("snail.event.deliveries")
                .tags("module", "orders", "state", "SKIPPED").gauge().value()).isEqualTo(1d);
        assertThat(registry.get("snail.event.deliveries.oldest.age")
                .tags("module", "orders", "state", "PENDING_OR_RETRY_WAIT").gauge().value())
                .isEqualTo(300d);
        assertThat(registry.get("snail.event.deliveries.oldest.age")
                .tags("module", "orders", "state", "PROCESSING").gauge().value())
                .isEqualTo(240d);
        assertThat(registry.getMeters()).allSatisfy(meter ->
                assertThat(meter.getId().getTags()).allSatisfy(tag ->
                        assertThat(tag.getKey()).isIn("module", "state")));
        assertThat(registry.getMeters()).allSatisfy(meter ->
                assertThat(meter.getId().getTag("module")).isEqualTo("orders"));
    }

    @Test
    void healthReportsCountsAndFailsClosedWhenOutboxStorageIsUnavailable() {
        ObjectProvider<OutboxRelay> relay = new StaticListableBeanFactory().getBeanProvider(OutboxRelay.class);
        ObjectProvider<OutboxRelayWorker> worker =
                new StaticListableBeanFactory().getBeanProvider(OutboxRelayWorker.class);
        SnailEventHealthIndicator indicator = new SnailEventHealthIndicator(
                new EventBacklogMonitor(provider, clock), relay, worker);

        Health up = indicator.health();

        assertThat(up.getStatus().getCode()).isEqualTo("UP");
        assertThat(up.getDetails().get("modules").toString())
                .contains("orders", "pending=1", "retryWait=1", "processing=1", "dead=1", "skipped=1",
                        "oldestPendingAgeSeconds=300.0", "oldestProcessingAgeSeconds=240.0");
        assertThat(up.getDetails().get("relay").toString())
                .contains("schedulerRegistered=false", "running=false", "poisoned=false",
                        "lastSuccessAt=never", "lastClaimError=none");

        jdbc.execute("DROP TABLE outbox_delivery");
        Health down = new SnailEventHealthIndicator(
                new EventBacklogMonitor(provider, clock), relay, worker).health();

        assertThat(down.getStatus().getCode()).isEqualTo("DOWN");
        assertThat(down.getDetails().get("error")).isEqualTo("BadSqlGrammarException");
        assertThat(down.getDetails()).doesNotContainKeys("exception");

        EventBacklogMonitor unavailable = new EventBacklogMonitor(provider, clock);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        new SnailEventMetricsBinder(unavailable).bindTo(registry);
        assertThat(unavailable.backlog("orders").isAvailable()).isFalse();
        assertThat(registry.get("snail.event.deliveries")
                .tags("module", "orders", "state", "PENDING").gauge().value()).isNaN();
        assertThat(registry.get("snail.event.deliveries.oldest.age")
                .tags("module", "orders", "state", "PROCESSING").gauge().value()).isNaN();
    }

    @Test
    void observabilityAutoConfigurationRegistersBeansOnlyWithProvider() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SnailEventObservabilityAutoConfiguration.class));

        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(EventBacklogMonitor.class);
            assertThat(context).doesNotHaveBean(SnailEventHealthIndicator.class);
            assertThat(context).doesNotHaveBean(SnailEventMetricsBinder.class);
        });
        runner.withBean(EventModuleResourcesProvider.class, () -> provider)
                .withBean(Clock.class, () -> clock)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(EventBacklogMonitor.class);
                    assertThat(context).hasSingleBean(SnailEventHealthIndicator.class);
        assertThat(context).hasSingleBean(SnailEventMetricsBinder.class);
        });
    }

    @Test
    void healthReportsRelaySuccessAndClaimErrorState() throws Exception {
        try (OutboxRelay relay = new OutboxRelay(
                List.of(new EventModuleResources(
                        "orders", dataSource, jdbc, new DataSourceTransactionManager(dataSource))),
                new EventSubscriptionRegistry(List.of()), new EventJsonCodec(),
                new SnailEventProperties(), null, null, clock)) {
            StaticListableBeanFactory beans = new StaticListableBeanFactory();
            beans.addBean("relay", relay);
            ObjectProvider<OutboxRelay> relayProvider = beans.getBeanProvider(OutboxRelay.class);
            ObjectProvider<OutboxRelayWorker> worker =
                    new StaticListableBeanFactory().getBeanProvider(OutboxRelayWorker.class);
            SnailEventHealthIndicator indicator = new SnailEventHealthIndicator(
                    new EventBacklogMonitor(provider, clock), relayProvider, worker);

            assertThat(indicator.health().getDetails().get("relay").toString())
                    .contains("lastSuccessAt=never", "lastClaimError=none");

            assertThat(relay.relayOnce()).isPositive();
            assertThat(indicator.health().getDetails().get("relay").toString())
                    .contains("lastSuccessAt=" + START, "lastClaimError=none");

            jdbc.execute("DROP TABLE outbox_delivery");
            org.assertj.core.api.Assertions.assertThatThrownBy(relay::relayOnce)
                    .isInstanceOf(RuntimeException.class);
            Health degraded = indicator.health();
            assertThat(degraded.getStatus().getCode()).isEqualTo("DOWN");
            assertThat(degraded.getDetails().get("relay").toString())
                    .contains("lastSuccessAt=" + START, "lastClaimError=BadSqlGrammarException");
        }
    }

    private void insertDeliveries() {
        insertEvent();
        insertDelivery(EVENT_ID, "consumer-pending", "PENDING", START.minusSeconds(300));
        insertDelivery(EVENT_ID, "consumer-retry", "RETRY_WAIT", START.minusSeconds(150));
        insertDelivery(EVENT_ID, "consumer-processing", "PROCESSING", START.minusSeconds(240));
        insertDelivery(EVENT_ID, "consumer-dead", "DEAD", START.minusSeconds(100));
        insertDelivery(EVENT_ID, "consumer-skipped", "SKIPPED", START.minusSeconds(90));
    }

    private void insertEvent() {
        jdbc.update("""
                INSERT INTO outbox_event
                    (event_id, producer_module, event_type, event_version, aggregate_id, scope, occurred_at,
                     payload, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, EVENT_ID, "orders", "snail.orders.order.created.v1", 1,
                "order-1", "GLOBAL", utc(START), "{}", utc(START));
    }

    private void insertDelivery(String eventId, String consumer, String status, Instant createdAt) {
        jdbc.update("""
                INSERT INTO outbox_delivery
                    (event_id, consumer_name, aggregate_id, status, attempt_count, next_attempt_at,
                     created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, eventId, consumer, "order-1", status, 0, utc(createdAt), utc(createdAt), utc(createdAt));
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static final class FixedClock extends Clock {
        private final Instant instant;

        private FixedClock(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
