package com.snail.platform.framework.core.context;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 通用上下文传播器。
 *
 * <p>汇总已注册的 {@link ContextSnapshotProvider}，供异步线程池、定时任务、事件消费与远程调用统一捕获、恢复、清理上下文。</p>
 */
public final class ContextPropagator {

    /** 已注册的上下文提供者，支持运行期注册与注销。 */
    private final List<ContextSnapshotProvider> providers = new CopyOnWriteArrayList<>();

    /**
     * 注册上下文提供者。
     *
     * @param provider 上下文提供者，为空时忽略
     */
    public void register(ContextSnapshotProvider provider) {
        if (provider != null) {
            providers.add(provider);
        }
    }

    /**
     * 注销上下文提供者。
     *
     * @param provider 上下文提供者
     */
    public void unregister(ContextSnapshotProvider provider) {
        providers.remove(provider);
    }

    /**
     * 捕获当前线程所有已注册上下文快照。
     *
     * @return 不可变快照
     */
    public Snapshot capture() {
        // 逐个提供者捕获，并记录提供者引用便于恢复时定位
        List<CapturedState> states = new ArrayList<>(providers.size());
        for (ContextSnapshotProvider provider : providers) {
            states.add(new CapturedState(provider, provider.capture()));
        }
        return new Snapshot(List.copyOf(states));
    }

    /**
     * 在目标线程恢复上下文快照。
     *
     * <p>快照为空表示提交线程没有可传播的上下文，此时必须清理目标线程的旧上下文，
     * 防止线程池复用时串用上一个任务的状态。快照非空时会恢复快照中记录的提供者，
     * 并清理当前已注册但未被该快照捕获的提供者旧状态。</p>
     *
     * @param snapshot 之前捕获的快照，可为空；为空时清理全部已注册上下文
     */
    public void restore(Snapshot snapshot) {
        if (snapshot == null) {
            // 空快照也要清理目标线程，避免保留线程池上一任务的状态
            clear();
            return;
        }
        // 按捕获时顺序逐个恢复
        for (CapturedState state : snapshot.states) {
            state.provider().restore(state.state());
        }
        // 清理快照之后新注册的提供者旧值，防止其上下文残留
        for (ContextSnapshotProvider provider : providers) {
            if (!snapshot.contains(provider)) {
                provider.clear();
            }
        }
    }

    /**
     * 清理当前线程所有已注册上下文。
     */
    public void clear() {
        for (ContextSnapshotProvider provider : providers) {
            provider.clear();
        }
    }

    /**
     * 已捕获的上下文快照。
     */
    public static final class Snapshot {

        /** 捕获的状态条目。 */
        private final List<CapturedState> states;

        /**
         * 构造快照。
         *
         * @param states 状态条目
         */
        private Snapshot(List<CapturedState> states) {
            this.states = states;
        }

        /**
         * 判断快照是否包含指定提供者（按引用身份比较）。
         *
         * @param provider 上下文提供者
         * @return 包含时返回 true
         */
        private boolean contains(ContextSnapshotProvider provider) {
            for (CapturedState state : states) {
                if (state.provider() == provider) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * 单个提供者的捕获结果。
     *
     * @param provider 上下文提供者
     * @param state 捕获的状态
     */
    private record CapturedState(ContextSnapshotProvider provider, Object state) {
    }
}
