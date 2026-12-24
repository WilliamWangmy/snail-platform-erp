package com.snail.platform.framework.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * 安全显式关闭时的风险告警装配。
 *
 * <p>snail.security.enabled=false 只能由应用显式配置；此时不注册任何安全
 * 过滤链，必须记录风险告警以留存审计痕迹。未配置 enabled 时本装配不生效。</p>
 */
@AutoConfiguration(after = SecurityAutoConfiguration.class)
@ConditionalOnProperty(prefix = "snail.security", name = "enabled", havingValue = "false")
public class SnailSecurityDisabledWarningAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(SnailSecurityDisabledWarningAutoConfiguration.class);

    /**
     * 启动期记录风险告警。
     *
     * @return 告警标记 Bean
     */
    @Bean
    public InitializingBean snailSecurityDisabledWarning() {
        return () -> log.warn(
                "snail.security.enabled=false：应用已显式关闭 Snail 安全自动装配，不会注册 Snail 安全过滤链，"
                        + "也不提供 Snail 认证与授权能力；若类路径仍包含 Spring Boot 安全自动装配，"
                        + "应用可能继续受到 Spring Boot 默认安全配置约束，请确认该行为经过安全评审");
    }
}
