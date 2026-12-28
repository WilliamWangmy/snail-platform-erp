package com.snail.platform.framework.data.migration;

import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import com.snail.platform.framework.data.config.SnailDataProperties;
import com.snail.platform.framework.data.datasource.ModuleDataAccess;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.schema.ModuleSchemaRegistry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 按启用模块顺序接管 Flyway 启动迁移；任一模块失败立即终止并保留可定位的原始原因。
 */
public final class FlywayMigrationRegistrar {

    /** 记录迁移跳过、完成及摘要信息的日志器。 */
    private static final Logger LOG = LoggerFactory.getLogger(FlywayMigrationRegistrar.class);
    /** 各模块 Flyway 迁移使用的固定历史表名。 */
    private static final String HISTORY_TABLE = "flyway_schema_history";

    /** 提供启用模块顺序与模块迁移配置的部署报告。 */
    private final DeploymentReport report;
    /** 提供 Flyway 开关与迁移锁重试配置的 snail.data 属性。 */
    private final SnailDataProperties properties;
    /** 提供各启用模块生效 Schema 的注册表。 */
    private final ModuleSchemaRegistry schemas;
    /** 提供各模块逻辑数据源访问入口的注册表。 */
    private final ModuleDataSourceRegistry dataSources;
    /** 模块 id 到部署元数据的有序索引，构造时由部署报告建立。 */
    private final Map<String, ModuleMetadata> metadataById;

    /**
     * 创建迁移执行器。构造阶段不执行数据库迁移。
     *
     * @param report 部署报告
     * @param properties snail.data 配置
     * @param schemas 已校验的 Schema 注册表
     * @param dataSources 模块数据源注册表
     * @throws NullPointerException {@code report} 或其模块元数据为 {@code null} 时
     */
    public FlywayMigrationRegistrar(
            DeploymentReport report,
            SnailDataProperties properties,
            ModuleSchemaRegistry schemas,
            ModuleDataSourceRegistry dataSources) {
        this.report = report;
        this.properties = properties;
        this.schemas = schemas;
        this.dataSources = dataSources;
        this.metadataById = new LinkedHashMap<>();
        for (ModuleMetadata metadata : report.modules()) {
            // 按模块 id 建立索引，供后续按启用顺序查找迁移配置。
            metadataById.put(metadata.id(), metadata);
        }
    }

    /**
     * 执行本次启动迁移；关闭开关时不发现脚本、不创建 Flyway 实例、不创建空 Schema。
     *
     * @return 实际执行的模块迁移摘要，按模块顺序排列
     * @throws IllegalArgumentException 模块缺少生效 Schema 或数据源访问入口时
     * @throws IllegalStateException 模块迁移位置为空或 Flyway 迁移失败时
     */
    public List<MigrationResult> migrate() {
        if (!properties.isFlywayEnabled()) {
            // 关闭后直接返回，不读取模块迁移配置、不连接或创建 Schema。
            LOG.info("snail-data migration skipped: snail.data.flyway-enabled=false");
            return List.of();
        }
        List<MigrationResult> results = new ArrayList<>();
        for (String moduleId : report.enabledModuleIds()) {
            ModuleMetadata metadata = metadataById.get(moduleId);
            if (metadata == null || metadata.migrations() == null || metadata.migrations().isBlank()) {
                // 未配置迁移位置的模块跳过；空白字符串视同未配置。
                continue;
            }
            if (!schemas.hasSchema(moduleId)) {
                // 无生效 Schema 的模块不创建 Flyway 实例，也不创建空 Schema。
                continue;
            }
            // 迁移失败时异常直接抛出，后续模块不再执行。
            results.add(migrateModule(moduleId, metadata));
        }
        return List.copyOf(results);
    }

