package com.snail.platform.framework.bootstrap.context;

import com.snail.platform.framework.bootstrap.deployment.DeploymentAutoConfiguration;
import com.snail.platform.framework.core.context.ContextPropagator;
import com.snail.platform.framework.core.context.ContextSnapshotProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * 通用上下文传播自动配置。
 *
 * <p>从容器收集全部 {@link ContextSnapshotProvider} 并注册到唯一的 {@link ContextPropagator}，
 * 避免各能力模块重复创建全局传播器；应用自定义传播器时完整保留其装配。</p>
 */
@AutoConfiguration(after = DeploymentAutoConfiguration.class)
public class ContextPropagationAutoConfiguration {

    /**
     * 创建应用上下文唯一的通用上下文传播器。
     *
     * @param providers 容器内全部上下文快照提供者，可为空
     * @return 已注册全部提供者的传播器
     */
    @Bean
    @ConditionalOnMissingBean(ContextPropagator.class)
    public ContextPropagator contextPropagator(ObjectProvider<ContextSnapshotProvider> providers) {
        ContextPropagator propagator = new ContextPropagator();
        // 按容器声明的顺序收集全部提供者，没有提供者时保留空传播器
        providers.orderedStream().forEach(propagator::register);
        return propagator;
    }
}
