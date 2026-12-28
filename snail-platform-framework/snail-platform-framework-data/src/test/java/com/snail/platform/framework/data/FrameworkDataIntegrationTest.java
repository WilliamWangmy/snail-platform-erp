package com.snail.platform.framework.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.data.audit.AuditActor;
import com.snail.platform.framework.data.audit.AuditMaintenanceAuditEvent;
import com.snail.platform.framework.data.audit.AuditMaintenanceExecutor;
import com.snail.platform.framework.data.audit.SnailMetaObjectHandler;
import com.snail.platform.framework.data.config.SnailDataProperties;
import com.snail.platform.framework.data.datasource.ModuleDataAccess;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.mybatis.ModuleMapperDefinition;
import com.snail.platform.framework.data.mybatis.ModuleMybatisContext;
import com.snail.platform.framework.data.mybatis.MybatisModuleRegistry;
import com.snail.platform.framework.data.schema.ModuleSchemaRegistry;
import com.snail.platform.framework.data.tenant.ControlledTenantExecutor;
import com.snail.platform.framework.data.tenant.CrossTenantAuditEvent;
import com.snail.platform.framework.data.tenant.SnailTenantLineHandler;
import com.snail.platform.framework.data.tenant.TenantTablePolicy;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 数据访问集成测试：基于 H2 的 MySQL 兼容模式验证审计字段填充、乐观锁、逻辑删除与租户隔离，
 * 并覆盖受控跨租户执行的授权与审计，以及审计维护入口的可信上下文和成功/失败审计。
 */
class FrameworkDataIntegrationTest {
    /** 测试模块标识。 */
    private static final String MODULE = "snail-demo";
    /** 测试模块使用的数据库 Schema。 */
    private static final String SCHEMA = "snail_demo";
    /** 每个用例独立的 H2 主数据源。 */
    private JdbcDataSource primary;
    /** 持有主数据源的模块数据源注册表，用例结束会关闭。 */
    private ModuleDataSourceRegistry dataSources;
    /** 默认不启用租户拦截的 MyBatis 模块注册表。 */
    private MybatisModuleRegistry mybatis;
    /** 基于可变主体引用和测试时钟的审计元对象处理器。 */
    private SnailMetaObjectHandler handler;
    /** 可变的测试当前时刻。 */
    private final AtomicReference<Instant> now = new AtomicReference<>();
    /** 可变的测试可信操作者。 */
    private final AtomicReference<AuditActor> actor = new AtomicReference<>();
    /** 可变的测试可信租户 id，null 表示租户上下文缺失。 */
    private final AtomicReference<Long> tenant = new AtomicReference<>();

