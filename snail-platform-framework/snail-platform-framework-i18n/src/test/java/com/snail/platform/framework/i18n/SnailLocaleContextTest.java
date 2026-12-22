package com.snail.platform.framework.i18n;

import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

class SnailLocaleContextTest {

    @AfterEach
    void clearContext() {
        SnailLocaleContext.clear();
    }

    @Test
    void shouldReturnNullWithoutContextEvenWhenJvmDefaultExists() {
        Locale originalDefault = Locale.getDefault();
        try {
            Locale.setDefault(Locale.US);

            assertThat(SnailLocaleContext.get()).isNull();
            assertThat(SnailLocaleContext.getOrDefault(Locale.FRANCE)).isEqualTo(Locale.FRANCE);
        } finally {
            Locale.setDefault(originalDefault);
        }
    }

    @Test
    void shouldReadWriteAndClearTheSpringContext() {
        SnailLocaleContext.set(Locale.US);
        assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.US);
        assertThat(SnailLocaleContext.get()).isEqualTo(Locale.US);
        assertThat(SnailLocaleContext.getOrDefault(Locale.FRANCE)).isEqualTo(Locale.US);

        SnailLocaleContext.clear();
        assertThat(SnailLocaleContext.get()).isNull();
        assertThat(LocaleContextHolder.getLocaleContext()).isNull();

        LocaleContextHolder.setLocale(Locale.FRANCE);
        assertThat(SnailLocaleContext.get()).isEqualTo(Locale.FRANCE);
    }

    @Test
    void shouldClearWhenSettingNull() {
        LocaleContextHolder.setLocale(Locale.US);

        SnailLocaleContext.set(null);

        assertThat(SnailLocaleContext.get()).isNull();
    }
}
