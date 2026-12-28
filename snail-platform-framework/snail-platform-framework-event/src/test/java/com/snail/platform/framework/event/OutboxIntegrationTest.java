package com.snail.platform.framework.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.event.config.EventModuleResourcesProvider;
import com.snail.platform.framework.event.config.EventModuleResources;
import com.snail.platform.framework.event.config.SnailEventProperties;
import com.snail.platform.framework.event.context.EventLocaleContext;
import com.snail.platform.framework.event.context.EventTenantContext;
import com.snail.platform.framework.event.publish.ModuleEventPublisher;
import com.snail.platform.framework.event.relay.EventCleanup;
import com.snail.platform.framework.event.relay.OutboxRelay;
import com.snail.platform.framework.event.retry.EventRecoveryActor;
import com.snail.platform.framework.event.retry.EventRecoveryAction;
import com.snail.platform.framework.event.retry.EventRecoveryAuditEvent;
import com.snail.platform.framework.event.retry.EventRecoveryService;
import com.snail.platform.framework.event.retry.JdbcEventRecoveryAuditSink;
import com.snail.platform.framework.event.serial.EventJsonCodec;
import com.snail.platform.framework.event.store.ClaimedDelivery;
import com.snail.platform.framework.event.store.OutboxRepository;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import com.snail.platform.framework.event.subscribe.EventSubscriptionRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.support.TransactionTemplate;

class OutboxIntegrationTest {

    private static final String ORDER_CREATED = "snail.orders.order.created.v1";
    private static final Instant START = Instant.parse("2026-12-24T00:00:00Z");

