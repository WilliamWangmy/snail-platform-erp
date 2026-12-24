package com.snail.platform.framework.event.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.snail.platform.framework.event.relay.OutboxRelay;
import com.snail.platform.framework.event.serial.EventJsonCodec;
import com.snail.platform.framework.event.subscribe.EventSubscriptionRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class SnailEventAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SnailEventAutoConfiguration.class));

    @Test
    void startsWithoutDataModuleAndDoesNotCreateRelay() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(EventJsonCodec.class);
            assertThat(context).doesNotHaveBean(EventModuleResourcesProvider.class);
            assertThat(context).doesNotHaveBean(OutboxRelay.class);
        });
    }

    @Test
    void disabledPropertySkipsWholeAutoConfiguration() {
        runner.withPropertyValues("snail.event.enabled=false").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(EventJsonCodec.class);
            assertThat(context).doesNotHaveBean(EventSubscriptionRegistry.class);
        });
    }
}
