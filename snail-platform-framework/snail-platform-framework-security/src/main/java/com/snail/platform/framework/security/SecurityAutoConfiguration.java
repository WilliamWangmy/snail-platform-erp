package com.snail.platform.framework.security;

import com.snail.platform.framework.data.audit.AuditActorProvider;
import com.snail.platform.framework.data.tenant.SnailTenantLineHandler;
import com.snail.platform.framework.data.tenant.TenantAccessAuthorizer;
import com.snail.platform.framework.data.tenant.TenantProvider;
import com.snail.platform.framework.security.config.SnailSecurityProperties;
import com.snail.platform.framework.security.context.DefaultSecurityContextFacade;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.data.DataPermissionProvider;
import com.snail.platform.framework.security.data.DataPermissionService;
import com.snail.platform.framework.security.data.SecurityAuditActorProvider;
import com.snail.platform.framework.security.data.SecurityTenantAccessAuthorizer;
import com.snail.platform.framework.security.data.SecurityTenantProvider;
import com.snail.platform.framework.security.jwt.MultiIssuerJwtDecoder;
import com.snail.platform.framework.security.jwt.TrustedIssuerRegistry;
import com.snail.platform.framework.security.jwt.TokenRevocationChecker;
import com.snail.platform.framework.security.permission.PermissionChecker;
import com.snail.platform.framework.security.permission.PrincipalPermissionChecker;
import com.snail.platform.framework.security.permission.ResourceInstancePermissionChecker;
import com.snail.platform.framework.security.permission.ResourceInstancePermissionService;
import com.snail.platform.framework.security.principal.PlatformPrincipalConverter;
import com.snail.platform.framework.security.task.SystemIdentityManager;
import com.snail.platform.framework.web.WebFilterOrder;
import com.snail.platform.framework.web.error.SnailErrorWriter;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureBefore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 安全基础设施自动装配。
 *
 * <p>装配约束：</p>
 * <ul>
 * <li>仅在存在 Spring Security 且 snail.security.enabled=true 时生效；
 * 未引入本模块或显式关闭安全的应用不受任何安全约束；</li>
 * <li>排在 Boot Servlet 安全自动装配之前：本模块注册 SecurityFilterChain 后，
 * Boot 默认安全链自动让位，避免双链并存导致默认链优先匹配；</li>
 * <li>核心 Bean（上下文门面、权限检查器、解码器等）使用
 * {@code @ConditionalOnMissingBean} 允许应用显式覆盖；</li>
 * <li>Servlet 安全链与 Web/Data 集成适配按对应类路径条件装配；
 * Servlet Web 应用启用安全却缺少 framework-web 错误出口时启动失败，
 * 不复制错误响应、不退化为静默放行；</li>
 * <li>配置不合法时启动失败，错误信息包含属性路径与发行方逻辑名，
 * 不输出令牌、密钥或证书内容。</li>
 * </ul>
 */
@AutoConfiguration(before =
        org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration.class)
