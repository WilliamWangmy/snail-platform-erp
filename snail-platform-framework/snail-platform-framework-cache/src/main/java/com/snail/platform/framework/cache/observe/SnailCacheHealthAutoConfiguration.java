package com.snail.platform.framework.cache.observe;

import com.snail.platform.framework.cache.SnailCacheManager;
import com.snail.platform.framework.cache.autoconfigure.SnailCacheAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;

/**
 * 可选 Actuator 健康项装配；缺类时静默不注册，但不影响缓存本身可用。
 */
@AutoConfiguration(after = SnailCacheAutoConfiguration.class)
@ConditionalOnClass(HealthIndicator.class)
@ConditionalOnBean(name = "snailCacheManager")
@ConditionalOnProperty(prefix = "snail.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SnailCacheHealthAutoConfiguration {

    /**
     * @param manager 已创建的默认缓存管理器
     * @return 低基数健康项
     */
    @Bean
    @ConditionalOnMissingBean(SnailCacheHealthIndicator.class)
    public SnailCacheHealthIndicator snailCacheHealthIndicator(SnailCacheManager manager) {
        return new SnailCacheHealthIndicator(manager);
    }
}
