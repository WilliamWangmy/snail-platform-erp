package com.snail.platform.framework.data.config;

import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.util.StringUtils;

/**
 * 校验 snail.data 配置与部署报告的一致性；模块相关错误信息包含模块 id 与属性名。
 */
public final class DataPropertiesValidator {

    /** 与 bootstrap 元数据一致的 Schema 命名规则。 */
    private static final Pattern SCHEMA = Pattern.compile("^snail_[a-z0-9_]+$");
    /** 平台表只允许小写常量名，拒绝通配符、表达式和 SQL 片段。 */
    private static final Pattern TABLE = Pattern.compile("^[a-z][a-z0-9_]*$");

    /**
     * 执行全部无数据库依赖的启动校验。
     * 依次检查生效 Schema 冲突、模块配置归属与参数、租户平台表白名单和迁移锁重试次数。
     *
     * @param properties 待校验配置，不得为 null
     * @param report 部署装配报告，不得为 null 且自身必须有效
     * @throws IllegalArgumentException 配置缺失或任一校验不通过
     * @throws IllegalStateException 部署报告存在缺失的强依赖或循环依赖
     */
    public void validate(SnailDataProperties properties, DeploymentReport report) {
        // 缺少配置或部署报告时无法继续校验
        if (properties == null || report == null) {
            throw new IllegalArgumentException("snail.data properties and deployment report are required");
        }
        // 先确认部署报告自身没有缺失强依赖或循环依赖
        report.requireValid();
        // 已启用模块 id 集合，用于拒绝未知或已禁用模块的配置
        Set<String> enabled = Set.copyOf(report.enabledModuleIds());
        // 记录各启用模块实际生效的 Schema，用于发现跨模块占用同一 Schema
        Set<String> effectiveSchemas = new HashSet<>();
        for (String moduleId : report.enabledModuleIds()) {
            java.util.List<String> declared = report.moduleSchemas().getOrDefault(moduleId, java.util.List.of());
            SnailDataProperties.Module configured = properties.getModules().get(moduleId);
            // 配置了非空白 Schema 即视为部署级覆盖
            boolean override = configured != null
                    && configured.getSchema() != null
                    && !configured.getSchema().isBlank();
            if (override && declared.size() == 1) {
                // 只有单 Schema 模块可被覆盖，登记覆盖后的恰好一个 Schema
                if (!effectiveSchemas.add(configured.getSchema())) {
                    throw new IllegalArgumentException(
                            "snail.data.modules." + moduleId + ".schema: effective schema already used by another module");
                }
            } else {
                // 未覆盖或多 Schema 模块逐个登记声明的 Schema，重复即冲突
                for (String schema : declared) {
                    if (!effectiveSchemas.add(schema)) {
                        throw new IllegalArgumentException(
                                "snail.data.modules." + moduleId + ".schema: effective schema already used by another module");
                    }
                }
            }
        }
        // 再校验配置中出现的模块：必须已启用且配置不能为 null
        for (String moduleId : properties.getModules().keySet()) {
            SnailDataProperties.Module module = properties.getModules().get(moduleId);
            if (!enabled.contains(moduleId)) {
                // 未知或已禁用模块不允许出现在配置中
                throw new IllegalArgumentException("snail.data.modules." + moduleId + ": unknown or disabled module");
            }
            if (module == null) {
                // 显式的 null 模块配置非法
                throw new IllegalArgumentException("snail.data.modules." + moduleId + ": module config must not be null");
            }
            validateModule(moduleId, module, report);
        }
        validateTenant(properties.getTenant());
        Integer retry = properties.getMigration().getLockRetryCount();
        // 未配置重试次数时沿用 Flyway 默认值，配置为负数则拒绝
        if (retry != null && retry < 0) {
            throw new IllegalArgumentException("snail.data.migration.lock-retry-count must not be negative");
        }
    }

    /**
     * 校验单个模块的 Schema 覆盖与独立数据源参数。
     * 数据源的所有字段均为空白且未配置连接池时视为未启用；否则 url、username、password 必须同时有非空白文本，driverClassName 可选。
     *
     * @throws IllegalArgumentException Schema 覆盖非法或独立数据源参数不完整
     */
    private void validateModule(String moduleId, SnailDataProperties.Module module, DeploymentReport report) {
        String override = module.getSchema();
        // 仅非空白 Schema 视为覆盖
        if (override != null && !override.isBlank()) {
            // 只接受与部署元数据一致的小写 Schema 命名
            if (!SCHEMA.matcher(override).matches()) {
                throw new IllegalArgumentException("snail.data.modules." + moduleId + ".schema: invalid schema '" + override + "'");
            }
            // 覆盖只允许作用于恰好声明一个 Schema 的模块
            int count = report.moduleSchemas().getOrDefault(moduleId, java.util.List.of()).size();
            if (count != 1) {
                throw new IllegalArgumentException(
                        "snail.data.modules." + moduleId + ".schema: override requires exactly one declared schema");
            }
        } else if (override != null) {
            // null 表示不覆盖，显式空串或空白串则拒绝
            throw new IllegalArgumentException("snail.data.modules." + moduleId + ".schema must not be blank");
        }
        SnailDataProperties.Datasource ds = module.getDatasource();
        // 未配置独立数据源时无需继续校验
        if (ds == null) {
            return;
        }
        boolean url = StringUtils.hasText(ds.getUrl());
        boolean user = StringUtils.hasText(ds.getUsername());
        boolean password = StringUtils.hasText(ds.getPassword());
        boolean driver = StringUtils.hasText(ds.getDriverClassName());
        // 任一数据源字段或连接池非空，即视为尝试启用独立数据源
        boolean partial = url || user || password || driver || ds.getPool() != null;
        // 全部为空时等同未配置独立数据源
        if (!partial) {
            return;
        }
        // 核心连接凭据必须成组提供，驱动类名不强制
        if (!(url && user && password)) {
            throw new IllegalArgumentException(
                    "snail.data.modules." + moduleId + ".datasource: url, username and password must be provided together");
        }
        validatePool(moduleId, ds.getPool());
    }

