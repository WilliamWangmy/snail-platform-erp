package com.snail.platform.framework.data.datasource;

import com.snail.platform.framework.data.config.SnailDataProperties;
import com.snail.platform.framework.data.schema.ModuleSchemaRegistry;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

/**
 * 创建并管理每个拥有 Schema 的启用模块的逻辑数据访问入口及独立连接池生命周期。
 */
public final class ModuleDataSourceRegistry implements DisposableBean, AutoCloseable {

    /** 按模块注册顺序保存的只读访问入口映射；构造成功后不再修改。 */
    private final LinkedHashMap<String, ModuleDataAccess> modules;
    /** 本注册表创建并负责关闭的独立 Hikari 池，按创建顺序保存。 */
    private final List<HikariDataSource> ownedPools = new ArrayList<>();
    /** 模块到实际底层数据源的有序映射：独立池或共享主数据源。 */
    private final LinkedHashMap<String, DataSource> underlyingSources = new LinkedHashMap<>();
    /** 模块到是否使用独立池的有序标记，用于观测模式展示。 */
    private final LinkedHashMap<String, Boolean> independentModules = new LinkedHashMap<>();
    /** 模块到借出计数器的有序映射，计数器与该模块逻辑数据源共享。 */
    private final LinkedHashMap<String, ConnectionBorrowMetrics> borrowMetrics = new LinkedHashMap<>();
    /** 独立池是否已统一关闭；仅在 synchronized 的 closeOwnedPools 中读写。 */
    private boolean closed;

    /**
     * 构建全部模块访问入口。主数据源仅在存在共享模式模块时必需，不会借出裸连接；
     * 构建失败会先关闭本次已创建的独立池再抛出，主数据源仍由外部管理。
     *
     * @param schemas 已校验的 Schema 注册表
     * @param properties snail.data 配置
     * @param primaryDataSource Spring Boot 主数据源，可为空（全部模块独立时）
     * @throws IllegalStateException 共享模式模块缺少主数据源时
     */
    public ModuleDataSourceRegistry(
            ModuleSchemaRegistry schemas, SnailDataProperties properties, DataSource primaryDataSource) {
        LinkedHashMap<String, ModuleDataAccess> access = new LinkedHashMap<>();
        try {
            // 先在局部变量中构建，全部模块成功后再写入最终映射。
            for (Map.Entry<String, List<String>> entry : schemas.schemas().entrySet()) {
                String moduleId = entry.getKey();
                String primarySchema = schemas.requirePrimarySchema(moduleId);
                SnailDataProperties.Module moduleProperties = properties.getModules().get(moduleId);
                SnailDataProperties.Datasource ds =
                        moduleProperties == null ? null : moduleProperties.getDatasource();
                boolean independentPool = ds != null
                        && ds.getUrl() != null
                        && !ds.getUrl().isBlank()
                        && ds.getUsername() != null
                        && !ds.getUsername().isBlank()
                        && ds.getPassword() != null
                        && !ds.getPassword().isBlank();
                // URL、用户名和密码均非空白才创建独立池，否则使用共享主数据源。
                DataSource underlying;
                if (independentPool) {
                    HikariDataSource pool = createPool(moduleId, ds);
                    // 只有本注册表创建的独立池进入关闭列表；共享主数据源由外部管理。
                    ownedPools.add(pool);
                    underlying = pool;
                } else {
                    if (primaryDataSource == null) {
                        // 共享模式缺少主数据源时在构造阶段快速失败。
                        throw new IllegalStateException("snail.data.modules." + moduleId
                                + ".datasource: no primary DataSource is available for shared mode");
                    }
                    underlying = primaryDataSource;
                }
                ConnectionBorrowMetrics metrics = new ConnectionBorrowMetrics();
                // 每个模块使用独立的逻辑数据源和指标，并绑定该模块的主 Schema。
                DataSource logical = new SchemaBindingDataSource(underlying, primarySchema, metrics);
                JdbcTemplate template = new JdbcTemplate(logical);
                DataSourceTransactionManager transactionManager = new DataSourceTransactionManager(logical);
                // 禁止嵌套事务，遇到嵌套传播时直接失败。
                transactionManager.setNestedTransactionAllowed(false);
                access.put(moduleId, new ModuleDataAccess(moduleId, logical, template, transactionManager));
                underlyingSources.put(moduleId, underlying);
                independentModules.put(moduleId, independentPool);
                borrowMetrics.put(moduleId, metrics);
            }
        } catch (RuntimeException | Error failure) {
            // 构造失败时回收已创建的独立池，避免连接池泄漏；主数据源不会被关闭。
            closeOwnedPools();
            throw failure;
        }
        // 全部模块构建成功后才发布最终映射。
        this.modules = access;
    }

