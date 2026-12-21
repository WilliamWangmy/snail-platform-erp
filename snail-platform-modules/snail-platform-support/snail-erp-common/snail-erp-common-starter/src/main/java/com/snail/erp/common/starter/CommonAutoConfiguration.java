package com.snail.erp.common.starter;

import com.snail.erp.common.api.facade.NumberingFacade;
import com.snail.erp.common.core.application.CommonNumberingFacade;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 通用支撑服务（编号/文件/通知） Starter 自动装配入口。
 *
 * <p>装配链路：JdbcTemplate（由 Spring Boot JDBC 自动配置提供）→
 * 编号服务实现；迁移脚本随 Flyway 自动执行（建 number_sequence 表）。</p>
 */
@AutoConfiguration
@ConditionalOnClass(JdbcTemplate.class)
public class CommonAutoConfiguration {

    /**
     * 注册编号服务，以 {@link NumberingFacade} 契约类型暴露。
     *
     * @param jdbcTemplate JDBC 模板（Spring Boot 自动配置提供的 Bean）
     * @param schema       common 模块归属 Schema，来自装配组合配置
     * @return 契约的进程内实现，调用方只依赖 api 包
     */
    @Bean
    @ConditionalOnMissingBean(NumberingFacade.class)
    public NumberingFacade numberingFacade(
            JdbcTemplate jdbcTemplate,
            @Value("${snail.module.schema.snail-erp-common:}") String schema) {
        // 实现持有 JdbcTemplate，SQL 按 Schema 限定落库
        return new CommonNumberingFacade(jdbcTemplate, schema);
    }
}
