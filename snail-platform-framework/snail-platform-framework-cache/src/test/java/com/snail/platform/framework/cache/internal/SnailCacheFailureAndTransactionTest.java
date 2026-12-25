package com.snail.platform.framework.cache.internal;

import com.snail.platform.framework.cache.CacheCodecException;
import com.snail.platform.framework.cache.CacheFailurePolicy;
import com.snail.platform.framework.cache.CacheKey;
import com.snail.platform.framework.cache.CacheLookup;
import com.snail.platform.framework.cache.CacheScope;
import com.snail.platform.framework.cache.CacheSpec;
import com.snail.platform.framework.cache.CacheUnavailableException;
import com.snail.platform.framework.cache.CacheValueCodec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 后端故障策略与 Spring 事务同步行为测试，使用可控失败后端而不依赖真实 Redis。
 */
class SnailCacheFailureAndTransactionTest {

    /** 每次测试后清理事务线程上下文，防止串扰其他用例。 */
    @AfterEach
    void clearTransactionContext() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    /** 普通缓存读故障降级为未命中，写和失效故障被消费但必须留失败信号。 */
    @Test
    void bestEffortDegradesProviderFailuresAndRecordsThem() {
        FlakyBackend backend = new FlakyBackend();
        RecordingMetrics metrics = new RecordingMetrics();
        DefaultSnailCache cache = cache(CacheSpec.builder("best").ttl(Duration.ofMinutes(1))
                .failurePolicy(CacheFailurePolicy.BEST_EFFORT).build(), backend, metrics);

        backend.failGet = true;
        assertThat(cache.get(CacheKey.of("k"), String.class).isMiss()).isTrue();
        assertThat(metrics.failures).contains("get");

        backend.failGet = false;
        backend.failPut = true;
        cache.put(CacheKey.of("k"), "value");
        assertThat(backend.values).isEmpty();
        assertThat(metrics.failures).contains("put");
        assertThat(metrics.writes).contains("failure");

        backend.failPut = false;
        backend.failEvict = true;
        assertThat(cache.evict(CacheKey.of("k"))).isFalse();
        assertThat(metrics.failures).contains("evict");
        assertThat(metrics.evictions).contains("failure");
    }

    /** 严格策略不得把提供者故障伪装为 miss 或成功返回值。 */
    @Test
    void strictPropagatesProviderFailures() {
        FlakyBackend backend = new FlakyBackend();
        DefaultSnailCache cache = cache(CacheSpec.builder("strict").ttl(Duration.ofMinutes(1))
                .failurePolicy(CacheFailurePolicy.STRICT).build(), backend, new RecordingMetrics());

        backend.failGet = true;
        assertThatThrownBy(() -> cache.get(CacheKey.of("k"), String.class))
                .isInstanceOf(CacheUnavailableException.class).hasRootCauseInstanceOf(IllegalStateException.class);
        backend.failGet = false;

        backend.failPut = true;
        assertThatThrownBy(() -> cache.put(CacheKey.of("k"), "value"))
                .isInstanceOf(CacheUnavailableException.class).hasRootCauseInstanceOf(IllegalStateException.class);
        backend.failPut = false;

        backend.failEvict = true;
        assertThatThrownBy(() -> cache.evict(CacheKey.of("k")))
                .isInstanceOf(CacheUnavailableException.class).hasRootCauseInstanceOf(IllegalStateException.class);
    }

