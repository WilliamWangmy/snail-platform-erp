package com.snail.erp.approval.starter;

import com.snail.erp.approval.api.client.ApprovalClient;
import com.snail.erp.approval.application.ApprovalInstanceService;
import com.snail.erp.approval.infrastructure.client.ApprovalLocalClientAdapter;
import com.snail.platform.framework.data.DataAutoConfiguration;
import com.snail.platform.framework.data.SnailMybatisAutoConfiguration;
import com.snail.platform.framework.data.mybatis.ModuleMapperDefinition;
import com.snail.platform.framework.i18n.I18nAutoConfiguration;
import com.snail.platform.framework.security.SecurityAutoConfiguration;
import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 审批工作流服务 Starter 自动装配入口。
 */
@AutoConfiguration(after = {DataAutoConfiguration.class, SecurityAutoConfiguration.class,
        I18nAutoConfiguration.class}, before = SnailMybatisAutoConfiguration.class)
@ConditionalOnProperty(prefix = "snail.approval", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableScheduling
@ComponentScan(basePackages = {"com.snail.erp.approval.application", "com.snail.erp.approval.config",
        "com.snail.erp.approval.domain", "com.snail.erp.approval.infrastructure"})
public class ApprovalAutoConfiguration {

    /** 声明审批平台表 Mapper 包，Mapper 内部使用 MyBatis-Plus BaseMapper/QueryWrapper。 */
    @Bean
    public ModuleMapperDefinition approvalModuleMapperDefinition() {
        return new ModuleMapperDefinition(
                "snail-erp-approval",
                List.of("com.snail.erp.approval.infrastructure.persistence.mapper"),
                List.of(),
                List.of());
    }

    /**
     * 本地嵌入模式默认装配：业务方注入 ApprovalClient 时直接进入审批服务层。
     * 远程模式（URL / SERVICE_NAME）下本 Bean 不生效，由 approval-client 自动装配。
     */
    @Bean
    @Primary
    @ConditionalOnProperty(prefix = "snail.approval.integration", name = "mode",
            havingValue = "LOCAL", matchIfMissing = true)
    public ApprovalClient approvalLocalClient(ApprovalInstanceService instances) {
        return new ApprovalLocalClientAdapter(instances);
    }
}
