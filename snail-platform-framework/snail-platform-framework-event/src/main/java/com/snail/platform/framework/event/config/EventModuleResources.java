package com.snail.platform.framework.event.config;

import java.util.Objects;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 单个业务模块绑定到事件模块的数据资源。
 *
 * <p>所有 SQL 与事务都使用同一个模块逻辑数据源，不访问容器默认主数据源。</p>
 */
public record EventModuleResources(
        String moduleId,
        DataSource dataSource,
        JdbcTemplate jdbcTemplate,
        PlatformTransactionManager transactionManager) {

    /** 校验模块资源完整且模块标识长度符合数据库列约束。 */
    public EventModuleResources {
        Objects.requireNonNull(moduleId, "moduleId");
        Objects.requireNonNull(dataSource, "dataSource");
        Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
        Objects.requireNonNull(transactionManager, "transactionManager");
        if (moduleId.isBlank() || moduleId.length() > 64) {
            throw new IllegalArgumentException("moduleId must be non-blank and at most 64 characters");
        }
        if (jdbcTemplate.getDataSource() != dataSource) {
            throw new IllegalArgumentException("jdbcTemplate must use the module dataSource");
        }
    }
}
