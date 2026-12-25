package com.snail.platform.hrm.starter;

import com.snail.platform.framework.data.DataAutoConfiguration;
import com.snail.platform.framework.data.SnailMybatisAutoConfiguration;
import com.snail.platform.framework.data.mybatis.ModuleMapperDefinition;
import com.snail.platform.framework.event.config.SnailEventAutoConfiguration;
import com.snail.platform.framework.i18n.I18nAutoConfiguration;
import com.snail.platform.hrm.config.HrmModule;
import com.snail.platform.hrm.config.HrmProperties;
import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;

/**
 * 组织人事系统 Starter 自动装配入口：启用 HRM 配置、扫描模块组件并声明本模块 Mapper 范围。
 */
@AutoConfiguration(after = {DataAutoConfiguration.class, SnailMybatisAutoConfiguration.class,
        I18nAutoConfiguration.class, SnailEventAutoConfiguration.class})
@EnableConfigurationProperties(HrmProperties.class)
@ComponentScan(basePackages = {"com.snail.platform.hrm.application", "com.snail.platform.hrm.config",
        "com.snail.platform.hrm.infrastructure"})
public class HrmAutoConfiguration {

    /**
     * 声明 HRM 模块的 Mapper 包与 XML 位置；AUTO 配置不自行创建数据源或事务管理器。
     *
     * @return Mapper 注册定义
     */
    @Bean
    public ModuleMapperDefinition hrmModuleMapperDefinition() {
        return new ModuleMapperDefinition(
                HrmModule.MODULE_ID,
                List.of("com.snail.platform.hrm.infrastructure.persistence.mapper"),
                List.of("classpath*:mapper/hrm/**/*.xml"),
                List.of());
    }
}
