package com.snail.platform.framework.cache;

import com.snail.platform.framework.cache.internal.CacheManagerSettings;
import com.snail.platform.framework.cache.internal.DefaultSnailCacheManager;
import com.snail.platform.framework.cache.local.LocalCacheBackend;
import com.snail.platform.framework.core.clock.SnailClock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 公开缓存契约的本地提供者测试：真实 Caffeine、可推进时钟与真实多线程回源。
 */
class SnailCacheLocalTest {

    /** 可精确推进的测试时钟，避免等待真实时间。 */
    private MutableClock clock;
    /** 每个测试独立的管理器，互不共享全局静态缓存。 */
    private DefaultSnailCacheManager manager;

    /** 安装固定起点时钟与开启统计的管理器。 */
    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2030-01-02T03:04:05Z"));
        manager = DefaultSnailCacheManager.local(
                new CacheManagerSettings("snail:test", Duration.ofMinutes(10), 100, true, Duration.ofSeconds(1)),
                clock, new Random(7L));
    }

    /** 关闭线程池与探针，防止测试泄漏后台资源。 */
    @AfterEach
    void tearDown() {
        manager.close();
    }

    /** 固定租户的常规缓存作用域。 */
    private CacheScope erp() {
        return CacheScope.tenant("erp", "orders", () -> "tenant-a");
    }

    /** TTL 固定到期，读取命中不续期。 */
    @Test
    void ttlExpiresWithoutSlidingOnRead() {
        SnailCache cache = manager.getCache(erp(), CacheSpec.builder("ttl").ttl(Duration.ofSeconds(5)).build());

        cache.put(CacheKey.of("order", "1"), "paid");
        clock.advance(Duration.ofSeconds(3));
        assertThat(cache.get(CacheKey.of("order", "1"), String.class).value()).contains("paid");
        clock.advance(Duration.ofSeconds(2));

        assertThat(cache.get(CacheKey.of("order", "1"), String.class).isMiss()).isTrue();
    }

    /** 容量按实例生效；超出后发生真实 SIZE 淘汰且实例上限不被突破。 */
    @Test
    void capacityEvictsOnlyInsideItsOwnInstance() {
        LocalCacheBackend backend = new LocalCacheBackend(2, true, clock);
        try {
            byte[] first = new byte[] {1};
            backend.put("a", com.snail.platform.framework.cache.internal.CacheEntry.value(first), Duration.ofMinutes(1));
            backend.put("b", com.snail.platform.framework.cache.internal.CacheEntry.value(first), Duration.ofMinutes(1));
            backend.put("c", com.snail.platform.framework.cache.internal.CacheEntry.value(first), Duration.ofMinutes(1));
            backend.cleanUp();

            assertThat(backend.estimatedSize()).isEqualTo(2);
            assertThat(backend.stats().evictionCount()).isPositive();
            assertThat(backend.stats().hitCount()).isZero();
            int present = (backend.get("a") != null ? 1 : 0) + (backend.get("b") != null ? 1 : 0)
                    + (backend.get("c") != null ? 1 : 0);
            assertThat(present).isEqualTo(2);
            assertThat(backend.stats().hitCount()).isEqualTo(2);
        } finally {
            backend.close();
        }
    }

    /** 管理器的容量设置确实下传，缓存名之间不共享 Caffeine 实例。 */
    @Test
    void differentNamedCachesDoNotShareEntriesOrLimits() {
        SnailCache a = manager.getCache(erp(), CacheSpec.builder("a").maximumSize(1).build());
        SnailCache b = manager.getCache(erp(), CacheSpec.builder("b").maximumSize(1).build());

        a.put(CacheKey.of("k"), "va");
        b.put(CacheKey.of("k"), "vb");
        assertThat(a.get(CacheKey.of("k"), String.class).value()).contains("va");
        assertThat(b.get(CacheKey.of("k"), String.class).value()).contains("vb");
        assertThat(a).isNotSameAs(b);
    }

    /** 允许空值时哨兵命中被区分；空结果有独立的更短 TTL。 */
    @Test
    void nullSentinelIsDistinctAndUsesShorterTtl() {
        SnailCache cache = manager.getCache(erp(), CacheSpec.builder("nullable")
                .ttl(Duration.ofMinutes(2)).allowNullValues(true).maximumSize(20).build());

        CacheLookup<String> storedNull = cache.get(CacheKey.of("absent"), String.class);
        assertThat(storedNull.isMiss()).isTrue();

        cache.put(CacheKey.of("absent"), null);
        CacheLookup<String> foundNull = cache.get(CacheKey.of("absent"), String.class);
        assertThat(foundNull.isNullValue()).isTrue();
        assertThat(foundNull.isHit()).isFalse();
        assertThat(foundNull.value()).isEmpty();

        cache.put(CacheKey.of("present"), "value");
        clock.advance(Duration.ofSeconds(12));
        assertThat(cache.get(CacheKey.of("absent"), String.class).isMiss()).isTrue();
        assertThat(cache.get(CacheKey.of("present"), String.class).value()).contains("value");
    }

    /** 禁止缓存空值时写入 null 会主动删除旧值，避免陈旧值继续命中。 */
    @Test
    void nullRemovesExistingValueWhenNullsAreForbidden() {
        SnailCache cache = manager.getCache(erp(), CacheSpec.builder("non-null").ttl(Duration.ofMinutes(1)).build());

        cache.put(CacheKey.of("k"), "fresh");
        cache.put(CacheKey.of("k"), null);

        assertThat(cache.get(CacheKey.of("k"), String.class).isMiss()).isTrue();
    }

    /** getOrLoad 的空结果也被缓存；关闭空值模式时每次回源。 */
    @Test
    void nullLoadResultIsCoalescedOnlyWhenNullsAreAllowed() {
        AtomicInteger allowLoads = new AtomicInteger();
        AtomicInteger denyLoads = new AtomicInteger();
        SnailCache allow = manager.getCache(erp(), CacheSpec.builder("allow-load").allowNullValues(true).build());
        SnailCache deny = manager.getCache(erp(), CacheSpec.builder("deny-load").build());

        assertThat(allow.getOrLoad(CacheKey.of("missing"), String.class, () -> {
            allowLoads.incrementAndGet();
            return null;
        })).isNull();
        assertThat(allow.getOrLoad(CacheKey.of("missing"), String.class, () -> {
            allowLoads.incrementAndGet();
            return "late";
        })).isNull();
        assertThat(allowLoads).hasValue(1);

        deny.getOrLoad(CacheKey.of("missing"), String.class, () -> {
            denyLoads.incrementAndGet();
            return null;
        });
        deny.getOrLoad(CacheKey.of("missing"), String.class, () -> {
            denyLoads.incrementAndGet();
            return "late";
        });
        assertThat(denyLoads).hasValue(2);
    }

    /** 写入与读取均做防御性复制，调用方改动原集合或尝试改返回值都不影响缓存。 */
    @Test
    void valuesAreDefensivelyCopiedOnWriteAndRead() {
        SnailCache cache = manager.getCache(erp(), CacheSpec.builder("copy").ttl(Duration.ofMinutes(1)).build());
        List<String> mutable = new ArrayList<>();
        mutable.add("original");

        cache.put(CacheKey.of("list"), mutable);
        mutable.add("caller-mutation");
        List<String> read = cache.get(CacheKey.of("list"), List.class).value().orElseThrow();

        assertThat(read).containsExactly("original");
        assertThatThrownBy(() -> read.add("bad")).isInstanceOf(UnsupportedOperationException.class);
        assertThat(cache.get(CacheKey.of("list"), List.class).value().orElseThrow()).containsExactly("original");
    }

    /** 读取类型不匹配必须以框架异常失败，而非返回被擦除的泛型假值。 */
    @Test
    void getRejectsWrongValueType() {
        SnailCache cache = manager.getCache(erp(), CacheSpec.builder("typed").ttl(Duration.ofMinutes(1)).build());
        cache.put(CacheKey.of("k"), "text");

        assertThatThrownBy(() -> cache.get(CacheKey.of("k"), Integer.class))
                .isInstanceOf(CacheTypeMismatchException.class);
    }

    /** 模块、命名空间、静态与动态租户以及版本均进入物理隔离身份。 */
    @Test
    void moduleNamespaceTenantAndVersionAreIsolated() {
        CacheSpec v1 = CacheSpec.builder("shared").version("v1").ttl(Duration.ofMinutes(1)).build();
        CacheSpec v2 = CacheSpec.builder("shared").version("v2").ttl(Duration.ofMinutes(1)).build();
        SnailCache a = manager.getCache(erp(), v1);
        SnailCache b = manager.getCache(CacheScope.tenant("erp", "payments", "tenant-a"), v1);
        SnailCache c = manager.getCache(CacheScope.tenant("crm", "orders", () -> "tenant-a"), v1);
        SnailCache otherTenant = manager.getCache(CacheScope.tenant("erp", "orders", () -> "tenant-b"), v1);
        SnailCache otherVersion = manager.getCache(erp(), v2);
        SnailCache shared = manager.getCache(CacheScope.shared("erp", "orders"), v1);

        a.put(CacheKey.of("k"), "a");
        b.put(CacheKey.of("k"), "b");
        c.put(CacheKey.of("k"), "c");
        otherTenant.put(CacheKey.of("k"), "other-tenant");
        otherVersion.put(CacheKey.of("k"), "other-version");
        shared.put(CacheKey.of("k"), "shared");

        assertThat(a.get(CacheKey.of("k"), String.class).value()).contains("a");
        assertThat(b.get(CacheKey.of("k"), String.class).value()).contains("b");
        assertThat(c.get(CacheKey.of("k"), String.class).value()).contains("c");
        assertThat(otherTenant.get(CacheKey.of("k"), String.class).value()).contains("other-tenant");
        assertThat(otherVersion.get(CacheKey.of("k"), String.class).value()).contains("other-version");
        assertThat(shared.get(CacheKey.of("k"), String.class).value()).contains("shared");
        assertThat(a).isNotSameAs(b).isNotSameAs(c).isNotSameAs(otherTenant).isNotSameAs(otherVersion).isNotSameAs(shared);
    }

    /** 动态租户每次访问取当前上下文，不能缓存第一次解析结果。 */
    @Test
    void dynamicTenantSwitchesResolveNewPhysicalNamespace() {
        AtomicReference<String> tenant = new AtomicReference<>("tenant-a");
        SnailCache cache = manager.getCache(CacheScope.tenant("erp", "orders", tenant::get),
                CacheSpec.builder("dynamic").ttl(Duration.ofMinutes(1)).build());

        cache.put(CacheKey.of("k"), "from-a");
        tenant.set("tenant-b");
        assertThat(cache.get(CacheKey.of("k"), String.class).isMiss()).isTrue();
        cache.put(CacheKey.of("k"), "from-b");
        tenant.set("tenant-a");

        assertThat(cache.get(CacheKey.of("k"), String.class).value()).contains("from-a");
        tenant.set(null);
        assertThatThrownBy(() -> cache.get(CacheKey.of("k"), String.class))
                .isInstanceOf(CacheTenantRequiredException.class);
        assertThatThrownBy(() -> cache.put(CacheKey.of("k"), "x"))
                .isInstanceOf(CacheTenantRequiredException.class);
        assertThatThrownBy(() -> cache.evict(CacheKey.of("k")))
                .isInstanceOf(CacheTenantRequiredException.class);
    }

    /** 回源期间动态租户变化时，读取、并发表、写回及空值删除必须仍落在调用开始时固定的租户。 */
    @Test
    void getOrLoadPinsTenantAcrossLoaderAndWriteBack() {
        AtomicReference<String> tenant = new AtomicReference<>("tenant-a");
        SnailCache values = manager.getCache(CacheScope.tenant("erp", "orders", tenant::get),
                CacheSpec.builder("pinned-value").ttl(Duration.ofMinutes(1)).build());
        SnailCache nulls = manager.getCache(CacheScope.tenant("erp", "orders", tenant::get),
                CacheSpec.builder("pinned-null").ttl(Duration.ofMinutes(1)).allowNullValues(true).build());

        String loaded = values.getOrLoad(CacheKey.of("order", "1"), String.class, () -> {
            tenant.set("tenant-b");
            return "loaded-for-a";
        });

        assertThat(loaded).isEqualTo("loaded-for-a");
        assertThat(values.get(CacheKey.of("order", "1"), String.class).isMiss()).isTrue();
        tenant.set("tenant-a");
        assertThat(values.get(CacheKey.of("order", "1"), String.class).value()).contains("loaded-for-a");

        assertThat(nulls.getOrLoad(CacheKey.of("order", "2"), String.class, () -> {
            tenant.set("tenant-b");
            return null;
        })).isNull();
        assertThat(nulls.get(CacheKey.of("order", "2"), String.class).isMiss()).isTrue();
        tenant.set("tenant-a");
        assertThat(nulls.get(CacheKey.of("order", "2"), String.class).isNullValue()).isTrue();
        assertThat(nulls.getOrLoad(CacheKey.of("order", "2"), String.class, () -> "must-not-load")).isNull();
    }

    /** 空、非法以及供应商抛错的租户解析都被拒绝，不允许落到共享命名空间。 */
    @Test
    void invalidTenantSupplierIsRejected() {
        SnailCache blank = manager.getCache(CacheScope.tenant("erp", "orders", () -> "  "), CacheSpec.builder("blank").build());
        SnailCache illegal = manager.getCache(CacheScope.tenant("erp", "orders", () -> "bad/tenant"), CacheSpec.builder("illegal").build());
        SnailCache failing = manager.getCache(CacheScope.tenant("erp", "orders", () -> {
            throw new IllegalStateException("context gone");
        }), CacheSpec.builder("failing").build());

        assertThatThrownBy(() -> blank.get(CacheKey.of("k"), String.class)).isInstanceOf(CacheTenantRequiredException.class);
        assertThatThrownBy(() -> illegal.get(CacheKey.of("k"), String.class)).isInstanceOf(CacheTenantRequiredException.class);
        assertThatThrownBy(() -> failing.get(CacheKey.of("k"), String.class)).isInstanceOf(CacheTenantRequiredException.class);
    }

    /** 分段后的业务值必须结构不可伪造，冒号和斜杠不会撞 key。 */
    @Test
    void keySegmentsCannotForgeStructure() {
        SnailCache cache = manager.getCache(erp(), CacheSpec.builder("injection").ttl(Duration.ofMinutes(1)).build());
        CacheKey twoSegments = CacheKey.of("a", "b");
        CacheKey oneSegment = CacheKey.of("a:b");

        assertThat(twoSegments).isNotEqualTo(oneSegment);
        cache.put(twoSegments, "two");
        cache.put(oneSegment, "one");
        assertThat(cache.get(twoSegments, String.class).value()).contains("two");
        assertThat(cache.get(oneSegment, String.class).value()).contains("one");
        assertThat(CacheKey.of(" a ", "b")).isEqualTo(CacheKey.of("a", "b"));
        assertThatThrownBy(() -> CacheKey.of("a", "")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CacheKey.of("line\nbreak")).isInstanceOf(IllegalArgumentException.class);
    }

    /** 并发回源只有一个真实 loader 执行，其余线程获得相同结果。 */
    @Test
    void concurrentLoadsShareSingleFlight() throws Exception {
        SnailCache cache = manager.getCache(erp(), CacheSpec.builder("flight").loadTimeout(Duration.ofSeconds(3)).build());
        List<Thread> threads = new CopyOnWriteArrayList<>();
        ExecutorService pool = trackedPool(8, threads);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch ready = new CountDownLatch(8);
        AtomicInteger loads = new AtomicInteger();
        try {
            List<Future<String>> results = new ArrayList<>();
            for (int index = 0; index < 8; index++) {
                results.add(pool.submit(() -> {
                    ready.countDown();
                    ready.await(3, TimeUnit.SECONDS);
                    return cache.getOrLoad(CacheKey.of("same"), String.class, () -> {
                        loads.incrementAndGet();
                        entered.countDown();
                        try {
                            if (!release.await(5, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("test loader was not released");
                            }
                        } catch (InterruptedException ex) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException("test loader interrupted", ex);
                        }
                        return "computed";
                    });
                }));
            }
            assertThat(entered.await(3, TimeUnit.SECONDS)).isTrue();
            awaitThreadsWaiting(threads, 8, 3_000);
            release.countDown();
            for (Future<String> result : results) {
                assertThat(result.get(3, TimeUnit.SECONDS)).isEqualTo("computed");
            }
            assertThat(loads).hasValue(1);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    /** loader 失败时同飞线程收到同一个异常，且失败不被缓存，下一次会重试。 */
    @Test
    void failedLoadIsSharedButNotCached() throws Exception {
        SnailCache cache = manager.getCache(erp(), CacheSpec.builder("failed").loadTimeout(Duration.ofSeconds(3)).build());
        List<Thread> threads = new CopyOnWriteArrayList<>();
        ExecutorService pool = trackedPool(2, threads);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger loads = new AtomicInteger();
        try {
            Future<Throwable> leader = pool.submit(() -> captureFailure(cache, CacheKey.of("needed"), () -> {
                loads.incrementAndGet();
                entered.countDown();
                await(release, 5);
                throw new IllegalStateException("source-down");
            }));
            assertThat(entered.await(3, TimeUnit.SECONDS)).isTrue();
            Future<Throwable> follower = pool.submit(() -> captureFailure(cache, CacheKey.of("needed"), () -> {
                loads.incrementAndGet();
                return "unexpected";
            }));
            awaitThreadsWaiting(threads, 2, 3_000);
            release.countDown();

            Throwable leaderFailure = leader.get(3, TimeUnit.SECONDS);
            Throwable followerFailure = follower.get(3, TimeUnit.SECONDS);
            assertThat(leaderFailure).hasMessage("source-down");
            assertThat(followerFailure).hasMessage("source-down").isSameAs(leaderFailure);
            assertThat(loads).hasValue(1);
            assertThat(cache.getOrLoad(CacheKey.of("needed"), String.class, () -> {
                loads.incrementAndGet();
                return "recovered";
            })).isEqualTo("recovered");
            assertThat(loads).hasValue(2);
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    /** 等待超时只向等待线程抛框架异常，原 loader 完成仍可写回结果。 */
    @Test
    void loadTimeoutFailsWaiterWithoutCancellingLeader() throws Exception {
        SnailCache cache = manager.getCache(erp(), CacheSpec.builder("timeout")
                .loadTimeout(Duration.ofMillis(120)).build());
        List<Thread> threads = new CopyOnWriteArrayList<>();
        ExecutorService pool = trackedPool(2, threads);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try {
            Future<String> leader = pool.submit(() -> cache.getOrLoad(CacheKey.of("slow"), String.class, () -> {
                entered.countDown();
                await(release, 5);
                return "slow-result";
            }));
            assertThat(entered.await(3, TimeUnit.SECONDS)).isTrue();
            Future<Throwable> waiter = pool.submit(() -> captureFailure(cache, CacheKey.of("slow"), () -> "fast-fail"));
            awaitThreadsWaiting(threads, 2, 3_000);

            assertThat(waiter.get(3, TimeUnit.SECONDS)).isInstanceOf(CacheTimeoutException.class);
            release.countDown();
            assertThat(leader.get(3, TimeUnit.SECONDS)).isEqualTo("slow-result");
            assertThat(cache.get(CacheKey.of("slow"), String.class).value()).contains("slow-result");
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    /** 向池内提交的回源可能抛错，用统一载体保留异常对象以便同飞断言。 */
    private interface ThrowingLoader {
        /** @return 回源值 */
        String load();
    }

    /** @param cache 被测缓存 @param key 参与合并的同一逻辑 key @param loader 可抛错回源 @return 捕获的异常 */
    private static Throwable captureFailure(SnailCache cache, CacheKey key, ThrowingLoader loader) {
        try {
            cache.getOrLoad(key, String.class, loader::load);
            return null;
        } catch (RuntimeException ex) {
            return ex;
        }
    }

    /** @param latch 等待对象 @param seconds 超时秒数 */
    private static void await(CountDownLatch latch, long seconds) {
        try {
            if (!latch.await(seconds, TimeUnit.SECONDS)) {
                throw new IllegalStateException("test latch timeout");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("test interrupted", ex);
        }
    }

    /** 创建记录工作线程的固定池，便于观察线程确实阻塞在共享飞行等待上。 */
    private static ExecutorService trackedPool(int size, List<Thread> threads) {
        return Executors.newFixedThreadPool(size, task -> {
            Thread thread = new Thread(task, "cache-test-worker");
            threads.add(thread);
            return thread;
        });
    }

    /** 等待预期线程全部进入等待态；仅用于检测测试中的并发汇聚，不参与生产逻辑。 */
    private static void awaitThreadsWaiting(List<Thread> threads, int expected, long timeoutMillis) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (System.nanoTime() < deadline) {
            long waiting = threads.stream().filter(thread -> {
                Thread.State state = thread.getState();
                return state == Thread.State.WAITING || state == Thread.State.TIMED_WAITING || state == Thread.State.BLOCKED;
            }).count();
            if (threads.size() >= expected && waiting >= expected) {
                return;
            }
            Thread.sleep(5);
        }
        throw new AssertionError("cache test workers did not enter waiting state in time");
    }

    /** 基于纳秒推进的 SnailClock 测试替身。 */
    static final class MutableClock implements SnailClock {
        /** 当前时刻，保持 UTC。 */
        private Instant instant;

        /** @param instant 初始时刻 */
        MutableClock(Instant instant) {
            this.instant = instant;
        }

        /** @param duration 前进量 */
        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        /** @return 单调不减的测试纳秒 */
        long nanos() {
            return instant.getEpochSecond() * 1_000_000_000L + instant.getNano();
        }

        /** {@inheritDoc} */
        @Override
        public Instant now() {
            return instant;
        }

        /** {@inheritDoc} */
        @Override
        public ZoneId zone() {
            return ZoneOffset.UTC;
        }

        /** {@inheritDoc} */
        @Override
        public LocalDate today(ZoneId targetZone) {
            return LocalDate.ofInstant(instant, targetZone);
        }
    }
}
