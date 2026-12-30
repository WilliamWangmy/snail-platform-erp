package com.snail.platform.framework.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.snail.platform.framework.core.constant.SnailHeaders;
import com.snail.platform.framework.data.DataAutoConfiguration;
import com.snail.platform.framework.data.observability.SnailDataObservabilityAutoConfiguration;
import com.snail.platform.framework.data.SnailMybatisAutoConfiguration;
import com.snail.platform.framework.bootstrap.deployment.DeploymentAutoConfiguration;
import com.snail.platform.framework.security.task.SnailIdentityHolder;
import com.snail.platform.framework.security.jwt.JwtTestSupport;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.security.permission.NoPermissionRequired;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 默认安全链 MockMvc 集成测试。
 *
 * <p>覆盖：未认证 401 统一错误结构、精确 permit-paths、合法令牌访问、
 * 权限不足 403、非法签名拒绝、请求后上下文清理。</p>
 */
@SpringBootTest(classes = SecurityFilterChainIntegrationTest.SecurityProbeApplication.class)
@AutoConfigureMockMvc
class SecurityFilterChainIntegrationTest {

    private static final String ISSUER = "https://iam.test";
    private static final String AUDIENCE = "erp-platform";

    private static JwtTestSupport.JwksServer jwksServer;
    private static JwtTestSupport.TestKey signingKey;

    @BeforeAll
    static void startJwksServer() throws Exception {
        jwksServer = JwtTestSupport.JwksServer.start();
        signingKey = JwtTestSupport.TestKey.generate("k1");
        jwksServer.publish(signingKey);
    }

    @AfterAll
    static void stopJwksServer() {
        jwksServer.close();
    }

    @DynamicPropertySource
    static void securityProperties(DynamicPropertyRegistry registry) {
        registry.add("snail.security.issuers.iam.issuer-uri", () -> ISSUER);
        registry.add("snail.security.issuers.iam.jwk-set-uri", jwksServer::jwkSetUri);
        registry.add("snail.security.issuers.iam.audiences", () -> AUDIENCE);
        registry.add("snail.security.issuers.iam.algorithms", () -> "RS256");
        registry.add("snail.security.permit-paths", () -> "/security-probe/health");
        registry.add("snail.security.allow-insecure-localhost", () -> "true");
    }

    @Autowired
    private MockMvc mockMvc;

    private static String validToken() {
        return JwtTestSupport.sign(signingKey, JWSAlgorithm.RS256, JwtTestSupport.userClaims(ISSUER));
    }

    private static String tokenWithPermission(String permission) {
        com.nimbusds.jwt.JWTClaimsSet.Builder claims = JwtTestSupport.userClaims(ISSUER)
                .claim("permissions", java.util.List.of(permission));
        return JwtTestSupport.sign(signingKey, JWSAlgorithm.RS256, claims);
    }

