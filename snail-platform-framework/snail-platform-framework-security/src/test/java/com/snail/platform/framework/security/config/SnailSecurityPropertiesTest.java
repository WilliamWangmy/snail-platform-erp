package com.snail.platform.framework.security.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * snail.security.* 配置校验测试。
 */
class SnailSecurityPropertiesTest {

    private SnailSecurityProperties validProperties() {
        SnailSecurityProperties properties = new SnailSecurityProperties();
        SnailSecurityProperties.IssuerProperties issuer = new SnailSecurityProperties.IssuerProperties();
        issuer.setIssuerUri("https://iam.example.com");
        issuer.setJwkSetUri("https://iam.example.com/jwks");
        issuer.setAudiences(List.of("erp-platform"));
        issuer.setAlgorithms(List.of("RS256"));
        properties.setIssuers(new java.util.LinkedHashMap<>(Map.of("iam", issuer)));
        return properties;
    }

    @Test
    void shouldPassWithValidConfiguration() {
        assertThatCode(() -> validProperties().validate()).doesNotThrowAnyException();
    }

    @Test
    void shouldRejectMissingIssuersWhenEnabled() {
        SnailSecurityProperties properties = new SnailSecurityProperties();
        properties.setIssuers(new java.util.LinkedHashMap<>());
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.security.issuers");
    }

    @Test
    void shouldSkipIssuerValidationWhenDisabled() {
        SnailSecurityProperties properties = new SnailSecurityProperties();
        properties.setEnabled(false);
        assertThatCode(properties::validate).doesNotThrowAnyException();
    }

    @Test
    void shouldRejectDuplicateIssuerUri() {
        SnailSecurityProperties properties = validProperties();
        SnailSecurityProperties.IssuerProperties second = new SnailSecurityProperties.IssuerProperties();
        second.setIssuerUri("https://iam.example.com");
        second.setJwkSetUri("https://other.example.com/jwks");
        second.setAudiences(List.of("other"));
        second.setAlgorithms(List.of("RS256"));
        properties.getIssuers().put("other", second);
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("issuer-uri")
                .hasMessageContaining("重复");
    }

    @Test
    void shouldRejectNonHttpsIssuerUriOutsideLocalhost() {
        SnailSecurityProperties properties = validProperties();
        properties.getIssuers().get("iam").setIssuerUri("http://iam.example.com");
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.security.issuers.iam.issuer-uri");
    }

    @Test
    void shouldRejectInsecureLocalhostUnlessExplicitlyAllowed() {
        SnailSecurityProperties properties = validProperties();
        SnailSecurityProperties.IssuerProperties issuer = properties.getIssuers().get("iam");
        issuer.setIssuerUri("http://localhost:8081");
        issuer.setJwkSetUri("http://127.0.0.1:8081/jwks");
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.security.allow-insecure-localhost");
    }

    @Test
    void shouldAllowHttpOnlyForLocalhostTestConfiguration() {
        SnailSecurityProperties properties = validProperties();
        properties.setAllowInsecureLocalhost(true);
        SnailSecurityProperties.IssuerProperties issuer = properties.getIssuers().get("iam");
        issuer.setIssuerUri("http://localhost:8081");
        issuer.setJwkSetUri("http://127.0.0.1:8081/jwks");
        assertThatCode(properties::validate).doesNotThrowAnyException();
    }

    @Test
    void shouldRejectDuplicateIssuerUriAfterTrim() {
        SnailSecurityProperties properties = validProperties();
        SnailSecurityProperties.IssuerProperties second = new SnailSecurityProperties.IssuerProperties();
        second.setIssuerUri(" https://iam.example.com ");
        second.setJwkSetUri("https://other.example.com/jwks");
        second.setAudiences(List.of("other"));
        second.setAlgorithms(List.of("RS256"));
        properties.getIssuers().put("other", second);
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("重复");
    }

    @Test
    void shouldRejectWildcardPermitPath() {
        SnailSecurityProperties properties = validProperties();
        properties.setPermitPaths(List.of("/actuator/*"));
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("通配符");
    }

    @Test
    void shouldRejectPermitPathNotStartingWithSlash() {
        SnailSecurityProperties properties = validProperties();
        properties.setPermitPaths(List.of("actuator/health"));
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("/ 开头");
    }

    @Test
    void shouldRejectDuplicatePermitPath() {
        SnailSecurityProperties properties = validProperties();
        properties.setPermitPaths(List.of("/a", "/a"));
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("重复");
    }

    @Test
    void shouldRejectSymmetricAlgorithm() {
        SnailSecurityProperties properties = validProperties();
        properties.getIssuers().get("iam").setAlgorithms(List.of("HS256"));
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.security.issuers.iam.algorithms");
    }

    @Test
    void shouldRejectEmptyAudiences() {
        SnailSecurityProperties properties = validProperties();
        properties.getIssuers().get("iam").setAudiences(new ArrayList<>());
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.security.issuers.iam.audiences");
    }

    @Test
    void shouldRejectInvalidClockSkew() {
        SnailSecurityProperties properties = validProperties();
        properties.getIssuers().get("iam").setClockSkew(Duration.ofMinutes(6));
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("clock-skew");
        properties.getIssuers().get("iam").setClockSkew(Duration.ofSeconds(-1));
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectInvalidJwkTimeouts() {
        SnailSecurityProperties properties = validProperties();
        properties.getJwk().setConnectTimeout(Duration.ZERO);
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.security.jwk.connect-timeout");
        properties.getJwk().setConnectTimeout(Duration.ofSeconds(11));
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectCacheTtlNotGreaterThanMinRefreshInterval() {
        SnailSecurityProperties properties = validProperties();
        properties.getJwk().setCacheTtl(Duration.ofSeconds(30));
        properties.getJwk().setMinRefreshInterval(Duration.ofSeconds(30));
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.security.jwk.cache-ttl");
    }

    @Test
    void shouldRejectInvalidSystemPrincipal() {
        SnailSecurityProperties properties = validProperties();
        SnailSecurityProperties.SystemPrincipalProperties system = new SnailSecurityProperties.SystemPrincipalProperties();
        properties.setSystemPrincipal(system);
        // 未配置 ID
        assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
        // 显示名超长
        system.setOperatorId(99L);
        system.setDisplayName("x".repeat(65));
        assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
        // 既非全局也未指定租户
        system.setDisplayName("maintenance");
        assertThatThrownBy(properties::validate)
                .hasMessageContaining("snail.security.system-principal.tenant-ids");
        // 全局与租户集合互斥
        system.setAllTenants(true);
        system.setTenantIds(List.of(1L));
        assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
        // 合法配置
        system.setAllTenants(false);
        system.setTenantIds(List.of(1L, 2L));
        assertThatCode(properties::validate).doesNotThrowAnyException();
    }
}