    /**
     * 为单个模块创建独立的 Hikari 连接池，并复制显式配置的池参数。
     *
     * @param moduleId 模块 id，用于组成池名
     * @param ds 已包含独立连接 URL 与凭据的数据源配置
     * @return 已启动的独立 Hikari 连接池
     * @throws RuntimeException Hikari 配置非法或连接池初始化失败时
     */
    private HikariDataSource createPool(String moduleId, SnailDataProperties.Datasource ds) {
        HikariConfig config = new HikariConfig();
        config.setPoolName("snail-data-" + moduleId);
        config.setJdbcUrl(ds.getUrl());
        config.setUsername(ds.getUsername());
        config.setPassword(ds.getPassword());
        // 驱动类名可选，空白时不显式覆盖，沿用 Hikari 的默认解析。
        if (ds.getDriverClassName() != null && !ds.getDriverClassName().isBlank()) {
            config.setDriverClassName(ds.getDriverClassName());
        }
        // 不在建池时绑定模块 Schema：空库首次启动时目标 Schema 尚未由 Flyway 创建。
        // 运行时由逻辑数据源每次借出连接后绑定并校验，迁移则走原始数据源。
        SnailDataProperties.Pool pool = ds.getPool();
        // 只复制显式提供的池参数，未配置项保留 Hikari 默认值。
        if (pool != null) {
            if (pool.getMaximumPoolSize() != null) {
                config.setMaximumPoolSize(pool.getMaximumPoolSize());
            }
            if (pool.getMinimumIdle() != null) {
                config.setMinimumIdle(pool.getMinimumIdle());
            }
            if (pool.getConnectionTimeout() != null) {
                config.setConnectionTimeout(pool.getConnectionTimeout());
            }
            if (pool.getValidationTimeout() != null) {
                config.setValidationTimeout(pool.getValidationTimeout());
            }
            if (pool.getIdleTimeout() != null) {
                config.setIdleTimeout(pool.getIdleTimeout());
            }
            if (pool.getMaxLifetime() != null) {
                config.setMaxLifetime(pool.getMaxLifetime());
            }
            if (pool.getKeepaliveTime() != null) {
                config.setKeepaliveTime(pool.getKeepaliveTime());
            }
            if (pool.getLeakDetectionThreshold() != null) {
                config.setLeakDetectionThreshold(pool.getLeakDetectionThreshold());
            }
        }
        return new HikariDataSource(config);
    }

    /**
     * 查询模块入口；未启用、未知或没有 Schema 时返回空。
     *
     * @param moduleId 模块 id，可为 {@code null}
     * @return 存在时返回模块访问入口，否则返回空 {@link Optional}
     */
    public Optional<ModuleDataAccess> find(String moduleId) {
        return Optional.ofNullable(modules.get(moduleId));
    }

    /**
     * 获取模块入口，不存在时快速失败。
     *
     * @param moduleId 模块 id
     * @return 模块访问入口
     * @throws IllegalArgumentException 模块不存在时
     */
    public ModuleDataAccess require(String moduleId) {
        ModuleDataAccess result = modules.get(moduleId);
        if (result == null) {
            throw new IllegalArgumentException("No module data access for module: " + moduleId);
        }
        return result;
    }

    /**
     * 获取模块入口，不存在时返回 {@code null}。
     *
     * @param moduleId 模块 id，可为 {@code null}
     * @return 模块访问入口；不存在时为 {@code null}
     */
    public ModuleDataAccess get(String moduleId) {
        return modules.get(moduleId);
    }

    /**
     * 按部署顺序返回全部模块入口，映射不可变。
     *
     * @return 模块到访问入口的有序映射
     */
    public Map<String, ModuleDataAccess> modules() {
        return Collections.unmodifiableMap(modules);
    }

    /**
     * 获取模块底层原始数据源，仅供 Flyway 在目标 Schema 尚未创建时执行建库迁移。
     * 业务读写不得直接使用该数据源，必须经由 {@link #require(String)} 获取的模块逻辑入口。
     *
     * @param moduleId 已注册模块 id
     * @return 该模块共享主数据源或独立连接池
     * @throws IllegalArgumentException 模块不存在时
     */
    public DataSource migrationDataSource(String moduleId) {
        DataSource result = underlyingSources.get(moduleId);
        if (result == null) {
            throw new IllegalArgumentException("No module data source for module: " + moduleId);
        }
        return result;
    }

    /**
     * 获取当前各模块连接池观测快照；不包含连接串、账号、密码或异常消息。
     *
     * @return 按部署顺序排列的池观测快照
     */
    public List<PoolMetrics> poolMetrics() {
        List<PoolMetrics> snapshots = new ArrayList<>(modules.size());
        for (String moduleId : modules.keySet()) {
            // 逐个实时读取，返回顺序与模块注册顺序一致。
            snapshots.add(snapshot(moduleId));
        }
        return List.copyOf(snapshots);
    }

    /**
     * 获取单个模块的实时连接池观测快照。
     *
     * @param moduleId 模块 id
     * @return 模块存在时返回快照，否则返回空
     */
    public Optional<PoolMetrics> poolMetricsFor(String moduleId) {
        if (!modules.containsKey(moduleId)) {
            return Optional.empty();
        }
        return Optional.of(snapshot(moduleId));
    }

