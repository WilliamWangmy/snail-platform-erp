package com.snail.platform.framework.bootstrap.context;

import com.snail.platform.framework.core.context.ContextPropagator;
import com.snail.platform.framework.core.context.ContextSnapshotProvider;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class ContextPropagationAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ContextPropagationAutoConfiguration.class));

    @Test
    void shouldCreateEmptyPropagatorWithoutProviders() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(ContextPropagator.class);
            ContextPropagator propagator = context.getBean(ContextPropagator.class);

            ContextPropagator.Snapshot snapshot = propagator.capture();

            assertThat(snapshot).isNotNull();
            assertThatCode(() -> propagator.restore(snapshot)).doesNotThrowAnyException();
            assertThatCode(propagator::clear).doesNotThrowAnyException();
        });
    }

    @Test
    void shouldRegisterAllProvidersForCaptureRestoreAndClear() {
        RecordingProvider first = new RecordingProvider("first");
        RecordingProvider second = new RecordingProvider("second");

        runner.withBean("firstContextProvider", RecordingProvider.class, () -> first)
                .withBean("secondContextProvider", RecordingProvider.class, () -> second)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(ContextPropagator.class);
                    ContextPropagator propagator = context.getBean(ContextPropagator.class);

                    ContextPropagator.Snapshot snapshot = propagator.capture();
                    assertThat(first.captureCalls()).isEqualTo(1);
                    assertThat(second.captureCalls()).isEqualTo(1);

                    propagator.restore(snapshot);
                    assertThat(first.restoredState()).isEqualTo("state-first");
                    assertThat(second.restoredState()).isEqualTo("state-second");

                    propagator.clear();
                    assertThat(first.restoredState()).isNull();
                    assertThat(second.restoredState()).isNull();
                    assertThat(first.clearCalls()).isEqualTo(1);
                    assertThat(second.clearCalls()).isEqualTo(1);
                });
    }

    @Test
    void shouldBackOffWhenApplicationProvidesCustomPropagator() {
        ContextPropagator customPropagator = new ContextPropagator();
        RecordingProvider provider = new RecordingProvider("custom");

        runner.withBean("customContextPropagator", ContextPropagator.class, () -> customPropagator)
                .withBean("customContextProvider", RecordingProvider.class, () -> provider)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(ContextPropagator.class);
                    assertThat(context.getBean(ContextPropagator.class)).isSameAs(customPropagator);

                    customPropagator.capture();
                    assertThat(provider.captureCalls()).isZero();
                });
    }

    @Test
    void shouldBeDeclaredAsBootAutoConfigurationImport() throws IOException {
        ClassPathResource resource = new ClassPathResource(
                "META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports");

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            assertThat(reader.lines().map(String::trim).toList())
                    .contains(ContextPropagationAutoConfiguration.class.getName());
        }
    }

    /**
     * 记录传播调用的测试提供者；状态仅用于确认自动配置已接入每个提供者。
     */
    private static final class RecordingProvider implements ContextSnapshotProvider {

        /** 提供者名称，同时作为捕获状态的标识。 */
        private final String name;

        /** 捕获调用计数。 */
        private final AtomicInteger captureCalls = new AtomicInteger();

        /** 清理调用计数。 */
        private final AtomicInteger clearCalls = new AtomicInteger();

        /** 最近一次恢复的状态，清理后置空。 */
        private final AtomicReference<Object> restoredState = new AtomicReference<>();

        /**
         * 创建测试提供者。
         *
         * @param name 提供者名称
         */
        private RecordingProvider(String name) {
            this.name = name;
        }

        /** {@inheritDoc} */
        @Override
        public String name() {
            return name;
        }

        /** {@inheritDoc} */
        @Override
        public Object capture() {
            captureCalls.incrementAndGet();
            return "state-" + name;
        }

        /** {@inheritDoc} */
        @Override
        public void restore(Object snapshot) {
            restoredState.set(snapshot);
        }

        /** {@inheritDoc} */
        @Override
        public void clear() {
            clearCalls.incrementAndGet();
            restoredState.set(null);
        }

        /** @return 捕获调用计数 */
        private int captureCalls() {
            return captureCalls.get();
        }

        /** @return 清理调用计数 */
        private int clearCalls() {
            return clearCalls.get();
        }

        /** @return 最近恢复的状态，清理后为空 */
        private Object restoredState() {
            return restoredState.get();
        }
    }
}
