package com.snail.erp.approval.starter;

import com.snail.platform.framework.data.DataAutoConfiguration;
import com.snail.platform.framework.data.SnailMybatisAutoConfiguration;
import com.snail.platform.framework.i18n.I18nAutoConfiguration;
import com.snail.platform.framework.security.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 审批工作流服务 Starter 自动装配入口。
 */
@AutoConfiguration(after = {DataAutoConfiguration.class, SnailMybatisAutoConfiguration.class,
        SecurityAutoConfiguration.class, I18nAutoConfiguration.class})
@ConditionalOnProperty(prefix = "snail.approval", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableScheduling
@ComponentScan(basePackages = {"com.snail.erp.approval.application", "com.snail.erp.approval.config",
        "com.snail.erp.approval.domain", "com.snail.erp.approval.infrastructure"})
public class ApprovalAutoConfiguration {
}
