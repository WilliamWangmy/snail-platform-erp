package com.snail.platform.framework.data;

import com.snail.platform.framework.bootstrap.deployment.DeploymentAutoConfiguration;
import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.core.clock.SystemSnailClock;
import com.snail.platform.framework.data.audit.AuditActorProvider;
import com.snail.platform.framework.data.audit.AuditMaintenanceAuditSink;
import com.snail.platform.framework.data.audit.AuditMaintenanceExecutor;
import com.snail.platform.framework.data.config.DataPropertiesValidator;
import com.snail.platform.framework.data.config.SnailDataProperties;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.migration.FlywayMigrationRegistrar;
import com.snail.platform.framework.data.migration.FlywayMigrationRunner;
import com.snail.platform.framework.data.schema.ModuleSchemaRegistry;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 数据访问基础设施自动装配：配置校验、Schema 与数据源注册以及 Flyway 启动迁移。
 * 在部署装配完成后生效并启用 {@link SnailDataProperties} 绑定，各 Bean 仅在容器缺少同类型 Bean 时创建。
 */
@AutoConfiguration(after = DeploymentAutoConfiguration.class)
@EnableConfigurationProperties(SnailDataProperties.class)
public class DataAutoConfiguration {

    /**
     * 校验 snail.data 配置与部署报告的一致性。
     *
     * @return 配置校验器
     */
    @Bean
    @ConditionalOnMissingBean
    public DataPropertiesValidator snailDataPropertiesValidator() {
        return new DataPropertiesValidator();
    }

    /**
     * 解析并校验所有启用模块的有效 Schema。
     *
     * @param validator 配置校验器
     * @param report 部署装配报告
     * @param properties 数据访问配置
     * @return Schema 注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public ModuleSchemaRegistry snailModuleSchemaRegistry(
            DataPropertiesValidator validator, DeploymentReport report, SnailDataProperties properties) {
        // 先校验配置与部署报告的一致性，校验失败会阻止后续注册。
        validator.validate(properties, report);
        return new ModuleSchemaRegistry(report, properties);
    }

    /**
     * 为拥有 Schema 的启用模块创建逻辑数据访问入口。
     *
     * @param schemas Schema 注册表
     * @param properties 数据访问配置
     * @param primaryDataSource 主数据源，全部独立部署时可为空
     * @return 模块数据源注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public ModuleDataSourceRegistry snailModuleDataSourceRegistry(
            ModuleSchemaRegistry schemas,
            SnailDataProperties properties,
            ObjectProvider<DataSource> primaryDataSource) {
        // 主数据源通过 ObjectProvider 可选获取：全部模块独立部署时允许为空，由注册表按模式判定。
        return new ModuleDataSourceRegistry(schemas, properties, primaryDataSource.getIfAvailable());
    }

    /**
     * 创建按模块分流数据源的 Flyway 迁移注册器。
     *
     * @param report 部署装配报告
     * @param properties 数据访问配置
     * @param schemas Schema 注册表
     * @param dataSources 模块数据源注册表
     * @return 迁移注册器
     */
    @Bean
    @ConditionalOnMissingBean
    public FlywayMigrationRegistrar flywayMigrationRegistrar(
            DeploymentReport report,
            SnailDataProperties properties,
            ModuleSchemaRegistry schemas,
            ModuleDataSourceRegistry dataSources) {
        // 构造注册器只保存依赖，实际迁移由启动执行器触发。
        return new FlywayMigrationRegistrar(report, properties, schemas, dataSources);
    }

    /**
     * 在应用启动阶段执行各模块迁移，任一模块失败即终止启动。
     *
     * @param registrar 迁移注册器
     * @return 启动迁移执行器
     */
    @Bean
    @ConditionalOnMissingBean
    public FlywayMigrationRunner snailFlywayMigrationRunner(FlywayMigrationRegistrar registrar) {
        return new FlywayMigrationRunner(registrar);
    }

    /**
     * 可信主体与结果审计落点就绪时，装配受控审计维护入口。
     *
     * @param dataSources 模块数据源注册表
     * @param clockProvider 统一时钟
     * @param actorProviders 可信操作者提供者
     * @param auditSinks 审计落点
     * @return 受控审计维护执行器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean({AuditActorProvider.class, AuditMaintenanceAuditSink.class})
    public AuditMaintenanceExecutor auditMaintenanceExecutor(
            ModuleDataSourceRegistry dataSources,
            ObjectProvider<SnailClock> clockProvider,
            ObjectProvider<AuditActorProvider> actorProviders,
            ObjectProvider<AuditMaintenanceAuditSink> auditSinks) {
        // 时钟可缺省：未提供统一时钟时退回系统时钟。
        SnailClock clock = clockProvider.getIfAvailable();
        if (clock == null) {
            clock = SystemSnailClock.INSTANCE;
        }
        // 条件注解已确保可信操作者与审计落点存在，这里直接取用。
        return new AuditMaintenanceExecutor(
                dataSources, clock, actorProviders.getObject(), auditSinks.getObject());
    }
}
