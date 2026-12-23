package com.snail.platform.framework.data.observability;

import static org.assertj.core.api.Assertions.assertThat;

import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import com.snail.platform.framework.data.config.SnailDataProperties;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.schema.ModuleSchemaRegistry;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.micrometer.core.instrument.FunctionTimer;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.sql.Connection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * 数据源可观测性集成测试：验证模块级健康状态、Micrometer 指标绑定，以及缺少 Micrometer 时的自动装配回退。
 */
class DataObservabilityIntegrationTest {

    /** 测试模块标识。 */
    private static final String MODULE = "snail-demo";
    /** 测试模块使用的 Schema。 */
    private static final String SCHEMA = "snail_demo";
    /** 测试用 Hikari 连接池名称，用于校验指标标签。 */
    private static final String POOL = "snail-observability-test";

    /** 每个用例独占的 Hikari 主数据源，测试结束关闭。 */
    private HikariDataSource primary;
    /** 以共享模式持有主数据源的模块数据源注册表。 */
    private ModuleDataSourceRegistry dataSources;

    /**
     * 为每个用例创建唯一的 H2 内存库、单模块部署报告及最大连接数为 3 的 Hikari 数据源，
     * 初始化 Schema 后完成模块数据源注册。
     *
     * @throws Exception 创建 Schema 失败时抛出
     */
    @BeforeEach
    void setUp() throws Exception {
        // 使用默认数据属性，并声明仅包含当前模块的单体部署报告。
        SnailDataProperties properties = new SnailDataProperties();
        ModuleMetadata metadata = new ModuleMetadata(
                MODULE, "Demo", null, null, null, List.of(SCHEMA), null);
        DeploymentReport report = new DeploymentReport(
                "demo",
                "monolith",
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
        // 固定连接池名、最大连接数与独立 H2 库，既隔离用例又便于按标签断言指标。
        HikariConfig config = new HikariConfig();
        config.setPoolName(POOL);
        config.setJdbcUrl("jdbc:h2:mem:observability_" + System.nanoTime()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        config.setUsername("sa");
        config.setMaximumPoolSize(3);
        primary = new HikariDataSource(config);
        // 建 Schema 会借出并归还一个连接，连接池随之启动并形成借出计数基线。
        try (Connection connection = primary.getConnection();
                var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA IF NOT EXISTS " + SCHEMA);
        }
        // 主数据源以共享模式注册，模块入口复用它并生成对应连接池快照。
        dataSources = new ModuleDataSourceRegistry(schemas, properties, primary);
    }

    /**
     * 先关闭模块数据源注册表，再显式关闭 Hikari 主数据源，释放本用例的连接池资源。
     */
    @AfterEach
    void tearDown() {
        // 初始化中途失败时字段可能为空，逐项判空后关闭。
        // 注册表只关闭其自有的池，共享的主数据源需在这里单独关闭。
        if (dataSources != null) {
            dataSources.close();
        }
        if (primary != null) {
            primary.close();
        }
    }

    /**
     * 验证自动装配在具备数据源注册表和 Micrometer 时注册模块级健康检查器与指标绑定器：
     * 健康状态按模块上报 UP，手动绑定后的 gauge 与 FunctionTimer 实时反映连接借还，超时计数为 0。
     */
    @Test
    void autoConfigurationRegistersModuleScopedHealthAndMetrics() {
        // 使用进程内 SimpleMeterRegistry 承载绑定后的指标并断言标签与数值。
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        // 仅运行可观测性自动装配，并注入共享注册表与测试指标注册表。
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SnailDataObservabilityAutoConfiguration.class))
                .withBean(ModuleDataSourceRegistry.class, () -> dataSources)
                .withBean(SimpleMeterRegistry.class, () -> meterRegistry)
                .run(context -> {
                    // 上下文应正常启动，两个观测 Bean 各注册一个。
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(SnailDataSourceHealthIndicator.class);
                    assertThat(context).hasSingleBean(SnailDataPoolMetricsBinder.class);
                    // 测试上下文不会自动触发 MeterBinder 绑定，这里手动调用 bindTo。
                    context.getBean(SnailDataPoolMetricsBinder.class).bindTo(meterRegistry);

                    // 底层 Hikari 池可连通，健康状态应为 UP 且只按模块 id 报告状态。
                    Health health = context.getBean(SnailDataSourceHealthIndicator.class).health();
                    assertThat(health.getStatus().getCode()).isEqualTo("UP");
                    assertThat(health.getDetails())
                            .containsEntry("modules", Map.of(MODULE, "UP"));

                    // 按 module、pool、mode 标签定位本模块的活跃连接 gauge 与成功借出 FunctionTimer。
                    Gauge active = meterRegistry
                            .find("snail.data.pool.connections.active")
                            .tags("module", MODULE, "pool", POOL, "mode", "shared")
                            .gauge();
                    assertThat(active).isNotNull();
                    FunctionTimer acquisition = meterRegistry
                            .find("snail.data.pool.connections.acquire")
                            .tags("module", MODULE, "pool", POOL, "mode", "shared")
                            .functionTimer();
                    assertThat(acquisition).isNotNull();
                    // setUp 建 Schema 时已经借出过连接，因此成功借出计数基线至少为 1。
                    double completedBefore = acquisition.count();
                    assertThat(completedBefore).isGreaterThanOrEqualTo(1.0);
                    // 借出连接期间活跃数为 1，归还后恢复为 0；本次借出使计数加一并累计非负耗时。
                    try (Connection connection = dataSources.require(MODULE).dataSource().getConnection()) {
                        assertThat(active.value()).isEqualTo(1.0);
                    }
                    assertThat(active.value()).isZero();
                    assertThat(acquisition.count()).isEqualTo(completedBefore + 1.0);
                    assertThat(acquisition.totalTime(TimeUnit.NANOSECONDS)).isGreaterThanOrEqualTo(0.0);
                    // 正常借出没有等待超时，超时计数应为 0。
                    assertThat(meterRegistry
                                    .get("snail.data.pool.connections.timeout")
                                    .tags("module", MODULE, "pool", POOL, "mode", "shared")
                                    .functionCounter()
                                    .count())
                            .isZero();
                });
    }

