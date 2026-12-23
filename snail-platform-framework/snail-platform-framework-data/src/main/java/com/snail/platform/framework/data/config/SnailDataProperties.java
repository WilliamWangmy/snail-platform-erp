package com.snail.platform.framework.data.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * framework-data 的配置绑定入口，前缀为 {@code snail.data}。
 *
 * <p>密码只保存在进程内的配置对象中，不提供带密码的字符串表示。</p>
 */
@ConfigurationProperties(prefix = "snail.data")
public class SnailDataProperties {

    /** 是否在启动时执行启用且有迁移脚本的模块。 */
    private boolean flywayEnabled = true;

    /** 多租户行级隔离配置。 */
    private Tenant tenant = new Tenant();

    /** 迁移并发锁重试配置。 */
    private Migration migration = new Migration();

    /** 按模块 id 配置的 Schema 覆盖与独立数据源。 */
    private Map<String, Module> modules = new LinkedHashMap<>();

    /**
     * 获取是否执行启动迁移。
     *
     * @return true 表示执行迁移
     */
    public boolean isFlywayEnabled() {
        return flywayEnabled;
    }

    /**
     * 设置是否执行启动迁移。
     *
     * @param flywayEnabled 是否执行迁移
     */
    public void setFlywayEnabled(boolean flywayEnabled) {
        this.flywayEnabled = flywayEnabled;
    }

    /**
     * 获取多租户配置。
     *
     * @return 多租户配置
     */
    public Tenant getTenant() {
        return tenant;
    }

    /**
     * 设置多租户配置。
     *
     * @param tenant 多租户配置，null 时重置为默认配置
     */
    public void setTenant(Tenant tenant) {
        this.tenant = tenant == null ? new Tenant() : tenant;
    }

    /**
     * 获取迁移配置。
     *
     * @return 迁移配置
     */
    public Migration getMigration() {
        return migration;
    }

    /**
     * 设置迁移配置。
     *
     * @param migration 迁移配置，null 时重置为默认配置
     */
    public void setMigration(Migration migration) {
        this.migration = migration == null ? new Migration() : migration;
    }

    /**
     * 获取模块配置。
     *
     * @return 按配置顺序保存的模块配置
     */
    public Map<String, Module> getModules() {
        return modules;
    }

    /**
     * 设置模块配置。
     *
     * @param modules 模块配置，null 时置为空映射，非空时按原顺序复制
     */
    public void setModules(Map<String, Module> modules) {
        this.modules = modules == null ? new LinkedHashMap<>() : new LinkedHashMap<>(modules);
    }

    /**
     * 多租户配置。
     */
    public static class Tenant {

        /** 是否启用 tenant_id 行级隔离。 */
        private boolean enabled;

        /** 不参与租户过滤的全局平台表精确白名单。 */
        private List<String> platformTables = new ArrayList<>();

        /**
         * 获取是否启用多租户拦截。
         *
         * @return 是否启用
         */
        public boolean isEnabled() {
            return enabled;
        }

        /**
         * 设置是否启用多租户拦截。
         *
         * @param enabled 是否启用
         */
        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        /**
         * 获取平台表白名单。
         *
         * @return 表名列表
         */
        public List<String> getPlatformTables() {
            return platformTables;
        }

        /**
         * 设置平台表白名单。
         *
         * @param platformTables 表名列表，null 时置为空列表，非空时复制一份
         */
        public void setPlatformTables(List<String> platformTables) {
            this.platformTables = platformTables == null ? new ArrayList<>() : new ArrayList<>(platformTables);
        }
    }

    /**
     * Flyway 并发锁配置。
     */
    public static class Migration {

        /** 覆盖 Flyway 默认锁重试次数；为空时沿用 Flyway 默认值。 */
        private Integer lockRetryCount;

        /**
         * 获取迁移锁重试次数。
         *
         * @return 重试次数，可为空
         */
        public Integer getLockRetryCount() {
            return lockRetryCount;
        }

        /**
         * 设置迁移锁重试次数。
         *
         * @param lockRetryCount 空表示沿用 Flyway 默认值，非负性由启动校验负责
         */
        public void setLockRetryCount(Integer lockRetryCount) {
            this.lockRetryCount = lockRetryCount;
        }
    }

    /**
     * 单个启用模块的部署配置。
     */
    public static class Module {

        /** 部署级 Schema 覆盖，仅单 Schema 模块可用。 */
        private String schema;

        /** 独立数据源配置；为空表示共享主数据源。 */
        private Datasource datasource;

        /**
         * 获取 Schema 覆盖。
         *
         * @return Schema 覆盖
         */
        public String getSchema() {
            return schema;
        }

        /**
         * 设置 Schema 覆盖。
         *
         * @param schema Schema 名，合法性由启动校验负责
         */
        public void setSchema(String schema) {
            this.schema = schema;
        }

        /**
         * 获取独立数据源配置。
         *
         * @return 独立数据源配置，可为空
         */
        public Datasource getDatasource() {
            return datasource;
        }

        /**
         * 设置独立数据源配置。
         *
         * @param datasource 独立数据源配置，null 表示共享主数据源
         */
        public void setDatasource(Datasource datasource) {
            this.datasource = datasource;
        }
    }

