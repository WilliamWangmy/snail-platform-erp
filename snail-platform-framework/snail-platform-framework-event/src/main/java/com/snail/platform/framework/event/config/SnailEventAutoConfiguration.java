package com.snail.platform.framework.event.config;

import com.snail.platform.framework.event.context.EventLocaleContext;
import com.snail.platform.framework.event.context.EventTenantContext;
import com.snail.platform.framework.event.integration.I18nEventLocaleContext;
import com.snail.platform.framework.event.integration.SecurityEventTenantContext;
import com.snail.platform.framework.event.publish.EventPublisherFactory;
import com.snail.platform.framework.event.relay.EventCleanup;
import com.snail.platform.framework.event.relay.EventCleanupWorker;
import com.snail.platform.framework.event.relay.OutboxRelay;
import com.snail.platform.framework.event.relay.OutboxRelayWorker;
import com.snail.platform.framework.event.retry.EventRecoveryAuditSink;
import com.snail.platform.framework.event.retry.EventRecoveryAuthorizer;
import com.snail.platform.framework.event.retry.EventRecoveryService;
import com.snail.platform.framework.event.retry.JdbcEventRecoveryAuditSink;
import com.snail.platform.framework.event.serial.EventJsonCodec;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import com.snail.platform.framework.event.subscribe.EventSubscriptionRegistry;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * framework-event 自动装配；核心在缺少可选模块时仍可独立加载。
 */
@AutoConfiguration(afterName = {
        "com.snail.platform.framework.data.DataAutoConfiguration",
        "com.snail.platform.framework.security.SecurityAutoConfiguration",
        "com.snail.platform.framework.i18n.I18nAutoConfiguration"})
