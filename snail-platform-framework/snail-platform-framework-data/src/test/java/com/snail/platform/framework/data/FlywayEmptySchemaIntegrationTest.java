package com.snail.platform.framework.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import com.snail.platform.framework.data.config.SnailDataProperties;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.migration.FlywayMigrationRegistrar;
import com.snail.platform.framework.data.migration.MigrationResult;
import com.snail.platform.framework.data.schema.ModuleSchemaRegistry;
import java.sql.Connection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 空库首次启动集成测试：验证目标模块 Schema 尚未创建时注册表可完成构造，
 * 启动迁移走原始数据源创建缺失 Schema 并执行脚本，迁移后模块逻辑数据源可正常绑定。
 */
class FlywayEmptySchemaIntegrationTest {

    /** 测试模块标识。 */
    private static final String MODULE = "snail-demo";
    /** 尚未预先创建、由 Flyway 首次启动创建的模块 Schema。 */
    private static final String SCHEMA = "snail_empty_probe";
    /** 测试迁移脚本位置。 */
    private static final String MIGRATIONS = "classpath:db/migration/framework-data-probe";

    /** 持有注册表，测试结束关闭其资源。 */
    private ModuleDataSourceRegistry dataSources;

    /**
     * 验证模块 Schema 缺失时：注册表构造不触发绑定失败，迁移能自动创建 Schema 并执行脚本，
     * 迁移前绑定逻辑数据源会因 Schema 缺失失败，迁移后可通过模块逻辑入口读写新表。
     *
     * @throws Exception 查询数据库失败时抛出
     */
    @Test
    void firstStartupMigrationCreatesMissingModuleSchemaBeforeBinding() throws Exception {
        SnailDataProperties properties = new SnailDataProperties();
        ModuleMetadata metadata = new ModuleMetadata(
                MODULE, "Demo", null, null, null, List.of(SCHEMA), MIGRATIONS);
        DeploymentReport report = new DeploymentReport(
                "demo",
                "none",
                "none",
                List.of(MODULE),
                List.of(metadata),
                List.of(),
                List.of(),
                List.of(),
                List.of(SCHEMA),
                Map.of(MODULE, List.of(SCHEMA)),
                List.of(),
                Set.of(),
                Set.of());
        ModuleSchemaRegistry schemas = new ModuleSchemaRegistry(report, properties);
        JdbcDataSource primary = new JdbcDataSource();
        primary.setURL("jdbc:h2:mem:flyway_empty_" + System.nanoTime()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        primary.setUser("sa");
        dataSources = new ModuleDataSourceRegistry(schemas, properties, primary);
        assertThatThrownBy(() -> dataSources.require(MODULE).jdbcTemplate().queryForObject(
                        "SELECT COUNT(*) FROM probe_item", Long.class))
                .isInstanceOf(Exception.class);

        FlywayMigrationRegistrar registrar = new FlywayMigrationRegistrar(report, properties, schemas, dataSources);
        List<MigrationResult> results = registrar.migrate();

        assertThat(results).hasSize(1);
        assertThat(results.get(0).moduleId()).isEqualTo(MODULE);
        assertThat(results.get(0).schemas()).containsExactly(SCHEMA);
        assertThat(results.get(0).migrationsExecuted()).isEqualTo(1);
        dataSources.require(MODULE).jdbcTemplate().update(
                "INSERT INTO probe_item (id, name) VALUES (?, ?)", 1L, "created");
        assertThat(dataSources.require(MODULE).jdbcTemplate().queryForObject(
                        "SELECT name FROM probe_item WHERE id = ?", String.class, 1L))
                .isEqualTo("created");
        try (Connection connection = dataSources.require(MODULE).dataSource().getConnection()) {
            assertThat(connection.getSchema()).isEqualToIgnoringCase(SCHEMA);
        }
    }

    /**
     * 关闭测试中创建的模块数据源注册表。
     */
    @AfterEach
    void tearDown() {
        if (dataSources != null) {
            dataSources.close();
        }
    }
}
