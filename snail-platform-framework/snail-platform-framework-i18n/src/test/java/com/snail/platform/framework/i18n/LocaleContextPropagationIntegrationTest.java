package com.snail.platform.framework.i18n;

import com.snail.platform.framework.bootstrap.context.ContextPropagationAutoConfiguration;
import com.snail.platform.framework.core.context.ContextPropagator;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class LocaleContextPropagationIntegrationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ContextPropagationAutoConfiguration.class, I18nAutoConfiguration.class));

    @Test
    void shouldPropagateLocaleAndClearWorkerContextWithoutAffectingCaller() throws Exception {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(ContextPropagator.class);
            ContextPropagator propagator = context.getBean(ContextPropagator.class);
            ExecutorService executor = Executors.newSingleThreadExecutor();
            try {
                // 预热工作线程，确保后续断言验证的是显式恢复而非线程创建时的隐式继承
                assertThat(executor.submit(SnailLocaleContext::get).get(5, TimeUnit.SECONDS)).isNull();

                SnailLocaleContext.set(Locale.US);
                ContextPropagator.Snapshot englishSnapshot = propagator.capture();
                executor.submit(() -> {
                    propagator.restore(englishSnapshot);
                    try {
                        assertThat(SnailLocaleContext.get()).isEqualTo(Locale.US);
                    } finally {
                        propagator.clear();
                    }
                    assertThat(SnailLocaleContext.get()).isNull();
                }).get(5, TimeUnit.SECONDS);

                SnailLocaleContext.set(Locale.SIMPLIFIED_CHINESE);
                ContextPropagator.Snapshot chineseSnapshot = propagator.capture();
                executor.submit(() -> {
                    propagator.restore(chineseSnapshot);
                    try {
                        assertThat(SnailLocaleContext.get()).isEqualTo(Locale.SIMPLIFIED_CHINESE);
                    } finally {
                        propagator.clear();
                    }
                }).get(5, TimeUnit.SECONDS);

                assertThat(SnailLocaleContext.get()).isEqualTo(Locale.SIMPLIFIED_CHINESE);
                assertThat(executor.submit(SnailLocaleContext::get).get(5, TimeUnit.SECONDS)).isNull();
            } finally {
                executor.shutdownNow();
                SnailLocaleContext.clear();
            }
        });
    }

    @Test
    void shouldClearWorkerLocaleWhenRestoringSnapshotCapturedWithoutContext() throws Exception {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            ContextPropagator propagator = context.getBean(ContextPropagator.class);
            ExecutorService executor = Executors.newSingleThreadExecutor();
            try {
                SnailLocaleContext.clear();
                ContextPropagator.Snapshot emptySnapshot = propagator.capture();
                executor.submit(() -> {
                    SnailLocaleContext.set(Locale.US);
                    propagator.restore(emptySnapshot);
                    try {
                        assertThat(SnailLocaleContext.get()).isNull();
                    } finally {
                        propagator.clear();
                    }
                }).get(5, TimeUnit.SECONDS);
                assertThat(executor.submit(SnailLocaleContext::get).get(5, TimeUnit.SECONDS)).isNull();
            } finally {
                executor.shutdownNow();
            }
        });
    }
}
