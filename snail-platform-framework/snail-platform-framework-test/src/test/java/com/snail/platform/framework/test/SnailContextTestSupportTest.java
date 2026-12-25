package com.snail.platform.framework.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.web.context.WebApplicationContext;

/**
 * 验证显式自动装配上下文辅助的加载范围、隔离、覆盖、关闭和失败可见性。
 */
class SnailContextTestSupportTest {

    @Test
    void loadsOnlyExplicitlyListedAutoConfigurationInNonWebContext() {
        SnailContextTestSupport.contextRunner(ProbeAutoConfiguration.class).run(context -> {
            assertThat(context.getStartupFailure()).isNull();
            assertThat(context.getBean(Probe.class).value()).isEqualTo("default");
            assertThat(context.getBeanNamesForType(UnlistedBean.class)).isEmpty();
            assertThat(context.getSourceApplicationContext()).isNotInstanceOf(WebApplicationContext.class);
        });
    }

    @Test
    void createsServletWebContextWithoutStartingRealServer() {
        SnailContextTestSupport.webContextRunner(ProbeAutoConfiguration.class).run(context -> {
            assertThat(context.getStartupFailure()).isNull();
            assertThat(context.getSourceApplicationContext()).isInstanceOf(WebApplicationContext.class);
            assertThat(((WebApplicationContext) context.getSourceApplicationContext()).getServletContext())
                    .isNotNull();
            assertThat(context.getBean(Probe.class).value()).isEqualTo("default");
        });
    }

    @Test
    void supportsExplicitPropertiesAndBeanOverride() {
        SnailContextTestSupport.contextRunner(ProbeAutoConfiguration.class)
                .withPropertyValues("snail.test.value=explicit")
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context.getEnvironment().getProperty("snail.test.value")).isEqualTo("explicit");
                    assertThat(context.getBean(Probe.class).value()).isEqualTo("explicit");
                });

        SnailContextTestSupport.contextRunner(ProbeAutoConfiguration.class)
                .withPropertyValues("snail.test.value=explicit")
                .withBean(Probe.class, () -> new Probe("overridden"))
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context.getBean(Probe.class).value()).isEqualTo("overridden");
                });
    }

    @Test
    void createsIndependentContextForEveryRunAndClosesItAfterCallback() {
        ApplicationContextRunner runner = SnailContextTestSupport.contextRunner(ProbeAutoConfiguration.class);
        AtomicReference<ConfigurableApplicationContext> firstContext = new AtomicReference<>();

        runner.run(context -> {
            firstContext.set(context.getSourceApplicationContext());
            assertThat(firstContext.get().isActive()).isTrue();
        });
        assertThat(firstContext.get().isActive()).isFalse();

        runner.run(context -> {
            assertThat(context.getStartupFailure()).isNull();
            assertThat(context.getSourceApplicationContext()).isNotSameAs(firstContext.get());
        });
        assertThat(firstContext.get().isActive()).isFalse();
    }

    @Test
    void closesContextAfterSuccessfulCallback() {
        TrackedResource.closedCount().set(0);

        SnailContextTestSupport.contextRunner(TrackedResourceAutoConfiguration.class).run(context -> {
            assertThat(context.getStartupFailure()).isNull();
            assertThat(context.getBean(TrackedResource.class)).isNotNull();
            assertThat(TrackedResource.closedCount()).hasValue(0);
        });

        assertThat(TrackedResource.closedCount()).hasValue(1);
    }

    @Test
    void closesContextAndPropagatesAssertionFailureUnchanged() {
        TrackedResource.closedCount().set(0);

        assertThatThrownBy(() -> SnailContextTestSupport.contextRunner(TrackedResourceAutoConfiguration.class)
                .run(context -> {
                    assertThat(context.getStartupFailure()).isNull();
                    assertThat(context.getBean(TrackedResource.class)).isNotNull();
                    throw new AssertionError("assertion boom");
                }))
                .isInstanceOf(AssertionError.class)
                .hasMessage("assertion boom");

        assertThat(TrackedResource.closedCount()).hasValue(1);
    }

    @Test
    void exposesSpringBootStartupFailureWithoutSwallowingCause() {
        AtomicReference<Throwable> startupFailure = new AtomicReference<>();

        SnailContextTestSupport.contextRunner(FailingAutoConfiguration.class).run(context -> {
            startupFailure.set(context.getStartupFailure());
            assertThat(startupFailure.get()).isNotNull();
        });

        assertThat(startupFailure.get())
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasRootCauseMessage("startup boom");
    }

    @Test
    void rejectsEmptyNullOrMissingAutoConfigurationEntries() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SnailContextTestSupport.contextRunner())
                .withMessageContaining("at least one class");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SnailContextTestSupport.webContextRunner((Class<?>[]) null))
                .withMessageContaining("at least one class");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SnailContextTestSupport.contextRunner(ProbeAutoConfiguration.class, null))
                .withMessageContaining("null at index 1");
    }

    /** 仅用于测试的最小自动装配声明，定义一个默认探针 Bean。 */
    @AutoConfiguration
    static class ProbeAutoConfiguration {

        @Bean
        @ConditionalOnMissingBean
        Probe probe(Environment environment) {
            return new Probe(environment.getProperty("snail.test.value", "default"));
        }
    }

    /** 声明一个未被显式列出的自动装配，用于验证不会隐式扫描。 */
    @AutoConfiguration
    static class UnlistedAutoConfiguration {

        @Bean
        UnlistedBean unlistedBean() {
            return new UnlistedBean();
        }
    }

    /** 声明可关闭资源，用于验证上下文关闭时 Bean 销毁回调被执行。 */
    @AutoConfiguration
    static class TrackedResourceAutoConfiguration {

        @Bean(destroyMethod = "close")
        TrackedResource trackedResource() {
            return new TrackedResource();
        }
    }

    /** 声明建 Bean 即失败的自动装配，用于验证启动失败原因可见。 */
    @AutoConfiguration
    static class FailingAutoConfiguration {

        @Bean
        String failingBean() {
            throw new IllegalStateException("startup boom");
        }
    }

    /**
     * 探针 Bean，携带测试读取的字符串。
     *
     * @param value 读取到的测试值
     */
    record Probe(String value) {
    }

    /** 未被加载的配置专用 Bean。 */
    static final class UnlistedBean {
    }

    /** 记录 close 调用的可关闭 Bean。 */
    static final class TrackedResource implements AutoCloseable {

        /** 已观测到的关闭次数。 */
        private static final AtomicInteger CLOSED_COUNT = new AtomicInteger();

        /**
         * 返回记录关闭次数的计数器。
         *
         * @return 关闭计数器
         */
        static AtomicInteger closedCount() {
            return CLOSED_COUNT;
        }

        @Override
        public void close() {
            CLOSED_COUNT.incrementAndGet();
        }
    }
}
