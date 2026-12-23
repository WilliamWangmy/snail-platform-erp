package com.snail.platform.framework.data.datasource;

import java.util.Objects;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 单个模块的逻辑数据访问门面。所有入口均绑定同一个模块 Schema 包装数据源，引用在构造后不再变化。
 */
public final class ModuleDataAccess {

    /** 所属模块 id。 */
    private final String moduleId;
    /** 已绑定模块 Schema 的逻辑数据源。 */
    private final DataSource dataSource;
    /** 通过逻辑数据源执行 SQL 的 JdbcTemplate。 */
    private final JdbcTemplate jdbcTemplate;
    /** 只管理逻辑数据源连接的事务管理器。 */
    private final PlatformTransactionManager transactionManager;

    /**
     * 创建单个模块的逻辑数据访问门面。
     *
     * @param moduleId 模块 id，非空
     * @param dataSource 绑定模块 Schema 的逻辑数据源，非空
     * @param jdbcTemplate 使用该逻辑数据源的 JdbcTemplate，非空
     * @param transactionManager 使用该逻辑数据源的事务管理器，非空
     * @throws NullPointerException 任一参数为 {@code null} 时
     */
    ModuleDataAccess(
            String moduleId,
            DataSource dataSource,
            JdbcTemplate jdbcTemplate,
            PlatformTransactionManager transactionManager) {
        this.moduleId = Objects.requireNonNull(moduleId, "moduleId");
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
        this.transactionManager = Objects.requireNonNull(transactionManager, "transactionManager");
    }

    /**
     * 获取模块 id。
     *
     * @return 模块 id
     */
    public String moduleId() {
        return moduleId;
    }

    /**
     * 获取绑定本模块 Schema 的逻辑数据源。
     *
     * @return 本模块的逻辑数据源
     */
    public DataSource dataSource() {
        return dataSource;
    }

    /**
     * 获取绑定本模块数据源的 JdbcTemplate。
     *
     * @return 本模块的 JdbcTemplate
     */
    public JdbcTemplate jdbcTemplate() {
        return jdbcTemplate;
    }

    /**
     * 获取只管理本模块数据源的事务管理器。
     *
     * @return 本模块的事务管理器
     */
    public PlatformTransactionManager transactionManager() {
        return transactionManager;
    }
}