    /** 坏缓存载荷在普通缓存中降级回源；严格缓存必须抛编解码异常，不能继续伪造命中。 */
    @Test
    void corruptPayloadFollowsFailurePolicy() {
        CacheValueCodec codec = new CacheValueCodec() {
            /** 简单可控编码，仅用于注入解码失败。 */
            @Override
            public byte[] encode(Object value) {
                return value.toString().getBytes(StandardCharsets.UTF_8);
            }

            /** 标记坏载荷触发解码异常。 */
            @Override
            public Object decode(byte[] payload) {
                if ("corrupt".equals(new String(payload, StandardCharsets.UTF_8))) {
                    throw new CacheCodecException(null);
                }
                return new String(payload, StandardCharsets.UTF_8);
            }
        };

        FlakyBackend bestBackend = new FlakyBackend();
        bestBackend.values.put("snail:test/erp/orders/best/c/best/t/t1/k", CacheEntry.value("corrupt".getBytes(StandardCharsets.UTF_8)));
        RecordingMetrics bestMetrics = new RecordingMetrics();
        DefaultSnailCache best = cache(CacheSpec.builder("best").ttl(Duration.ofMinutes(1)).valueCodec(codec)
                .failurePolicy(CacheFailurePolicy.BEST_EFFORT).build(), bestBackend, bestMetrics);
        assertThat(best.get(CacheKey.of("k"), String.class).isMiss()).isTrue();
        assertThat(bestMetrics.failures).contains("get");
        assertThat(best.getOrLoad(CacheKey.of("k"), String.class, () -> "fresh")).isEqualTo("fresh");

        FlakyBackend strictBackend = new FlakyBackend();
        strictBackend.values.put("snail:test/erp/orders/strict/c/strict/t/t1/k", CacheEntry.value("corrupt".getBytes(StandardCharsets.UTF_8)));
        DefaultSnailCache strict = cache(CacheSpec.builder("strict").ttl(Duration.ofMinutes(1)).valueCodec(codec)
                .failurePolicy(CacheFailurePolicy.STRICT).build(), strictBackend, new RecordingMetrics());
        assertThatThrownBy(() -> strict.get(CacheKey.of("k"), String.class)).isInstanceOf(CacheCodecException.class);
    }

    /** 不可编码的值在 BEST_EFFORT 不破坏业务也不写缓存；STRICT 显式失败。 */
    @Test
    void encodingFailureFollowsPolicyAndNeverWrites() {
        CacheValueCodec rejecting = new CacheValueCodec() {
            /** 模拟只接受白名单类型的编码器。 */
            @Override
            public byte[] encode(Object value) {
                throw new IllegalArgumentException("unsupported type");
            }

            /** 本用例不读取。 */
            @Override
            public Object decode(byte[] payload) {
                return null;
            }
        };
        FlakyBackend bestBackend = new FlakyBackend();
        RecordingMetrics bestMetrics = new RecordingMetrics();
        DefaultSnailCache best = cache(CacheSpec.builder("best-encode").ttl(Duration.ofMinutes(1)).valueCodec(rejecting)
                .failurePolicy(CacheFailurePolicy.BEST_EFFORT).build(), bestBackend, bestMetrics);
        best.put(CacheKey.of("k"), new Object());
        assertThat(bestBackend.values).isEmpty();
        assertThat(bestMetrics.writes).contains("failure");
        assertThat(bestMetrics.failures).contains("put");

        DefaultSnailCache strict = cache(CacheSpec.builder("strict-encode").ttl(Duration.ofMinutes(1)).valueCodec(rejecting)
                .failurePolicy(CacheFailurePolicy.STRICT).build(), new FlakyBackend(), new RecordingMetrics());
        assertThatThrownBy(() -> strict.put(CacheKey.of("k"), new Object())).isInstanceOf(CacheCodecException.class);
    }

    /** 回源业务异常必须原样抛出且不能写空哨兵或失败缓存，下一次仍会回源。 */
    @Test
    void loaderFailureIsNeverConvertedOrCached() {
        FlakyBackend backend = new FlakyBackend();
        AtomicInteger loads = new AtomicInteger();
        DefaultSnailCache cache = cache(CacheSpec.builder("loader").ttl(Duration.ofMinutes(1))
                .allowNullValues(true).failurePolicy(CacheFailurePolicy.BEST_EFFORT).build(), backend, new RecordingMetrics());

        assertThatThrownBy(() -> cache.getOrLoad(CacheKey.of("k"), String.class, () -> {
            loads.incrementAndGet();
            throw new IllegalArgumentException("source failure");
        })).isInstanceOf(IllegalArgumentException.class).hasMessage("source failure");
        assertThat(backend.values).isEmpty();
        assertThat(cache.getOrLoad(CacheKey.of("k"), String.class, () -> {
            loads.incrementAndGet();
            return "recovered";
        })).isEqualTo("recovered");
        assertThat(loads).hasValue(2);
    }

