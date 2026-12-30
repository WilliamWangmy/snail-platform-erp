package com.snail.platform.framework.event.relay;

import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.event.EventContractException;
import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventPermanentException;
import com.snail.platform.framework.event.EventScope;
import com.snail.platform.framework.event.config.EventModuleResources;
import com.snail.platform.framework.event.config.SnailEventProperties;
import com.snail.platform.framework.event.context.EventLocaleContext;
import com.snail.platform.framework.event.context.EventTenantContext;
import com.snail.platform.framework.event.retry.RetryPolicy;
import com.snail.platform.framework.event.serial.EventJsonCodec;
import com.snail.platform.framework.event.store.ClaimedDelivery;
import com.snail.platform.framework.event.store.OutboxRepository;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import com.snail.platform.framework.event.subscribe.EventSubscriptionRegistry;
import com.snail.platform.framework.event.subscribe.InboxRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.random.RandomGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Outbox 中继：短事务领取、无事务分发、owner 栅栏回写与持久化失败退避。
 */
public final class OutboxRelay implements AutoCloseable {

    /** 中继安全日志，只记录受控标识与异常类别。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(OutboxRelay.class);

    /** 各业务模块事件数据资源。 */
    private final Map<String, EventModuleResources> modules;
    /** 冻结的本地订阅关系。 */
    private final EventSubscriptionRegistry subscriptions;
    /** JSON 编解码器。 */
    private final EventJsonCodec codec;
    /** 事件配置。 */
    private final SnailEventProperties properties;
    /** 可选租户适配。 */
    private final EventTenantContext tenantContext;
    /** 可选 Locale 适配。 */
    private final EventLocaleContext localeContext;
    /** 退避策略。 */
    private final RetryPolicy retryPolicy;
    /** 时钟。 */
    private final Clock clock;
    /** 有界分发线程池。 */
    private final ThreadPoolExecutor workers;
    /** 单线程后台续租调度器，为长任务周期性续期 PROCESSING 租约。 */
    private final ScheduledExecutorService leaseRenewer;
    /** 作用域恢复失败后停止继续复用的失败关闭标记。 */
    private volatile boolean poisoned;
    /** 最近一次完整成功中继的时刻；尚未成功时为空。 */
    private volatile Instant lastSuccessAt;
    /** 最近一次领取事务失败的异常简单类名；下一次成功领取或完整成功后清除。 */
    private volatile String lastClaimError;

    /**
     * 创建中继。
     *
     * @param resources 全部启用模块的数据资源
     * @param subscriptions 订阅注册表
     * @param codec 编解码器
     * @param properties 事件配置
     * @param tenantContext 可选租户适配
     * @param localeContext 可选 Locale 适配
     * @param clock 时钟
     */
    public OutboxRelay(
            Collection<EventModuleResources> resources,
            EventSubscriptionRegistry subscriptions,
            EventJsonCodec codec,
            SnailEventProperties properties,
            EventTenantContext tenantContext,
            EventLocaleContext localeContext,
            Clock clock) {
        Objects.requireNonNull(resources, "resources");
        Map<String, EventModuleResources> byModule = new LinkedHashMap<>();
        for (EventModuleResources resource : resources) {
            if (byModule.put(resource.moduleId(), resource) != null) {
                throw new IllegalArgumentException("duplicate event module resource: " + resource.moduleId());
            }
        }
        this.modules = Map.copyOf(byModule);
        this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
        this.codec = Objects.requireNonNull(codec, "codec");
        this.properties = Objects.requireNonNull(properties, "properties");
        this.tenantContext = tenantContext;
        this.localeContext = localeContext;
        this.clock = Objects.requireNonNull(clock, "clock");
        this.retryPolicy = new RetryPolicy(properties.getRetry());
        int workersCount = properties.getRelay().getWorkerCount();
        this.workers = new ThreadPoolExecutor(
                workersCount, workersCount, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(Math.max(1, properties.getRelay().getBatchSize())),
                daemonFactory(), new ThreadPoolExecutor.CallerRunsPolicy());
        this.leaseRenewer = Executors.newSingleThreadScheduledExecutor(
                daemonFactory("snail-event-relay-lease-"));
    }

