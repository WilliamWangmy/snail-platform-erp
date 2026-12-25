package com.snail.platform.framework.core.util;

import com.snail.platform.framework.core.constant.SnailDateFormats;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 日期工具测试。
 */
class DateUtilsTest {

    @Test
    void shouldParseDateWithDateFormatters() {
        assertThat(DateUtils.parseDate("20261225", SnailDateFormats.DAY))
                .isEqualTo(LocalDate.of(2026, 12, 25));
        assertThat(DateUtils.parseDate("2026-12-25", SnailDateFormats.ISO_DATE))
                .isEqualTo(LocalDate.of(2026, 12, 25));
    }

    @Test
    void shouldRejectNullDateInputs() {
        assertThatNullPointerException()
                .isThrownBy(() -> DateUtils.parseDate(null, SnailDateFormats.DAY))
                .withMessage("text must not be null");
        assertThatNullPointerException()
                .isThrownBy(() -> DateUtils.parseDate("20261225", null))
                .withMessage("formatter must not be null");
    }

    @Test
    void shouldKeepDateTimeParseSemanticsUnchanged() {
        assertThat(DateUtils.parse("2026-12-25 08:30:00", SnailDateFormats.DATETIME))
                .isEqualTo(LocalDateTime.of(2026, 12, 25, 8, 30));
        assertThatThrownBy(() -> DateUtils.parse("20261225", SnailDateFormats.DAY))
                .isInstanceOf(DateTimeParseException.class);
    }
}
