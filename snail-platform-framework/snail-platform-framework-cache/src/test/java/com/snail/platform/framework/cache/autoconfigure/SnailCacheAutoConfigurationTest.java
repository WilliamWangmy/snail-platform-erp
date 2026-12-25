package com.snail.platform.framework.cache.autoconfigure;

import com.snail.platform.framework.cache.CacheKey;
import com.snail.platform.framework.cache.CacheScope;
import com.snail.platform.framework.cache.CacheSpec;
import com.snail.platform.framework.cache.SnailCache;
import com.snail.platform.framework.cache.SnailCacheManager;
import com.snail.platform.framework.cache.observe.MicrometerCacheMetrics;
import com.snail.platform.framework.cache.observe.SnailCacheHealthAutoConfiguration;
import com.snail.platform.framework.cache.observe.SnailCacheHealthIndicator;
import com.snail.platform.framework.cache.observe.SnailCacheMetricsAutoConfiguration;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证缓存装配边界：默认本地、显式禁用、错误提供者快速失败以及可选观测组件。
 */
class SnailCacheAutoConfigurationTest {

    /** 只加载本模块的自动配置，避免真实应用中的数据源等无关条件干扰。 */
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    SnailCacheAutoConfiguration.class,
                    SnailCacheMetricsAutoConfiguration.class,
                    SnailCacheHealthAutoConfiguration.class));

    /** 默认启用本地流，无需任何外部连接即可读写，且健康项报告当前提供者。 */
    @Test
    void localProviderIsDefaultAndHealthy() {
        runner.withPropertyValues("snail.cache.key-prefix=app:cache", "snail.cache.default-ttl=2m")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(SnailCacheManager.class);
                    SnailCacheManager manager = context.getBean(SnailCacheManager.class);
                    SnailCache cache = manager.getCache(CacheScope.tenant("erp", "orders", () -> "t1"),
                            CacheSpec.builder("orders").build());
                    cache.put(CacheKey.of("id", "1"), "paid");

                    assertThat(cache.get(CacheKey.of("id", "1"), String.class).value()).contains("paid");
                    assertThat(context).doesNotHaveBean(MicrometerCacheMetrics.class);

                    SnailCacheHealthIndicator health = context.getBean(SnailCacheHealthIndicator.class);
                    assertThat(health.health().getStatus().getCode()).isEqualTo("UP");
                    assertThat(health.health().getDetails()).hasSize(1).containsEntry("provider", "local");

                    manager.close();
                    assertThat(health.health().getStatus().getCode()).isEqualTo("DOWN");
                    assertThat(health.health().getDetails()).hasSize(1).containsEntry("provider", "local");
                });
    }

    /** 显式关闭时不得留下管理器、指标、健康项等缓存 Bean。 */
    @Test
    void disabledLeavesNoCacheBeans() {
        runner.withBean(SimpleMeterRegistry.class, SimpleMeterRegistry::new)
                .withPropertyValues("snail.cache.enabled=false")
                .run(context -> assertThat(context).hasNotFailed()
                        .doesNotHaveBean(SnailCacheManager.class)
                        .doesNotHaveBean(MicrometerCacheMetrics.class)
                        .doesNotHaveBean(SnailCacheHealthIndicator.class)
                        .hasSingleBean(SimpleMeterRegistry.class));
    }

    /** 未知提供者必须破坏启动而不是静默改用本地缓存。 */
    @Test
    void unknownProviderFailsStartup() {
        runner.withPropertyValues("snail.cache.provider=unknown")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootCause(context.getStartupFailure()))
                            .hasMessageContaining("local or redis");
                });
    }

    /** Redis 提供者缺少客户端时快速失败，绝不在测试或生产环境暗中回退本地。 */
    @Test
    void redisProviderWithoutClientFailsInsteadOfFallingBack() {
        runner.withPropertyValues("snail.cache.provider=redis")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootCause(context.getStartupFailure()))
                            .hasMessageContaining("RedissonClient");
                });
    }

    /** 有且仅有一个 Redisson 客户端时创建 Redis 管理器；装配本身不连接服务器。 */
    @Test
    void redisProviderUsesSingleRedissonClient() {
        runner.withBean("redissonClient", RedissonClient.class, SnailCacheAutoConfigurationTest::fakeRedisson)
                .withPropertyValues("snail.cache.provider=redis")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(SnailCacheManager.class);
                    SnailCacheManager manager = context.getBean(SnailCacheManager.class);
                    SnailCache cache = manager.getCache(CacheScope.tenant("erp", "orders", () -> "t1"),
                            CacheSpec.builder("orders").build());
                    assertThat(cache).isNotNull();
                });
    }

    /** 多个 Redisson 客户端无法判定归属，应快速失败而不是随机选择。 */
    @Test
    void redisProviderRejectsAmbiguousClients() {
        RedissonClient first = fakeRedisson();
        runner.withBean("first", RedissonClient.class, () -> first)
                .withBean("second", RedissonClient.class, SnailCacheAutoConfigurationTest::fakeRedisson)
                .withPropertyValues("snail.cache.provider=redis")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(rootCause(context.getStartupFailure()))
                            .hasMessageContaining("RedissonClient");
                });
    }

    /** 类路径有 Micrometer 但没有注册表时仍可启动，只有实际提供 MeterRegistry 才启用指标。 */
    @Test
    void metricsRequireAnActualRegistry() {
        runner.run(context -> assertThat(context).hasNotFailed()
                .doesNotHaveBean(MicrometerCacheMetrics.class)
                .hasSingleBean(SnailCacheHealthIndicator.class));
        runner.withBean(SimpleMeterRegistry.class, SimpleMeterRegistry::new).run(context -> {
            assertThat(context).hasNotFailed()
                    .hasSingleBean(MicrometerCacheMetrics.class)
                    .hasSingleBean(SnailCacheHealthIndicator.class);
            SnailCache cache = context.getBean(SnailCacheManager.class).getCache(
                    CacheScope.tenant("erp", "orders", () -> "tenant-a"), CacheSpec.builder("orders").build());
            cache.put(CacheKey.of("id", "secret-value"), "paid");
            assertThat(cache.get(CacheKey.of("id", "secret-value"), String.class).value()).contains("paid");
            assertThat(cache.get(CacheKey.of("id", "missing"), String.class).isMiss()).isTrue();

            SimpleMeterRegistry registry = context.getBean(SimpleMeterRegistry.class);
            assertThat(registry.find("snail.cache.hits").tags("provider", "local", "module", "erp", "cache", "orders")
                    .counter()).isNotNull().extracting(counter -> counter.count()).isEqualTo(1.0);
            assertThat(registry.find("snail.cache.misses").tags("provider", "local", "module", "erp", "cache", "orders")
                    .counter()).isNotNull().extracting(counter -> counter.count()).isEqualTo(1.0);
            assertThat(registry.find("snail.cache.local.entries").tags("provider", "local", "module", "erp", "cache", "orders")
                    .gauge()).isNotNull().extracting(gauge -> gauge.value()).isEqualTo(1.0);
            assertThat(registry.getMeters()).allSatisfy(meter -> {
                assertThat(meter.getId().getTags()).allSatisfy(tag -> assertThat(tag.getValue())
                        .doesNotContain("tenant-a").doesNotContain("secret-value").doesNotContain("paid"));
                assertThat(meter.getId().getTags()).allSatisfy(tag -> assertThat(tag.getKey())
                        .isNotIn("tenant", "key", "value"));
            });
        });
    }

    /** 沿包装异常链找到最内层原因，便于断言启动失败的真实语义。 */
    private static Throwable rootCause(Throwable failure) {
        Throwable current = failure;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    /** 构造不访问网络的 Redisson 接口代理；自动配置只解析客户端类型与实例。 */
    private static RedissonClient fakeRedisson() {
        return (RedissonClient) Proxy.newProxyInstance(RedissonClient.class.getClassLoader(),
                new Class<?>[] {RedissonClient.class}, (proxy, method, args) -> {
                    if ("toString".equals(method.getName())) {
                        return "fake-redisson";
                    }
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    if ("equals".equals(method.getName())) {
                        return proxy == args[0];
                    }
                    Class<?> type = method.getReturnType();
                    if (type == boolean.class) {
                        return false;
                    }
                    if (type == int.class) {
                        return 0;
                    }
                    if (type == long.class) {
                        return 0L;
                    }
                    return null;
                });
    }
}
