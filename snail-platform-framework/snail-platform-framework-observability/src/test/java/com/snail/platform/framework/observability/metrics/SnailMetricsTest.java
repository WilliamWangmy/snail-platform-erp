package com.snail.platform.framework.observability.metrics;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SnailMetricsTest {

    private SimpleMeterRegistry registry;
    private SnailMetrics metrics;
    private SnailMetricTag success;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        metrics = new SnailMetrics(registry);
        success = SnailMetricTag.of(SnailMetricTagKey.RESULT, "SUCCESS", Set.of("SUCCESS", "FAILURE"));
    }

    @AfterEach
    void closeRegistry() {
        registry.close();
    }

    @Test
    void shouldExposeOnlyAttributeKeysThatDoNotIdentifyTracesTenantsOrUsers() {
        assertThat(Arrays.stream(SnailMetricTagKey.values()).map(SnailMetricTagKey::tagName))
                .containsExactly("module", "operation", "result", "provider");
        assertThat(Arrays.stream(SnailMetricTagKey.values()).map(Enum::name).toList())
                .noneMatch(name -> name.contains("TRACE") || name.contains("TENANT") || name.contains("USER"));

        assertThatThrownBy(() -> SnailMetricTag.class.getMethod("of", SnailMetricTagKey.class, String.class))
                .isInstanceOf(NoSuchMethodException.class);
        assertThat(Arrays.stream(SnailMetricTag.class.getDeclaredMethods()).map(Method::getName).toList())
                .contains("of")
                .doesNotContain("tenant", "user", "traceId");
    }

    @Test
    void shouldResolveNamesUnderSnailDomain() {
        assertThat(SnailMetrics.resolveName("data", "pool.usage")).isEqualTo("snail.data.pool.usage");
        assertThat(SnailMetrics.resolveName("order", "create.attempt")).isEqualTo("snail.order.create.attempt");

        assertThatThrownBy(() -> SnailMetrics.resolveName("Data", "x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SnailMetrics.resolveName("data", "Upper")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SnailMetrics.resolveName("data", "x..y")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SnailMetrics.resolveName("data", "")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SnailMetrics.resolveName("", "x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SnailMetrics.resolveName("data", "x y")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SnailMetrics.resolveName("data", "x/y")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldBuildTagsOnlyFromEnumConstantsOrWhitelistedValues() {
        assertThat(SnailMetricTag.of(SnailMetricTagKey.MODULE, SampleModule.ORDER).key())
                .isEqualTo(SnailMetricTagKey.MODULE);
        assertThat(SnailMetricTag.of(SnailMetricTagKey.MODULE, SampleModule.ORDER).value()).isEqualTo("ORDER");
        assertThat(SnailMetricTag.of(SnailMetricTagKey.RESULT, "SUCCESS", Set.of("SUCCESS")).value())
                .isEqualTo("SUCCESS");

        assertThatThrownBy(() -> SnailMetricTag.of(SnailMetricTagKey.RESULT, "TIMEOUT", Set.of("SUCCESS")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("whitelist");
        assertThatThrownBy(() -> SnailMetricTag.of(SnailMetricTagKey.MODULE, "order", Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SnailMetricTag.of(SnailMetricTagKey.MODULE, "order", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SnailMetricTag.of(SnailMetricTagKey.MODULE, (String) null, Set.of("order")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SnailMetricTag.of(SnailMetricTagKey.MODULE, "bad value", Set.of("bad value")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid metric tag value");
        assertThatThrownBy(() -> SnailMetricTag.of(SnailMetricTagKey.MODULE, "a".repeat(65), Set.of("a".repeat(65))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SnailMetricTag.of(null, "SUCCESS", Set.of("SUCCESS")))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> SnailMetricTag.of(SnailMetricTagKey.MODULE, (Enum<?>) null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldCountWithPrefixedNameAndOnlyDeclaredTags() {
        SnailMetricTag module = SnailMetricTag.of(SnailMetricTagKey.MODULE, "order", Set.of("order"));

        metrics.increment("order", "created", module, success);

        assertThat(registry.get("snail.order.created").tag("module", "order").tag("result", "SUCCESS")
                .counter().count()).isEqualTo(1.0);
        List<Meter> meters = registry.get("snail.order.created").meters().stream().toList();
        assertThat(meters).hasSize(1);
        Map<String, String> meterTags = meters.get(0).getId().getTags().stream()
                .collect(java.util.stream.Collectors.toMap(Tag::getKey, Tag::getValue));
        assertThat(meterTags).containsOnlyKeys("module", "result");
        assertThat(SnailMetrics.resolveName("order", "created")).isEqualTo("snail.order.created");
    }

    @Test
    void shouldAccumulateCountsAndExposeServiceTagOnlyWhenConfigured() {
        metrics.increment("order", "created", success);
        metrics.increment("order", "created", success);
        metrics.increment("order", "created", 2.5, success);

        assertThat(registry.get("snail.order.created").tag("result", "SUCCESS").counter().count()).isEqualTo(4.5);
        assertThat(registry.get("snail.order.created").meters().iterator().next().getId().getTag("service")).isNull();
        assertThat(registry.getMeters()).hasSize(1);

        SimpleMeterRegistry withServiceRegistry = new SimpleMeterRegistry();
        try {
            SnailMetrics withService = new SnailMetrics(withServiceRegistry, "order-service");
            withService.increment("order", "created", success);
            Meter.Id id = withServiceRegistry.get("snail.order.created").meters().iterator().next().getId();
            assertThat(id.getTag("service")).isEqualTo("order-service");
            assertThat(id.getTag("result")).isEqualTo("SUCCESS");
            assertThat(id.getTags()).hasSize(2);
        } finally {
            withServiceRegistry.close();
        }

        SimpleMeterRegistry blankServiceRegistry = new SimpleMeterRegistry();
        try {
            new SnailMetrics(blankServiceRegistry, "  ").increment("order", "created", success);
            assertThat(blankServiceRegistry.get("snail.order.created").meters().iterator().next().getId().getTag("service")).isNull();
        } finally {
            blankServiceRegistry.close();
        }
    }

    @Test
    void shouldRejectDuplicateAndNullTags() {
        SnailMetrics withService = new SnailMetrics(registry, "order-service");
        SnailMetricTag module = SnailMetricTag.of(SnailMetricTagKey.MODULE, "order", Set.of("order"));

        assertThatThrownBy(() -> withService.increment("order", "created", module, module))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Duplicate metric tag: module");
        assertThatThrownBy(() -> metrics.increment("order", "created", success, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Metric tag must not be null");
        assertThatThrownBy(() -> withService.increment("order", "created", module, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Metric tag must not be null");
        assertThat(registry.getMeters()).isEmpty();
    }

    @Test
    void shouldRejectInvalidAmountsAndDurationsWithoutCreatingMeters() {
        assertThatThrownBy(() -> metrics.increment("order", "created", -1, success))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> metrics.increment("order", "created", Double.NaN, success))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> metrics.increment("order", "created", Double.POSITIVE_INFINITY, success))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> metrics.record("order", "latency", null, success))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> metrics.record("order", "latency", Duration.ofMillis(-1), success))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> metrics.increment("order", "created", -0.1, success))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(registry.getMeters()).isEmpty();

        metrics.increment("order", "created", 0, success);
        assertThat(registry.get("snail.order.created").tag("result", "SUCCESS").counter().count()).isZero();
    }

    @Test
    void shouldRecordDurationsUnderSnailDomainWithTags() {
        SnailMetricTag module = SnailMetricTag.of(SnailMetricTagKey.MODULE, SampleModule.CACHE);

        metrics.record("cache", "load", Duration.ofMillis(25), module, success);
        metrics.record("cache", "load", Duration.ofMillis(15), module, success);
        metrics.record("cache", "load", Duration.ofMillis(10), module, success);

        Timer timer = registry.get("snail.cache.load").tag("result", "SUCCESS").tag("module", "CACHE").timer();
        assertThat(timer.count()).isEqualTo(3);
        assertThat(timer.totalTime(TimeUnit.MILLISECONDS)).isEqualTo(50.0);
        assertThat(timer.getId().getTag("module")).isEqualTo("CACHE");
        assertThat(registry.get("snail.cache.load").meters()).hasSize(1);
    }

    @Test
    void shouldNotRequireAnyRegistryOrAutoRegisterMeters() {
        SimpleMeterRegistry freshRegistry = new SimpleMeterRegistry();
        try {
            SnailMetrics freshMetrics = new SnailMetrics(freshRegistry);
            assertThat(freshRegistry.getMeters()).isEmpty();
            assertThatThrownBy(() -> new SnailMetrics(null)).isInstanceOf(NullPointerException.class);
            freshMetrics.record("cache", "load", Duration.ZERO, success);
            assertThat(freshRegistry.getMeters()).hasSize(1);
        } finally {
            freshRegistry.close();
        }
    }

    /** 业务侧示例枚举：验证枚举常量标签可直接使用。 */
    enum SampleModule {
        /** 订单模块。 */
        ORDER,
        /** 缓存模块。 */
        CACHE
    }

}
