package com.snail.platform.iam.infrastructure.keycloak;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.config.IamProperties;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Keycloak Admin API 适配器（配置即代码的用户生命周期动作）。
 *
 * <p>P0 仅封装最小动作集：创建用户（置随机临时密码）、启停用、维护
 * UPDATE_PASSWORD Required Action、删除会话。snail.iam.keycloak.enabled=false 时
 * （本地未部署 Keycloak）所有动作降级为记录日志的空操作，不阻断本地开发闭环。</p>
 */
@Component
public class KeycloakAdminClient {

    /** IAM 配置。 */
    private final IamProperties properties;
    /** REST 客户端，可缺省（未配置 spring-web 场景兜底）。 */
    private final ObjectProvider<RestClient.Builder> builders;

    /**
     * 创建 Admin API 适配器。
     *
     * @param properties IAM 配置
     * @param builders REST 客户端构造器，可缺省
     */
    public KeycloakAdminClient(IamProperties properties, ObjectProvider<RestClient.Builder> builders) {
        this.properties = properties;
        this.builders = builders;
    }

    /**
     * 创建 Keycloak 用户并置随机临时密码与 UPDATE_PASSWORD Required Action（方案 A 时序 §6.1）。
     *
     * @param username 登录名
     * @param email 邮箱，可空
     * @param displayName 显示名
     * @param temporaryPassword 一次性临时密码（不返回给前端）
     * @return Keycloak 用户 id；未启用 Admin API 时返回 null
     * @throws BizException Admin API 调用失败（KEYCLOAK 侧异常收敛为系统错误）
     */
    public String createUserWithRequiredAction(String username, String email, String displayName,
                                               String temporaryPassword) {
        if (!properties.getKeycloak().isEnabled()) {
            // 本地降级：不调用 Admin API，账号状态仍由 IAM 表驱动
            return null;
        }
        try {
            Map<String, Object> body = Map.of(
                    "username", username,
                    "enabled", true,
                    "emailVerified", email != null && !email.isBlank(),
                    "email", email == null ? "" : email,
                    "firstName", displayName,
                    "credentials", List.of(Map.of(
                            "type", "password",
                            "value", temporaryPassword,
                            "temporary", true)));
            // Keycloak 创建成功返回 201 且 Location 携带用户 id
            java.net.URI location = client().post()
                    .uri("/admin/realms/{realm}/users", properties.getKeycloak().getRealm())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity()
                    .getHeaders()
                    .getLocation();
            String path = location == null ? "" : location.getPath();
            return path.substring(path.lastIndexOf('/') + 1);
        } catch (RuntimeException ex) {
            // Keycloak 侧失败统一映射系统错误，避免泄漏内部细节
            throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
        }
    }

    /**
     * 启用/禁用 Keycloak 用户（账号启停用联动，详细设计 §7.4）。
     *
     * @param keycloakSub Keycloak 用户 id
     * @param enabled true=启用，false=禁用
     */
    public void setUserEnabled(String keycloakSub, boolean enabled) {
        if (!properties.getKeycloak().isEnabled() || keycloakSub == null) {
            return;
        }
        client().put()
                .uri("/admin/realms/{realm}/users/{id}", properties.getKeycloak().getRealm(), keycloakSub)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("enabled", enabled))
                .retrieve()
                .toBodilessEntity();    }

    /**
     * 删除用户会话（管理员强制下线联动，详细设计 §6.5）。
     *
     * @param keycloakSub Keycloak 用户 id
     */
    public void deleteUserSessions(String keycloakSub) {
        if (!properties.getKeycloak().isEnabled() || keycloakSub == null) {
            return;
        }
        client().delete()
                .uri("/admin/realms/{realm}/users/{id}/sessions", properties.getKeycloak().getRealm(), keycloakSub)
                .retrieve()
                .toBodilessEntity();
    }

    /**
     * 构建带 Admin 凭据的 REST 客户端；凭据由配置注入（生产经 Vault），不写日志。
     *
     * @return REST 客户端
     */
    private RestClient client() {
        RestClient.Builder builder = builders.getIfAvailable(RestClient::builder);
        return builder
                .baseUrl(properties.getKeycloak().getBaseUrl())
                // P0 用 HTTP Basic 携带 admin client 凭据；P1 切换 token 端点换取 bearer
                .defaultHeaders(h -> h.setBasicAuth(properties.getKeycloak().getAdminClientId(),
                        properties.getKeycloak().getAdminClientSecret()))
                .build();
    }
}
