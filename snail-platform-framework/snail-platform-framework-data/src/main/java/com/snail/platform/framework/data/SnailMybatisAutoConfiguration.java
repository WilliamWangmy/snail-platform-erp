package com.snail.platform.framework.data;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.core.clock.SystemSnailClock;
import com.snail.platform.framework.data.audit.AuditActorProvider;
import com.snail.platform.framework.data.audit.SnailMetaObjectHandler;
import com.snail.platform.framework.data.config.SnailDataProperties;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.mybatis.ModuleMapperDefinition;
import com.snail.platform.framework.data.mybatis.MybatisModuleRegistry;
import com.snail.platform.framework.data.tenant.SnailTenantLineHandler;
import com.snail.platform.framework.data.tenant.ControlledTenantExecutor;
import com.snail.platform.framework.data.tenant.CrossTenantAuditSink;
import com.snail.platform.framework.data.tenant.TenantAccessAuthorizer;
import com.snail.platform.framework.data.tenant.TenantProvider;
import com.snail.platform.framework.data.tenant.TenantTablePolicy;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * MyBatis-Plus 模块级自动装配：审计填充、租户策略、每模块会话工厂与插件链。
 * 在数据访问自动装配之后执行，且仅在类路径存在 {@link MybatisPlusInterceptor} 时生效。
 */
@AutoConfiguration(after = DataAutoConfiguration.class)
@ConditionalOnClass(MybatisPlusInterceptor.class)
public class SnailMybatisAutoConfiguration {

    /**
     * 创建审计公共字段填充器；业务未提供可信主体时写入阶段会拒绝匿名。
     *
     * @param clockProvider 统一时钟
     * @param actorProviders 可信审计主体提供者
     * @return 审计填充器
     */
    @Bean
    @ConditionalOnMissingBean
    public SnailMetaObjectHandler snailMetaObjectHandler(
            ObjectProvider<SnailClock> clockProvider, ObjectProvider<AuditActorProvider> actorProviders) {
        // 时钟缺失时退回系统时钟；主体提供者缺失时退回返回 null 的提供者，由填充器在写入时拒绝匿名。
        SnailClock clock = clockProvider.getIfAvailable();
        if (clock == null) {
            clock = SystemSnailClock.INSTANCE;
        }
        AuditActorProvider actorProvider = actorProviders.getIfAvailable();
        if (actorProvider == null) {
            actorProvider = () -> null;
        }
        return new SnailMetaObjectHandler(clock, actorProvider);
    }

    /**
     * 构建启动时固定的平台表精确白名单策略。
     *
     * @param properties 数据访问配置
     * @return 平台表策略
     */
    @Bean
    @ConditionalOnMissingBean
    public TenantTablePolicy snailTenantTablePolicy(SnailDataProperties properties) {
        // TenantTablePolicy 构造时会复制并校验白名单，因此白名单在启动时固定。
        return new TenantTablePolicy(properties.getTenant().getPlatformTables());
    }

    /**
     * 仅显式启用多租户时创建租户条件处理器；缺少可信租户上下文时查询失败。
     *
     * @param provider 可信租户身份提供者
     * @param policy 平台表白名单策略
     * @return 租户处理器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "snail.data.tenant", name = "enabled", havingValue = "true")
    public SnailTenantLineHandler snailTenantLineHandler(
            ObjectProvider<TenantProvider> provider, TenantTablePolicy policy) {
        // 未注册 TenantProvider 时退回返回 null 的提供者，真正取租户值时由处理器拒绝执行。
        TenantProvider tenantProvider = provider.getIfAvailable();
        if (tenantProvider == null) {
            tenantProvider = () -> null;
        }
        return new SnailTenantLineHandler(tenantProvider, policy);
    }

    /**
     * 安全域提供可信主体、跨租户授权和审计落点后，装配受控跨租户执行入口。
     * 仅在显式启用多租户且容器同时存在所需三类 Bean 时创建。
     *
     * @param tenantHandler 已启用的租户处理器
     * @param actorProvider 可信操作者提供者
     * @param authorizer 跨租户授权判定
     * @param auditSink 结果审计落点
     * @param clockProvider 统一时钟
     * @return 受控跨租户执行器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "snail.data.tenant", name = "enabled", havingValue = "true")
    @ConditionalOnBean({AuditActorProvider.class, TenantAccessAuthorizer.class, CrossTenantAuditSink.class})
    public ControlledTenantExecutor controlledTenantExecutor(
            SnailTenantLineHandler tenantHandler,
            AuditActorProvider actorProvider,
            TenantAccessAuthorizer authorizer,
            CrossTenantAuditSink auditSink,
            ObjectProvider<SnailClock> clockProvider) {
        // 时钟可缺省：未提供统一时钟时退回系统时钟，用于记录跨租户审计时刻。
        SnailClock clock = clockProvider.getIfAvailable();
        if (clock == null) {
            clock = SystemSnailClock.INSTANCE;
        }
        return new ControlledTenantExecutor(tenantHandler, actorProvider, authorizer, auditSink, clock);
    }

    /**
     * 按业务模块声明的 Mapper 范围构建独立 MyBatis-Plus 上下文。
     *
     * @param dataSources 模块数据源注册表
     * @param definitions 业务声明的 Mapper 范围
     * @param metaObjectHandler 审计公共字段填充器
     * @param tenantHandlers 启用时的租户处理器
     * @return 模块 MyBatis 注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public MybatisModuleRegistry snailMybatisModuleRegistry(
            ModuleDataSourceRegistry dataSources,
            ObjectProvider<ModuleMapperDefinition> definitions,
            SnailMetaObjectHandler metaObjectHandler,
            ObjectProvider<SnailTenantLineHandler> tenantHandlers) {
        // 按 Spring 排序规则汇总全部模块的 Mapper 定义；租户处理器仅启用时存在，缺失时传 null 表示不加租户拦截。
        return new MybatisModuleRegistry(
                dataSources, definitions.orderedStream().toList(), metaObjectHandler, tenantHandlers.getIfAvailable());
    }
}
