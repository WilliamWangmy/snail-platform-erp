package com.snail.erp.common.starter;

import com.snail.erp.common.config.CommonModule;
import com.snail.erp.common.config.CommonProperties;
import com.snail.platform.framework.data.DataAutoConfiguration;
import com.snail.platform.framework.data.SnailMybatisAutoConfiguration;
import com.snail.platform.framework.data.mybatis.ModuleMapperDefinition;
import com.snail.platform.framework.event.config.SnailEventAutoConfiguration;
import com.snail.platform.framework.i18n.I18nAutoConfiguration;
import com.snail.platform.framework.security.SecurityAutoConfiguration;
import java.util.List;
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
}