    /**
     * 模块独立数据源配置。凭据只能由环境变量或密钥管理注入。
     */
    public static class Datasource {

        /** 独立数据源 JDBC URL。 */
        private String url;

        /** 独立数据源账号。 */
        private String username;

        /** 独立数据源密码。 */
        private String password;

        /** MySQL 驱动类名。 */
        private String driverClassName;

        /** 模块独立 HikariCP 参数。 */
        private Pool pool;

        /** 获取独立数据源 JDBC URL。 */
        public String getUrl() {
            return url;
        }

        /** 设置独立数据源 JDBC URL。 */
        public void setUrl(String url) {
            this.url = url;
        }

        /** 获取独立数据源账号。 */
        public String getUsername() {
            return username;
        }

        /** 设置独立数据源账号。 */
        public void setUsername(String username) {
            this.username = username;
        }

        /** 获取独立数据源密码。 */
        public String getPassword() {
            return password;
        }

        /** 设置独立数据源密码。 */
        public void setPassword(String password) {
            this.password = password;
        }

        /** 获取 MySQL 驱动类名。 */
        public String getDriverClassName() {
            return driverClassName;
        }

        /** 设置 MySQL 驱动类名。 */
        public void setDriverClassName(String driverClassName) {
            this.driverClassName = driverClassName;
        }

        /** 获取模块独立 HikariCP 参数。 */
        public Pool getPool() {
            return pool;
        }

        /** 设置模块独立 HikariCP 参数。 */
        public void setPool(Pool pool) {
            this.pool = pool;
        }

        /** 仅暴露 URL 是否已配置，避免凭据进入日志或异常文本。 */
        @Override
        public String toString() {
            return "Datasource{urlConfigured=" + (url != null && !url.isBlank()) + "}";
        }
    }

    /**
     * 独立连接池参数；仅声明过的字段覆盖 HikariCP 默认值，时间字段单位均为毫秒。
     */
    public static class Pool {

        /** 最大连接数。 */
        private Integer maximumPoolSize;
        /** 最小空闲连接数。 */
        private Integer minimumIdle;
        /** 获取连接的超时时间（毫秒）。 */
        private Long connectionTimeout;
        /** 连接可用性校验超时时间（毫秒）。 */
        private Long validationTimeout;
        /** 空闲连接被回收前的等待时间（毫秒）。 */
        private Long idleTimeout;
        /** 连接最长存活时间（毫秒）。 */
        private Long maxLifetime;
        /** 空闲连接保活检查间隔（毫秒）。 */
        private Long keepaliveTime;
        /** 连接泄漏检测阈值（毫秒）。 */
        private Long leakDetectionThreshold;

        /** 获取最大连接数。 */
        public Integer getMaximumPoolSize() {
            return maximumPoolSize;
        }

        /** 设置最大连接数。 */
        public void setMaximumPoolSize(Integer maximumPoolSize) {
            this.maximumPoolSize = maximumPoolSize;
        }

        /** 获取最小空闲连接数。 */
        public Integer getMinimumIdle() {
            return minimumIdle;
        }

        /** 设置最小空闲连接数。 */
        public void setMinimumIdle(Integer minimumIdle) {
            this.minimumIdle = minimumIdle;
        }

        /** 获取连接超时时间（毫秒）。 */
        public Long getConnectionTimeout() {
            return connectionTimeout;
        }

        /** 设置连接超时时间（毫秒）。 */
        public void setConnectionTimeout(Long connectionTimeout) {
            this.connectionTimeout = connectionTimeout;
        }

        /** 获取连接校验超时时间（毫秒）。 */
        public Long getValidationTimeout() {
            return validationTimeout;
        }

        /** 设置连接校验超时时间（毫秒）。 */
        public void setValidationTimeout(Long validationTimeout) {
            this.validationTimeout = validationTimeout;
        }

        /** 获取空闲超时时间（毫秒）。 */
        public Long getIdleTimeout() {
            return idleTimeout;
        }

        /** 设置空闲超时时间（毫秒）。 */
        public void setIdleTimeout(Long idleTimeout) {
            this.idleTimeout = idleTimeout;
        }

        /** 获取连接最长存活时间（毫秒）。 */
        public Long getMaxLifetime() {
            return maxLifetime;
        }

        /** 设置连接最长存活时间（毫秒）。 */
        public void setMaxLifetime(Long maxLifetime) {
            this.maxLifetime = maxLifetime;
        }

        /** 获取保活检查间隔（毫秒）。 */
        public Long getKeepaliveTime() {
            return keepaliveTime;
        }

        /** 设置保活检查间隔（毫秒）。 */
        public void setKeepaliveTime(Long keepaliveTime) {
            this.keepaliveTime = keepaliveTime;
        }

        /** 获取连接泄漏检测阈值（毫秒）。 */
        public Long getLeakDetectionThreshold() {
            return leakDetectionThreshold;
        }

        /** 设置连接泄漏检测阈值（毫秒）。 */
        public void setLeakDetectionThreshold(Long leakDetectionThreshold) {
            this.leakDetectionThreshold = leakDetectionThreshold;
        }
    }
}
