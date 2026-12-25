package com.snail.platform.framework.observability.trace;

import com.snail.platform.framework.core.context.ContextPropagator;
import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.observability.logging.SnailMdcFields;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class TraceContextSnapshotProviderTest {

    @AfterEach
    void clearContext() {
        TraceContext.clear();
        MDC.clear();
    }

    @Test
    void shouldExposeProviderNameAndHandleNonTextSnapshots() {
        TraceContextSnapshotProvider provider = new TraceContextSnapshotProvider();

        assertThat(provider.name()).isEqualTo("traceContext");
        TraceContext.set("trace-original");
        Object snapshot = provider.capture();
        assertThat(snapshot).isEqualTo(TraceContext.get());

        provider.clear();
        assertThat(TraceContext.get()).isNull();
        provider.restore(snapshot);
        assertThat(TraceContext.get()).isEqualTo("trace-original");
        provider.restore(12345);
        assertThat(TraceContext.get()).isNull();
    }

    @Test
    void shouldPropagateTraceThroughCorePropagatorAcrossExecutorThread() throws Exception {
        ContextPropagator propagator = new ContextPropagator();
        propagator.register(new TraceContextSnapshotProvider());
        TraceContext.set("trace-async-0001");
        ContextPropagator.Snapshot snapshot = propagator.capture();

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<String> propagated = executor.submit(() -> {
                TraceContext.set("trace-worker-old");
                propagator.restore(snapshot);
                return TraceContext.get() + "|" + MDC.get(SnailMdcFields.TRACE_ID);
            });
            assertThat(propagated.get()).isEqualTo("trace-async-0001|trace-async-0001");

            Future<String> cleared = executor.submit(() -> {
                propagator.restore(null);
                return TraceContext.get() + "|" + MDC.get(SnailMdcFields.TRACE_ID);
            });
            assertThat(cleared.get()).isEqualTo("null|null");
        } finally {
            executor.shutdownNow();
        }
    }
}