    /** 无活动事务时立即按 scoped key 失效，且不得创建事务资源或同步器。 */
    @Test
    void noTransactionEvictsImmediatelyWithoutStartingOne() {
        FlakyBackend backend = new FlakyBackend();
        DefaultSnailCache cache = cache(CacheSpec.builder("no-tx").ttl(Duration.ofMinutes(1)).build(), backend, new RecordingMetrics());
        cache.put(CacheKey.of("k"), "value");

        cache.evictAfterCommit(CacheKey.of("k"));

        assertThat(cache.get(CacheKey.of("k"), String.class).isMiss()).isTrue();
        assertThat(TransactionSynchronizationManager.isSynchronizationActive()).isFalse();
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
    }

    /** 有同步但无真实事务时不按 afterCommit 延后，避免把非事务资源误当活动事务。 */
    @Test
    void synchronizationWithoutActualTransactionDoesNotDefer() {
        FlakyBackend backend = new FlakyBackend();
        DefaultSnailCache cache = cache(CacheSpec.builder("fake-tx").ttl(Duration.ofMinutes(1)).build(), backend, new RecordingMetrics());
        cache.put(CacheKey.of("k"), "value");
        TransactionSynchronizationManager.initSynchronization();
        try {
            cache.evictAfterCommit(CacheKey.of("k"));
            assertThat(cache.get(CacheKey.of("k"), String.class).isMiss()).isTrue();
            assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    /** 活动事务内不在调用点失效；提交回调执行后精确删除该 key。 */
    @Test
    void activeTransactionDefersEvictionUntilAfterCommit() {
        FlakyBackend backend = new FlakyBackend();
        DefaultSnailCache cache = cache(CacheSpec.builder("commit").ttl(Duration.ofMinutes(1)).build(), backend, new RecordingMetrics());
        CacheKey key = CacheKey.of("order", "42");
        cache.put(key, "committed");
        beginTransaction();

        cache.evictAfterCommit(key);

        assertThat(cache.get(key, String.class).value()).contains("committed");
        List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
        assertThat(synchronizations).hasSize(1);
        TransactionSynchronization synchronization = synchronizations.get(0);
        synchronization.beforeCommit(false);
        synchronization.afterCommit();
        synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        assertThat(cache.get(key, String.class).isMiss()).isTrue();
        assertThat(backend.evictCalls).hasValue(1);
    }

    /** 回滚只通知 afterCompletion，缓存保留，证明未在注册时提前删除。 */
    @Test
    void rollbackDoesNotEvict() {
        FlakyBackend backend = new FlakyBackend();
        DefaultSnailCache cache = cache(CacheSpec.builder("rollback").ttl(Duration.ofMinutes(1)).build(), backend, new RecordingMetrics());
        CacheKey key = CacheKey.of("order", "43");
        cache.put(key, "keep");
        beginTransaction();

        cache.evictAfterCommit(key);
        TransactionSynchronization synchronization = TransactionSynchronizationManager.getSynchronizations().get(0);
        synchronization.beforeCompletion();
        synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

        assertThat(cache.get(key, String.class).value()).contains("keep");
        assertThat(backend.evictCalls).hasValue(0);
    }

    /** 提交回调在注册时冻结租户物理 key，不因提交前动态上下文切走而误删其他租户。 */
    @Test
    void afterCommitFreezesTenantAtRegistration() {
        AtomicReference<String> tenant = new AtomicReference<>("tenant-a");
        FlakyBackend backend = new FlakyBackend();
        DefaultSnailCache cache = new DefaultSnailCache(CacheScope.tenant("erp", "orders", tenant::get),
                CacheSpec.builder("tenant-commit").ttl(Duration.ofMinutes(1)).build(), Duration.ofMinutes(1),
                "snail:test/erp/orders/tenant-commit/c/tenant-commit", backend, new RecordingMetrics(), new Random(7L));
        CacheKey key = CacheKey.of("k");
        cache.put(key, "a-value");
        tenant.set("tenant-b");
        cache.put(key, "b-value");
        tenant.set("tenant-a");
        beginTransaction();

        cache.evictAfterCommit(key);
        tenant.set("tenant-b");
        TransactionSynchronizationManager.getSynchronizations().get(0).afterCommit();

        assertThat(cache.get(key, String.class).value()).contains("b-value");
        tenant.set("tenant-a");
        assertThat(cache.get(key, String.class).isMiss()).isTrue();
    }

    /** afterCommit 失效失败在两种策略下都不反抛给已提交业务，并留下失败指标供告警。 */
    @Test
    void afterCommitEvictionFailureIsConsumedAndObserved() {
        for (CacheFailurePolicy policy : CacheFailurePolicy.values()) {
            FlakyBackend backend = new FlakyBackend();
            RecordingMetrics metrics = new RecordingMetrics();
            DefaultSnailCache cache = cache(CacheSpec.builder("commit-failure").ttl(Duration.ofMinutes(1))
                    .failurePolicy(policy).build(), backend, metrics);
            CacheKey key = CacheKey.of("k");
            cache.put(key, "value");
            beginTransaction();
            try {
                cache.evictAfterCommit(key);
                backend.failEvict = true;
                TransactionSynchronization synchronization = TransactionSynchronizationManager.getSynchronizations().get(0);

                synchronization.afterCommit();
                synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);

                assertThat(cache.get(key, String.class).isHit()).as("policy=%s", policy).isTrue();
                assertThat(metrics.failures).as("policy=%s", policy).contains("after_commit");
                assertThat(metrics.evictions).as("policy=%s", policy).contains("failure");
            } finally {
                TransactionSynchronizationManager.clearSynchronization();
                TransactionSynchronizationManager.setActualTransactionActive(false);
            }
        }
    }

    /** 开启真实事务同步上下文，只用于模拟 Spring 已激活事务的回调时序。 */
    private static void beginTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
    }

