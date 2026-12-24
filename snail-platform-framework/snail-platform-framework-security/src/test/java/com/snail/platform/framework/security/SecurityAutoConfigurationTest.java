package com.snail.platform.framework.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.snail.platform.framework.data.audit.AuditActorProvider;
import com.snail.platform.framework.data.tenant.TenantAccessAuthorizer;
import com.snail.platform.framework.data.tenant.TenantProvider;
import com.snail.platform.framework.i18n.I18nAutoConfiguration;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.data.DataPermissionService;
import com.snail.platform.framework.security.jwt.MultiIssuerJwtDecoder;
import com.snail.platform.framework.security.jwt.TrustedIssuerRegistry;
import com.snail.platform.framework.security.permission.PermissionChecker;
import com.snail.platform.framework.security.permission.ResourceInstancePermissionService;
import com.snail.platform.framework.security.principal.PlatformPrincipalConverter;
import com.snail.platform.framework.security.task.SystemIdentityManager;
import com.snail.platform.framework.web.WebFilterOrder;
import com.snail.platform.framework.web.error.SnailErrorWriter;
import com.snail.platform.framework.web.i18n.WebAutoConfiguration;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 安全自动装配测试：条件装配、imports 登记、配置校验失败与 Bean 覆盖。
 */
class SecurityAutoConfigurationTest {

    private static final String[] ISSUER_PROPERTIES = {
            "snail.security.issuers.iam.issuer-uri=https://iam.test",
            "snail.security.issuers.iam.jwk-set-uri=http://127.0.0.1:1/jwks",
            "snail.security.issuers.iam.audiences=erp-platform",
            "snail.security.issuers.iam.algorithms=RS256",
            "snail.security.allow-insecure-localhost=true"};

