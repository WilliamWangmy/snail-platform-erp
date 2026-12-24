package com.snail.platform.framework.event.context;

import com.snail.platform.framework.event.EventEnvelope;
import java.util.Optional;

/**
 * 可选安全模块适配的租户上下文端口。
 */
public interface EventTenantContext {

    /**
     * 获取当前可信租户。
     *
     * @return 正整数租户标识，缺失时为空
     */
    Optional<Long> currentTenantId();

    /**
     * 为消费显式打开系统身份作用域，调用方必须在处理线程关闭。
     *
     * @param event 持久化信封
     * @return 可关闭的作用域句柄
     */
    Scope openConsumerScope(EventEnvelope<?> event);

    /** 可还原进入前绑定的身份作用域。 */
    @FunctionalInterface
    interface Scope extends AutoCloseable {

        @Override
        void close();
    }
}
