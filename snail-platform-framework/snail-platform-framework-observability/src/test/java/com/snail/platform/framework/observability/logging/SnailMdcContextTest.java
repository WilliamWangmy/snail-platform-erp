package com.snail.platform.framework.observability.logging;

import com.snail.platform.framework.core.constant.SnailMdcKeys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SnailMdcContextTest {

    @BeforeEach
    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void shouldReuseCoreKeysAndDeclareStableFieldNames() {
        assertThat(SnailMdcFields.TRACE_ID).isEqualTo(SnailMdcKeys.TRACE_ID).isEqualTo("traceId");
        assertThat(SnailMdcFields.SPAN_ID).isEqualTo("spanId");
        assertThat(SnailMdcFields.MODULE).isEqualTo(SnailMdcKeys.MODULE);
        assertThat(SnailMdcFields.TENANT_ID).isEqualTo(SnailMdcKeys.TENANT_ID);
        assertThat(SnailMdcFields.LOGICAL_SERVICE).isEqualTo(SnailMdcKeys.LOGICAL_SERVICE);
        assertThat(SnailMdcFields.STAGE).isEqualTo("stage");
    }

    @Test
    void shouldWriteFieldsAndRestorePreviousValuesOnClose() {
        MDC.put(SnailMdcFields.TRACE_ID, "outer-trace");
        MDC.put("unrelated", "keep");

        try (SnailMdcContext.Scope ignored = SnailMdcContext.open(Map.of(
                SnailMdcFields.TRACE_ID, "inner-trace",
                SnailMdcFields.SPAN_ID, "span-1",
                SnailMdcFields.STAGE, "dispatch"))) {
            assertThat(MDC.get(SnailMdcFields.TRACE_ID)).isEqualTo("inner-trace");
            assertThat(MDC.get(SnailMdcFields.SPAN_ID)).isEqualTo("span-1");
            assertThat(MDC.get(SnailMdcFields.STAGE)).isEqualTo("dispatch");
            assertThat(MDC.get("unrelated")).isEqualTo("keep");
        }

        assertThat(MDC.get(SnailMdcFields.TRACE_ID)).isEqualTo("outer-trace");
        assertThat(MDC.get(SnailMdcFields.SPAN_ID)).isNull();
        assertThat(MDC.get(SnailMdcFields.STAGE)).isNull();
        assertThat(MDC.get("unrelated")).isEqualTo("keep");
    }

    @Test
    void shouldOmitBlankValuesByRemovingTheKey() {
        MDC.put(SnailMdcFields.TRACE_ID, "outer-trace");
        MDC.put(SnailMdcFields.STAGE, "outer-stage");
        Map<String, String> fields = new HashMap<>();
        fields.put(SnailMdcFields.TRACE_ID, "   ");
        fields.put(SnailMdcFields.STAGE, null);

        try (SnailMdcContext.Scope ignored = SnailMdcContext.open(fields)) {
            assertThat(MDC.get(SnailMdcFields.TRACE_ID)).isNull();
            assertThat(MDC.get(SnailMdcFields.STAGE)).isNull();
        }

        assertThat(MDC.get(SnailMdcFields.TRACE_ID)).isEqualTo("outer-trace");
        assertThat(MDC.get(SnailMdcFields.STAGE)).isEqualTo("outer-stage");
    }

    @Test
    void shouldBeIdempotentOnRepeatedClose() {
        SnailMdcContext.Scope scope = SnailMdcContext.open(Map.of(SnailMdcFields.SPAN_ID, "span-1"));
        scope.close();
        MDC.put(SnailMdcFields.SPAN_ID, "written-after-close");

        scope.close();

        assertThat(MDC.get(SnailMdcFields.SPAN_ID)).isEqualTo("written-after-close");
    }

    @Test
    void shouldTreatNullOrEmptyFieldsAsNoOpAndSkipBlankKeys() {
        MDC.put(SnailMdcFields.TRACE_ID, "keep-trace");

        try (SnailMdcContext.Scope ignored = SnailMdcContext.open(null);
             SnailMdcContext.Scope second = SnailMdcContext.open(Map.of())) {
            assertThat(MDC.get(SnailMdcFields.TRACE_ID)).isEqualTo("keep-trace");
        }

        Map<String, String> fields = new HashMap<>();
        fields.put(null, "ignored");
        fields.put("  ", "ignored");
        fields.put(SnailMdcFields.MODULE, "order");
        try (SnailMdcContext.Scope ignored = SnailMdcContext.open(fields)) {
            assertThat(MDC.get(SnailMdcFields.MODULE)).isEqualTo("order");
            assertThat(MDC.get(SnailMdcFields.TRACE_ID)).isEqualTo("keep-trace");
        }
        assertThat(MDC.get(SnailMdcFields.MODULE)).isNull();
    }

    @Test
    void shouldRestoreNestedScopesInReverseOrder() {
        try (SnailMdcContext.Scope outer = SnailMdcContext.open(Map.of(SnailMdcFields.STAGE, "outer"))) {
            try (SnailMdcContext.Scope inner = SnailMdcContext.open(Map.of(SnailMdcFields.STAGE, "inner"))) {
                assertThat(MDC.get(SnailMdcFields.STAGE)).isEqualTo("inner");
            }
            assertThat(MDC.get(SnailMdcFields.STAGE)).isEqualTo("outer");
        }
        assertThat(MDC.get(SnailMdcFields.STAGE)).isNull();
    }
}
