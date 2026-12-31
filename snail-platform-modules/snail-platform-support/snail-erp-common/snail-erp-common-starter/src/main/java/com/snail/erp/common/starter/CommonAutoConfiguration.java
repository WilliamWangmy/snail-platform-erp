package com.snail.erp.common.starter;

import com.snail.erp.common.api.client.FileClient;
import com.snail.erp.common.api.client.IdClient;
import com.snail.erp.common.api.client.NotificationClient;
import com.snail.erp.common.application.file.FileApplicationService;
import com.snail.erp.common.application.id.IdService;
import com.snail.erp.common.application.notify.NotificationApplicationService;
import com.snail.erp.common.config.CommonModule;
import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.infrastructure.client.FileLocalClientAdapter;
import com.snail.erp.common.infrastructure.client.IdLocalClientAdapter;
import com.snail.erp.common.infrastructure.client.NotificationLocalClientAdapter;
import com.snail.platform.framework.data.DataAutoConfiguration;
import com.snail.platform.framework.data.SnailMybatisAutoConfiguration;
import com.snail.platform.framework.data.mybatis.ModuleMapperDefinition;
import com.snail.platform.framework.event.config.SnailEventAutoConfiguration;
import com.snail.platform.framework.i18n.I18nAutoConfiguration;
import com.snail.platform.framework.security.SecurityAutoConfiguration;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

/**
 * common 模块 Starter 自动装配入口：启用配置属性、扫描 common 组件并声明本模块 Mapper 范围。
 *
 * <p>装配顺序排在 Data/Mybatis/Security/I18n/Event 之后，保证模块数据源、
 * 安全链、事件资源均已就绪；不自行创建数据源或事务管理器。</p>
 */
@AutoConfiguration(after = {DataAutoConfiguration.class, SnailMybatisAutoConfiguration.class,
        SecurityAutoConfiguration.class, I18nAutoConfiguration.class, SnailEventAutoConfiguration.class})
@EnableConfigurationProperties(CommonProperties.class)
@ComponentScan(basePackages = {"com.snail.erp.common.application", "com.snail.erp.common.config",
        "com.snail.erp.common.infrastructure"})
@Import(CommonSchedulingConfiguration.class)
public class CommonAutoConfiguration {

    /**
     * 声明 common 模块的 Mapper 包与 XML 位置。
     *
     * @return Mapper 注册定义
     */
    @Bean
    public ModuleMapperDefinition commonModuleMapperDefinition() {
        return new ModuleMapperDefinition(
                CommonModule.MODULE_ID,
                List.of("com.snail.erp.common.infrastructure.persistence.mapper"),
                List.of("classpath*:mapper/common/**/*.xml"),
                List.of());
    }

    /**
     * 本地调用模式的文件业务客户端：直接委托同进程应用服务，不经过 HTTP。
     *
     * @param fileApplicationService 文件应用服务
     * @return 文件业务客户端
     */
    @Bean
    @ConditionalOnProperty(prefix = "snail.common.integration", name = "mode",
            havingValue = "LOCAL", matchIfMissing = true)
    @ConditionalOnMissingBean(FileClient.class)
    public FileClient commonFileLocalClient(FileApplicationService fileApplicationService) {
        return new FileLocalClientAdapter(fileApplicationService);
    }

    /**
     * 本地调用模式的取号业务客户端。
     *
     * @param idService 编号应用服务
     * @return 取号业务客户端
     */
    @Bean
    @ConditionalOnProperty(prefix = "snail.common.integration", name = "mode",
            havingValue = "LOCAL", matchIfMissing = true)
    @ConditionalOnMissingBean(IdClient.class)
    public IdClient commonIdLocalClient(IdService idService) {
        return new IdLocalClientAdapter(idService);
    }

    /**
     * 本地调用模式的通知业务客户端。
     *
     * @param notificationApplicationService 通知应用服务
     * @return 通知业务客户端
     */
    @Bean
    @ConditionalOnProperty(prefix = "snail.common.integration", name = "mode",
            havingValue = "LOCAL", matchIfMissing = true)
    @ConditionalOnMissingBean(NotificationClient.class)
    public NotificationClient commonNotificationLocalClient(
            NotificationApplicationService notificationApplicationService) {
        return new NotificationLocalClientAdapter(notificationApplicationService);
    }
}