@AutoConfigureBefore(name = {
        "com.snail.platform.framework.data.DataAutoConfiguration",
        "com.snail.platform.framework.data.SnailMybatisAutoConfiguration"
})
@ConditionalOnClass(JwtDecoder.class)
@ConditionalOnProperty(prefix = "snail.security", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(SnailSecurityProperties.class)
public class SecurityAutoConfiguration {

    /**
     * 注册只读安全上下文门面。
     *
     * @return 安全上下文门面
     */
    @Bean
    @ConditionalOnMissingBean
    public SecurityContextFacade snailSecurityContextFacade() {
        return new DefaultSecurityContextFacade();
    }

    /**
     * 注册功能权限检查器。
     *
     * @param securityContextFacade 安全上下文门面
     * @return 权限检查器
     */
    @Bean
    @ConditionalOnMissingBean
    public PermissionChecker snailPermissionChecker(SecurityContextFacade securityContextFacade) {
        return new PrincipalPermissionChecker(securityContextFacade);
    }

    /**
     * 注册资源实例权限默认拒绝判定服务；未注册检查器时所有资源实例权限请求均被拒绝。
     *
     * @param checkers 应用注册的资源实例权限检查器
     * @return 资源实例权限服务
     */
    @Bean
    @ConditionalOnMissingBean
    public ResourceInstancePermissionService snailResourceInstancePermissionService(
            ObjectProvider<ResourceInstancePermissionChecker> checkers) {
        return new ResourceInstancePermissionService(checkers.stream().toList());
    }

    /**
     * 注册已验签令牌到平台主体的转换器。
     *
     * @return 主体转换器
     */
    @Bean
    @ConditionalOnMissingBean
    public PlatformPrincipalConverter snailPlatformPrincipalConverter() {
        return new PlatformPrincipalConverter();
    }

    /**
     * 注册本地可信发行方注册表；JWK 生命周期按配置约束构建。
     *
     * @param properties 安全配置
     * @return 发行方注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public TrustedIssuerRegistry snailTrustedIssuerRegistry(SnailSecurityProperties properties) {
        return TrustedIssuerRegistry.from(properties);
    }

    /**
     * 注册多发行方 JWT 解码器；JwtDecoder Bean 存在同时令 Boot 默认用户装配让位。
     *
     * @param registry 发行方注册表
     * @param revocationCheckers 应用注册的令牌吊销判定器
     * @return 多发行方解码器
     */
    @Bean
    @ConditionalOnMissingBean(JwtDecoder.class)
    public MultiIssuerJwtDecoder snailMultiIssuerJwtDecoder(TrustedIssuerRegistry registry,
                                                             ObjectProvider<TokenRevocationChecker> revocationCheckers) {
        return new MultiIssuerJwtDecoder(registry, revocationCheckers.stream().toList());
    }

    /**
     * 注册无用户系统任务系统主体管理器。
     *
     * @param properties 安全配置
     * @return 系统主体管理器
     */
    @Bean
    @ConditionalOnMissingBean
    public SystemIdentityManager snailSystemIdentityManager(SnailSecurityProperties properties) {
        return new SystemIdentityManager(properties);
    }

    /**
     * 注册数据权限默认拒绝判定服务；未注册提供者时所有需要数据权限的访问均被拒绝。
     *
     * @param providers 应用注册的数据权限提供者
     * @return 数据权限服务
     */
    @Bean
    @ConditionalOnMissingBean
    public DataPermissionService snailDataPermissionService(ObjectProvider<DataPermissionProvider> providers) {
        return new DataPermissionService(providers.stream().toList());
    }

    /**
     * 按类名导入包私有的 Spring Security HttpSecurityConfiguration：
     * 应用排除 Boot Security 自动装配时（部署基线即如此），HttpSecurity 原型 Bean
     * 无其他来源，缺少它安全链将无法构建导致启动失败。
     */
    static class HttpSecurityImportSelector
            implements org.springframework.context.annotation.ImportSelector {

        /**
         * 返回 HttpSecurityConfiguration 类名。
         *
         * @param metadata 导入方注解元数据
         * @return 导入类名数组
         */
        @Override
        public String[] selectImports(org.springframework.core.type.AnnotationMetadata metadata) {
            // HttpSecurityConfiguration 包私有且依赖 ObjectPostProcessor 与
            // AuthenticationConfiguration，二者在排除 Boot Security 自动装配时同样无人提供
            return new String[]{
                    "org.springframework.security.config.annotation.web.configuration.HttpSecurityConfiguration",
                    "org.springframework.security.config.annotation.configuration.ObjectPostProcessorConfiguration",
                    "org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration"};
        }
    }

    /**
     * Servlet Web 安全链装配：仅在 Servlet 环境生效。
     *
     * <p>显式导入 Spring Security 的 HttpSecurityConfiguration（见
     * {@link HttpSecurityImportSelector}），保证安全链在任何装配基线下可构建。</p>
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(SecurityFilterChain.class)
    @org.springframework.context.annotation.Import(HttpSecurityImportSelector.class)
    static class ServletSecurityConfiguration {

        /**
         * 注册 springSecurityFilterChain（FilterChainProxy）。
         *
         * <p>应用排除 Boot Security 自动装配时无人开启 @EnableWebSecurity，
         * SecurityFilterChain Bean 不会被包装成名为 springSecurityFilterChain 的
         * FilterChainProxy；本 Bean 补齐该缺位。Boot 自动装配在场时，Boot 的
         * WebSecurityEnablerConfiguration 因本 Bean 已存在而跳过 @EnableWebSecurity，
         * 不会产生同名 Bean 冲突。</p>
         *
         * @param snailSecurityFilterChain 本模块装配的安全过滤链
         * @return FilterChainProxy
         */
        @Bean(name = "springSecurityFilterChain")
        @ConditionalOnMissingBean(name = "springSecurityFilterChain")
        public org.springframework.security.web.FilterChainProxy snailSpringSecurityFilterChain(
                SecurityFilterChain snailSecurityFilterChain) {
            return new org.springframework.security.web.FilterChainProxy(snailSecurityFilterChain);
        }

        /**
         * 把 springSecurityFilterChain 挂入 Servlet 容器（仅当 Boot 未注册时）。
         *
         * <p>部署基线排除 Boot SecurityFilterAutoConfiguration 后，无人注册
         * DelegatingFilterProxyRegistrationBean；本工厂后置处理器在 Bean 定义层
         * 检测 Boot 的 securityFilterChainRegistration 是否存在，缺失时补注册，
         * 两者在场时（Boot 自动装配未排除）互斥，避免同名过滤器重复注册。</p>
         *
         * @return BeanFactoryPostProcessor
         */
        @Bean
        public static org.springframework.beans.factory.config.BeanFactoryPostProcessor
                snailSecurityFilterChainRegistrationGuard() {
            return beanFactory -> {
                if (beanFactory.containsBeanDefinition("securityFilterChainRegistration")) {
                    // Boot SecurityFilterAutoConfiguration 在场，由 Boot 注册过滤链代理
                    return;
                }
                org.springframework.beans.factory.support.BeanDefinitionBuilder builder =
                        org.springframework.beans.factory.support.BeanDefinitionBuilder
                                .genericBeanDefinition(
                                        org.springframework.boot.web.servlet.DelegatingFilterProxyRegistrationBean.class,
                                        () -> {
                                            org.springframework.boot.web.servlet.DelegatingFilterProxyRegistrationBean
                                                    registration =
                                                    new org.springframework.boot.web.servlet.DelegatingFilterProxyRegistrationBean(
                                                            "springSecurityFilterChain");
                                            registration.setOrder(WebFilterOrder.SECURITY_FILTER_CHAIN);
                                            return registration;
                                        });
                org.springframework.beans.factory.support.BeanDefinitionRegistry registry =
                        (org.springframework.beans.factory.support.BeanDefinitionRegistry) beanFactory;
                registry.registerBeanDefinition("snailSecurityFilterChainRegistration",
                        builder.getBeanDefinition());
            };
        }

        /**
         * 带 framework-web 错误出口的完整安全链装配。
         */
        @Configuration(proxyBeanMethods = false)
        @ConditionalOnClass(SnailErrorWriter.class)
        static class WebErrorIntegrationConfiguration {

            /**
             * 注册认证入口（401）。
             *
             * @param errorWriter 统一错误写出器
             * @return 认证入口
             */
            @Bean
            @ConditionalOnMissingBean
            public com.snail.platform.framework.security.web.SnailAuthenticationEntryPoint snailAuthenticationEntryPoint(
                    SnailErrorWriter errorWriter) {
                return new com.snail.platform.framework.security.web.SnailAuthenticationEntryPoint(errorWriter);
            }

            /**
             * 注册拒权处理器（403）。
             *
             * @param errorWriter 统一错误写出器
             * @return 拒权处理器
             */
            @Bean
            @ConditionalOnMissingBean
            public com.snail.platform.framework.security.web.SnailAccessDeniedHandler snailAccessDeniedHandler(
                    SnailErrorWriter errorWriter) {
                return new com.snail.platform.framework.security.web.SnailAccessDeniedHandler(errorWriter);
            }

            /**
             * 注册功能权限拦截器。
             *
             * @param permissionChecker 权限检查器
             * @param errorWriter 统一错误写出器
             * @return 权限拦截器
             */
            @Bean
            @ConditionalOnMissingBean
            public com.snail.platform.framework.security.web.SnailPermissionInterceptor snailPermissionInterceptor(
                    PermissionChecker permissionChecker, SnailErrorWriter errorWriter) {
                return new com.snail.platform.framework.security.web.SnailPermissionInterceptor(
                        permissionChecker, errorWriter);
            }

            /**
             * 将权限拦截器挂载到 MVC 拦截器链。
             *
             * @param interceptor 权限拦截器
             * @return MVC 配置器
             */
            @Bean
            @ConditionalOnMissingBean(name = "snailPermissionInterceptorConfigurer")
            public WebMvcConfigurer snailPermissionInterceptorConfigurer(
                    com.snail.platform.framework.security.web.SnailPermissionInterceptor interceptor) {
                return new WebMvcConfigurer() {
                    @Override
                    public void addInterceptors(InterceptorRegistry registry) {
                        registry.addInterceptor(interceptor);
                    }
                };
            }

            /**
             * 注册显式身份绑定兜底清理过滤器，固定早于 Security 过滤链之后的顺序。
             *
             * @return 过滤器注册
             */
            @Bean
            @ConditionalOnMissingBean(name = "snailSecurityContextCleanupFilterRegistration")
            public FilterRegistrationBean<com.snail.platform.framework.security.web.SnailSecurityContextCleanupFilter>
                    snailSecurityContextCleanupFilterRegistration() {
                FilterRegistrationBean<com.snail.platform.framework.security.web.SnailSecurityContextCleanupFilter>
                        registration =
                        new FilterRegistrationBean<>(
                                new com.snail.platform.framework.security.web.SnailSecurityContextCleanupFilter());
                registration.setName("snailSecurityContextCleanupFilter");
                registration.setOrder(WebFilterOrder.SECURITY_CONTEXT_CLEANUP);
                return registration;
            }

            /**
             * 装配无状态默认安全链：仅 Bearer 访问令牌、精确放行规则、
             * 统一 401/403 错误出口；禁用表单登录、HTTP Basic、默认用户与 Session。
             *
             * @param http HttpSecurity 构建器
             * @param properties 安全配置
     * @param principalConverter 主体转换器
     * @param jwtDecoder JWT 解码器（默认多发行方解码器，可由应用显式覆盖）
     * @param authenticationEntryPoint 认证入口
     * @param accessDeniedHandler 拒权处理器
     * @return 安全过滤链
     * @throws Exception 构建失败
     */
    @Bean
    @ConditionalOnMissingBean(SecurityFilterChain.class)
    public SecurityFilterChain snailSecurityFilterChain(
            HttpSecurity http,
            SnailSecurityProperties properties,
            PlatformPrincipalConverter principalConverter,
            JwtDecoder jwtDecoder,
            com.snail.platform.framework.security.web.SnailAuthenticationEntryPoint authenticationEntryPoint,
            com.snail.platform.framework.security.web.SnailAccessDeniedHandler accessDeniedHandler)
                    throws Exception {
                List<String> permitPaths = properties.getPermitPaths();
                http
                        // 无状态资源服务器：不使用 CSRF 与应用会话
                        .csrf(AbstractHttpConfigurer::disable)
                        .formLogin(AbstractHttpConfigurer::disable)
                        .httpBasic(AbstractHttpConfigurer::disable)
                        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                        .authorizeHttpRequests(auth -> {
                            if (!permitPaths.isEmpty()) {
                                // 仅配置的精确路径免认证；没有隐式业务白名单
                                auth.requestMatchers(permitPaths.toArray(new String[0])).permitAll();
                            }
                            auth.anyRequest().authenticated();
                        })
                        .oauth2ResourceServer(rs -> rs
                                .authenticationEntryPoint(authenticationEntryPoint)
                                .accessDeniedHandler(accessDeniedHandler)
                                .jwt(jwt -> jwt
                                        .decoder(jwtDecoder)
                                        .jwtAuthenticationConverter(principalConverter)));
                return http.build();
            }
        }

        /**
         * 启用安全但缺失 framework-web 错误出口时的启动失败守卫。
         */
        @Configuration(proxyBeanMethods = false)
        @ConditionalOnMissingClass("com.snail.platform.framework.web.error.SnailErrorWriter")
        static class MissingWebIntegrationGuardConfiguration {

            /**
             * 守卫 Bean：创建即失败，阻止应用以静默放行启动。
             *
             * @return 永不返回
             */
            @Bean
            public Object snailWebErrorIntegrationMissingGuard() {
                throw new IllegalStateException(
                        "Servlet Web 应用启用 snail.security 时必须引入 framework-web 以复用统一错误出口 "
                                + "SnailErrorWriter；缺失该集成时启动失败，不得复制错误响应或退化为静默放行");
            }
        }
    }

    /**
     * framework-data 窄接口适配装配：仅当类路径存在 framework-data 时生效。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(AuditActorProvider.class)
    static class DataIntegrationConfiguration {

        /**
         * 注册审计主体提供者。
         *
         * @param securityContextFacade 安全上下文门面
         * @return 审计主体提供者
         */
        @Bean
        @ConditionalOnMissingBean(AuditActorProvider.class)
        public AuditActorProvider snailSecurityAuditActorProvider(SecurityContextFacade securityContextFacade) {
            return new SecurityAuditActorProvider(securityContextFacade);
        }

        /**
         * 注册可信租户提供者；受控跨租户执行入口绑定目标租户时，优先返回该受控绑定租户。
         *
         * @param securityContextFacade 安全上下文门面
         * @param tenantHandlerProvider 数据层租户处理器，按需延迟解析以避免循环依赖
         * @return 可信租户提供者
         */
        @Bean
        @ConditionalOnMissingBean(TenantProvider.class)
        public TenantProvider snailSecurityTenantProvider(
                SecurityContextFacade securityContextFacade,
                ObjectProvider<SnailTenantLineHandler> tenantHandlerProvider) {
            Supplier<Long> controlledTenantSupplier = () -> {
                SnailTenantLineHandler handler = tenantHandlerProvider.getIfAvailable();
                return handler == null ? null : handler.currentScopedTenantId();
            };
            return new SecurityTenantProvider(securityContextFacade, controlledTenantSupplier);
        }

        /**
         * 注册受控跨租户授权器。
         *
         * @param securityContextFacade 安全上下文门面
         * @param systemIdentityManager 系统主体管理器
         * @return 跨租户授权器
         */
        @Bean
        @ConditionalOnMissingBean(TenantAccessAuthorizer.class)
        public TenantAccessAuthorizer snailSecurityTenantAccessAuthorizer(
                SecurityContextFacade securityContextFacade,
                SystemIdentityManager systemIdentityManager) {
            return new SecurityTenantAccessAuthorizer(securityContextFacade, systemIdentityManager);
        }
    }
}