    /**
     * 扫描全部模块并分发一轮到期任务。
     *
     * @return 本轮成功领取的任务数量
     */
    public int relayOnce() {
        if (poisoned) {
            throw new IllegalStateException("outbox relay is poisoned after context restore failure");
        }
        int totalClaimed = 0;
        for (EventModuleResources resource : modules.values()) {
            // 领取时再取时钟，避免前一个模块的处理耗时消耗后一个模块的租约。
            Instant now = Instant.now(clock);
            // 只领取可直接交给空闲 worker 的数量，避免任务在本地队列中未开始执行就先耗尽租约。
            int limit = Math.min(properties.getRelay().getBatchSize(), properties.getRelay().getWorkerCount());
            OutboxRepository repository = new OutboxRepository(resource.jdbcTemplate());
            TransactionTemplate claimTx = requiresNew(resource.transactionManager());
            List<ClaimedDelivery> claimed;
            try {
                claimed = claimTx.execute(
                        status -> repository.claimBatch(
                                resource.moduleId(), now, properties.getRelay().getLeaseDuration(), limit));
                lastClaimError = null;
            } catch (RuntimeException | Error failure) {
                lastClaimError = safeError(failure);
                if (isOutboxTableMissing(failure)) {
                    // 模块 Flyway 迁移尚未建出 outbox 表（全新库启动窗口），跳过该模块等下一轮，
                    // 不抛错刷屏，也不中断其他模块的领取。
                    LOGGER.warn("event relay skipped, module outbox tables not ready yet, moduleId={}, cause={}",
                            resource.moduleId(), rootMessage(failure));
                    continue;
                }
                throw failure;
            }
            if (claimed == null) {
                continue;
            }
            totalClaimed += claimed.size();
            if (!claimed.isEmpty()) {
                LOGGER.debug("event delivery claimed, producerModule={}, count={}, workerCount={}",
                        resource.moduleId(), claimed.size(), properties.getRelay().getWorkerCount());
            }
            List<CompletableFuture<Void>> tasks = new ArrayList<>(claimed.size());
            for (ClaimedDelivery delivery : claimed) {
                tasks.add(CompletableFuture.runAsync(() -> process(resource, delivery), workers));
            }
            try {
                CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new)).join();
            } catch (RuntimeException e) {
                Error fatal = findCause(e, Error.class);
                if (fatal != null) {
                    throw fatal;
                }
                throw new IllegalStateException("outbox relay round failed", e);
            }
        }
        lastSuccessAt = Instant.now(clock);
        return totalClaimed;
    }

    private void process(EventModuleResources producer, ClaimedDelivery claimed) {
        LeaseRenewal renewal = startLeaseRenewal(producer, claimed);
        try {
            processClaimed(producer, claimed);
        } finally {
            // 状态回写或异常处理后立即停止该任务的续租，避免无意义的后台更新。
            renewal.stop();
        }
    }

    private void processClaimed(EventModuleResources producer, ClaimedDelivery claimed) {
        OutboxRepository producerRepo = new OutboxRepository(producer.jdbcTemplate());
        Instant now = Instant.now(clock);
        EventSubscription<?> subscription = subscriptions.find(claimed.consumerName()).orElse(null);
        if (subscription == null
                || !subscription.eventType().equals(claimed.eventType())
                || subscription.version() != claimed.eventVersion()) {
            markDead(producerRepo, claimed, now, "EventContractException:missing-or-mismatched-subscription");
            return;
        }
        if (claimed.scope() == EventScope.TENANT && tenantContext == null) {
            markDead(producerRepo, claimed, now, "EventContractException:missing-tenant-context");
            return;
        }
        EventEnvelope<Object> event;
        try {
            Object decoded = codec.decode(claimed.payloadJson(), subscription.payloadType());
            event = new EventEnvelope<>(
                    claimed.eventId(), claimed.eventType(), claimed.eventVersion(), claimed.occurredAt(),
                    claimed.scope(), claimed.tenantId(), claimed.traceId(), claimed.locale(),
                    claimed.aggregateId(), decoded);
        } catch (EventContractException e) {
            markDead(producerRepo, claimed, now, safeError(e));
            return;
        }
        EventModuleResources consumer = modules.get(subscription.moduleId());
        if (consumer == null) {
            markDead(producerRepo, claimed, now, "EventContractException:missing-consumer-module");
            return;
        }
        String previousTrace = TraceContext.capture();
        EventTenantContext.Scope tenantScope = null;
        EventLocaleContext.Scope localeScope = null;
        Throwable failure = null;
        RuntimeException restoreFailure;
        try {
            if (tenantContext != null) {
                tenantScope = tenantContext.openConsumerScope(event);
            }
            if (localeContext != null) {
                localeScope = localeContext.open(event.locale());
            }
            TraceContext.restore(event.traceId());
            consume(consumer, subscription, event);
        } catch (Throwable caught) {
            failure = caught;
        } finally {
            restoreFailure = restoreContext(localeScope, tenantScope, previousTrace);
        }
        if (restoreFailure != null) {
            // 线程可能残留旧身份或 Locale，不再复用该中继并保留可重试的任务状态。
            poisoned = true;
            workers.shutdownNow();
            LOGGER.error("event consumer context restore failed, type={}", safeError(restoreFailure));
            if (failure != null) {
                restoreFailure.addSuppressed(failure);
            }
            recordFailure(producerRepo, claimed, restoreFailure, false);
            throw new IllegalStateException("event consumer context restore failed", restoreFailure);
        }
        if (failure != null) {
            Error fatal = findCause(failure, Error.class);
            boolean interrupted = findCause(failure, InterruptedException.class) != null;
            if (fatal != null) {
                try {
                    recordFailure(producerRepo, claimed, fatal, true);
                } catch (Throwable stateFailure) {
                    fatal.addSuppressed(stateFailure);
                    LOGGER.error("event delivery fatal failure state update failed, type={}",
                            safeError(stateFailure));
                } finally {
                    if (interrupted) {
                        Thread.currentThread().interrupt();
                    }
                }
                throw fatal;
            }
            try {
                recordFailure(producerRepo, claimed, failure, false);
            } finally {
                if (interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
            return;
        }
        if (!producerRepo.complete(claimed, Instant.now(clock))) {
            LOGGER.warn("event delivery completion rejected by owner lease fence, eventId={}, consumer={}",
                    event.eventId(), subscription.consumerName());
        } else {
            LOGGER.debug("event delivery completed, eventId={}, eventType={}, version={}, consumer={}, attempt={}, traceId={}",
                    event.eventId(), event.eventType(), event.version(), subscription.consumerName(),
                    claimed.attemptCount(), event.traceId());
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void consume(EventModuleResources consumer, EventSubscription subscription, EventEnvelope<?> event) {
        TransactionTemplate tx = requiresNew(consumer.transactionManager());
        tx.executeWithoutResult(status -> {
            InboxRepository inbox = new InboxRepository(consumer.jdbcTemplate());
            if (!inbox.tryStart(subscription.consumerName(), event.eventId(), Instant.now(clock))) {
                return;
            }
            ((EventSubscription) subscription).onEvent(event);
        });
    }

    private void recordFailure(
            OutboxRepository repository, ClaimedDelivery claimed, Throwable failure, boolean fatal) {
        Instant now = Instant.now(clock);
        boolean permanent = fatal
                || failure instanceof EventPermanentException
                || failure instanceof EventContractException;
        String error = safeError(failure);
        if (permanent || claimed.attemptCount() >= properties.getRetry().getMaxAttempts()) {
            boolean recorded = repository.dead(claimed, now, error);
            LOGGER.warn("event delivery failed, eventId={}, eventType={}, version={}, consumer={}, attempt={}, result=DEAD, recorded={}, error={}, traceId={}",
                    claimed.eventId(), claimed.eventType(), claimed.eventVersion(), claimed.consumerName(),
                    claimed.attemptCount(), recorded, error, claimed.traceId());
            return;
        }
        Instant next = retryPolicy.nextAttempt(now, claimed.attemptCount(), RandomGenerator.getDefault());
        boolean recorded = repository.retry(claimed, now, next, error);
        LOGGER.warn("event delivery failed, eventId={}, eventType={}, version={}, consumer={}, attempt={}, result=RETRY_WAIT, recorded={}, error={}, traceId={}",
                claimed.eventId(), claimed.eventType(), claimed.eventVersion(), claimed.consumerName(),
                claimed.attemptCount(), recorded, error, claimed.traceId());
    }

    /** 契约或状态机直接判死时同样校验 owner/lease 栅栏，回写被拒绝只告警不覆盖新持有者。 */
    private void markDead(OutboxRepository repository, ClaimedDelivery claimed, Instant now, String error) {
        if (!repository.dead(claimed, now, error)) {
            LOGGER.warn("event delivery dead-letter rejected by owner lease fence, eventId={}, consumer={}, error={}",
                    claimed.eventId(), claimed.consumerName(), error);
        }
    }

    /** 启动长任务租约续期；间隔为租约时长的三分之一，保证在到期前至少完成两次续租尝试。 */
    private LeaseRenewal startLeaseRenewal(EventModuleResources producer, ClaimedDelivery claimed) {
        Duration leaseDuration = properties.getRelay().getLeaseDuration();
        long intervalMillis = Math.max(1L, leaseDuration.toMillis() / 3L);
        LeaseRenewal renewal = new LeaseRenewal(producer, claimed, leaseDuration);
        renewal.future = leaseRenewer.scheduleWithFixedDelay(
                renewal::renew, intervalMillis, intervalMillis, TimeUnit.MILLISECONDS);
        return renewal;
    }

    /** 单个投递任务的续租句柄；使用生产者模块自己的事务管理器在独立短事务中续期。 */
    private final class LeaseRenewal {

        /** 生产者模块资源。 */
        private final EventModuleResources producer;
        /** 当前持有的投递任务。 */
        private final ClaimedDelivery claimed;
        /** 每次续期使用的租约时长。 */
        private final Duration leaseDuration;
        /** 任务仍在处理中时为 true，停止后不再发起续租。 */
        private final AtomicBoolean active = new AtomicBoolean(true);
        /** 定时调度句柄，用于处理结束或关闭时取消。 */
        private volatile ScheduledFuture<?> future;

        private LeaseRenewal(EventModuleResources producer, ClaimedDelivery claimed, Duration leaseDuration) {
            this.producer = producer;
            this.claimed = claimed;
            this.leaseDuration = leaseDuration;
        }

        private void renew() {
            if (!active.get()) {
                return;
            }
            try {
                Instant now = Instant.now(clock);
                OutboxRepository repository = new OutboxRepository(producer.jdbcTemplate());
                Boolean renewed = requiresNew(producer.transactionManager()).execute(
                        status -> repository.renewLease(claimed, now, leaseDuration));
                if (!Boolean.TRUE.equals(renewed) && active.get()) {
                    // 任务仍在处理但续租被 owner/lease 栅栏拒绝，说明持有权已丢失，停止后续续期。
                    active.set(false);
                    LOGGER.warn("event delivery lease renewal rejected by owner lease fence, eventId={}, consumer={}",
                            claimed.eventId(), claimed.consumerName());
                }
            } catch (RuntimeException failure) {
                // 单次续租失败不打断业务处理，下一周期重试；租约过期后状态回写仍受 owner 栅栏保护。
                if (active.get()) {
                    LOGGER.warn("event delivery lease renewal failed, eventId={}, consumer={}, error={}",
                            claimed.eventId(), claimed.consumerName(), safeError(failure));
                }
            }
        }

        private void stop() {
            active.set(false);
            ScheduledFuture<?> scheduled = future;
            if (scheduled != null) {
                scheduled.cancel(false);
            }
        }
    }

    private static String safeError(Throwable failure) {
        String name = failure.getClass().getSimpleName();
        return name.length() <= 128 ? name : name.substring(0, 128);
    }

    /**
     * 判断领取失败是否因 outbox 表尚未创建。
     *
     * <p>全新数据库启动时，事件中继（SmartLifecycle）先于模块 Flyway 迁移开始轮询，
     * 此阶段查询会抛出「Table 'xxx' doesn't exist」；属预期窗口，等待下一轮即可。</p>
     *
     * @param failure 领取阶段抛出的异常
     * @return 沿 cause 链存在表不存在的报错时返回 true
     */
    private static boolean isOutboxTableMissing(Throwable failure) {
        Throwable current = failure;
        for (int depth = 0; current != null && depth < 64; depth++) {
            String message = current.getMessage();
            if (message != null && message.contains("doesn't exist")
                    && (message.contains("Table ") || message.contains("table "))) {
                return true;
            }
            current = current.getCause() == current ? null : current.getCause();
        }
        return false;
    }

    /** 取最深一层非空异常消息，用于 WARN 日志定位；超长截断。 */
    private static String rootMessage(Throwable failure) {
        Throwable current = failure;
        String message = failure.getMessage();
        for (int depth = 0; current != null && depth < 64; depth++) {
            if (current.getMessage() != null) {
                message = current.getMessage();
            }
            current = current.getCause() == current ? null : current.getCause();
        }
        if (message == null) {
            return "unknown";
        }
        return message.length() <= 200 ? message : message.substring(0, 200) + "...";
    }

    /** 沿 cause 链查找指定类型，避免 CompletableFuture/CompletionException 包装遗漏 Error 或中断。 */
    private static <T extends Throwable> T findCause(Throwable failure, Class<T> type) {
        Throwable current = failure;
        for (int depth = 0; current != null && depth < 64; depth++) {
            if (type.isInstance(current)) {
                return type.cast(current);
            }
            Throwable cause = current.getCause();
            if (cause == current) {
                return null;
            }
            current = cause;
        }
        return null;
    }

    private static TransactionTemplate requiresNew(PlatformTransactionManager manager) {
        TransactionTemplate template = new TransactionTemplate(manager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    private static RuntimeException restoreContext(
            EventLocaleContext.Scope localeScope,
            EventTenantContext.Scope tenantScope,
            String previousTrace) {
        RuntimeException failure = null;
        try {
            if (localeScope != null) {
                localeScope.close();
            }
        } catch (RuntimeException caught) {
            failure = caught;
        }
        try {
            if (tenantScope != null) {
                tenantScope.close();
            }
        } catch (RuntimeException caught) {
            if (failure == null) {
                failure = caught;
            } else {
                failure.addSuppressed(caught);
            }
        }
        try {
            TraceContext.restore(previousTrace);
        } catch (RuntimeException caught) {
            if (failure == null) {
                failure = caught;
            } else {
                failure.addSuppressed(caught);
            }
        }
        return failure;
    }

    private static java.util.concurrent.ThreadFactory daemonFactory() {
        return daemonFactory("snail-event-relay-");
    }

    private static java.util.concurrent.ThreadFactory daemonFactory(String prefix) {
        AtomicInteger sequence = new AtomicInteger();
        return runnable -> {
            Thread thread = new Thread(runnable, prefix + sequence.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }

    @Override
    public void close() {
        poisoned = true;
        workers.shutdown();
        try {
            if (!workers.awaitTermination(5, TimeUnit.SECONDS)) {
                workers.shutdownNow();
                if (!workers.awaitTermination(5, TimeUnit.SECONDS)) {
                    LOGGER.error("event relay worker threads did not terminate after shutdown");
                }
            }
        } catch (InterruptedException e) {
            workers.shutdownNow();
            Thread.currentThread().interrupt();
        } finally {
            // 处理线程全部退出后再停止续租调度，避免关闭排空期间活跃任务失去租约保护。
            leaseRenewer.shutdownNow();
        }
    }

    /**
     * 是否已因作用域恢复失败或关闭而拒绝继续领取任务。
     *
     * @return 已失败关闭时为 true
     */
    public boolean isPoisoned() {
        return poisoned;
    }

    /**
     * 最近一次完整成功中继的时刻。
     *
     * @return 成功时刻；尚未成功时为 {@code null}
     */
    public Instant lastSuccessAt() {
        return lastSuccessAt;
    }

    /**
     * 最近一次领取事务失败的安全异常摘要。
     *
     * @return 异常简单类名；当前没有领取失败时为空
     */
    public String lastClaimError() {
        return lastClaimError;
    }
}