    /**
     * 为每个用例创建独立的 H2 内存库、模块部署报告与数据表，并准备固定初始时刻的审计处理器和 MyBatis 注册表。
     *
     * @throws Exception 创建 Schema 或数据表失败时抛出
     */
    @BeforeEach
    void setUp() throws Exception {
        primary = new JdbcDataSource();
        // 用例间使用不同的内存库名，避免数据相互影响。
        primary.setURL("jdbc:h2:mem:data_" + System.nanoTime()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        primary.setUser("sa");
        // 使用默认数据属性，并声明仅包含当前模块的单体部署报告。
        SnailDataProperties props = new SnailDataProperties();
        ModuleMetadata metadata = new ModuleMetadata(MODULE, "Demo", null, null, null, List.of(SCHEMA), null);
        DeploymentReport report = new DeploymentReport("demo", "none", "none",
                List.of(MODULE), List.of(metadata), List.of(), List.of(), List.of(), List.of(SCHEMA),
                Map.of(MODULE, List.of(SCHEMA)), List.of(), Set.of(), Set.of());
        ModuleSchemaRegistry schemas = new ModuleSchemaRegistry(report, props);
        try (var connection = primary.getConnection(); var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA IF NOT EXISTS " + SCHEMA);
        }
        // 以共享主数据源的方式注册模块数据源。
        dataSources = new ModuleDataSourceRegistry(schemas, props, primary);
        ModuleDataAccess access = dataSources.require(MODULE);
        // 固定测试时钟与带空白的主体名，验证审计时刻读取及主体名规范化。
        now.set(Instant.parse("2026-12-23T03:04:05.678Z"));
        actor.set(new AuditActor(7L, "  Alice  "));
        SnailClock clock = testClock();
        // 传入 actor::get 便于用例中切换可信主体。
        handler = new SnailMetaObjectHandler(clock, actor::get);
        // 默认注册表不启用租户拦截，只验证审计填充、乐观锁与逻辑删除。
        mybatis = new MybatisModuleRegistry(dataSources,
                List.of(new ModuleMapperDefinition(MODULE, List.of(), List.of(), List.of(ItemMapper.class))),
                handler, null);
        // 建立覆盖审计列、租户列、乐观锁列与逻辑删除列的测试表。
        access.jdbcTemplate().execute("""
                CREATE TABLE biz_item (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY,
                  name VARCHAR(64) NOT NULL,
                  tenant_id BIGINT NOT NULL,
                  creator_id BIGINT NOT NULL,
                  creator_name VARCHAR(64) NOT NULL,
                  create_time TIMESTAMP(3) NOT NULL,
                  updater_id BIGINT NOT NULL,
                  update_time TIMESTAMP(3) NOT NULL,
                  version INT NOT NULL,
                  deleted TINYINT NOT NULL DEFAULT 0
                )""");
    }

    /**
     * 关闭模块数据源注册表，释放其自有的连接池资源。
     */
    @AfterEach
    void tearDown() {
        // 初始化中途失败时字段可能为空，判空后再关闭。
        if (dataSources != null) dataSources.close();
    }

    /**
     * 创建读取可变测试时刻的时钟，时区固定为 UTC。
     *
     * @return 使用 {@link #now} 和 UTC 的测试时钟
     */
    private SnailClock testClock() {
        return new SnailClock() {
            /** 返回当前测试时刻。 */
            public Instant now() { return now.get(); }
            /** 固定使用 UTC 时区。 */
            public ZoneId zone() { return ZoneOffset.UTC; }
            /** 按给定区域将当前测试时刻转换为日期。 */
            public LocalDate today(ZoneId zone) { return LocalDate.ofInstant(now.get(), zone); }
        };
    }

    /**
     * 验证插入自动填充审计列，更新仅刷新更新人和更新时间并保护创建信息，
     * 同时验证乐观锁版本递增以及逻辑删除后按 id 查询不可见。
     *
     * @throws Exception 执行测试 SQL 失败时抛出
     */
    @Test
    void insertUpdateAndOptimisticLockAreWorking() throws Exception {
        ItemMapper mapper = mybatis.require(MODULE).sqlSessionTemplate().getMapper(ItemMapper.class);
        Item item = new Item();
        // 业务只设置非审计列，审计字段交给元对象处理器填充。
        item.setName("first");
        item.setTenantId(11L);
        item.setVersion(0);
        item.setDeleted(0);
        assertThat(mapper.insert(item)).isEqualTo(1);
        assertThat(item.getId()).isNotNull();
        assertThat(item.getCreatorId()).isEqualTo(7L);
        assertThat(item.getCreatorName()).isEqualTo("Alice");
        assertThat(item.getCreateTime()).isEqualTo(now.get());
        assertThat(item.getUpdaterId()).isEqualTo(7L);
        assertThat(item.getUpdateTime()).isEqualTo(now.get());
        // 记录首次插入时刻，随后切换操作者与时刻并尝试篡改创建审计列。
        Instant created = now.get();
        actor.set(new AuditActor(8L, "Bob"));
        now.set(Instant.parse("2026-12-23T04:05:06.789Z"));
        item.setName("changed");
        item.setCreatorId(999L);
        item.setCreatorName("Mallory");
        item.setCreateTime(Instant.parse("2000-01-01T00:00:00Z"));
        // 更新应刷新更新审计列，并让版本号从 0 递增到 1。
        assertThat(mapper.updateById(item)).isEqualTo(1);
        assertThat(item.getVersion()).isEqualTo(1);
        Item loaded = mapper.selectById(item.getId());
        // 重查确认名称已改、创建审计列保留首插值、更新审计列已刷新。
        assertThat(loaded.getName()).isEqualTo("changed");
        assertThat(loaded.getCreatorId()).isEqualTo(7L);
        assertThat(loaded.getCreatorName()).isEqualTo("Alice");
        assertThat(loaded.getCreateTime()).isEqualTo(created);
        assertThat(loaded.getUpdaterId()).isEqualTo(8L);
        assertThat(loaded.getUpdateTime()).isEqualTo(now.get());
        // 逻辑删除后按 id 的普通查询应被逻辑删除条件过滤。
        assertThat(mapper.deleteById(item.getId())).isEqualTo(1);
        assertThat(mapper.selectById(item.getId())).isNull();
    }

    /**
     * 验证审计字段缺失或只读时在 SQL 执行前失败，不能落入数据库默认值或实体预置值；
     * 同时验证从父类继承的审计 JavaBean 属性仍可正常填充与更新。
     */
    @Test
    void auditFillFailsClosedAndSupportsInheritedAuditProperties() {
        ModuleDataAccess access = dataSources.require(MODULE);
        createAuditDefaultsTable("audit_default_item");
        createAuditDefaultsTable("readonly_audit_item");
        access.jdbcTemplate().execute("""
                CREATE TABLE inherited_item (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY,
                  name VARCHAR(64) NOT NULL,
                  tenant_id BIGINT NOT NULL,
                  creator_id BIGINT NOT NULL,
                  creator_name VARCHAR(64) NOT NULL,
                  create_time TIMESTAMP(3) NOT NULL,
                  updater_id BIGINT NOT NULL,
                  update_time TIMESTAMP(3) NOT NULL
                )""");
        MybatisModuleRegistry auditMybatis = new MybatisModuleRegistry(
                dataSources,
                List.of(new ModuleMapperDefinition(MODULE, List.of(), List.of(),
                        List.of(InheritedItemMapper.class, MissingAuditItemMapper.class,
                                ReadOnlyCreatorItemMapper.class))),
                handler,
                null);
        SqlSessionTemplate template = auditMybatis.require(MODULE).sqlSessionTemplate();

        // 实体没有五列审计属性时，即使数据库给出了 NOT NULL 默认值也必须拒绝插入。
        MissingAuditItem missing = new MissingAuditItem();
        missing.setName("missing");
        missing.setTenantId(11L);
        MissingAuditItemMapper missingMapper = template.getMapper(MissingAuditItemMapper.class);
        assertThatThrownBy(() -> missingMapper.insert(missing))
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasStackTraceContaining("creatorId");
        assertThat(access.jdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM audit_default_item", Integer.class)).isZero();

        // 创建审计属性只有读取器且被实体预置为伪造值时，同样必须在写库前失败。
        ReadOnlyCreatorItem readOnly = new ReadOnlyCreatorItem();
        readOnly.setName("readonly");
        readOnly.setTenantId(11L);
        ReadOnlyCreatorItemMapper readOnlyMapper = template.getMapper(ReadOnlyCreatorItemMapper.class);
        assertThatThrownBy(() -> readOnlyMapper.insert(readOnly))
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasStackTraceContaining("creatorId");
        assertThat(access.jdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM readonly_audit_item", Integer.class)).isZero();

        // 更新所需的更新时间只读时，处理器自身也必须拒绝，不能静默只刷新更新人。
        ReadOnlyUpdateTimeEntity readOnlyUpdateTime = new ReadOnlyUpdateTimeEntity();
        readOnlyUpdateTime.setUpdaterId(7L);
        MetaObject updateMeta = SystemMetaObject.forObject(readOnlyUpdateTime);
        assertThatThrownBy(() -> handler.updateFill(updateMeta))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("updateTime");

        // 五列审计属性由公共父类继承，MyBatis MetaObject 应识别这些可读写属性并正常落库。
        InheritedItem inherited = new InheritedItem();
        inherited.setName("inherited");
        inherited.setTenantId(11L);
        InheritedItemMapper inheritedMapper = template.getMapper(InheritedItemMapper.class);
        assertThat(inheritedMapper.insert(inherited)).isEqualTo(1);
        assertThat(inherited.getCreatorId()).isEqualTo(7L);
        assertThat(inherited.getCreatorName()).isEqualTo("Alice");
        assertThat(inherited.getCreateTime()).isEqualTo(now.get());
        assertThat(inherited.getUpdaterId()).isEqualTo(7L);
        assertThat(inherited.getUpdateTime()).isEqualTo(now.get());
        Instant created = now.get();

        // 继承属性同样受更新保护：刷新更新审计列，已尝试篡改的创建审计列保持首插值。
        actor.set(new AuditActor(8L, "Bob"));
        now.set(Instant.parse("2026-12-23T04:05:06.789Z"));
        inherited.setName("inherited-updated");
        inherited.setCreatorId(999L);
        inherited.setCreatorName("Mallory");
        inherited.setCreateTime(Instant.parse("2000-01-01T00:00:00Z"));
        assertThat(inheritedMapper.updateById(inherited)).isEqualTo(1);
        InheritedItem reloaded = inheritedMapper.selectById(inherited.getId());
        assertThat(reloaded.getCreatorId()).isEqualTo(7L);
        assertThat(reloaded.getCreatorName()).isEqualTo("Alice");
        assertThat(reloaded.getCreateTime()).isEqualTo(created);
        assertThat(reloaded.getUpdaterId()).isEqualTo(8L);
        assertThat(reloaded.getUpdateTime()).isEqualTo(now.get());
    }

    /**
     * 创建带数据库默认审计值的测试表，用于证明缺审计属性时不会静默采用默认值。
     *
     * @param table 测试表名，仅由本测试传入固定常量
     */
    private void createAuditDefaultsTable(String table) {
        dataSources.require(MODULE).jdbcTemplate().execute("""
                CREATE TABLE %s (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY,
                  name VARCHAR(64) NOT NULL,
                  tenant_id BIGINT NOT NULL,
                  creator_id BIGINT NOT NULL DEFAULT 0,
                  creator_name VARCHAR(64) NOT NULL DEFAULT 'db-default',
                  create_time TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
                  updater_id BIGINT NOT NULL DEFAULT 0,
                  update_time TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP
                )""".formatted(table));
    }

    /**
     * 验证租户过滤以可信上下文为准而非实体 tenantId：插入强制归属当前租户，跨租户读写删不可见，
     * 更新不能改变记录归属，租户上下文缺失时拒绝查询。
     */
    @Test
    void tenantFilterCannotBeOverriddenByEntityValues() {
        // 当前可信租户为 11，并启用按该上下文过滤的租户拦截器。
        tenant.set(11L);
        SnailTenantLineHandler tenantHandler = new SnailTenantLineHandler(tenant::get, new TenantTablePolicy(List.of()));
        MybatisModuleRegistry tenantMybatis = new MybatisModuleRegistry(
                dataSources,
                List.of(new ModuleMapperDefinition(MODULE, List.of(), List.of(), List.of(ItemMapper.class))),
                handler,
                tenantHandler);
        ItemMapper mapper = tenantMybatis.require(MODULE).sqlSessionTemplate().getMapper(ItemMapper.class);
        Item item = new Item();
        item.setName("tenant-a");
        // 故意提交伪造的 tenantId，验证插入由拦截器写入可信租户 11。
        item.setTenantId(999L);
        item.setVersion(0);
        item.setDeleted(0);
        assertThat(mapper.insert(item)).isEqualTo(1);
        // 直接通过 JDBC 绕开 Mapper 核对落库的租户值。
        Long storedTenant = dataSources.require(MODULE)
                .jdbcTemplate()
                .queryForObject("SELECT tenant_id FROM biz_item WHERE id = ?", Long.class, item.getId());
        assertThat(storedTenant).isEqualTo(11L);

        // 切换到另一租户后，按 id 查询、列表查询、更新与删除都不应命中租户 11 的记录。
        tenant.set(22L);
        assertThat(mapper.selectById(item.getId())).isNull();
        assertThat(mapper.selectList(null)).isEmpty();
        assertThat(mapper.updateById(item)).isZero();
        assertThat(mapper.deleteById(item.getId())).isZero();

        // 切回租户 11，验证更新时显式提交的 tenantId 不会改变记录归属。
        tenant.set(11L);
        Item current = mapper.selectById(item.getId());
        current.setName("renamed");
        current.setTenantId(22L);
        assertThat(mapper.updateById(current)).isEqualTo(1);
        Item reloaded = mapper.selectById(current.getId());
        assertThat(reloaded.getName()).isEqualTo("renamed");
        assertThat(reloaded.getTenantId()).isEqualTo(11L);
        assertThat(mapper.deleteById(current.getId())).isEqualTo(1);

        // 可信租户缺失时，带租户条件的查询应以包含 tenant 的异常拒绝执行。
        tenant.set(null);
        assertThatThrownBy(() -> mapper.selectList(null))
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasMessageContaining("tenant");
    }

    /**
     * 验证未提供 tenant_id 列的 INSERT 也必须由租户插件补齐可信租户；限定其他 Schema 的同名平台表
     * 写入、更新、删除均按租户隔离，且可信租户缺失时插入拒绝落库。
     */
    @Test
    void insertWithoutTenantColumnGetsTrustedTenantAndQualifiedWritesStayIsolated() {
        ModuleDataAccess access = dataSources.require(MODULE);
        access.jdbcTemplate().execute("CREATE TABLE sys_dict (code VARCHAR(16) PRIMARY KEY, label VARCHAR(32) NOT NULL)");
        access.jdbcTemplate().execute("CREATE SCHEMA other_schema");
        access.jdbcTemplate().execute("""
                CREATE TABLE other_schema.sys_dict (
                  code VARCHAR(16) PRIMARY KEY,
                  label VARCHAR(32),
                  tenant_id BIGINT NOT NULL
                )""");
        access.jdbcTemplate().update("""
                INSERT INTO other_schema.sys_dict (code, label, tenant_id)
                VALUES ('A', 'own', 11), ('B', 'other', 22)""");

        tenant.set(11L);
        SnailTenantLineHandler tenantHandler =
                new SnailTenantLineHandler(tenant::get, new TenantTablePolicy(List.of("sys_dict")));
        MybatisModuleRegistry tenantMybatis = new MybatisModuleRegistry(
                dataSources,
                List.of(new ModuleMapperDefinition(MODULE, List.of(), List.of(),
                        List.of(ItemMapper.class, PlatformTableMapper.class))),
                handler,
                tenantHandler);
        SqlSessionTemplate template = tenantMybatis.require(MODULE).sqlSessionTemplate();
        ItemMapper itemMapper = template.getMapper(ItemMapper.class);
        PlatformTableMapper tableMapper = template.getMapper(PlatformTableMapper.class);

        // 实体 tenantId 为空时 MyBatis-Plus 不会生成 tenant_id 列，租户插件仍须强制补齐可信租户。
        Item bare = new Item();
        bare.setName("bare-insert");
        bare.setVersion(0);
        bare.setDeleted(0);
        assertThat(itemMapper.insert(bare)).isEqualTo(1);
        assertThat(access.jdbcTemplate().queryForObject(
                "SELECT tenant_id FROM biz_item WHERE id = ?", Long.class, bare.getId())).isEqualTo(11L);

        // 当前 Schema 未限定平台表不注入租户列；限定其他 Schema 的同名表必须注入可信租户。
        assertThat(tableMapper.insertPlatform("P3", "platform")).isEqualTo(1);
        assertThat(access.jdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM sys_dict WHERE code = 'P3'", Integer.class)).isEqualTo(1);
        assertThat(tableMapper.insertOtherSchema("C")).isEqualTo(1);
        assertThat(access.jdbcTemplate().queryForObject(
                "SELECT tenant_id FROM other_schema.sys_dict WHERE code = 'C'", Long.class)).isEqualTo(11L);

        // 租户 22 不能更新或删除租户 11 在限定同名表中的记录。
        tenant.set(22L);
        assertThat(tableMapper.updateOtherSchema("C", "hacked")).isZero();
        assertThat(tableMapper.deleteOtherSchema("C")).isZero();
        assertThat(tableMapper.deleteOtherSchema("A")).isZero();
        // 租户 11 仍可正常更新并删除自己的记录。
        tenant.set(11L);
        assertThat(tableMapper.updateOtherSchema("C", "mine")).isEqualTo(1);
        assertThat(tableMapper.deleteOtherSchema("C")).isEqualTo(1);
        assertThat(tableMapper.deleteOtherSchema("A")).isEqualTo(1);

        // 可信租户上下文缺失时，未带 tenant_id 的插入必须拒绝且不落库。
        tenant.set(null);
        Item noTenant = new Item();
        noTenant.setName("must-fail");
        noTenant.setVersion(0);
        noTenant.setDeleted(0);
        assertThatThrownBy(() -> itemMapper.insert(noTenant))
                .hasRootCauseInstanceOf(IllegalStateException.class);
        assertThat(access.jdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM biz_item WHERE name = 'must-fail'", Integer.class)).isZero();
    }

    /**
     * 验证分页插件未写死 MySQL 方言，按模块连接实际数据库执行分页并返回准确总数。
     */
    @Test
    void paginationUsesConnectionDialectAndReturnsPageRecords() {
        ItemMapper mapper = mybatis.require(MODULE).sqlSessionTemplate().getMapper(ItemMapper.class);
        for (int i = 0; i < 3; i++) {
            Item item = new Item();
            item.setName("page-" + i);
            item.setTenantId(11L);
            item.setVersion(0);
            item.setDeleted(0);
            mapper.insert(item);
        }
        Page<Item> first = mapper.selectPage(new Page<>(1, 2), new QueryWrapper<Item>().orderByAsc("id"));
        assertThat(first.getTotal()).isEqualTo(3);
        assertThat(first.getRecords()).extracting(Item::getName).containsExactly("page-0", "page-1");
        Page<Item> second = mapper.selectPage(new Page<>(2, 2), new QueryWrapper<Item>().orderByAsc("id"));
        assertThat(second.getRecords()).extracting(Item::getName).containsExactly("page-2");
    }

    /**
     * 验证模块事务管理器绑定该模块的逻辑数据源，事务内连接被复用，回滚后写入不落库。
     */
    @Test
    void moduleTransactionManagerBindsLogicalDataSourceAndRollsBack() {
        ModuleDataAccess access = dataSources.require(MODULE);
        DataSourceTransactionManager transactionManager =
                (DataSourceTransactionManager) access.transactionManager();
        // 事务管理器与 JdbcTemplate 必须绑定同一模块逻辑数据源，而不是全局主数据源。
        assertThat(transactionManager.getDataSource()).isSameAs(access.dataSource());
        assertThat(transactionManager.getDataSource()).isNotSameAs(primary);
        assertThat(access.jdbcTemplate().getDataSource()).isSameAs(access.dataSource());

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            access.jdbcTemplate().update("""
                    INSERT INTO biz_item (
                      name, tenant_id, creator_id, creator_name, create_time,
                      updater_id, update_time, version, deleted
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                    "tx-rollback", 11L, 7L, "Alice", Timestamp.from(now.get()),
                    7L, Timestamp.from(now.get()), 0, 0);
            // 事务内通过同一逻辑数据源应能看到尚未提交的数据。
            assertThat(access.jdbcTemplate().queryForObject(
                    "SELECT COUNT(*) FROM biz_item WHERE name = 'tx-rollback'", Integer.class)).isEqualTo(1);
            throw new IllegalStateException("force rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(access.jdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM biz_item WHERE name = 'tx-rollback'", Integer.class)).isZero();
    }

    /**
     * 验证平台表白名单只放行当前 Schema 的未限定表名，显式限定其他 Schema 的同名表仍按租户过滤，
     * 并覆盖裸写、双引号与反引号三种 SQL 形态及普通业务表过滤。
     */
    @Test
    void platformTableWhitelistDoesNotIgnoreQualifiedTablesFromOtherSchemas() {
        ModuleDataAccess access = dataSources.require(MODULE);
        access.jdbcTemplate().execute("CREATE TABLE sys_dict (code VARCHAR(16) PRIMARY KEY, label VARCHAR(32) NOT NULL)");
        access.jdbcTemplate().update("INSERT INTO sys_dict (code, label) VALUES ('P1', 'one'), ('P2', 'two')");
        access.jdbcTemplate().execute("CREATE SCHEMA other_schema");
        access.jdbcTemplate().execute("""
                CREATE TABLE other_schema.sys_dict (
                  code VARCHAR(16) PRIMARY KEY,
                  tenant_id BIGINT NOT NULL
                )""");
        access.jdbcTemplate().update("""
                INSERT INTO other_schema.sys_dict (code, tenant_id)
                VALUES ('A', 11), ('B', 22)""");

        // 策略同时拒绝带限定符、别名、混杂引用符或不符合标识符格式的输入。
        TenantTablePolicy policy = new TenantTablePolicy(List.of("sys_dict"));
        assertThat(policy.isPlatformTable("sys_dict")).isTrue();
        assertThat(policy.isPlatformTable("`SYS_DICT`")).isTrue();
        assertThat(policy.isPlatformTable("\"sys_dict\"")).isTrue();
        assertThat(policy.isPlatformTable("other_schema.sys_dict")).isFalse();
        assertThat(policy.isPlatformTable("`other`.`sys_dict`")).isFalse();
        assertThat(policy.isPlatformTable("sys_dict d")).isFalse();
        assertThat(policy.isPlatformTable("sys_\"dict\"")).isFalse();
        assertThat(policy.isPlatformTable("sys_dict`")).isFalse();
        assertThat(policy.isPlatformTable("")).isFalse();

        tenant.set(11L);
        SnailTenantLineHandler tenantHandler = new SnailTenantLineHandler(tenant::get, policy);
        MybatisModuleRegistry tenantMybatis = new MybatisModuleRegistry(
                dataSources,
                List.of(new ModuleMapperDefinition(MODULE, List.of(), List.of(),
                        List.of(ItemMapper.class, PlatformTableMapper.class))),
                handler,
                tenantHandler);
        SqlSessionTemplate template = tenantMybatis.require(MODULE).sqlSessionTemplate();
        PlatformTableMapper tableMapper = template.getMapper(PlatformTableMapper.class);
        ItemMapper itemMapper = template.getMapper(ItemMapper.class);

        // 当前 Schema 的未限定平台表不附加租户列条件；上下文缺失时也允许读取全局平台表。
        assertThat(tableMapper.currentSchema()).containsExactly("P1", "P2");
        tenant.set(null);
        assertThat(tableMapper.currentSchema()).containsExactly("P1", "P2");
        tenant.set(11L);

        // 限定其他 Schema 的 sys_dict 不得命中白名单，只能读到当前租户 11 的记录。
        assertThat(tableMapper.otherSchema()).containsExactly("A");
        assertThat(tableMapper.doubleQuotedOtherSchema()).containsExactly("A");
        assertThat(tableMapper.backtickQuotedOtherSchema()).containsExactly("A");

        // 混合白名单的普通业务表仍严格按当前租户隔离。
        Item own = new Item();
        own.setName("tenant-11");
        own.setVersion(0);
        own.setDeleted(0);
        assertThat(itemMapper.insert(own)).isEqualTo(1);
        tenant.set(22L);
        Item other = new Item();
        other.setName("tenant-22");
        other.setVersion(0);
        other.setDeleted(0);
        assertThat(itemMapper.insert(other)).isEqualTo(1);
        assertThat(tableMapper.businessNames()).containsExactly("tenant-22");
        tenant.set(11L);
        assertThat(tableMapper.businessNames()).containsExactly("tenant-11");
    }

    /**
     * 验证受控跨租户执行：授权通过时临时按目标租户查询并在结束后恢复原作用域，
     * 成功、未授权和业务异常均记录审计；失败事件仅记录异常类型，不保存业务异常消息。
     */
    @Test
    void controlledTenantExecutionRequiresAuthorizationRecordsAuditAndRestoresScope() {
        // 在租户 11 下准备一条测试数据，并启用租户拦截器。
        tenant.set(11L);
        SnailTenantLineHandler tenantHandler =
                new SnailTenantLineHandler(tenant::get, new TenantTablePolicy(List.of()));
        MybatisModuleRegistry tenantMybatis = new MybatisModuleRegistry(
                dataSources,
                List.of(new ModuleMapperDefinition(MODULE, List.of(), List.of(), List.of(ItemMapper.class))),
                handler,
                tenantHandler);
        ItemMapper mapper = tenantMybatis.require(MODULE).sqlSessionTemplate().getMapper(ItemMapper.class);
        Item item = new Item();
        item.setName("tenant-a");
        item.setTenantId(11L);
        item.setVersion(0);
        item.setDeleted(0);
        assertThat(mapper.insert(item)).isEqualTo(1);

        // 只授权主体 7 访问租户 22；审计事件收集到内存，时钟读取可变测试时刻。
        List<CrossTenantAuditEvent> events = new ArrayList<>();
        ControlledTenantExecutor executor = new ControlledTenantExecutor(
                tenantHandler,
                actor::get,
                (current, targetTenantId) -> current.id() == 7L && targetTenantId == 22L,
                events::add,
                testClock());

        // 执行期间外部提供者仍为租户 11，数据层受控绑定为 22，Mapper 按目标租户查询；用途两端空白应被规范化。
        List<Item> report = executor.execute(
                22L, "  report  ", "quarterly settlement", () -> {
                    assertThat(tenant.get()).isEqualTo(11L);
                    assertThat(tenantHandler.currentScopedTenantId()).isEqualTo(22L);
                    return mapper.selectList(null);
                });

        // 目标租户下查询为空；退出后受控绑定清理、作用域恢复为租户 11，能再次看到 tenant-a。
        assertThat(tenantHandler.currentScopedTenantId()).isNull();
        assertThat(report).isEmpty();
        assertThat(mapper.selectList(null)).extracting(Item::getName).containsExactly("tenant-a");
        // 成功事件记录规范化后的主体、用途、原因、目标租户与测试时刻。
        assertThat(events).containsExactly(new CrossTenantAuditEvent(
                new AuditActor(7L, "Alice"), 22L, "report", "quarterly settlement", now.get(), true, null));

        // 未授权目标应抛 SecurityException，并追加失败审计，其中异常类型字段只记录类名。
        assertThatThrownBy(() -> executor.execute(33L, "report", "not granted", () -> mapper.selectList(null)))
                .isInstanceOf(SecurityException.class);
        assertThat(events).hasSize(2);
        assertThat(events.get(1).succeeded()).isFalse();
        assertThat(events.get(1).failureType()).isEqualTo(SecurityException.class.getName());

        // 业务异常原样传播，审计仅保留异常类型与规范化原因，不记录业务异常消息。
        assertThatThrownBy(() -> executor.execute(22L, "repair", "failure trace", () -> {
                    throw new IllegalStateException("business detail must not enter the audit event");
                }))
                .isInstanceOf(IllegalStateException.class);
        // 失败后作用域同样恢复，后续查询仍只看到原租户数据。
        assertThat(mapper.selectList(null)).extracting(Item::getName).containsExactly("tenant-a");
        assertThat(events).hasSize(3);
        assertThat(events.get(2).succeeded()).isFalse();
        assertThat(events.get(2).failureType()).isEqualTo(IllegalStateException.class.getName());
        assertThat(events.get(2).reason()).isEqualTo("failure trace");
    }

    /**
     * 验证审计维护入口使用测试时钟与可信操作者构造上下文，显式写入的审计列可落库，
     * 成功和失败均记录审计，缺少可信主体时在动作前拒绝且不追加事件。
     */
    @Test
    void auditMaintenanceUsesTrustedContextAndAuditsSuccessAndFailure() {
        // 审计事件收集到内存，时钟与主体均由用例字段提供。
        List<AuditMaintenanceAuditEvent> events = new ArrayList<>();
        AuditMaintenanceExecutor executor =
                new AuditMaintenanceExecutor(dataSources, testClock(), actor::get, events::add);

        // 用途带首尾空白，验证上下文使用规范化值，并携带可信操作者、固定时刻与模块数据访问入口。
        Integer inserted = executor.execute(MODULE, "  legacy-import  ", "restore historical item", context -> {
            assertThat(context.moduleId()).isEqualTo(MODULE);
            assertThat(context.operator()).isEqualTo(new AuditActor(7L, "Alice"));
            assertThat(context.occurredAt()).isEqualTo(now.get());
            assertThat(context.purpose()).isEqualTo("legacy-import");
            return context.access().jdbcTemplate().update("""
                    INSERT INTO biz_item (
                      name, tenant_id, creator_id, creator_name, create_time,
                      updater_id, update_time, version, deleted
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                    "legacy", 11L, context.operator().id(), context.operator().displayName(),
                    Timestamp.from(context.occurredAt()), context.operator().id(),
                    Timestamp.from(context.occurredAt()), 0, 0);
        });

        // 动作通过上下文直接插入历史记录，变更行数应为 1。
        assertThat(inserted).isEqualTo(1);
        ModuleDataAccess access = dataSources.require(MODULE);
        // 回查确认创建审计列来自可信上下文中的操作者与发生时刻。
        assertThat(access.jdbcTemplate().queryForObject(
                "SELECT creator_id FROM biz_item WHERE name = 'legacy'", Long.class)).isEqualTo(7L);
        assertThat(access.jdbcTemplate().queryForObject(
                "SELECT creator_name FROM biz_item WHERE name = 'legacy'", String.class)).isEqualTo("Alice");
        assertThat(access.jdbcTemplate().queryForObject(
                "SELECT create_time FROM biz_item WHERE name = 'legacy'", Timestamp.class).toInstant())
                .isEqualTo(now.get());
        // 成功审计记录规范化后的用途、原因、测试时刻与操作者。
        assertThat(events).containsExactly(new AuditMaintenanceAuditEvent(
                MODULE, new AuditActor(7L, "Alice"), now.get(),
                "legacy-import", "restore historical item", true, null));

        // 业务异常及消息原样传播，审计仅保留异常类型与规范化原因，不保存异常消息。
        assertThatThrownBy(() -> executor.execute(MODULE, "repair", "failed import", context -> {
                    throw new IllegalArgumentException("sensitive detail");
                }))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("sensitive detail");
        assertThat(events).hasSize(2);
        assertThat(events.get(1).succeeded()).isFalse();
        assertThat(events.get(1).failureType()).isEqualTo(IllegalArgumentException.class.getName());
        assertThat(events.get(1).purpose()).isEqualTo("repair");
        assertThat(events.get(1).reason()).isEqualTo("failed import");

        // 可信主体缺失时，入口应拒绝执行且不产生新审计事件。
        actor.set(null);
        assertThatThrownBy(() -> executor.execute(MODULE, "repair", "missing actor", context -> 1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("actor");
        assertThat(events).hasSize(2);
    }

    /**
     * 映射 biz_item 表的测试实体，声明审计自动填充、乐观锁和逻辑删除字段。
     */
    @TableName("biz_item")
    static class Item {
        /** 数据库自增主键。 */
        @TableId(type = IdType.AUTO)
        private Long id;
        /** 业务名称。 */
        private String name;
        /** 租户 id，由租户拦截器负责写入与过滤。 */
        private Long tenantId;
        /** 创建人 id，仅在插入时自动填充。 */
        @TableField(fill = FieldFill.INSERT)
        private Long creatorId;
        /** 创建人显示名，仅在插入时自动填充。 */
        @TableField(fill = FieldFill.INSERT)
        private String creatorName;
        /** 创建时刻，仅在插入时自动填充。 */
        @TableField(fill = FieldFill.INSERT)
        private Instant createTime;
        /** 更新人 id，插入和更新时自动刷新。 */
        @TableField(fill = FieldFill.INSERT_UPDATE)
        private Long updaterId;
        /** 更新时刻，插入和更新时自动刷新。 */
        @TableField(fill = FieldFill.INSERT_UPDATE)
        private Instant updateTime;
        /** 乐观锁版本号，更新成功时递增。 */
        @Version
        private Integer version;
        /** 逻辑删除标记，0 表示未删除、1 表示已删除。 */
        @TableLogic
        private Integer deleted;
        /** 获取自增主键 id。 */
        public Long getId() { return id; }
        /** 设置自增主键 id。 */
        public void setId(Long id) { this.id = id; }
        /** 获取业务名称。 */
        public String getName() { return name; }
        /** 设置业务名称。 */
        public void setName(String name) { this.name = name; }
        /** 获取租户 id。 */
        public Long getTenantId() { return tenantId; }
        /** 设置租户 id。 */
        public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
        /** 获取创建人 id。 */
        public Long getCreatorId() { return creatorId; }
        /** 设置创建人 id。 */
        public void setCreatorId(Long creatorId) { this.creatorId = creatorId; }
        /** 获取创建人显示名。 */
        public String getCreatorName() { return creatorName; }
        /** 设置创建人显示名。 */
        public void setCreatorName(String creatorName) { this.creatorName = creatorName; }
        /** 获取创建时刻。 */
        public Instant getCreateTime() { return createTime; }
        /** 设置创建时刻。 */
        public void setCreateTime(Instant createTime) { this.createTime = createTime; }
        /** 获取更新人 id。 */
        public Long getUpdaterId() { return updaterId; }
        /** 设置更新人 id。 */
        public void setUpdaterId(Long updaterId) { this.updaterId = updaterId; }
        /** 获取更新时刻。 */
        public Instant getUpdateTime() { return updateTime; }
        /** 设置更新时刻。 */
        public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
        /** 获取乐观锁版本号。 */
        public Integer getVersion() { return version; }
        /** 设置乐观锁版本号。 */
        public void setVersion(Integer version) { this.version = version; }
        /** 获取逻辑删除标记。 */
        public Integer getDeleted() { return deleted; }
        /** 设置逻辑删除标记。 */
        public void setDeleted(Integer deleted) { this.deleted = deleted; }
    }

    /**
     * 测试用 MyBatis-Plus Mapper，通过继承通用 CRUD 验证插件链对 biz_item 的读写。
     */
    interface ItemMapper extends BaseMapper<Item> {
    }

    /**
     * 直接声明 SQL 的测试 Mapper，验证拦截器按 JSqlParser 解析出的表引用而非表名末段判断白名单。
     */
    interface PlatformTableMapper {
        /** 查询当前 Schema 的未限定平台表。 */
        @Select("SELECT code FROM sys_dict ORDER BY code")
        List<String> currentSchema();
        /** 查询其他 Schema 的未限定标识符形态平台表。 */
        @Select("SELECT code FROM other_schema.sys_dict ORDER BY code")
        List<String> otherSchema();
        /** 查询其他 Schema 的双引号引用形态平台表。 */
        @Select("SELECT code FROM \"other_schema\".\"sys_dict\" ORDER BY code")
        List<String> doubleQuotedOtherSchema();
        /** 查询其他 Schema 的反引号引用形态平台表。 */
        @Select("SELECT code FROM `other_schema`.`sys_dict` ORDER BY code")
        List<String> backtickQuotedOtherSchema();
        /** 查询普通业务表以验证混合 SQL 未被整体豁免。 */
        @Select("SELECT name FROM biz_item ORDER BY name")
        List<String> businessNames();
        /** 向当前 Schema 未限定的平台表插入数据，不提供 tenant_id 列。 */
        @Insert("INSERT INTO sys_dict (code, label) VALUES (#{code}, #{label})")
        int insertPlatform(@Param("code") String code, @Param("label") String label);
        /** 向其他 Schema 的同名受保护表插入数据，故意不提供 tenant_id 列。 */
        @Insert("INSERT INTO other_schema.sys_dict (code) VALUES (#{code})")
        int insertOtherSchema(@Param("code") String code);
        /** 更新其他 Schema 同名表的标签，应按当前租户过滤。 */
        @Update("UPDATE other_schema.sys_dict SET label = #{label} WHERE code = #{code}")
        int updateOtherSchema(@Param("code") String code, @Param("label") String label);
        /** 删除其他 Schema 同名表的记录，应按当前租户过滤。 */
        @Delete("DELETE FROM other_schema.sys_dict WHERE code = #{code}")
        int deleteOtherSchema(@Param("code") String code);
    }

    /**
     * 继承父类审计属性的测试实体，验证合法继承模型不被 fail closed 校验误伤。
     */
    @TableName("inherited_item")
    static class InheritedItem extends AuditProperties {
        /** 自增主键。 */
        @TableId(type = IdType.AUTO)
        private Long id;
        /** 业务名称。 */
        private String name;
        /** 测试租户列。 */
        private Long tenantId;
        /** 获取自增主键。 */
        public Long getId() { return id; }
        /** 设置自增主键。 */
        public void setId(Long id) { this.id = id; }
        /** 获取业务名称。 */
        public String getName() { return name; }
        /** 设置业务名称。 */
        public void setName(String name) { this.name = name; }
        /** 获取测试租户列。 */
        public Long getTenantId() { return tenantId; }
        /** 设置测试租户列。 */
        public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    }

    /**
     * 五列审计属性基类，覆盖 JavaBean 继承场景。
     */
    static abstract class AuditProperties {
        /** 创建人 id。 */
        @TableField(fill = FieldFill.INSERT)
        private Long creatorId;
        /** 创建人显示名。 */
        @TableField(fill = FieldFill.INSERT)
        private String creatorName;
        /** 创建时刻。 */
        @TableField(fill = FieldFill.INSERT)
        private Instant createTime;
        /** 更新人 id。 */
        @TableField(fill = FieldFill.INSERT_UPDATE)
        private Long updaterId;
        /** 更新时刻。 */
        @TableField(fill = FieldFill.INSERT_UPDATE)
        private Instant updateTime;
        /** 获取创建人 id。 */
        public Long getCreatorId() { return creatorId; }
        /** 设置创建人 id。 */
        public void setCreatorId(Long creatorId) { this.creatorId = creatorId; }
        /** 获取创建人显示名。 */
        public String getCreatorName() { return creatorName; }
        /** 设置创建人显示名。 */
        public void setCreatorName(String creatorName) { this.creatorName = creatorName; }
        /** 获取创建时刻。 */
        public Instant getCreateTime() { return createTime; }
        /** 设置创建时刻。 */
        public void setCreateTime(Instant createTime) { this.createTime = createTime; }
        /** 获取更新人 id。 */
        public Long getUpdaterId() { return updaterId; }
        /** 设置更新人 id。 */
        public void setUpdaterId(Long updaterId) { this.updaterId = updaterId; }
        /** 获取更新时刻。 */
        public Instant getUpdateTime() { return updateTime; }
        /** 设置更新时刻。 */
        public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
    }

    /**
     * 完全缺少审计属性的测试实体，用于验证数据库默认值不会替代可信审计填充。
     */
    @TableName("audit_default_item")
    static class MissingAuditItem {
        /** 自增主键。 */
        @TableId(type = IdType.AUTO)
        private Long id;
        /** 业务名称。 */
        private String name;
        /** 测试租户列。 */
        private Long tenantId;
        /** 获取自增主键。 */
        public Long getId() { return id; }
        /** 设置自增主键。 */
        public void setId(Long id) { this.id = id; }
        /** 获取业务名称。 */
        public String getName() { return name; }
        /** 设置业务名称。 */
        public void setName(String name) { this.name = name; }
        /** 获取测试租户列。 */
        public Long getTenantId() { return tenantId; }
        /** 设置测试租户列。 */
        public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    }

    /**
     * 创建审计属性只读的测试实体，模拟不可信预置审计值无法被框架覆盖的场景。
     */
    @TableName("readonly_audit_item")
    static class ReadOnlyCreatorItem extends UpdateProperties {
        /** 自增主键。 */
        @TableId(type = IdType.AUTO)
        private Long id;
        /** 业务名称。 */
        private String name;
        /** 测试租户列。 */
        private Long tenantId;
        /** 获取自增主键。 */
        public Long getId() { return id; }
        /** 设置自增主键。 */
        public void setId(Long id) { this.id = id; }
        /** 获取业务名称。 */
        public String getName() { return name; }
        /** 设置业务名称。 */
        public void setName(String name) { this.name = name; }
        /** 获取测试租户列。 */
        public Long getTenantId() { return tenantId; }
        /** 设置测试租户列。 */
        public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
        /** 获取无 setter、无对应字段的只读创建人 id。 */
        public Long getCreatorId() { return 999L; }
        /** 获取无 setter、无对应字段的只读创建人显示名。 */
        public String getCreatorName() { return "Mallory"; }
        /** 获取无 setter、无对应字段的只读创建时刻。 */
        public Instant getCreateTime() { return Instant.parse("2000-01-01T00:00:00Z"); }
    }

    /**
     * 仅包含更新审计属性的基类，供只读创建属性实体继承。
     */
    static abstract class UpdateProperties {
        /** 更新人 id。 */
        @TableField(fill = FieldFill.INSERT_UPDATE)
        private Long updaterId;
        /** 更新时刻。 */
        @TableField(fill = FieldFill.INSERT_UPDATE)
        private Instant updateTime;
        /** 获取更新人 id。 */
        public Long getUpdaterId() { return updaterId; }
        /** 设置更新人 id。 */
        public void setUpdaterId(Long updaterId) { this.updaterId = updaterId; }
        /** 获取更新时刻。 */
        public Instant getUpdateTime() { return updateTime; }
        /** 设置更新时刻。 */
        public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
    }

    /**
     * 更新时间只读的测试对象，用于直接验证更新填充处理器 fail closed。
     */
    public static class ReadOnlyUpdateTimeEntity {
        /** 可写更新人 id。 */
        private Long updaterId;
        /** 获取更新人 id。 */
        public Long getUpdaterId() { return updaterId; }
        /** 设置更新人 id。 */
        public void setUpdaterId(Long updaterId) { this.updaterId = updaterId; }
        /** 获取无 setter、无对应字段的只读更新时间。 */
        public Instant getUpdateTime() { return Instant.parse("2000-01-01T00:00:00Z"); }
    }

    /** 继承审计属性实体的测试 Mapper。 */
    interface InheritedItemMapper extends BaseMapper<InheritedItem> {
    }

    /** 缺少审计属性实体的测试 Mapper。 */
    interface MissingAuditItemMapper extends BaseMapper<MissingAuditItem> {
    }

    /** 创建审计属性只读实体的测试 Mapper。 */
    interface ReadOnlyCreatorItemMapper extends BaseMapper<ReadOnlyCreatorItem> {
    }
}