    /**
     * 执行单个模块的 Flyway 迁移并生成摘要。
     *
     * @param moduleId 已启用且配置了迁移位置的模块 id
     * @param metadata 该模块的部署元数据，迁移位置为逗号分隔字符串
     * @return 本次模块迁移摘要
     * @throws IllegalArgumentException 模块缺少生效 Schema 或数据源访问入口时
     * @throws IllegalStateException 拆分后的迁移位置为空，或 Flyway 迁移失败时
     */
    private MigrationResult migrateModule(String moduleId, ModuleMetadata metadata) {
        List<String> effectiveSchemas = schemas.requireSchemas(moduleId);
        String primary = schemas.requirePrimarySchema(moduleId);
        List<String> locations = Arrays.stream(metadata.migrations().split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
        if (locations.isEmpty()) {
            // 配置值可能仅由逗号和空白组成（isBlank 为 false），此时必须报错而非静默跳过。
            throw new IllegalStateException("Migration failed for module " + moduleId + ": empty migration locations");
        }
        ModuleDataAccess access = dataSources.require(moduleId);
        long started = System.nanoTime();
        try {
            // 迁移使用未绑定目标 Schema 的原始数据源，空库首次启动时才能先建 Schema 再迁移；
            // Flyway 会按 schemas 创建缺失 Schema，运行期读写仍走绑定 Schema 的模块逻辑数据源。
            var configuration = Flyway.configure()
                    .dataSource(dataSources.migrationDataSource(moduleId))
                    .locations(locations.toArray(String[]::new))
                    .schemas(effectiveSchemas.toArray(String[]::new))
                    .defaultSchema(primary)
                    .createSchemas(true)
                    .validateOnMigrate(true)
                    .outOfOrder(false)
                    // 禁止自动 baseline，避免把没有历史表的非空 Schema 静默当作基线。
                    .baselineOnMigrate(false)
                    // 启动迁移一律禁用 clean，避免误清库。
                    .cleanDisabled(true)
                    // 配置的迁移位置缺失时直接失败，不静默忽略。
                    .failOnMissingLocations(true)
                    .table(HISTORY_TABLE);
            Integer retry = properties.getMigration().getLockRetryCount();
            if (retry != null) {
                // 仅在显式配置时覆盖锁重试次数；null 分支保留 Flyway 默认值。
                configuration = configuration.lockRetryCount(retry);
            }
            MigrateResult result = configuration.load().migrate();
            // 纳秒差按整数除法截断为毫秒。
            long durationMillis = (System.nanoTime() - started) / 1_000_000L;
            MigrationResult summary = new MigrationResult(
                    moduleId,
                    effectiveSchemas,
                    locations,
                    result.migrationsExecuted,
                    durationMillis);
            LOG.info(
                    "snail-data migration completed module={} schemas={} locations={} scripts={} durationMs={}",
                    moduleId,
                    effectiveSchemas,
                    locations,
                    result.migrationsExecuted,
                    durationMillis);
            return summary;
        } catch (RuntimeException failure) {
            // 顶层消息带上模块、Schema 与迁移位置以便定位，并脱敏 JDBC URL；原始异常保留为 cause。
            throw new IllegalStateException(
                    "Flyway migration failed for module=" + moduleId + ", schemas=" + effectiveSchemas
                            + ", locations=" + locations + ": " + safeMessage(failure),
                    failure);
        }
    }

    /**
     * 提取失败原因并脱敏常见的 JDBC URL 片段。
     * 仅替换 {@code jdbc:} 后至少一个连续非空白字符为 {@code jdbc:<redacted>}，不保证屏蔽其他格式的敏感信息。
     *
     * @param failure 原始异常，非空
     * @return 异常消息；消息为 {@code null} 时返回异常简单类名
     * @throws NullPointerException {@code failure} 为 {@code null} 时
     */
    private String safeMessage(Throwable failure) {
        String message = failure.getMessage();
        if (message == null) {
            return failure.getClass().getSimpleName();
        }
        // 常见驱动错误可能回显 URL；不把可能带凭据的整段连接串写入错误文本。
        return message.replaceAll("jdbc:[^\\s]+", "jdbc:<redacted>");
    }
}