    /** 使用生产默认缓存实现和给定替身后端创建被测对象。 */
    private static DefaultSnailCache cache(CacheSpec spec, FlakyBackend backend, RecordingMetrics metrics) {
        return new DefaultSnailCache(CacheScope.tenant("erp", "orders", () -> "t1"), spec,
                spec.ttl().orElse(Duration.ofMinutes(1)), "snail:test/erp/orders/" + spec.name() + "/c/" + spec.name(),
                backend, metrics, new Random(7L));
    }

    /** 可控失败、内存保存的窄后端替身，不模拟扫描或 Redis 协议。 */
    static final class FlakyBackend implements CacheBackend {
        /** 已写入条目，测试可直接检查不缓存失败值。 */
        private final Map<String, CacheEntry> values = new HashMap<>();
        /** 是否让读失败。 */
        private boolean failGet;
        /** 是否让写失败。 */
        private boolean failPut;
        /** 是否让精确失效失败。 */
        private boolean failEvict;
        /** 精确失效调用次数。 */
        private final AtomicInteger evictCalls = new AtomicInteger();

        /** {@inheritDoc} */
        @Override
        public CacheEntry get(String physicalKey) {
            if (failGet) {
                throw new IllegalStateException("backend get down");
            }
            return values.get(physicalKey);
        }

        /** {@inheritDoc} */
        @Override
        public void put(String physicalKey, CacheEntry entry, Duration ttl) {
            if (failPut) {
                throw new IllegalStateException("backend put down");
            }
            values.put(physicalKey, entry);
        }

        /** {@inheritDoc} */
        @Override
        public boolean evict(String physicalKey) {
            evictCalls.incrementAndGet();
            if (failEvict) {
                throw new IllegalStateException("backend evict down");
            }
            return values.remove(physicalKey) != null;
        }

        /** {@inheritDoc} */
        @Override
        public CacheHealth health() {
            return new CacheHealth(!failGet && !failPut && !failEvict, "fake");
        }
    }

    /** 记录固定结果桶的观测探针，用于验证故障不会静默丢失。 */
    static final class RecordingMetrics implements CacheMetrics {
        /** 所有 failure 的操作名。 */
        private final List<String> failures = new ArrayList<>();
        /** 所有写结果。 */
        private final List<String> writes = new ArrayList<>();
        /** 所有失效结果。 */
        private final List<String> evictions = new ArrayList<>();

        /** {@inheritDoc} */
        @Override
        public void failure(CacheGaugeSource source, String operation) {
            failures.add(operation);
        }

        /** {@inheritDoc} */
        @Override
        public void write(CacheGaugeSource source, String result) {
            writes.add(result);
        }

        /** {@inheritDoc} */
        @Override
        public void eviction(CacheGaugeSource source, String result) {
            evictions.add(result);
        }
    }
}
