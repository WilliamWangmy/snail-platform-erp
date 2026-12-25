package com.snail.platform.framework.observability.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SnailObservabilityPropertiesTest {

    @Test
    void shouldUseDefaultSwitchesAndFallbackServiceName() {
        SnailObservabilityProperties properties = new SnailObservabilityProperties();

        assertThat(properties.isEnabled()).isTrue();
        assertThat(properties.getServiceName()).isNull();
        assertThat(properties.getLogging().isMaskEnabled()).isTrue();
        assertThat(properties.getMetrics().isEnabled()).isTrue();
        assertThat(properties.getHealth().isEnabled()).isTrue();
        assertThat(properties.resolveServiceName(null)).isEqualTo("application");
        assertThat(properties.resolveServiceName("   ")).isEqualTo("application");
    }

    @Test
    void shouldPreferExplicitServiceNameAndFallbackToApplicationName() {
        SnailObservabilityProperties properties = new SnailObservabilityProperties();
        assertThat(properties.resolveServiceName(" order-service ")).isEqualTo("order-service");

        properties.setServiceName("  payments ");
        assertThat(properties.getServiceName()).isEqualTo("payments");
        assertThat(properties.resolveServiceName("order-service")).isEqualTo("payments");

        properties.setServiceName("   ");
        assertThat(properties.getServiceName()).isNull();
        assertThat(properties.resolveServiceName("order-service")).isEqualTo("order-service");
    }

    @Test
    void shouldRejectInvalidServiceNamesAtBoundary() {
        SnailObservabilityProperties properties = new SnailObservabilityProperties();

        assertThatThrownBy(() -> properties.setServiceName("bad name"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties.setServiceName("-leading"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties.setServiceName("a".repeat(65)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties.setServiceName("服务"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties.resolveServiceName("bad/name"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("[A-Za-z0-9._-]");

        properties.setServiceName("a".repeat(64));
        assertThat(properties.getServiceName()).hasSize(64);
    }
}
