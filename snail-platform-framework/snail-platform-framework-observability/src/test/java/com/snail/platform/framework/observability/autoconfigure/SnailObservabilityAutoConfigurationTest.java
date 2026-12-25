package com.snail.platform.framework.observability.autoconfigure;

import com.snail.platform.framework.observability.config.SnailObservabilityProperties;
import com.snail.platform.framework.observability.health.SnailObservabilityHealthIndicator;
import com.snail.platform.framework.observability.logging.SensitiveDataMasker;
import com.snail.platform.framework.observability.logging.SensitiveKeyProvider;
import com.snail.platform.framework.observability.metrics.SnailMetricTag;
import com.snail.platform.framework.observability.metrics.SnailMetricTagKey;
import com.snail.platform.framework.observability.metrics.SnailMetrics;
import com.snail.platform.framework.observability.trace.OfficialSpan;
import com.snail.platform.framework.observability.trace.SnailTraceBridge;
import com.snail.platform.framework.observability.trace.TraceContextSnapshotProvider;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SnailObservabilityAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    SnailObservabilityAutoConfiguration.class,
                    SnailObservabilityMetricsAutoConfiguration.class,
                    SnailObservabilityHealthAutoConfiguration.class));

    private final SnailMetricTag success =
            SnailMetricTag.of(SnailMetricTagKey.RESULT, "SUCCESS", Set.of("SUCCESS"));

    @Test
    void shouldRegisterCoreBeansAndHealthWithDefaults() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(SnailObservabilityProperties.class);
            SnailObservabilityProperties properties = context.getBean(SnailObservabilityProperties.class);
            assertThat(properties.isEnabled()).isTrue();
            assertThat(properties.getLogging().isMaskEnabled()).isTrue();
            assertThat(context).hasSingleBean(SensitiveDataMasker.class);
            assertThat(context).hasSingleBean(SnailTraceBridge.class);
            assertThat(context).hasSingleBean(TraceContextSnapshotProvider.class);
            assertThat(context).doesNotHaveBean(SnailMetrics.class);
            assertThat(context).hasSingleBean(SnailObservabilityHealthIndicator.class);

            Health health = context.getBean(SnailObservabilityHealthIndicator.class).health();
            assertThat(health.getStatus()).isEqualTo(Status.UP);
            assertThat(health.getDetails())
                    .containsOnlyKeys("service", "loggingMaskEnabled", "metricsEnabled")
                    .containsEntry("service", "application")
                    .containsEntry("loggingMaskEnabled", true)
                    .containsEntry("metricsEnabled", true);
            assertThat(context.getBean(SensitiveDataMasker.class).isEnabled()).isTrue();
        });
    }

    @Test
    void shouldRegisterNothingWhenGloballyDisabled() {
        runner.withPropertyValues("snail.observability.enabled=false", "spring.application.name=orders")
                .withBean(SimpleMeterRegistry.class, SimpleMeterRegistry::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    for (Class<?> type : List.of(SnailObservabilityProperties.class, SensitiveDataMasker.class,
                            SnailTraceBridge.class, TraceContextSnapshotProvider.class, SnailMetrics.class,
                            SnailObservabilityHealthIndicator.class)) {
                        assertThat(context).doesNotHaveBean(type);
                    }
                    assertThat(context.getBean(SimpleMeterRegistry.class).getMeters()).isEmpty();
                });
    }

    @Test
    void shouldBindPropertiesAndDisableLoggingMaskingByProperty() {
        runner.withPropertyValues("spring.application.name=payments",
                        "snail.observability.service-name=ledger",
                        "snail.observability.logging.mask-enabled=false",
                        "snail.observability.metrics.enabled=false")
                .withBean(SimpleMeterRegistry.class, SimpleMeterRegistry::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    SnailObservabilityProperties properties = context.getBean(SnailObservabilityProperties.class);
                    assertThat(properties.getServiceName()).isEqualTo("ledger");
                    assertThat(properties.getLogging().isMaskEnabled()).isFalse();
                    assertThat(properties.getMetrics().isEnabled()).isFalse();
                    assertThat(properties.getHealth().isEnabled()).isTrue();

                    SensitiveDataMasker masker = context.getBean(SensitiveDataMasker.class);
                    assertThat(masker.isEnabled()).isFalse();
                    assertThat(masker.mask("password", "raw-secret")).isEqualTo("raw-secret");
                    assertThat(context).doesNotHaveBean(SnailMetrics.class);
                    assertThat(context.getBean(SimpleMeterRegistry.class).getMeters()).isEmpty();

                    Health health = context.getBean(SnailObservabilityHealthIndicator.class).health();
                    assertThat(health.getDetails())
                            .containsEntry("service", "ledger")
                            .containsEntry("loggingMaskEnabled", false)
                            .containsEntry("metricsEnabled", false);
                });
    }

    @Test
    void shouldApplyServiceNameFallbackChainToMetricsAndHealth() {
        runner.withPropertyValues("spring.application.name=payments")
                .withBean(SimpleMeterRegistry.class, SimpleMeterRegistry::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    SimpleMeterRegistry registry = context.getBean(SimpleMeterRegistry.class);
                    context.getBean(SnailMetrics.class).increment("order", "created", success);

                    assertThat(registry.get("snail.order.created").tag("service", "payments")
                            .tag("result", "SUCCESS").counter().count()).isEqualTo(1.0);
                    assertThat(context.getBean(SnailObservabilityHealthIndicator.class).health().getDetails())
                            .containsEntry("service", "payments");
                });

        runner.withPropertyValues("spring.application.name=payments", "snail.observability.service-name=ledger")
                .withBean(SimpleMeterRegistry.class, SimpleMeterRegistry::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    SimpleMeterRegistry registry = context.getBean(SimpleMeterRegistry.class);
                    context.getBean(SnailMetrics.class).increment("order", "created", success);

                    assertThat(registry.get("snail.order.created").tag("service", "ledger")
                            .tag("result", "SUCCESS").counter().count()).isEqualTo(1.0);
                    assertThat(context.getBean(SnailObservabilityHealthIndicator.class).health().getDetails())
                            .containsEntry("service", "ledger");
                });
    }

    @Test
    void shouldFailStartupOnInvalidServiceNameBoundFromProperties() {
        runner.withPropertyValues("snail.observability.service-name=bad name")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(IllegalArgumentException.class);
                });

        runner.withPropertyValues("spring.application.name=bad name")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(IllegalArgumentException.class);
                });
    }

    @Test
    void shouldSkipMetricsWhenSwitchOffOrRegistryMissing() {
        runner.withPropertyValues("snail.observability.metrics.enabled=false")
                .withBean(SimpleMeterRegistry.class, SimpleMeterRegistry::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(SnailMetrics.class);
                    assertThat(context.getBean(SimpleMeterRegistry.class).getMeters()).isEmpty();
                    assertThat(context.getBean(SnailObservabilityHealthIndicator.class).health().getDetails())
                            .containsEntry("metricsEnabled", false);
                });

        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(SnailMetrics.class);
            assertThat(context).hasSingleBean(SensitiveDataMasker.class);
            assertThat(context).hasSingleBean(SnailObservabilityHealthIndicator.class);
        });
    }

    @Test
    void shouldSkipHealthWhenSwitchOffWithoutAffectingOtherCapabilities() {
        runner.withPropertyValues("snail.observability.health.enabled=false")
                .withBean(SimpleMeterRegistry.class, SimpleMeterRegistry::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(SnailObservabilityHealthIndicator.class);
                    assertThat(context).hasSingleBean(SnailMetrics.class);
                    assertThat(context).hasSingleBean(SensitiveDataMasker.class);
                    assertThat(context).hasSingleBean(SnailTraceBridge.class);

                    SimpleMeterRegistry registry = context.getBean(SimpleMeterRegistry.class);
                    context.getBean(SnailMetrics.class).increment("order", "created", success);
                    assertThat(registry.get("snail.order.created").tag("result", "SUCCESS").counter().count())
                            .isEqualTo(1.0);
                });
    }

    @Test
    void shouldBackOffForEveryUserProvidedBean() {
        SensitiveDataMasker customMasker = new SensitiveDataMasker(false);
        SnailTraceBridge customBridge =
                new SnailTraceBridge(() -> new OfficialSpan("user-trace-0001", "user-span-0001"));
        TraceContextSnapshotProvider customProvider = new TraceContextSnapshotProvider();
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        try {
            SnailMetrics customMetrics = new SnailMetrics(registry, "custom-order-service");
            SnailObservabilityHealthIndicator customHealth =
                    new SnailObservabilityHealthIndicator("custom-order-service", false, false);

            runner.withBean(MeterRegistry.class, () -> registry)
                    .withBean(SensitiveDataMasker.class, () -> customMasker)
                    .withBean(SnailTraceBridge.class, () -> customBridge)
                    .withBean(TraceContextSnapshotProvider.class, () -> customProvider)
                    .withBean(SnailMetrics.class, () -> customMetrics)
                    .withBean(SnailObservabilityHealthIndicator.class, () -> customHealth)
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context.getBean(SensitiveDataMasker.class)).isSameAs(customMasker);
                        assertThat(context.getBean(SnailTraceBridge.class)).isSameAs(customBridge);
                        assertThat(context.getBean(TraceContextSnapshotProvider.class)).isSameAs(customProvider);
                        assertThat(context.getBean(SnailMetrics.class)).isSameAs(customMetrics);
                        assertThat(context.getBean(SnailObservabilityHealthIndicator.class)).isSameAs(customHealth);
                        assertThat(customBridge.currentTraceId()).isEqualTo("user-trace-0001");
                        assertThat(customMasker.mask("password", "raw-secret")).isEqualTo("raw-secret");
                        assertThat(customHealth.health().getDetails())
                                .containsEntry("service", "custom-order-service")
                                .containsEntry("loggingMaskEnabled", false)
                                .containsEntry("metricsEnabled", false);
                    });
        } finally {
            registry.close();
        }
    }

    @Test
    void shouldUseUserSensitiveKeyProviderAndKeepOtherHealthIndicators() {
        HealthIndicator customIndicator = () -> Health.up().withDetail("custom", true).build();

        runner.withBean(SensitiveKeyProvider.class,
                        () -> (SensitiveKeyProvider) () -> List.of("pin", "idCardNo"))
                .withBean(HealthIndicator.class, () -> customIndicator)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    SensitiveDataMasker masker = context.getBean(SensitiveDataMasker.class);
                    assertThat(masker.mask("pin", "1234")).isEqualTo(SensitiveDataMasker.MASK);
                    assertThat(masker.mask("idCardNo", "abc")).isEqualTo(SensitiveDataMasker.MASK);
                    assertThat(masker.mask("password", "raw")).isEqualTo(SensitiveDataMasker.MASK);
                    assertThat(masker.mask("remark", "plain")).isEqualTo("plain");

                    assertThat(context).hasSingleBean(SnailObservabilityHealthIndicator.class);
                    assertThat(context.getBeansOfType(HealthIndicator.class)).hasSize(2)
                            .containsValue(customIndicator);
                });
    }

    @Test
    void shouldStartWithoutMicrometerOnClasspath() {
        runner.withClassLoader(new FilteredClassLoader("io.micrometer.core.instrument"))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(SnailMetrics.class);
                    assertThat(context).hasSingleBean(SensitiveDataMasker.class);
                    assertThat(context).hasSingleBean(SnailTraceBridge.class);
                    assertThat(context).hasSingleBean(SnailObservabilityHealthIndicator.class);
                });
    }

    @Test
    void shouldStartWithoutHealthModuleOnClasspath() {
        runner.withClassLoader(new FilteredClassLoader("org.springframework.boot.health.contributor"))
                .withBean(SimpleMeterRegistry.class, SimpleMeterRegistry::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(SnailObservabilityHealthIndicator.class);
                    assertThat(context).hasSingleBean(SnailMetrics.class);
                    assertThat(context).hasSingleBean(SensitiveDataMasker.class);
                    assertThat(context).hasSingleBean(SnailTraceBridge.class);

                    SimpleMeterRegistry registry = context.getBean(SimpleMeterRegistry.class);
                    context.getBean(SnailMetrics.class).increment("order", "created", success);
                    assertThat(registry.get("snail.order.created").tag("result", "SUCCESS").counter().count())
                            .isEqualTo(1.0);
                });
    }

    @Test
    void shouldDeclareAllAutoConfigurationsInImportsFile() throws IOException {
        ClassLoader loader = SnailObservabilityAutoConfiguration.class.getClassLoader();
        try (InputStream stream = loader.getResourceAsStream(
                "META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports")) {
            assertThat(stream).as("AutoConfiguration.imports").isNotNull();
            List<String> lines = new String(stream.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .map(String::trim)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .toList();
            assertThat(lines).containsExactlyInAnyOrder(
                    SnailObservabilityAutoConfiguration.class.getName(),
                    SnailObservabilityMetricsAutoConfiguration.class.getName(),
                    SnailObservabilityHealthAutoConfiguration.class.getName());
        }
    }
}