    private final WebApplicationContextRunner servletRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    I18nAutoConfiguration.class, WebAutoConfiguration.class,
                    org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration.class,
                    org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration.class,
                    org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration.class,
                    SecurityAutoConfiguration.class, SnailSecurityDisabledWarningAutoConfiguration.class))
            .withPropertyValues(ISSUER_PROPERTIES);

    @Test
    void shouldDeclareBothAutoConfigurationsInImportsFile() throws IOException {
        String imports = org.springframework.util.StreamUtils.copyToString(
                new ClassPathResource(
                        "META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports")
                        .getInputStream(),
                StandardCharsets.UTF_8);
        assertThat(imports).contains(SecurityAutoConfiguration.class.getName());
        assertThat(imports).contains(SnailSecurityDisabledWarningAutoConfiguration.class.getName());
    }

    @Test
    void shouldCreateSecurityBeansInServletEnvironment() {
        servletRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(SecurityContextFacade.class);
            assertThat(context).hasSingleBean(PermissionChecker.class);
            assertThat(context).hasSingleBean(ResourceInstancePermissionService.class);
            assertThat(context).hasSingleBean(PlatformPrincipalConverter.class);
            assertThat(context).hasSingleBean(TrustedIssuerRegistry.class);
            assertThat(context).hasSingleBean(MultiIssuerJwtDecoder.class);
            assertThat(context).hasSingleBean(SystemIdentityManager.class);
            assertThat(context).hasSingleBean(DataPermissionService.class);
            assertThat(context).hasSingleBean(SecurityFilterChain.class);
            assertThat(context).hasSingleBean(com.snail.platform.framework.security.web.SnailAuthenticationEntryPoint.class);
            assertThat(context).hasSingleBean(com.snail.platform.framework.security.web.SnailAccessDeniedHandler.class);
            assertThat(context).hasSingleBean(com.snail.platform.framework.security.web.SnailPermissionInterceptor.class);
            // framework-data 在测试类路径上：窄接口适配 Bean 应存在
            assertThat(context).hasSingleBean(AuditActorProvider.class);
            assertThat(context).hasSingleBean(TenantProvider.class);
            assertThat(context).hasSingleBean(TenantAccessAuthorizer.class);
            // 清理过滤器固定在 Security 过滤链（-100）之后
            FilterRegistrationBean<?> cleanup = context.getBean(
                    "snailSecurityContextCleanupFilterRegistration", FilterRegistrationBean.class);
            assertThat(cleanup.getOrder()).isEqualTo(WebFilterOrder.SECURITY_CONTEXT_CLEANUP);
            assertThat(cleanup.getOrder()).isGreaterThan(-100);
        });
    }

    @Test
    void shouldNotCreateSecurityBeansWhenDisabledExplicitly() {
        servletRunner.withPropertyValues("snail.security.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    // 本框架不注册安全过滤链与任何安全 Bean；Boot 默认链是否生效由应用自行决定
                    assertThat(context).doesNotHaveBean("snailSecurityFilterChain");
                    assertThat(context).doesNotHaveBean(SecurityContextFacade.class);
                    assertThat(context).doesNotHaveBean(MultiIssuerJwtDecoder.class);
                    assertThat(context).doesNotHaveBean(AuditActorProvider.class);
                    assertThat(context).doesNotHaveBean(
                            com.snail.platform.framework.security.web.SnailAuthenticationEntryPoint.class);
                    // 显式关闭时必须存在风险告警标记 Bean
                    assertThat(context).hasBean("snailSecurityDisabledWarning");
                });
    }

    @Test
    void shouldFailStartupWhenEnabledButIssuersMissing() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        I18nAutoConfiguration.class, WebAutoConfiguration.class, SecurityAutoConfiguration.class))
                .run(context -> {
                    // 配置校验失败必须阻止应用启动
                    assertThat(context).hasFailed();
                });
    }

    @Test
    void shouldBackOffForUserProvidedFacade() {
        SecurityContextFacade custom = new com.snail.platform.framework.security.context.DefaultSecurityContextFacade();
        servletRunner.withBean("userSecurityContextFacade", SecurityContextFacade.class, () -> custom)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(SecurityContextFacade.class)).isSameAs(custom);
                });
    }

    @Test
    void shouldUseUserProvidedJwtDecoderWithoutStartingFailure() {
        JwtDecoder custom = token -> {
            throw new BadJwtException("custom decoder");
        };
        servletRunner.withBean("customJwtDecoder", JwtDecoder.class, () -> custom)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(JwtDecoder.class);
                    assertThat(context.getBean(JwtDecoder.class)).isSameAs(custom);
                    assertThat(context).hasSingleBean(SecurityFilterChain.class);
                });
    }

    @Test
    void shouldBackOffForUserProvidedErrorWriter() {
        SnailErrorWriter custom = new SnailErrorWriter(
                new com.snail.platform.framework.i18n.I18nMessageResolver(
                        new org.springframework.context.support.ResourceBundleMessageSource(),
                        new com.snail.platform.framework.i18n.I18nProperties()),
                new com.snail.platform.framework.i18n.I18nProperties());
        servletRunner.withBean(SnailErrorWriter.class, () -> custom)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(SnailErrorWriter.class)).isSameAs(custom);
                    // 用户自定义错误写出器仍被安全入口使用
                    assertThat(context.getBean(
                            com.snail.platform.framework.security.web.SnailAuthenticationEntryPoint.class))
                            .isNotNull();
                });
    }

    @Test
    void shouldNotCreateServletSecurityBeansOutsideWebApplication() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(I18nAutoConfiguration.class, SecurityAutoConfiguration.class))
                .withPropertyValues(ISSUER_PROPERTIES)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    // 非 Web 应用仍有核心认证 Bean，但不装配 Servlet 安全链
                    assertThat(context).hasSingleBean(SecurityContextFacade.class);
                    assertThat(context).hasSingleBean(MultiIssuerJwtDecoder.class);
                    assertThat(context).doesNotHaveBean(SecurityFilterChain.class);
                    assertThat(context).doesNotHaveBean(
                            com.snail.platform.framework.security.web.SnailAuthenticationEntryPoint.class);
                });
    }
}