    /**
     * 校验连接池参数；null 直接通过，非空值必须为正，时间字段还需不小于各自的毫秒下限，且最小空闲连接数不得超过最大连接数。
     *
     * @throws IllegalArgumentException 任一数值越界或最小空闲数大于最大连接数
     */
    private void validatePool(String moduleId, SnailDataProperties.Pool pool) {
        if (pool == null) {
            return;
        }
        String prefix = "snail.data.modules." + moduleId + ".datasource.pool.";
        // 所有已声明的数值都必须为正数
        requirePositive(prefix + "maximum-pool-size", pool.getMaximumPoolSize());
        requirePositive(prefix + "minimum-idle", pool.getMinimumIdle());
        requirePositive(prefix + "connection-timeout", pool.getConnectionTimeout());
        requirePositive(prefix + "validation-timeout", pool.getValidationTimeout());
        requirePositive(prefix + "idle-timeout", pool.getIdleTimeout());
        requirePositive(prefix + "max-lifetime", pool.getMaxLifetime());
        requirePositive(prefix + "keepalive-time", pool.getKeepaliveTime());
        requirePositive(prefix + "leak-detection-threshold", pool.getLeakDetectionThreshold());
        // 以下为各时间字段的毫秒下限
        if (pool.getConnectionTimeout() != null && pool.getConnectionTimeout() < 250) {
            throw new IllegalArgumentException(prefix + "connection-timeout must be at least 250ms");
        }
        if (pool.getValidationTimeout() != null && pool.getValidationTimeout() < 250) {
            throw new IllegalArgumentException(prefix + "validation-timeout must be at least 250ms");
        }
        if (pool.getIdleTimeout() != null && pool.getIdleTimeout() < 10000) {
            throw new IllegalArgumentException(prefix + "idle-timeout must be at least 10000ms");
        }
        if (pool.getMaxLifetime() != null && pool.getMaxLifetime() < 30000) {
            throw new IllegalArgumentException(prefix + "max-lifetime must be at least 30000ms");
        }
        if (pool.getLeakDetectionThreshold() != null && pool.getLeakDetectionThreshold() < 2000) {
            throw new IllegalArgumentException(prefix + "leak-detection-threshold must be at least 2000ms");
        }
        if (pool.getKeepaliveTime() != null && pool.getKeepaliveTime() < 30000) {
            throw new IllegalArgumentException(prefix + "keepalive-time must be at least 30000ms");
        }
        // 最小空闲连接数不得超过最大连接数
        if (pool.getMinimumIdle() != null && pool.getMaximumPoolSize() != null
                && pool.getMinimumIdle() > pool.getMaximumPoolSize()) {
            throw new IllegalArgumentException(prefix + "minimum-idle must not exceed maximum-pool-size");
        }
    }

    /**
     * 校验数值是否为正；null 表示未配置，直接放行。
     *
     * @throws IllegalArgumentException 值小于等于 0
     */
    private void requirePositive(String key, Number value) {
        if (value != null && value.longValue() <= 0) {
            throw new IllegalArgumentException(key + " must be positive");
        }
    }

    /**
     * 校验租户平台表白名单：每项必须是合法的小写精确表名，且不允许重复。
     *
     * @throws IllegalArgumentException 表名为 null、格式非法或重复
     */
    private void validateTenant(SnailDataProperties.Tenant tenant) {
        // 记录已出现的表名，用于查重
        Set<String> seen = new HashSet<>();
        for (String table : tenant.getPlatformTables()) {
            // 只接受小写字母开头的常量表名，拒绝通配符、表达式或 SQL 片段
            if (table == null || !TABLE.matcher(table).matches()) {
                throw new IllegalArgumentException("snail.data.tenant.platform-tables: invalid exact table name '" + table + "'");
            }
            // 同一表重复出现时拒绝
            if (!seen.add(table)) {
                throw new IllegalArgumentException("snail.data.tenant.platform-tables: duplicate table '" + table + "'");
            }
        }
    }
}
