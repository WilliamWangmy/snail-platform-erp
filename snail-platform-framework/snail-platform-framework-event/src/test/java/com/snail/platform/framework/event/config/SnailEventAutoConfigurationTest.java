package com.snail.platform.framework.event.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.snail.platform.framework.event.relay.OutboxRelay;
import com.snail.platform.framework.event.retry.EventRecoveryAuditSink;
import com.snail.platform.framework.event.retry.JdbcEventRecoveryAuditSink;
import com.snail.platform.framework.event.serial.EventJsonCodec;
import com.snail.platform.framework.event.subscribe.EventSubscriptionRegistry;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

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

    @Test
    void registersDefaultJdbcAuditSinkWhenDataResourcesArePresent() {
        DataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:event_autoconfig_" + java.util.UUID.randomUUID() + ";MODE=MySQL", "sa", "");
        EventModuleResources resource = new EventModuleResources("orders", dataSource,
                new JdbcTemplate(dataSource), new DataSourceTransactionManager(dataSource));
        runner.withBean(EventModuleResourcesProvider.class,
                        () -> new EventModuleResourcesProvider(List.of(resource)))
                .withPropertyValues("snail.event.relay.enabled=false", "snail.event.cleanup.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(EventRecoveryAuditSink.class);
                    assertThat(context.getBean(EventRecoveryAuditSink.class))
                            .isInstanceOf(JdbcEventRecoveryAuditSink.class);
                });
    }

    @Test
    void applicationProvidedAuditSinkOverridesDefault() {
        DataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:event_autoconfig_" + java.util.UUID.randomUUID() + ";MODE=MySQL", "sa", "");
        EventModuleResources resource = new EventModuleResources("orders", dataSource,
                new JdbcTemplate(dataSource), new DataSourceTransactionManager(dataSource));
        EventRecoveryAuditSink custom = event -> { };
        runner.withBean(EventModuleResourcesProvider.class,
                        () -> new EventModuleResourcesProvider(List.of(resource)))
                .withBean(EventRecoveryAuditSink.class, () -> custom)
                .withPropertyValues("snail.event.relay.enabled=false", "snail.event.cleanup.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(EventRecoveryAuditSink.class)).isSameAs(custom);
                });
    }
}
