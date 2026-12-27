package com.snail.platform.framework.web.operationlog;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 操作日志自动装配：按 snail.operation-log.enabled 装配切面（默认开启）。
 */
@AutoConfiguration
@EnableConfigurationProperties(OperationLogProperties.class)
@ConditionalOnProperty(prefix = "snail.operation-log", name = "enabled", havingValue = "true", matchIfMissing = true)
public class WebOperationLogAutoConfiguration {

    /**
     * 装配操作日志切面；Sink 与主体提供者均容忍缺失（缺失时降级跳过/记空）。
     *
     * @param sinks Sink 提供者
     * @param principals 操作主体提供者
     * @param properties 配置
     * @return 切面 Bean
     */
    @Bean
    public OperationLogAspect operationLogAspect(ObjectProvider<OperationLogSink> sinks,
                                                 ObjectProvider<OperationLogPrincipalProvider> principals,
                                                 OperationLogProperties properties) {
        return new OperationLogAspect(sinks, principals, properties);
    }
}