    /**
     * 读取单个已注册模块的连接池观测值并组装快照。
     * 池状态不可读时相应数值保持 -1，避免把未知状态误报为 0。
     *
     * @param moduleId 已注册模块 id
     * @return 不含连接串、凭据或异常消息的观测快照
     */
    private PoolMetrics snapshot(String moduleId) {
        DataSource underlying = underlyingSources.get(moduleId);
        ConnectionBorrowMetrics metrics = borrowMetrics.get(moduleId);
        // 先填不可读时的哨兵值，后续只覆盖能够安全读取的字段。
        boolean hikariAvailable = false;
        String poolName = underlying == null ? "" : underlying.getClass().getSimpleName();
        int maximumPoolSize = -1;
        int activeConnections = -1;
        int idleConnections = -1;
        int threadsAwaitingConnection = -1;
        int totalConnections = -1;
        if (underlying instanceof HikariDataSource hikari) {
            // 只有 Hikari 池可读取池名、规模与 MXBean 状态；非 Hikari 数据源保留类名。
            poolName = hikari.getPoolName();
            maximumPoolSize = hikari.getMaximumPoolSize();
            try {
                HikariPoolMXBean pool = hikari.getHikariPoolMXBean();
                if (pool != null) {
                    // MXBean 非空才读取实时连接状态，并将 hikariAvailable 置为 true。
                    hikariAvailable = true;
                    activeConnections = pool.getActiveConnections();
                    idleConnections = pool.getIdleConnections();
                    threadsAwaitingConnection = pool.getThreadsAwaitingConnection();
                    totalConnections = pool.getTotalConnections();
                }
            } catch (RuntimeException ignored) {
                // 池尚未启动或已关闭时不读取 JMX 状态，避免观测路径影响业务关闭流程。
            }
        }
        // 运行状态不可读时保留 -1；累计借出指标仍取自本模块自己的计数器。
        return new PoolMetrics(
                moduleId,
                poolName,
                independentModules.getOrDefault(moduleId, false) ? "independent" : "shared",
                hikariAvailable,
                activeConnections,
                idleConnections,
                threadsAwaitingConnection,
                totalConnections,
                maximumPoolSize,
                metrics.completedAcquisitions(),
                metrics.totalAcquisitionNanos(),
                metrics.timeoutFailures());
    }

    /**
     * 单个模块所使用连接池的无敏感信息观测快照。
     *
     * @param moduleId 模块 id
     * @param poolName Hikari 池名；非 Hikari 数据源使用数据源类型名
     * @param mode 共享或独立模式：{@code shared} / {@code independent}
     * @param hikariAvailable 当前是否能从 Hikari 读取池状态
     * @param activeConnections 活跃连接数，不可读时为 -1
     * @param idleConnections 空闲连接数，不可读时为 -1
     * @param threadsAwaitingConnection 等待连接的线程数，不可读时为 -1
     * @param totalConnections 当前总连接数，不可读时为 -1
     * @param maximumPoolSize 池最大连接数，不可读时为 -1
     * @param completedAcquisitions 成功借出连接的累计次数
     * @param totalAcquisitionNanos 成功借出连接的累计耗时，单位纳秒
     * @param timeoutFailures 连接借出等待超时的累计次数
     */
    public record PoolMetrics(
            String moduleId,
            String poolName,
            String mode,
            boolean hikariAvailable,
            int activeConnections,
            int idleConnections,
            int threadsAwaitingConnection,
            int totalConnections,
            int maximumPoolSize,
            long completedAcquisitions,
            long totalAcquisitionNanos,
            long timeoutFailures) {}

    /**
     * 获取本注册表已登记的独立连接池数量，包含已关闭的池。
     *
     * @return 已创建的独立连接池总数；关闭后不清零
     */
    public int ownedPoolCount() {
        return ownedPools.size();
    }

    /**
     * 返回由本注册表拥有、调用时尚未关闭的独立连接池数量。
     *
     * @return 运行中的独立连接池数量（调用时的瞬时观测）
     */
    public long activeOwnedPoolCount() {
        return ownedPools.stream().filter(pool -> !pool.isClosed()).count();
    }

    /**
     * Spring Bean 销毁回调：关闭本注册表创建的独立连接池，不关闭共享主数据源。
     */
    @Override
    public void destroy() {
        closeOwnedPools();
    }

    /**
     * 关闭本注册表创建的独立连接池，与 {@link #destroy()} 共用幂等关闭逻辑。
     */
    @Override
    public void close() {
        closeOwnedPools();
    }

    /**
     * 串行、幂等地逆序关闭全部独立连接池，不关闭共享主数据源。
     * 单个池关闭抛出的 RuntimeException 会被忽略，以便继续释放其余池。
     */
    private synchronized void closeOwnedPools() {
        // closed 只在此同步方法中读写，保证并发或重复关闭最多执行一次。
        if (closed) {
            return;
        }
        closed = true;
        // 按创建顺序的逆序关闭，先释放后创建的连接池。
        for (int index = ownedPools.size() - 1; index >= 0; index--) {
            try {
                ownedPools.get(index).close();
            } catch (RuntimeException ignored) {
                // 继续关闭其他独立池，不触碰主数据源
            }
        }
    }
}