    @Test
    void shouldServePermitPathWithoutToken() throws Exception {
        mockMvc.perform(get("/security-probe/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
    }

    @Test
    void shouldReturnUnified401ForMissingToken() throws Exception {
        MvcResult result = mockMvc.perform(get("/security-probe/open").header(SnailHeaders.TRACE_ID, "trace-sec-1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("snail.common.error.unauthorized"))
                .andExpect(jsonPath("$.traceId").value("trace-sec-1"))
                .andReturn();
        assertThat(result.getResponse().getHeader(SnailHeaders.CONTENT_LANGUAGE)).isNotBlank();
        assertThat(result.getResponse().getHeader(SnailHeaders.TRACE_ID)).isEqualTo("trace-sec-1");
        // 无状态：不创建应用会话
        assertThat(result.getResponse().getHeader("Set-Cookie")).isNull();
    }

    @Test
    void shouldAllowValidTokenOnProtectedEndpoint() throws Exception {
        mockMvc.perform(get("/security-probe/open").header("Authorization", "Bearer " + validToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
        // 请求结束后显式身份绑定必须清理
        assertThat(SnailIdentityHolder.get()).isNull();
    }

    @Test
    void shouldReturnUnified403WhenPermissionMissing() throws Exception {
        mockMvc.perform(get("/security-probe/perm").header("Authorization", "Bearer " + validToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("snail.common.error.forbidden"))
                .andExpect(jsonPath("$.traceId").exists());
    }

    @Test
    void shouldAllowEndpointWhenPermissionGranted() throws Exception {
        mockMvc.perform(get("/security-probe/perm")
                        .header("Authorization", "Bearer " + tokenWithPermission("sales:order:read")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data").value(1001));
    }

    @Test
    void shouldReturn403ForExplicitlyEmptyPermissionDeclaration() throws Exception {
        mockMvc.perform(get("/security-probe/empty-perm")
                        .header("Authorization", "Bearer " + tokenWithPermission("sales:order:read")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("snail.common.error.forbidden"));
    }

    @Test
    void shouldRejectTamperedSignature() throws Exception {
        // kid 正确但签名密钥不是 JWKS 内公钥对应的私钥：直接篡改 payload 后无法重签，
        // 使用另一把未发布私钥签名（kid=k1）模拟签名错误
        JwtTestSupport.TestKey forged = JwtTestSupport.TestKey.generate("k1");
        String token = JwtTestSupport.sign(forged, JWSAlgorithm.RS256, JwtTestSupport.userClaims(ISSUER));
        mockMvc.perform(get("/security-probe/open").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("snail.common.error.unauthorized"));
    }

    @Test
    void shouldRejectUnknownIssuer() throws Exception {
        String token = JwtTestSupport.sign(signingKey, JWSAlgorithm.RS256,
                JwtTestSupport.userClaims("https://evil.example.com"));
        mockMvc.perform(get("/security-probe/open").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    /**
     * 安全链路探针应用：仅启用自动装配与探针控制器，排除数据层与数据源装配。
     */
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = {
            DataAutoConfiguration.class,
            SnailMybatisAutoConfiguration.class,
            SnailDataObservabilityAutoConfiguration.class,
            DeploymentAutoConfiguration.class,
            org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration.class,
            org.springframework.boot.jdbc.autoconfigure.DataSourceInitializationAutoConfiguration.class})
    static class SecurityProbeApplication {

        /**
         * 探针控制器：公开健康端点、受保护端点与权限声明端点。
         */
        @RestController
        static class SecurityProbeController {

            /**
             * 精确放行端点：无需认证。
             */
            @GetMapping("/security-probe/health")
            @NoPermissionRequired
            public com.snail.platform.framework.core.response.ApiResponse<String> health() {
                return com.snail.platform.framework.core.response.ApiResponse.success("ok");
            }

            /**
             * 受保护端点：仅需认证。
             */
            @GetMapping("/security-probe/open")
            @NoPermissionRequired
            public com.snail.platform.framework.core.response.ApiResponse<String> open() {
                return com.snail.platform.framework.core.response.ApiResponse.success("open");
            }

            /**
             * 权限声明端点：需要 sales:order:read 权限码。
             */
            @RequiresPermission("sales:order:read")
            @GetMapping("/security-probe/perm")
            public com.snail.platform.framework.core.response.ApiResponse<Long> perm() {
                return com.snail.platform.framework.core.response.ApiResponse.success(
                        new com.snail.platform.framework.security.context.DefaultSecurityContextFacade()
                                .currentPrincipal().orElseThrow().userId());
            }

            /**
             * 非法空权限声明端点：显式空集合必须按失败关闭返回 403。
             */
            @RequiresPermission({})
            @GetMapping("/security-probe/empty-perm")
            public com.snail.platform.framework.core.response.ApiResponse<String> emptyPerm() {
                return com.snail.platform.framework.core.response.ApiResponse.success("empty");
            }
        }
    }
}