    /**
     * 验证连接池关闭后，健康检查将模块标记为 DOWN 并汇总 failedModules，
     * 且健康详情不泄露 JDBC URL、密码或用户名等连接细节。
     */
    @Test
    void healthReportsModuleDownWithoutExposingConnectionDetails() {
        // 先创建健康检查器，再关闭底层 Hikari 连接池以模拟数据源不可用。
        SnailDataSourceHealthIndicator indicator = new SnailDataSourceHealthIndicator(dataSources);
        primary.close();

        // 借出连接失败应映射为 DOWN，并记录失败模块。
        Health health = indicator.health();

        assertThat(health.getStatus().getCode()).isEqualTo("DOWN");
        assertThat(health.getDetails())
                .containsEntry("modules", Map.of(MODULE, "DOWN"))
                .containsEntry("failedModules", List.of(MODULE));
        // 健康详情的序列化文本不得出现连接串前缀、密码字样或测试用户名。
        assertThat(health.getDetails().toString())
                .doesNotContain("jdbc:")
                .doesNotContain("password")
                .doesNotContain("sa");
    }

    /**
     * 验证类路径缺少 Micrometer 时自动装配安全回退：上下文正常启动，不注册健康检查器与指标绑定器。
     */
    @Test
    void autoConfigurationBacksOffWithoutMicrometer() {
        // 屏蔽 io.micrometer.core.instrument 包以模拟类路径没有 Micrometer。
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SnailDataObservabilityAutoConfiguration.class))
                .withClassLoader(new FilteredClassLoader("io.micrometer.core.instrument"))
                .withBean(ModuleDataSourceRegistry.class, () -> dataSources)
                .run(context -> {
                    // 自动装配条件不满足时应整体退避，两个观测 Bean 都不创建。
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(SnailDataSourceHealthIndicator.class);
                    assertThat(context).doesNotHaveBean(SnailDataPoolMetricsBinder.class);
                });
    }
}
