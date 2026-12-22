package com.snail.platform.framework.i18n;

import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocaleContextSnapshotProviderTest {

    private LocaleContextSnapshotProvider provider;

    @BeforeEach
    void setUp() {
        provider = new LocaleContextSnapshotProvider();
    }

    @AfterEach
    void tearDown() {
        SnailLocaleContext.clear();
    }

    @Test
    void shouldExposeNameAndCaptureCurrentLocale() {
        assertThat(provider.name()).isEqualTo("locale");
        assertThat(provider.capture()).isNull();

        SnailLocaleContext.set(Locale.US);

        assertThat(provider.capture()).isEqualTo(Locale.US);
    }

    @Test
    void shouldRestoreAndClearLocaleContext() {
        SnailLocaleContext.set(Locale.US);

        provider.restore(Locale.FRANCE);

        assertThat(SnailLocaleContext.get()).isEqualTo(Locale.FRANCE);
        provider.clear();
        assertThat(SnailLocaleContext.get()).isNull();
    }

    @Test
    void shouldClearStaleContextWhenRestoringNullSnapshot() {
        SnailLocaleContext.set(Locale.US);

        provider.restore(null);

        assertThat(SnailLocaleContext.get()).isNull();
    }

    @Test
    void shouldRejectNonLocaleSnapshotWithoutClearingCurrentContext() {
        SnailLocaleContext.set(Locale.US);

        assertThatThrownBy(() -> provider.restore("en-US"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("String");

        assertThat(SnailLocaleContext.get()).isEqualTo(Locale.US);
    }

    @Test
    void shouldNotLeakContextAcrossFixedPoolTasksOnNormalOrExceptionalPaths() throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            SnailLocaleContext.set(Locale.SIMPLIFIED_CHINESE);
            Object chineseSnapshot = provider.capture();
            executor.submit(() -> {
                provider.restore(chineseSnapshot);
                try {
                    assertThat(SnailLocaleContext.get()).isEqualTo(Locale.SIMPLIFIED_CHINESE);
                } finally {
                    provider.clear();
                }
            }).get(5, TimeUnit.SECONDS);

            SnailLocaleContext.set(Locale.US);
            Object englishSnapshot = provider.capture();
            Future<?> exceptionalTask = executor.submit(() -> {
                provider.restore(englishSnapshot);
                try {
                    assertThat(SnailLocaleContext.get()).isEqualTo(Locale.US);
                    throw new IllegalStateException("模拟业务异常");
                } finally {
                    provider.clear();
                }
            });
            assertThatThrownBy(() -> exceptionalTask.get(5, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .hasRootCauseInstanceOf(IllegalStateException.class);

            Future<Locale> nextTaskLocale = executor.submit(SnailLocaleContext::get);
            assertThat(nextTaskLocale.get(5, TimeUnit.SECONDS)).isNull();

            Future<?> staleThenNullSnapshot = executor.submit(() -> {
                provider.restore(Locale.GERMANY);
                assertThat(SnailLocaleContext.get()).isEqualTo(Locale.GERMANY);
                provider.restore(null);
                assertThat(SnailLocaleContext.get()).isNull();
            });
            staleThenNullSnapshot.get(5, TimeUnit.SECONDS);
            assertThat(executor.submit(SnailLocaleContext::get).get(5, TimeUnit.SECONDS)).isNull();

            assertThat(SnailLocaleContext.get()).isEqualTo(Locale.US);
        } finally {
            executor.shutdownNow();
            SnailLocaleContext.clear();
        }
    }
}