    private DataSource dataSource;
    private JdbcTemplate producerJdbc;
    private DataSourceTransactionManager producerTx;
    private MutableClock clock;
    private SnailEventProperties properties;
    private EventModuleResources producer;
    private EventModuleResources consumer;
    private EventJsonCodec codec;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:event_" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        producerJdbc = new JdbcTemplate(dataSource);
        producerTx = new DataSourceTransactionManager(dataSource);
        try (var connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("event-test-schema.sql"));
        }
        clock = new MutableClock(START);
        properties = new SnailEventProperties();
        codec = new EventJsonCodec();
        producer = new EventModuleResources("orders", dataSource, producerJdbc, producerTx);
        consumer = new EventModuleResources("billing", dataSource, new JdbcTemplate(dataSource),
                new DataSourceTransactionManager(dataSource));
    }

    @AfterEach
    void clearTrace() {
        TraceContext.clear();
    }

    @Test
    void publishParticipatesInBusinessTransactionAndRequiresTrustedTenant() {
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> { });
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), locale("en-US"));
        EventEnvelope<TestPayload> event = event(EventScope.TENANT, 7L, "order-1");

        assertThatThrownBy(() -> publisher.publish(event))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("requires an active transaction");

        inTx(() -> publisher.publish(event));
        assertThat(count("SELECT COUNT(*) FROM outbox_event")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM outbox_delivery")).isEqualTo(1);
        assertThat(producerJdbc.queryForObject("SELECT locale FROM outbox_event", String.class)).isEqualTo("en-US");
        assertThat(producerJdbc.queryForObject("SELECT scope FROM outbox_event", String.class)).isEqualTo("TENANT");

        new TransactionTemplate(producerTx).executeWithoutResult(status -> {
                    publisher.publish(event(EventScope.TENANT, 7L, "order-2"));
                    status.setRollbackOnly();
                });
        assertThat(count("SELECT COUNT(*) FROM outbox_event")).isEqualTo(1);

        EventEnvelope<TestPayload> wrongTenant = event(EventScope.TENANT, 8L, "order-3");
        assertThatThrownBy(() -> inTx(() -> publisher.publish(wrongTenant)))
                .isInstanceOf(EventContractException.class)
                .hasMessageContaining("trusted tenant");
    }

    @Test
    void relayConsumesOnceRestoresContextAndIsIdempotentOnRedelivery() {
        AtomicInteger calls = new AtomicInteger();
        AtomicBoolean tenantOpened = new AtomicBoolean();
        AtomicBoolean tenantClosed = new AtomicBoolean();
        EventTenantContext tenant = new EventTenantContext() {
            @Override
            public Optional<Long> currentTenantId() {
                return Optional.of(7L);
            }

            @Override
            public Scope openConsumerScope(EventEnvelope<?> event) {
                assertThat(event.scope()).isEqualTo(EventScope.TENANT);
                assertThat(event.tenantId()).isEqualTo(7L);
                tenantOpened.set(true);
                return () -> tenantClosed.set(true);
            }
        };
        EventLocaleContext locale = locale("en-US");
        AtomicReference<String> seenTrace = new AtomicReference<>();
        AtomicReference<String> seenLocale = new AtomicReference<>();
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> {
            calls.incrementAndGet();
            seenTrace.set(TraceContext.get());
            seenLocale.set("bound");
        });
        ModuleEventPublisher publisher = publisher(subscription, tenant, locale);
        TraceContext.set("trace-12345678");
        inTx(() -> publisher.publish(event(EventScope.TENANT, 7L, "order-1")));
        TraceContext.clear();

        try (OutboxRelay relay = relay(subscription, tenant, locale)) {
            assertThat(relay.lastSuccessAt()).isNull();
            assertThat(relay.lastClaimError()).isNull();
            assertThat(relay.relayOnce()).isEqualTo(1);
            assertThat(relay.lastSuccessAt()).isEqualTo(START);
            assertThat(relay.lastClaimError()).isNull();
            assertThat(calls).hasValue(1);
            assertThat(seenTrace.get()).isEqualTo("trace-12345678");
            assertThat(TraceContext.get()).isNull();
            assertThat(tenantOpened).isTrue();
            assertThat(tenantClosed).isTrue();
            assertThat(status()).isEqualTo("COMPLETED");
            assertThat(count("SELECT COUNT(*) FROM event_inbox")).isEqualTo(1);

            producerJdbc.update("""
                    UPDATE outbox_delivery SET status = 'PENDING', attempt_count = 0,
                        next_attempt_at = ?, lease_owner = NULL, lease_until = NULL, completed_at = NULL
                    """, java.time.LocalDateTime.ofInstant(START, ZoneOffset.UTC));
            assertThat(relay.relayOnce()).isEqualTo(1);
            assertThat(calls).hasValue(1);
            assertThat(status()).isEqualTo("COMPLETED");
            assertThat(count("SELECT COUNT(*) FROM event_inbox")).isEqualTo(1);
        }
    }

    @Test
    void recordsLastSuccessAndClaimFailureWithoutReplacingSuccessfulTime() {
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> { });
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        inTx(() -> publisher.publish(event(EventScope.TENANT, 7L, "order-1")));
        try (OutboxRelay relay = relay(subscription, tenant(7L), null)) {
            assertThat(relay.relayOnce()).isEqualTo(1);
            assertThat(relay.lastSuccessAt()).isEqualTo(START);
            assertThat(relay.lastClaimError()).isNull();

            producerJdbc.execute("DROP TABLE outbox_delivery");
            assertThatThrownBy(relay::relayOnce).isInstanceOf(RuntimeException.class);
            assertThat(relay.lastClaimError()).isEqualTo("BadSqlGrammarException");
            assertThat(relay.lastSuccessAt()).isEqualTo(START);
        }
    }

    @Test
    void transientFailureRetriesWithBackoffThenDeadAndCanBeRequeued() {
        properties.getRetry().setMaxAttempts(2);
        AtomicInteger calls = new AtomicInteger();
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> {
            calls.incrementAndGet();
            throw new IllegalStateException("database temporary unavailable");
        });
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        inTx(() -> publisher.publish(event(EventScope.TENANT, 7L, "order-1")));
        try (OutboxRelay relay = relay(subscription, tenant(7L), null)) {
            relay.relayOnce();
            assertThat(status()).isEqualTo("RETRY_WAIT");
            assertThat(count("SELECT attempt_count FROM outbox_delivery")).isEqualTo(1);
            assertThat(count("SELECT COUNT(*) FROM event_inbox")).isZero();
            assertThat(producerJdbc.queryForObject("SELECT last_error FROM outbox_delivery", String.class))
                    .isEqualTo("IllegalStateException");
            clock.advance(Duration.ofSeconds(1));
            relay.relayOnce();
            assertThat(status()).isEqualTo("DEAD");
            assertThat(count("SELECT attempt_count FROM outbox_delivery")).isEqualTo(2);
            assertThat(count("SELECT COUNT(*) FROM event_inbox")).isZero();
        }
        OutboxRepository repository = new OutboxRepository(producerJdbc);
        String eventId = producerJdbc.queryForObject("SELECT event_id FROM outbox_event", String.class);
        assertThat(repository.requeue("billing-order", eventId, Instant.now(clock))).isTrue();
        assertThat(status()).isEqualTo("PENDING");
        assertThat(count("SELECT attempt_count FROM outbox_delivery")).isZero();
        producerJdbc.update("UPDATE outbox_delivery SET status = 'DEAD'");
        assertThat(repository.skip("billing-order", eventId, Instant.now(clock))).isTrue();
        assertThat(status()).isEqualTo("SKIPPED");
        assertThat(calls).hasValue(2);
    }

    @Test
    void errorFromConsumerMarksDeliveryDeadAndPropagatesFatalError() {
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> {
            throw new AssertionError("programming failure");
        });
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        EventEnvelope<TestPayload> event = event(EventScope.TENANT, 7L, "order-1");
        inTx(() -> publisher.publish(event));

        try (OutboxRelay relay = relay(subscription, tenant(7L), null)) {
            assertThatThrownBy(relay::relayOnce)
                    .isInstanceOf(AssertionError.class)
                    .hasMessage("programming failure");
            assertThat(statusOf(event.eventId())).isEqualTo("DEAD");
            assertThat(count("SELECT attempt_count FROM outbox_delivery")).isEqualTo(1);
            assertThat(producerJdbc.queryForObject("SELECT last_error FROM outbox_delivery", String.class))
                    .isEqualTo("AssertionError");
            assertThat(count("SELECT COUNT(*) FROM event_inbox")).isZero();
        }
    }

    @Test
    void envelopeRejectsNonCanonicalOrInvalidLocales() {
        for (String locale : new String[]{"en-us", "EN-us", "en_US", "en-a", "und", "root"}) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> new EventEnvelope<>(
                    UUID.randomUUID().toString(), ORDER_CREATED, 1, START, EventScope.GLOBAL,
                    null, null, locale, "order-1", new TestPayload("order-1")))
                    .isInstanceOf(EventContractException.class)
                    .hasMessageContaining("locale");
        }
        EventEnvelope<TestPayload> valid = new EventEnvelope<>(
                UUID.randomUUID().toString(), ORDER_CREATED, 1, START, EventScope.GLOBAL,
                null, null, "zh-CN", "order-1", new TestPayload("order-1"));
        assertThat(valid.locale()).isEqualTo("zh-CN");
    }

    @Test
    void errorWrappedByCompletionExceptionIsNotTreatedAsRetryable() {
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> {
            throw new CompletionException(new AssertionError("nested programming failure"));
        });
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        EventEnvelope<TestPayload> event = event(EventScope.TENANT, 7L, "order-1");
        inTx(() -> publisher.publish(event));

        try (OutboxRelay relay = relay(subscription, tenant(7L), null)) {
            assertThatThrownBy(relay::relayOnce)
                    .isInstanceOf(AssertionError.class)
                    .hasMessage("nested programming failure");
            assertThat(statusOf(event.eventId())).isEqualTo("DEAD");
            assertThat(count("SELECT attempt_count FROM outbox_delivery")).isEqualTo(1);
            assertThat(count("SELECT COUNT(*) FROM event_inbox")).isZero();
        }
    }

    @Test
    void sameConsumerAndAggregatePreservesOrderUntilEarlierEventCompletes() {
        List<String> handled = new ArrayList<>();
        AtomicInteger attempts = new AtomicInteger();
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> {
            handled.add(event.eventId());
            if (attempts.incrementAndGet() == 1) {
                throw new IllegalStateException("retry first event");
            }
        });
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        EventEnvelope<TestPayload> first = event(EventScope.TENANT, 7L, "order-1");
        EventEnvelope<TestPayload> second = event(EventScope.TENANT, 7L, "order-1");
        inTx(() -> {
            publisher.publish(first);
            publisher.publish(second);
        });
        try (OutboxRelay relay = relay(subscription, tenant(7L), null)) {
            relay.relayOnce();
            assertThat(handled).containsExactly(first.eventId());
            assertThat(statusOf(first.eventId())).isEqualTo("RETRY_WAIT");
            assertThat(statusOf(second.eventId())).isEqualTo("PENDING");

            clock.advance(Duration.ofSeconds(1));
            relay.relayOnce();
            assertThat(handled).containsExactly(first.eventId(), first.eventId());
            assertThat(statusOf(first.eventId())).isEqualTo("COMPLETED");
            assertThat(statusOf(second.eventId())).isEqualTo("PENDING");

            relay.relayOnce();
            assertThat(handled).containsExactly(first.eventId(), first.eventId(), second.eventId());
            assertThat(statusOf(second.eventId())).isEqualTo("COMPLETED");
        }
    }

    @Test
    void cleanupDeletesOnlyTerminalEventsAndExpiredInboxRows() {
        AtomicInteger calls = new AtomicInteger();
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> calls.incrementAndGet());
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        inTx(() -> publisher.publish(event(EventScope.TENANT, 7L, "order-1")));
        try (OutboxRelay relay = relay(subscription, tenant(7L), null)) {
            relay.relayOnce();
            assertThat(calls).hasValue(1);
        }
        properties.getCleanup().setTerminalRetention(Duration.ofSeconds(1));
        properties.getCleanup().setInboxRetention(Duration.ofSeconds(1));
        EventCleanup cleanup = new EventCleanup(List.of(producer, consumer),
                new EventSubscriptionRegistry(List.of(subscription)), properties, clock);
        assertThat(cleanup.cleanupOnce()).isZero();
        clock.advance(Duration.ofSeconds(2));
        assertThat(cleanup.cleanupOnce()).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM outbox_event")).isZero();
        assertThat(count("SELECT COUNT(*) FROM outbox_delivery")).isZero();
        assertThat(count("SELECT COUNT(*) FROM event_inbox")).isZero();
    }

    @Test
    void cleanupDeletesExpiredTerminalEventButKeepsUnfinishedEvent() {
        TestSubscription subscription = new TestSubscription(
                "billing-order", "billing", event -> { });
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        EventEnvelope<TestPayload> completed = event(EventScope.TENANT, 7L, "order-1");
        EventEnvelope<TestPayload> unfinished = event(EventScope.TENANT, 7L, "order-2");
        inTx(() -> publisher.publish(completed));
        try (OutboxRelay relay = relay(subscription, tenant(7L), null)) {
            assertThat(relay.relayOnce()).isEqualTo(1);
        }
        inTx(() -> publisher.publish(unfinished));
        producerJdbc.update("""
                UPDATE outbox_delivery SET status = 'RETRY_WAIT', completed_at = NULL
                 WHERE event_id = ?
                """, unfinished.eventId());
        properties.getCleanup().setTerminalRetention(Duration.ofSeconds(1));
        properties.getCleanup().setInboxRetention(Duration.ofSeconds(1));
        EventCleanup cleanup = new EventCleanup(List.of(producer, consumer),
                new EventSubscriptionRegistry(List.of(subscription)), properties, clock);

        clock.advance(Duration.ofSeconds(2));
        assertThat(cleanup.cleanupOnce()).isEqualTo(2);
        assertThat(producerJdbc.queryForList("SELECT event_id FROM outbox_event", String.class))
                .containsExactly(unfinished.eventId());
        assertThat(producerJdbc.queryForList("SELECT status FROM outbox_delivery", String.class))
                .containsExactly("RETRY_WAIT");
        assertThat(count("SELECT COUNT(*) FROM event_inbox")).isZero();
    }

    @Test
    void deleteEventRequiresEveryDeliveryToBeTerminalAndExpired() {
        TestSubscription subscription = new TestSubscription(
                "billing-order", "billing", event -> { });
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        EventEnvelope<TestPayload> event = event(EventScope.TENANT, 7L, "order-1");
        inTx(() -> publisher.publish(event));
        OutboxRepository repository = new OutboxRepository(producerJdbc);
        Instant cutoff = START.plusSeconds(1);
        for (String status : List.of("PENDING", "PROCESSING", "RETRY_WAIT", "DEAD")) {
            producerJdbc.update(
                    "UPDATE outbox_delivery SET status = ?, completed_at = NULL WHERE event_id = ?",
                    status, event.eventId());
            assertThat(repository.deleteEvent(event.eventId(), cutoff)).isZero();
            assertThat(count("SELECT COUNT(*) FROM outbox_event")).isEqualTo(1);
            assertThat(count("SELECT COUNT(*) FROM outbox_delivery")).isEqualTo(1);
        }

        producerJdbc.update("""
                UPDATE outbox_delivery SET status = 'COMPLETED', completed_at = ? WHERE event_id = ?
                """, java.time.LocalDateTime.ofInstant(cutoff, ZoneOffset.UTC), event.eventId());
        assertThat(repository.deleteEvent(event.eventId(), cutoff)).isZero();
        producerJdbc.update("""
                UPDATE outbox_delivery SET completed_at = ? WHERE event_id = ?
                """, java.time.LocalDateTime.ofInstant(START, ZoneOffset.UTC), event.eventId());

        new TransactionTemplate(producerTx).executeWithoutResult(status -> {
            assertThat(repository.deleteEvent(event.eventId(), cutoff)).isEqualTo(1);
            status.setRollbackOnly();
        });
        assertThat(count("SELECT COUNT(*) FROM outbox_event")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM outbox_delivery")).isEqualTo(1);

        producerJdbc.update("UPDATE outbox_delivery SET status = 'SKIPPED' WHERE event_id = ?", event.eventId());
        assertThat(repository.deleteEvent(event.eventId(), cutoff)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM outbox_event")).isZero();
        assertThat(count("SELECT COUNT(*) FROM outbox_delivery")).isZero();
    }

    @Test
    void readOnlyTransactionCannotPublishOutbox() {
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> { });
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        TransactionTemplate readOnly = new TransactionTemplate(producerTx);
        readOnly.setReadOnly(true);
        assertThatThrownBy(() -> readOnly.executeWithoutResult(
                        status -> publisher.publish(event(EventScope.TENANT, 7L, "order-1"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("read-write");
        assertThat(count("SELECT COUNT(*) FROM outbox_event")).isZero();
        assertThat(count("SELECT COUNT(*) FROM outbox_delivery")).isZero();
    }

    @Test
    void expiredLeaseCanBeReclaimedAndOldOwnerCannotComplete() {
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> { });
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        inTx(() -> publisher.publish(event(EventScope.TENANT, 7L, "order-1")));
        OutboxRepository repository = new OutboxRepository(producerJdbc);
        Instant now = Instant.now(clock);
        List<ClaimedDelivery> first = repository.claimBatch("orders", now, Duration.ofSeconds(30), 1);
        assertThat(first).hasSize(1);
        clock.advance(Duration.ofSeconds(30));
        List<ClaimedDelivery> second = repository.claimBatch(
                "orders", Instant.now(clock), Duration.ofSeconds(30), 1);
        assertThat(second).hasSize(1);
        assertThat(second.get(0).leaseOwner()).isNotEqualTo(first.get(0).leaseOwner());
        assertThat(repository.complete(first.get(0), Instant.now(clock))).isFalse();
        assertThat(repository.complete(second.get(0), Instant.now(clock))).isTrue();
        assertThat(status()).isEqualTo("COMPLETED");
    }

    @Test
    void recoveryRollsBackStateWhenAuditFails() {
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> { });
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        inTx(() -> publisher.publish(event(EventScope.TENANT, 7L, "order-1")));
        producerJdbc.update("UPDATE outbox_delivery SET status = 'DEAD', updated_at = ?",
                java.time.LocalDateTime.ofInstant(Instant.now(clock), ZoneOffset.UTC));
        EventModuleResourcesProvider provider = new EventModuleResourcesProvider(List.of(producer));
        EventRecoveryService failingAudit = new EventRecoveryService(
                provider,
                (producerModule, consumerName, eventId, action, reason) ->
                        new EventRecoveryActor(1L, "operator"),
                event -> {
                    throw new IllegalStateException("audit storage unavailable");
                },
                clock);
        String eventId = producerJdbc.queryForObject("SELECT event_id FROM outbox_event", String.class);

        assertThatThrownBy(() -> failingAudit.requeue("orders", "billing-order", eventId, "replay"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("audit storage unavailable");
        assertThat(status()).isEqualTo("DEAD");
    }

    @Test
    void contextRestoreFailurePoisonsRelayAndDoesNotCompleteDelivery() {
        AtomicBoolean handled = new AtomicBoolean();
        TestSubscription subscription = new TestSubscription(
                "billing-order", "billing", event -> handled.set(true));
        EventLocaleContext brokenLocale = new EventLocaleContext() {
            @Override
            public String currentLocale() {
                return "en-US";
            }

            @Override
            public String resolve(String value) {
                return "en-US";
            }

            @Override
            public Scope open(String value) {
                return () -> {
                    throw new IllegalStateException("locale restore failed");
                };
            }
        };
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), brokenLocale);
        inTx(() -> publisher.publish(event(EventScope.TENANT, 7L, "order-1")));
        OutboxRelay relay = relay(subscription, tenant(7L), brokenLocale);
        try {
            assertThatThrownBy(relay::relayOnce)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("outbox relay round failed");
            assertThat(handled).isTrue();
            assertThat(relay.isPoisoned()).isTrue();
            assertThat(status()).isEqualTo("RETRY_WAIT");
            assertThat(producerJdbc.queryForObject(
                    "SELECT last_error FROM outbox_delivery", String.class))
                    .isEqualTo("IllegalStateException");
            assertThatThrownBy(relay::relayOnce)
                    .hasMessageContaining("poisoned");
        } finally {
            relay.close();
        }
    }

    @Test
    void renewLeaseExtendsLeaseOnlyForCurrentOwner() {
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> { });
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        inTx(() -> publisher.publish(event(EventScope.TENANT, 7L, "order-1")));
        OutboxRepository repository = new OutboxRepository(producerJdbc);
        List<ClaimedDelivery> first = repository.claimBatch(
                "orders", Instant.now(clock), Duration.ofSeconds(30), 1);
        assertThat(first).hasSize(1);

        clock.advance(Duration.ofSeconds(20));
        // 续租把租约延长到当前时刻之后，原到期时刻不再允许其他 worker 重领。
        assertThat(repository.renewLease(first.get(0), Instant.now(clock), Duration.ofSeconds(30))).isTrue();
        clock.advance(Duration.ofSeconds(15));
        assertThat(repository.claimBatch("orders", Instant.now(clock), Duration.ofSeconds(30), 1)).isEmpty();
        assertThat(repository.complete(first.get(0), Instant.now(clock))).isTrue();
        assertThat(repository.renewLease(first.get(0), Instant.now(clock), Duration.ofSeconds(30))).isFalse();

        // 租约被回收后，旧 owner 既不能续租也不能回写终态。
        inTx(() -> publisher.publish(event(EventScope.TENANT, 7L, "order-2")));
        List<ClaimedDelivery> oldOwner = repository.claimBatch(
                "orders", Instant.now(clock), Duration.ofSeconds(30), 1);
        assertThat(oldOwner).hasSize(1);
        clock.advance(Duration.ofSeconds(30));
        List<ClaimedDelivery> newOwner = repository.claimBatch(
                "orders", Instant.now(clock), Duration.ofSeconds(30), 1);
        assertThat(newOwner).hasSize(1);
        assertThat(repository.renewLease(oldOwner.get(0), Instant.now(clock), Duration.ofSeconds(30))).isFalse();
        assertThat(repository.renewLease(newOwner.get(0), Instant.now(clock), Duration.ofSeconds(30))).isTrue();
    }

    @Test
    void longRunningDeliveryRenewsLeaseAndPreventsReclaim() throws Exception {
        properties.getRelay().setLeaseDuration(Duration.ofMillis(400));
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> {
            calls.incrementAndGet();
            entered.countDown();
            try {
                if (!release.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("handler timed out");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("handler interrupted", e);
            }
        });
        // 心跳依赖真实时间推进，因此发布与中继都使用系统 UTC 时钟。
        Clock realClock = Clock.systemUTC();
        EventSubscriptionRegistry registry = new EventSubscriptionRegistry(List.of(subscription));
        ModuleEventPublisher realPublisher = new ModuleEventPublisher(
                producer, registry, codec, properties, tenant(7L), null, realClock);
        inTx(() -> realPublisher.publish(event(EventScope.TENANT, 7L, "order-1")));
        OutboxRelay relay = new OutboxRelay(
                List.of(producer, consumer), registry, codec, properties, tenant(7L), null, realClock);
        ExecutorService round = Executors.newSingleThreadExecutor();
        try {
            Future<Integer> result = round.submit(relay::relayOnce);
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            // 阻塞超过两个完整租约周期，后台心跳应持续续期，其他 worker 不能重领。
            Thread.sleep(1200);
            OutboxRepository repository = new OutboxRepository(producerJdbc);
            assertThat(repository.claimBatch(
                    "orders", Instant.now(realClock), Duration.ofMillis(400), 1)).isEmpty();
            assertThat(status()).isEqualTo("PROCESSING");
            assertThat(calls).hasValue(1);

            release.countDown();
            assertThat(result.get(5, TimeUnit.SECONDS)).isEqualTo(1);
            assertThat(status()).isEqualTo("COMPLETED");
            assertThat(calls).hasValue(1);
            assertThat(count("SELECT COUNT(*) FROM event_inbox")).isEqualTo(1);
        } finally {
            release.countDown();
            relay.close();
            round.shutdownNow();
        }
    }

    @Test
    void inboxRetentionMustCoverOutboxTerminalRetentionAndRetryWindow() {
        SnailEventProperties valid = new SnailEventProperties();
        valid.getCleanup().setTerminalRetention(Duration.ofDays(7));
        valid.getCleanup().setInboxRetention(Duration.ofDays(7));
        assertThatThrownBy(valid::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("inbox-retention");

        // 默认 max-attempts=8、max-backoff=5m，重试窗口上界为 35 分钟。
        valid.getCleanup().setInboxRetention(Duration.ofDays(7).plusMinutes(35));
        valid.validate();
    }

    @Test
    void inboxDedupSurvivesOutboxCleanupAndOnlyExpiresWithRetention() {
        properties.getRetry().setMaxAttempts(1);
        AtomicInteger calls = new AtomicInteger();
        TestSubscription subscription = new TestSubscription(
                "billing-order", "billing", event -> calls.incrementAndGet());
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        EventEnvelope<TestPayload> envelope = event(EventScope.TENANT, 7L, "order-1");
        inTx(() -> publisher.publish(envelope));
        try (OutboxRelay relay = relay(subscription, tenant(7L), null)) {
            assertThat(relay.relayOnce()).isEqualTo(1);
        }
        assertThat(calls).hasValue(1);

        properties.getCleanup().setTerminalRetention(Duration.ofSeconds(1));
        properties.getCleanup().setInboxRetention(Duration.ofSeconds(10));
        EventCleanup cleanup = new EventCleanup(List.of(producer, consumer),
                new EventSubscriptionRegistry(List.of(subscription)), properties, clock);
        clock.advance(Duration.ofSeconds(2));
        // Outbox 终态记录先过期；Inbox 幂等记录仍在保留期，清理只能删除 Outbox 一侧。
        assertThat(cleanup.cleanupOnce()).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM outbox_event")).isZero();
        assertThat(count("SELECT COUNT(*) FROM outbox_delivery")).isZero();
        assertThat(count("SELECT COUNT(*) FROM event_inbox")).isEqualTo(1);

        // 同一事件 ID 在 Outbox 清理后重放：仍被 Inbox 去重，不重复执行副作用。
        inTx(() -> publisher.publish(envelope));
        try (OutboxRelay relay = relay(subscription, tenant(7L), null)) {
            assertThat(relay.relayOnce()).isEqualTo(1);
        }
        assertThat(calls).hasValue(1);
        assertThat(status()).isEqualTo("COMPLETED");
        assertThat(count("SELECT COUNT(*) FROM event_inbox")).isEqualTo(1);

        // 边界：Inbox 保留期也到期后，幂等记录随清理消失；此后再次投递同一事件 ID 会重新执行。
        clock.advance(Duration.ofSeconds(10));
        assertThat(cleanup.cleanupOnce()).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM outbox_event")).isZero();
        assertThat(count("SELECT COUNT(*) FROM event_inbox")).isZero();
        inTx(() -> publisher.publish(envelope));
        try (OutboxRelay relay = relay(subscription, tenant(7L), null)) {
            assertThat(relay.relayOnce()).isEqualTo(1);
        }
        assertThat(calls).hasValue(2);
    }

    @Test
    void defaultJdbcAuditSinkPersistsAuditWithinRecoveryTransactionAndFailsClosed() {
        TestSubscription subscription = new TestSubscription("billing-order", "billing", event -> { });
        ModuleEventPublisher publisher = publisher(subscription, tenant(7L), null);
        inTx(() -> publisher.publish(event(EventScope.TENANT, 7L, "order-1")));
        producerJdbc.update("UPDATE outbox_delivery SET status = 'DEAD', updated_at = ?",
                java.time.LocalDateTime.ofInstant(Instant.now(clock), ZoneOffset.UTC));
        EventModuleResourcesProvider provider = new EventModuleResourcesProvider(List.of(producer));
        JdbcEventRecoveryAuditSink sink = new JdbcEventRecoveryAuditSink(provider);
        EventRecoveryService recovery = new EventRecoveryService(
                provider,
                (producerModule, consumerName, eventId, action, reason) ->
                        new EventRecoveryActor(9L, "operator"),
                sink,
                clock);
        String eventId = producerJdbc.queryForObject("SELECT event_id FROM outbox_event", String.class);

        recovery.requeue("orders", "billing-order", eventId, "replay after fix");
        assertThat(status()).isEqualTo("PENDING");
        assertThat(producerJdbc.queryForObject(
                "SELECT actor_id FROM event_recovery_audit", Long.class)).isEqualTo(9L);
        assertThat(producerJdbc.queryForObject(
                "SELECT actor_display_name FROM event_recovery_audit", String.class)).isEqualTo("operator");
        assertThat(producerJdbc.queryForObject(
                "SELECT producer_module FROM event_recovery_audit", String.class)).isEqualTo("orders");
        assertThat(producerJdbc.queryForObject(
                "SELECT action FROM event_recovery_audit", String.class)).isEqualTo("REQUEUE");
        assertThat(producerJdbc.queryForObject(
                "SELECT reason FROM event_recovery_audit", String.class)).isEqualTo("replay after fix");
        assertThat(producerJdbc.queryForObject(
                "SELECT succeeded FROM event_recovery_audit", Boolean.class)).isTrue();
        // H2 的 TIMESTAMP 无时区，存储的是 UTC 墙上时间，直接用 LocalDateTime 读取避免时区换算。
        java.time.LocalDateTime occurredAt = producerJdbc.queryForObject(
                "SELECT occurred_at FROM event_recovery_audit",
                (rs, rowNum) -> rs.getObject(1, java.time.LocalDateTime.class));
        assertThat(occurredAt)
                .isEqualTo(java.time.LocalDateTime.ofInstant(START, java.time.ZoneOffset.UTC));

        // 无模块事务直接调用审计出口必须拒绝，避免审计脱离状态迁移单独提交。
        EventRecoveryAuditEvent auditEvent = new EventRecoveryAuditEvent(
                new EventRecoveryActor(9L, "operator"), "orders", "billing-order", eventId,
                EventRecoveryAction.REQUEUE, "replay", START, true);
        assertThatThrownBy(() -> sink.record(auditEvent))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("active read-write transaction bound to module orders");
        assertThat(count("SELECT COUNT(*) FROM event_recovery_audit")).isEqualTo(1);

        // 审计写入失败时整个恢复事务回滚，状态保持 DEAD。
        producerJdbc.update("UPDATE outbox_delivery SET status = 'DEAD' WHERE event_id = ?", eventId);
        producerJdbc.execute("DROP TABLE event_recovery_audit");
        assertThatThrownBy(() -> recovery.skip("orders", "billing-order", eventId, "drop bad message"))
                .isInstanceOf(DataAccessException.class);
        assertThat(status()).isEqualTo("DEAD");
    }

    private ModuleEventPublisher publisher(
            EventSubscription<?> subscription, EventTenantContext tenant, EventLocaleContext locale) {
        return new ModuleEventPublisher(producer, new EventSubscriptionRegistry(List.of(subscription)),
                codec, properties, tenant, locale, clock);
    }

    private OutboxRelay relay(
            EventSubscription<?> subscription, EventTenantContext tenant, EventLocaleContext locale) {
        return new OutboxRelay(List.of(producer, consumer),
                new EventSubscriptionRegistry(List.of(subscription)),
                codec, properties, tenant, locale, clock);
    }

    private static EventTenantContext tenant(long tenantId) {
        return new EventTenantContext() {
            @Override
            public Optional<Long> currentTenantId() {
                return Optional.of(tenantId);
            }

            @Override
            public Scope openConsumerScope(EventEnvelope<?> event) {
                return () -> { };
            }
        };
    }

    private static EventLocaleContext locale(String tag) {
        return new EventLocaleContext() {
            @Override
            public String currentLocale() {
                return tag;
            }

            @Override
            public String resolve(String value) {
                return tag;
            }

            @Override
            public Scope open(String value) {
                return () -> { };
            }
        };
    }

    private static EventEnvelope<TestPayload> event(EventScope scope, long tenantId, String aggregateId) {
        return new EventEnvelope<>(UUID.randomUUID().toString(), ORDER_CREATED, 1, START, scope,
                scope == EventScope.TENANT ? tenantId : null, null, null, aggregateId, new TestPayload(aggregateId));
    }

    private void inTx(Runnable action) {
        new TransactionTemplate(producerTx).executeWithoutResult(status -> action.run());
    }

    private int count(String sql) {
        Integer value = producerJdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private String status() {
        return producerJdbc.queryForObject("SELECT status FROM outbox_delivery", String.class);
    }

    private String statusOf(String eventId) {
        return producerJdbc.queryForObject(
                "SELECT status FROM outbox_delivery WHERE event_id = ?", String.class, eventId);
    }

    private record TestPayload(String orderId) { }

    private static final class TestSubscription implements EventSubscription<TestPayload> {
        private final String consumerName;
        private final String moduleId;
        private final java.util.function.Consumer<EventEnvelope<TestPayload>> handler;

        private TestSubscription(
                String consumerName,
                String moduleId,
                java.util.function.Consumer<EventEnvelope<TestPayload>> handler) {
            this.consumerName = consumerName;
            this.moduleId = moduleId;
            this.handler = handler;
        }

        @Override
        public String moduleId() {
            return moduleId;
        }

        @Override
        public String consumerName() {
            return consumerName;
        }

        @Override
        public String eventType() {
            return ORDER_CREATED;
        }

        @Override
        public int version() {
            return 1;
        }

        @Override
        public Class<TestPayload> payloadType() {
            return TestPayload.class;
        }

        @Override
        public void onEvent(EventEnvelope<TestPayload> event) {
            handler.accept(event);
        }
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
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
