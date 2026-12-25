package com.snail.platform.framework.observability.trace;

import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.observability.logging.SnailMdcFields;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.assertj.core.api.Assertions.assertThat;

class SnailTraceBridgeTest {

    @AfterEach
    void clearContext() {
        TraceContext.clear();
        MDC.clear();
    }

    @Test
    void shouldFallBackToCoreTraceContextWithoutOfficialSpan() {
        SnailTraceBridge bridge = new SnailTraceBridge(() -> null);

        assertThat(bridge.currentTraceId()).isNull();
        assertThat(bridge.currentSpanId()).isNull();
        assertThat(bridge.hasOfficialSpan()).isFalse();

        TraceContext.set("core-trace-0001");
        assertThat(bridge.currentTraceId()).isEqualTo("core-trace-0001");
        assertThat(bridge.currentSpanId()).isNull();
        assertThat(bridge.hasOfficialSpan()).isFalse();
    }

    @Test
    void shouldPreferOfficialTraceIdAndSpanIdWithoutNewThreadLocal() {
        TraceContext.set("core-trace-0001");
        MDC.put(SnailMdcFields.SPAN_ID, "mdc-span-kept");
        SnailTraceBridge bridge = new SnailTraceBridge(() -> new OfficialSpan("official-trace-0001", "official-span-0001"));

        assertThat(bridge.hasOfficialSpan()).isTrue();
        assertThat(bridge.currentTraceId()).isEqualTo("official-trace-0001");
        assertThat(bridge.currentSpanId()).isEqualTo("official-span-0001");
        assertThat(MDC.get(SnailMdcFields.TRACE_ID)).isEqualTo("core-trace-0001");
        assertThat(MDC.get(SnailMdcFields.SPAN_ID)).isEqualTo("mdc-span-kept");
    }

    @Test
    void shouldIgnoreOfficialSpanWithoutTraceIdAndTreatBlankAsAbsent() {
        TraceContext.set("core-trace-0001");

        assertThat(new SnailTraceBridge(() -> new OfficialSpan("  ", "span-only")).currentTraceId())
                .isEqualTo("core-trace-0001");
        assertThat(new SnailTraceBridge(() -> new OfficialSpan("  ", "span-only")).hasOfficialSpan()).isFalse();
        assertThat(new SnailTraceBridge(() -> new OfficialSpan("  ", "span-only")).currentSpanId()).isNull();
        assertThat(new SnailTraceBridge(() -> new OfficialSpan("trace-1", " ")).currentSpanId()).isNull();
        assertThat(new SnailTraceBridge(() -> new OfficialSpan(" ", " ")).currentTraceId()).isEqualTo("core-trace-0001");
    }

    @Test
    void shouldTreatProbeFailureAsNoOfficialSpan() {
        SnailTraceBridge bridge = new SnailTraceBridge(() -> {
            throw new IllegalStateException("probe failed");
        });
        TraceContext.set("core-trace-0001");

        assertThat(bridge.currentTraceId()).isEqualTo("core-trace-0001");
        assertThat(bridge.hasOfficialSpan()).isFalse();
    }

    @Test
    void shouldSyncAndClearTheCoreTraceContext() {
        TraceContext.set("core-old-0001");
        SnailTraceBridge official = new SnailTraceBridge(() -> new OfficialSpan("official-trace-0001", "official-span-0001"));

        assertThat(official.syncToCore()).isEqualTo("official-trace-0001");
        assertThat(TraceContext.get()).isEqualTo("official-trace-0001");
        assertThat(MDC.get(SnailMdcFields.TRACE_ID)).isEqualTo("official-trace-0001");

        SnailTraceBridge fallback = new SnailTraceBridge(() -> null);
        assertThat(fallback.syncToCore()).isEqualTo("official-trace-0001");
        official.syncToCore();
        official.clear();
        assertThat(TraceContext.get()).isNull();
        assertThat(MDC.get(SnailMdcFields.TRACE_ID)).isNull();
        assertThat(official.currentTraceId()).isEqualTo("official-trace-0001");
        assertThat(official.syncToCore()).isEqualTo("official-trace-0001");
        assertThat(fallback.syncToCore()).isEqualTo("official-trace-0001");
        fallback.clear();
        assertThat(fallback.currentTraceId()).isNull();
        assertThat(fallback.syncToCore()).isNull();
    }

    @Test
    void shouldDetectMicrometerTracerWithoutPublicThirdPartySignature() {
        final class FakeSpan {
            public String traceId() {
                return "micrometer-trace-0001";
            }

            public String spanId() {
                return "micrometer-span-0001";
            }
        }
        final class FakeTracer {
            public FakeSpan currentSpan() {
                return new FakeSpan();
            }
        }

        SnailTraceBridge bridge = SnailTraceBridge.forTracer(new FakeTracer());

        assertThat(bridge.currentTraceId()).isEqualTo("micrometer-trace-0001");
        assertThat(bridge.currentSpanId()).isEqualTo("micrometer-span-0001");
        assertThat(bridge.hasOfficialSpan()).isTrue();
        assertThat(SnailTraceBridge.forTracer(null)).isNotNull();
        assertThat(SnailTraceBridge.forTracer("not-a-tracer").hasOfficialSpan()).isFalse();
        assertThat(SnailTraceBridge.forTracer(new Object()).currentTraceId()).isNull();
    }

    @Test
    void shouldTolerateNullSpanFromTracer() {
        final class NullSpanTracer {
            public Object currentSpan() {
                return null;
            }
        }
        TraceContext.set("core-trace-0001");

        SnailTraceBridge bridge = SnailTraceBridge.forTracer(new NullSpanTracer());

        assertThat(bridge.hasOfficialSpan()).isFalse();
        assertThat(bridge.currentTraceId()).isEqualTo("core-trace-0001");
    }
}
