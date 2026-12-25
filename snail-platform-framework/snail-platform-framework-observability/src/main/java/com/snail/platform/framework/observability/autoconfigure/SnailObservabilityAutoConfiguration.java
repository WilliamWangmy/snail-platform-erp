package com.snail.platform.framework.observability.autoconfigure;

import com.snail.platform.framework.observability.config.SnailObservabilityProperties;
import com.snail.platform.framework.observability.logging.SensitiveDataMasker;
import com.snail.platform.framework.observability.logging.SensitiveKeyProvider;
import com.snail.platform.framework.observability.trace.SnailTraceBridge;
import com.snail.platform.framework.observability.trace.TraceContextSnapshotProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 可观测性核心薄装配：绑定配置，并注册脱敏入口、traceId 桥接与 core 上下文快照提供者。
 *
 * <p>总开关关闭时整组装配退出；所有 Bean 均让位于用户自定义实现，不创建官方注册表或追踪组件。</p>
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = SnailObservabilityProperties.PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(SnailObservabilityProperties.class)
public class SnailObservabilityAutoConfiguration {

    /** 官方 Micrometer Tracer 的类名；只以字符串探测，避免引入 tracing 制品的编译期依赖。 */
    private static final String MICROMETER_TRACER_CLASS = "io.micrometer.tracing.Tracer";

    /**
     * 注册脱敏入口，合并业务声明的扩展敏感键；用户已有同类型 Bean 时不覆盖。
     *
     * @param properties 已绑定配置
     * @param sensitiveKeyProviders 业务扩展敏感键提供者
     * @return 可复用的脱敏入口
     */
    @Bean
    @ConditionalOnMissingBean
    public SensitiveDataMasker snailSensitiveDataMasker(SnailObservabilityProperties properties,
                                                        ObjectProvider<SensitiveKeyProvider> sensitiveKeyProviders) {
        List<String> extraKeys = new ArrayList<>();
        sensitiveKeyProviders.orderedStream().forEach(provider -> {
            Collection<String> keys = provider.sensitiveKeys();
            if (keys != null) {
                extraKeys.addAll(keys);
            }
        });
        return new SensitiveDataMasker(properties.getLogging().isMaskEnabled(), extraKeys);
    }

    /**
     * 注册 traceId 桥接；发现官方 Tracer Bean 时优先读取，否则回落 core 或 OpenTelemetry 静态上下文。
     *
     * @param context 用于可选探测官方 Tracer Bean 的应用上下文
     * @return traceId 统一入口
     */
    @Bean
    @ConditionalOnMissingBean
    public SnailTraceBridge snailTraceBridge(ApplicationContext context) {
        return SnailTraceBridge.forTracer(findOfficialTracer(context));
    }

    /**
     * 注册 core traceId 的上下文快照提供者，接入既有 ContextPropagator，不新建线程本地存储。
     *
     * @return core traceId 快照提供者
     */
    @Bean
    @ConditionalOnMissingBean
    public TraceContextSnapshotProvider snailTraceContextSnapshotProvider() {
        return new TraceContextSnapshotProvider();
    }

    /**
     * 反射查找可选官方 Tracer Bean；类缺失、无 Bean、多个候选或初始化失败都按未接入官方追踪处理。
     */
    private static Object findOfficialTracer(ApplicationContext context) {
        try {
            ClassLoader classLoader = context.getClassLoader();
            if (classLoader == null) {
                classLoader = SnailObservabilityAutoConfiguration.class.getClassLoader();
            }
            Class<?> tracerType = Class.forName(MICROMETER_TRACER_CLASS, false, classLoader);
            return context.getBeanProvider(tracerType).getIfUnique();
        } catch (ClassNotFoundException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }
}