@EnableConfigurationProperties(SnailEventProperties.class)
@ConditionalOnProperty(prefix = "snail.event", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SnailEventAutoConfiguration {

    /**
     * 注册默认 JSON 编解码器。
     *
     * @return 编解码器
     */
    @Bean
    @ConditionalOnMissingBean
    public EventJsonCodec eventJsonCodec() {
        return new EventJsonCodec();
    }

    /**
     * 冻结应用声明的全部本地订阅。
     *
     * @param subscriptions Spring 订阅 Bean
     * @return 订阅注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public EventSubscriptionRegistry eventSubscriptionRegistry(ObjectProvider<EventSubscription<?>> subscriptions) {
        return new EventSubscriptionRegistry(subscriptions.orderedStream().toList());
    }

    /**
     * 注册默认可替换时钟。
     *
     * @return UTC 系统时钟
     */
    @Bean
    @ConditionalOnMissingBean
    public Clock eventClock() {
        return Clock.systemUTC();
    }

    /** framework-data 存在时的多数据源资源装配。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry")
    static class DataIntegration {

        /**
         * 将每个启用模块的 ModuleDataAccess 映射为事件资源。
         *
         * @param registry 模块数据源注册表
         * @param properties 事件配置
         * @param subscriptions 订阅注册表
         * @return 事件资源提供者
         */
        @Bean
        @ConditionalOnBean(type = "com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry")
        @ConditionalOnMissingBean
        public EventModuleResourcesProvider eventModuleResourcesProvider(
                com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry registry,
                SnailEventProperties properties,
                EventSubscriptionRegistry subscriptions) {
            var available = registry.modules();
            Set<String> enabled = new LinkedHashSet<>(properties.getModules());
            subscriptions.all().forEach(subscription -> enabled.add(subscription.moduleId()));
            for (String module : enabled) {
                if (!available.containsKey(module)) {
                    throw new IllegalStateException("framework-event module is not registered: " + module);
                }
            }
            List<EventModuleResources> resources = new ArrayList<>();
            available.values().stream()
                    .filter(access -> enabled.contains(access.moduleId()))
                    .forEach(access -> resources.add(new EventModuleResources(
                            access.moduleId(), access.dataSource(), access.jdbcTemplate(), access.transactionManager())));
            return new EventModuleResourcesProvider(resources);
        }

        /**
         * 创建按模块获取的发布器工厂，每个发布器只使用所属模块的数据源和事务。
         *
         * @param provider 模块资源
         * @param subscriptions 订阅注册表
         * @param codec 编解码器
         * @param properties 事件配置
         * @param tenantContext 可选租户适配
         * @param localeContext 可选 Locale 适配
         * @param clock 时钟
         * @return 发布器工厂
         */
        @Bean
        @ConditionalOnBean(EventModuleResourcesProvider.class)
        @ConditionalOnMissingBean
        public EventPublisherFactory eventPublisherFactory(
                EventModuleResourcesProvider provider,
                EventSubscriptionRegistry subscriptions,
                EventJsonCodec codec,
                SnailEventProperties properties,
                ObjectProvider<EventTenantContext> tenantContext,
                ObjectProvider<EventLocaleContext> localeContext,
                Clock clock) {
            return new EventPublisherFactory(provider.all(), subscriptions, codec, properties,
                    tenantContext.getIfAvailable(), localeContext.getIfAvailable(), clock);
        }

        /**
         * 启动时校验 Outbox、投递与本地消费 Inbox 表已通过模块迁移建立。
         *
         * @param provider 模块资源
         * @param subscriptions 订阅注册表
         * @return 启动校验器
         */
        @Bean
        @ConditionalOnBean(EventModuleResourcesProvider.class)
        @ConditionalOnMissingBean
        public EventSchemaVerifier eventSchemaVerifier(
                EventModuleResourcesProvider provider, EventSubscriptionRegistry subscriptions) {
            return new EventSchemaVerifier(provider, subscriptions);
        }

        /**
         * 创建内置中继。
         *
         * @param provider 模块资源
         * @param subscriptions 订阅注册表
         * @param codec 编解码器
         * @param properties 事件配置
         * @param tenantContext 可选租户适配
         * @param localeContext 可选 Locale 适配
         * @param clock 时钟
         * @return 中继
         */
        @Bean(destroyMethod = "close")
        @ConditionalOnBean(EventModuleResourcesProvider.class)
        @ConditionalOnMissingBean
        public OutboxRelay outboxRelay(
                EventModuleResourcesProvider provider,
                EventSubscriptionRegistry subscriptions,
                EventJsonCodec codec,
                SnailEventProperties properties,
                ObjectProvider<EventTenantContext> tenantContext,
                ObjectProvider<EventLocaleContext> localeContext,
                Clock clock) {
            return new OutboxRelay(provider.all(), subscriptions, codec, properties,
                    tenantContext.getIfAvailable(), localeContext.getIfAvailable(), clock);
        }

        /**
         * 按配置启动后台中继轮询。
         *
         * @param relay 中继
         * @param properties 配置
         * @return 生命周期工作器
         */
        @Bean
        @ConditionalOnBean(OutboxRelay.class)
        @ConditionalOnProperty(prefix = "snail.event.relay", name = "enabled", havingValue = "true", matchIfMissing = true)
        public OutboxRelayWorker outboxRelayWorker(OutboxRelay relay, SnailEventProperties properties) {
            return new OutboxRelayWorker(relay, properties.getRelay().getPollInterval().toMillis());
        }

        /**
     * 创建受控清理组件。
         *
         * @param provider 模块资源
         * @param subscriptions 订阅注册表
         * @param properties 配置
         * @param clock 时钟
         * @return 清理组件
         */
        @Bean
        @ConditionalOnBean(EventModuleResourcesProvider.class)
        @ConditionalOnProperty(prefix = "snail.event.cleanup", name = "enabled", havingValue = "true", matchIfMissing = true)
        @ConditionalOnMissingBean
        public EventCleanup eventCleanup(
                EventModuleResourcesProvider provider,
                EventSubscriptionRegistry subscriptions,
                SnailEventProperties properties,
                Clock clock) {
            return new EventCleanup(provider.all(), subscriptions, properties, clock);
        }

        /**
         * 按固定周期在后台执行受控历史清理；单轮失败不影响后续轮次。
         *
         * @param cleanup 清理组件
         * @return 清理生命周期工作器
         */
        @Bean
        @ConditionalOnBean(EventCleanup.class)
        @ConditionalOnMissingBean
        public EventCleanupWorker eventCleanupWorker(EventCleanup cleanup) {
            return new EventCleanupWorker(cleanup);
        }

        /**
         * 注册默认的 JDBC 死信治理审计出口；应用可提供自定义 EventRecoveryAuditSink 覆盖。
         *
         * @param provider 模块资源
         * @return 绑定生产者模块事务的审计出口
         */
        @Bean
        @ConditionalOnBean(EventModuleResourcesProvider.class)
        @ConditionalOnMissingBean
        public EventRecoveryAuditSink eventRecoveryAuditSink(EventModuleResourcesProvider provider) {
            return new JdbcEventRecoveryAuditSink(provider);
        }

        /**
         * 注册死信治理入口；应用未提供授权器或审计出口时由服务失败关闭。
         *
         * @param provider 模块资源
         * @param authorizer 可选授权器
         * @param auditSink 可选审计出口
         * @param clock 时钟
         * @return 死信治理服务
         */
        @Bean
        @ConditionalOnBean(EventModuleResourcesProvider.class)
        @ConditionalOnMissingBean
        public EventRecoveryService eventRecoveryService(
                EventModuleResourcesProvider provider,
                ObjectProvider<EventRecoveryAuthorizer> authorizer,
                ObjectProvider<EventRecoveryAuditSink> auditSink,
                Clock clock) {
            return new EventRecoveryService(
                    provider, authorizer.getIfAvailable(), auditSink.getIfAvailable(), clock);
        }
    }

    /** framework-security 存在时的显式系统身份适配。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = {
            "com.snail.platform.framework.security.context.SecurityContextFacade",
            "com.snail.platform.framework.security.task.SystemIdentityManager"})
    static class SecurityIntegration {

        /**
         * 注册安全租户上下文适配。
         *
         * @param facade 只读上下文
         * @param identities 系统主体管理器
         * @return 事件租户上下文
         */
        @Bean
        @ConditionalOnBean(type = {
                "com.snail.platform.framework.security.context.SecurityContextFacade",
                "com.snail.platform.framework.security.task.SystemIdentityManager"})
        @ConditionalOnMissingBean
        public EventTenantContext eventTenantContext(
                com.snail.platform.framework.security.context.SecurityContextFacade facade,
                com.snail.platform.framework.security.task.SystemIdentityManager identities) {
            return new SecurityEventTenantContext(facade, identities);
        }
    }

    /** framework-i18n 存在时的 Locale 适配。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.snail.platform.framework.i18n.SupportedLocaleMatcher")
    static class I18nIntegration {

        /**
         * 注册 Locale 上下文适配。
         *
         * @param matcher Locale 匹配器
         * @return 事件 Locale 上下文
         */
        @Bean
        @ConditionalOnBean(type = "com.snail.platform.framework.i18n.SupportedLocaleMatcher")
        @ConditionalOnMissingBean
        public EventLocaleContext eventLocaleContext(
                com.snail.platform.framework.i18n.SupportedLocaleMatcher matcher) {
            return new I18nEventLocaleContext(matcher);
        }
    }
}
