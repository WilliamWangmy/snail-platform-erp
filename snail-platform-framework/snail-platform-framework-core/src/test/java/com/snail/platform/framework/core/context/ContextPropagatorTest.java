package com.snail.platform.framework.core.context;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 通用上下文传播器测试。
 */
class ContextPropagatorTest {

    @Test
    void shouldRestoreCapturedContext() {
        StubProvider provider = new StubProvider();
        ContextPropagator propagator = new ContextPropagator();
        propagator.register(provider);
        provider.value = "submit-thread";

        ContextPropagator.Snapshot snapshot = propagator.capture();
        provider.value = "worker-thread-stale";
        propagator.restore(snapshot);

        assertThat(provider.value).isEqualTo("submit-thread");
    }

    @Test
    void shouldClearStaleContextWhenRestoringNullSnapshot() {
        StubProvider first = new StubProvider();
        first.value = "first-stale";
        StubProvider second = new StubProvider();
        second.value = "second-stale";
        ContextPropagator propagator = new ContextPropagator();
        propagator.register(first);
        propagator.register(second);

        propagator.restore(null);

        assertThat(first.value).isNull();
        assertThat(second.value).isNull();
        assertThat(first.clearCount).isEqualTo(1);
        assertThat(second.clearCount).isEqualTo(1);
    }

    @Test
    void shouldClearStaleContextOfProviderRegisteredAfterSnapshotWasCaptured() {
        StubProvider captured = new StubProvider();
        captured.value = "submit-thread";
        ContextPropagator propagator = new ContextPropagator();
        propagator.register(captured);
        ContextPropagator.Snapshot snapshot = propagator.capture();

        StubProvider late = new StubProvider();
        late.value = "worker-thread-stale";
        propagator.register(late);
        captured.value = "worker-thread-stale";

        propagator.restore(snapshot);

        assertThat(captured.value).isEqualTo("submit-thread");
        assertThat(captured.clearCount).isZero();
        assertThat(late.value).isNull();
        assertThat(late.clearCount).isEqualTo(1);
    }

    /**
     * 以字符串保存上下文的最小测试提供者。
     */
    private static final class StubProvider implements ContextSnapshotProvider {

        /** 当前测试上下文值。 */
        private Object value;

        /** 清理调用次数。 */
        private int clearCount;

        /**
         * 获取提供者名称。
         *
         * @return 固定测试名称
         */
        @Override
        public String name() {
            return "stub";
        }

        /**
         * 捕获当前上下文值。
         *
         * @return 当前值，可为空
         */
        @Override
        public Object capture() {
            return value;
        }

        /**
         * 恢复上下文值。
         *
         * @param snapshot 捕获值
         */
        @Override
        public void restore(Object snapshot) {
            value = snapshot;
        }

        /**
         * 清理当前上下文值并记录调用次数。
         */
        @Override
        public void clear() {
            value = null;
            clearCount++;
        }
    }
}
