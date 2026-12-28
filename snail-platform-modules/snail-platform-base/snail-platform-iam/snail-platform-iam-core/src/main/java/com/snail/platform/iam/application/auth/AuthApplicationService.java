package com.snail.platform.iam.application.auth;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.security.task.IdentityScope;
import com.snail.platform.framework.security.task.SystemIdentityManager;
import com.snail.platform.iam.api.dto.auth.CallbackRequest;
import com.snail.platform.iam.api.dto.auth.CallbackResponse;
import com.snail.platform.iam.api.dto.auth.LoginResponse;
import com.snail.platform.iam.api.dto.auth.LoginUrlResponse;
import com.snail.platform.iam.api.dto.auth.LogoutRequest;
import com.snail.platform.iam.api.dto.auth.MeView;
import com.snail.platform.iam.api.enums.AccountStatus;
import com.snail.platform.iam.api.enums.SsoSessionStatus;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.api.event.IamEventTypes;
import com.snail.platform.iam.api.event.SessionRevokedPayload;
import com.snail.platform.iam.application.account.AccountApplicationService;
import com.snail.platform.iam.application.account.CredentialApplicationService;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.application.permission.IamPermissionAssembler;
import com.snail.platform.iam.config.IamProperties;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.config.IamTransactions;
import com.snail.platform.iam.infrastructure.auth.AccountTokenRevocationStore;
import com.snail.platform.iam.infrastructure.auth.PkceSessionStore;
import com.snail.platform.iam.infrastructure.event.IamEventPublisher;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.sso.ClientMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.sso.SsoSessionMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.tenant.TenantMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import com.snail.platform.iam.infrastructure.persistence.po.sso.ClientPo;
import com.snail.platform.iam.infrastructure.persistence.po.sso.SsoSessionPo;
import com.snail.platform.iam.infrastructure.persistence.po.tenant.TenantPo;
import com.snail.platform.iam.infrastructure.security.IamCryptoService;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * 认证应用服务：登录 URL、回调对账、登出与 /auth/me（详细设计 §6.3 / §6.5 / §7.3）。
 *
 * <p>PKCE verifier/state 只存服务端；回调单次消费会话后由服务端以授权码换取
 * ID Token，完成验签、声明校验、外部身份对账与平台令牌签发。</p>
 */
@Component
public class AuthApplicationService {

    /** 模块级 Mapper 获取入口，所有 Mapper 经 IAM 专属 SqlSessionTemplate 代理访问。 */
    private final IamPersistence persistence;

    /** PKCE 会话存储。 */
    private final PkceSessionStore pkceStore;
    /** 凭据服务（用于 /auth/me 对账强改密）。 */
    private final CredentialApplicationService credentials;
    /** 账号密码登录服务（复用平台令牌签发与锁定清理）。 */
    private final PasswordLoginService passwordLogin;
    /** 无令牌入口跨租户检索账号的系统主体作用域管理器。 */
    private final SystemIdentityManager identityManager;
    /** HMAC 组件（ID Token 摘要落库与登出对账）。 */
    private final IamCryptoService crypto;
    /** 账号服务（加载账号）。 */
    private final AccountApplicationService accounts;
    /** 权限组装器。 */
    private final IamPermissionAssembler permissionAssembler;
    /** 审计写入器。 */
    private final IamAuditWriter audit;
    /** 事件发布。 */
    private final IamEventPublisher events;
    /** 事务模板。 */
    private final IamTransactions transactions;
    /** 租户上下文。 */
    private final IamTenantContext tenantContext;
    /** IAM 配置。 */
    private final IamProperties properties;
    /** 账号访问令牌吊销存储。 */
    private final AccountTokenRevocationStore tokenRevocations;

    /**
     * 创建认证应用服务。
     *
     * @param persistence 模块级 Mapper 获取入口
     * @param pkceStore PKCE 会话存储
     * @param credentials 凭据服务
     * @param passwordLogin 账号密码登录服务
     * @param identityManager 系统身份管理器
     * @param crypto HMAC 组件
     * @param accounts 账号服务
     * @param permissionAssembler 权限组装器
     * @param audit 审计写入器
     * @param events 事件发布
     * @param transactions 事务模板
     * @param tenantContext 租户上下文
     * @param properties IAM 配置
     * @param tokenRevocations 账号访问令牌吊销存储
     */
    public AuthApplicationService(IamPersistence persistence,
                                  PkceSessionStore pkceStore,
                                  CredentialApplicationService credentials,
                                  PasswordLoginService passwordLogin,
                                  SystemIdentityManager identityManager,
                                  IamCryptoService crypto,
                                  AccountApplicationService accounts,
                                  IamPermissionAssembler permissionAssembler,
                                  IamAuditWriter audit,
                                  IamEventPublisher events,
                                  IamTransactions transactions,
                                  IamTenantContext tenantContext,
                                  IamProperties properties,
                                  AccountTokenRevocationStore tokenRevocations) {
        this.persistence = persistence;
        this.pkceStore = pkceStore;
        this.credentials = credentials;
        this.passwordLogin = passwordLogin;
        this.identityManager = identityManager;
        this.crypto = crypto;
        this.accounts = accounts;
        this.permissionAssembler = permissionAssembler;
        this.audit = audit;
        this.events = events;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.properties = properties;
        this.tokenRevocations = tokenRevocations;
    }

    /** 获取 SSO 客户端 Mapper 代理。 */
    private ClientMapper clientMapper() {
        return persistence.mapper(ClientMapper.class);
    }

    /** 获取账号 Mapper 代理。 */
    private AccountMapper accountMapper() {
        return persistence.mapper(AccountMapper.class);
    }

    /** 获取 SSO 会话 Mapper 代理。 */
    private SsoSessionMapper sessionMapper() {
        return persistence.mapper(SsoSessionMapper.class);
    }

    /** 获取租户 Mapper 代理。 */
    private TenantMapper tenantMapper() {
        return persistence.mapper(TenantMapper.class);
    }

    /**
     * 生成 Keycloak 授权 URL：校验客户端与回调白名单后创建服务端 PKCE 会话。
     *
     * @param clientId 客户端标识
     * @param redirectUri 回调地址（精确白名单）
     * @return 授权 URL 与 sessionRef
     * @throws BizException 客户端未注册 / 白名单未命中 / 已停用
     */
    public LoginUrlResponse buildLoginUrl(String clientId, String redirectUri) {
        ClientPo client = requireClient(clientId);
        // 回调地址必须精确命中白名单，禁止前缀/通配匹配
        if (!client.redirectUriList().contains(redirectUri)) {
            throw new BizException(IamErrorCode.CLIENT_NOT_REGISTERED);
        }
        PkceSessionStore.CreatedSession session = pkceStore.create(clientId, redirectUri);
        String url = properties.getAuth().getAuthorizationUri()
                + "?client_id=" + encode(clientId)
                + "&redirect_uri=" + encode(redirectUri)
                + "&response_type=code"
                + "&scope=" + encode("openid profile")
                + "&state=" + encode(session.state())
                + "&nonce=" + encode(session.nonce())
                + "&code_challenge=" + encode(session.challenge())
                + "&code_challenge_method=S256";
        return new LoginUrlResponse(url, session.sessionRef(), properties.getAuth().getPkceSessionTtlSeconds());
    }

    /**
     * 登录回调：消费 PKCE 会话，服务端完成授权码交换、ID Token 验签，并按 sub 对账账号后签发平台令牌。
     *
     * @param request 回调请求
     * @return 账号摘要、强改密标记与平台令牌
     */
    public CallbackResponse callback(CallbackRequest request) {
        // 1) 单次消费 PKCE 会话：state/clientId 不匹配或已消费直接拒绝
        PkceSessionStore.ConsumedSession session =
                pkceStore.consume(request.sessionRef(), request.state(), request.clientId());
        ClientPo client = requireClient(request.clientId());
        // 2) 服务端交换授权码并校验 ID Token（签名、iss、aud、nonce、exp、sub）
        String idToken = exchangeIdToken(client, session, request.code());
        Jwt idClaims = verifyIdToken(idToken, client, session.nonce());
        String subject = idClaims.getSubject();
        // 3) 外部身份按 sub 跨租户精确对账；无法唯一确定账号时拒绝自动登录
        List<AccountPo> candidates = findAccountsBySubject(subject);
        if (candidates.isEmpty()) {
            audit.writeTenantEvent("LOGIN_FAILURE", null, subject, client.getClientId(),
                    "DENIED", "{\"mode\":\"sso\",\"reason\":\"ACCOUNT_NOT_FOUND\"}");
            throw new BizException(IamErrorCode.ACCOUNT_NOT_FOUND);
        }
        if (candidates.size() > 1) {
            audit.writeTenantEvent("LOGIN_FAILURE", null, subject, client.getClientId(),
                    "DENIED", "{\"mode\":\"sso\",\"reason\":\"ACCOUNT_AMBIGUOUS\"}");
            throw new BizException(IamErrorCode.SSO_ACCOUNT_AMBIGUOUS);
        }
        AccountPo located = candidates.get(0);
        // 4) 目标租户作用域内复核账号状态、签发令牌并登记 SSO 会话
        try (IdentityScope scope = identityManager.openForTenant(located.getTenantId())) {
            TenantPo tenant = tenantMapper().selectById(located.getTenantId());
            AccountPo account = accountMapper().selectById(located.getId());
            if (account == null) {
                throw new BizException(IamErrorCode.ACCOUNT_NOT_FOUND);
            }
            if (tenant == null || !"ENABLED".equals(tenant.getStatus())) {
                auditSsoFailure(account, client, "TENANT_DISABLED");
                throw new BizException(IamErrorCode.CREDENTIAL_INVALID);
            }
            String denial = deniedReason(account);
            if (denial != null) {
                auditSsoFailure(account, client, denial);
                throw new BizException(denialError(denial));
            }
            LoginResponse login = transactions.execute(() -> {
                LoginResponse issued = passwordLogin.issueToken(account, tenant, client.getClientId(), "sso");
                SsoSessionPo sessionPo = new SsoSessionPo();
                Instant now = Instant.now();
                sessionPo.setTenantId(account.getTenantId());
                sessionPo.setAccountId(account.getId());
                String sid = idClaims.getClaimAsString("sid");
                sessionPo.setSid(sid == null || sid.isBlank() ? session.state() : sid);
                sessionPo.setIssuerCode(client.getIssuerCode());
                sessionPo.setClientId(client.getClientId());
                sessionPo.setStatus(SsoSessionStatus.ACTIVE.name());
                sessionPo.setLoginAt(now);
                sessionPo.setExpiresAt(now.plusSeconds(issued.expiresIn()));
                sessionPo.setIdTokenHash(crypto.hmacHex(idToken));
                sessionMapper().insert(sessionPo);
                return issued;
            });
            return new CallbackResponse(account.getId(), account.getDisplayName(), login.mustChangePassword(),
                    (long) login.expiresIn(), login.accessToken(), login.tokenType());
        }
    }

    /**
     * 授权码交换：服务端以 PKCE verifier 调用配置的 OIDC Token 端点。
     *
     * @param client 客户端
     * @param session 已消费 PKCE 会话
     * @param code 授权码
     * @return ID Token 原始字符串
     */
    private String exchangeIdToken(ClientPo client, PkceSessionStore.ConsumedSession session, String code) {
        String tokenUri = properties.getAuth().getTokenUri();
        if (code == null || code.isBlank() || tokenUri == null || tokenUri.isBlank()) {
            throw new BizException(IamErrorCode.SSO_TOKEN_EXCHANGE_FAILED);
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("redirect_uri", session.redirectUri());
        form.add("client_id", client.getClientId());
        form.add("code_verifier", session.verifier());
        OidcTokenResponse response;
        try {
            response = RestClient.create().post()
                    .uri(tokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(OidcTokenResponse.class);
        } catch (RestClientException ex) {
            throw new BizException(IamErrorCode.SSO_TOKEN_EXCHANGE_FAILED);
        }
        if (response == null || response.idToken() == null || response.idToken().isBlank()) {
            throw new BizException(IamErrorCode.SSO_TOKEN_EXCHANGE_FAILED);
        }
        return response.idToken();
    }

    /**
     * 校验 ID Token：仅信任配置的 JWK Set，强制 RS256 并校验 iss/aud/nonce/sub。
     *
     * @param idToken 原始 ID Token
     * @param client 客户端
     * @param expectedNonce 服务端保存的 nonce
     * @return 已验证的 JWT 声明
     */
    private Jwt verifyIdToken(String idToken, ClientPo client, String expectedNonce) {
        String issuerUri = properties.getAuth().getIssuerUri();
        String jwkSetUri = properties.getAuth().getJwkSetUri();
        if (issuerUri == null || issuerUri.isBlank() || jwkSetUri == null || jwkSetUri.isBlank()) {
            throw new BizException(IamErrorCode.SSO_ID_TOKEN_INVALID);
        }
        try {
            NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri)
                    .jwsAlgorithm(SignatureAlgorithm.RS256)
                    .build();
            OAuth2TokenValidator<Jwt> defaults = JwtValidators.createDefaultWithIssuer(issuerUri);
            decoder.setJwtValidator(jwt -> {
                OAuth2TokenValidatorResult result = defaults.validate(jwt);
                if (result.hasErrors()) {
                    return result;
                }
                List<String> errors = new ArrayList<>();
                if (jwt.getAudience() == null || !jwt.getAudience().contains(client.getClientId())) {
                    errors.add("aud");
                }
                if (!expectedNonce.equals(jwt.getClaimAsString("nonce"))) {
                    errors.add("nonce");
                }
                if (jwt.getSubject() == null || jwt.getSubject().isBlank()) {
                    errors.add("sub");
                }
                if (jwt.getIssuedAt() == null) {
                    errors.add("iat");
                }
                if (errors.isEmpty()) {
                    return OAuth2TokenValidatorResult.success();
                }
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "invalid claims: " + String.join(",", errors), null));
            });
            return decoder.decode(idToken);
        } catch (RuntimeException ex) {
            throw new BizException(IamErrorCode.SSO_ID_TOKEN_INVALID);
        }
    }

    /**
     * 按外部主体标识跨启用租户检索账号。
     *
     * @param subject ID Token sub
     * @return 命中的账号列表
     */
    private List<AccountPo> findAccountsBySubject(String subject) {
        List<AccountPo> matches = new ArrayList<>();
        List<TenantPo> tenants = tenantMapper().selectList(new LambdaQueryWrapper<TenantPo>()
                .eq(TenantPo::getStatus, "ENABLED")
                .orderByAsc(TenantPo::getId));
        for (TenantPo tenant : tenants) {
            try (IdentityScope scope = identityManager.openForTenant(tenant.getId())) {
                matches.addAll(accountMapper().selectList(new LambdaQueryWrapper<AccountPo>()
                        .eq(AccountPo::getKeycloakSub, subject)
                        .orderByAsc(AccountPo::getId)));
            }
        }
        return matches;
    }

    /** 返回账号拒绝原因；空表示允许登录。 */
    private String deniedReason(AccountPo account) {
        if (AccountStatus.DISABLED.name().equals(account.getStatus())) {
            return "DISABLED";
        }
        if (AccountStatus.PENDING_ACTIVATION.name().equals(account.getStatus())) {
            return "PENDING_ACTIVATION";
        }
        if (AccountStatus.LOCKED.name().equals(account.getStatus())) {
            return "LOCKED";
        }
        return null;
    }

    /** 登录拒绝原因映射到稳定错误码。 */
    private IamErrorCode denialError(String reason) {
        return switch (reason) {
            case "DISABLED" -> IamErrorCode.ACCOUNT_DISABLED;
            case "PENDING_ACTIVATION" -> IamErrorCode.ACCOUNT_PENDING_ACTIVATION;
            case "LOCKED" -> IamErrorCode.ACCOUNT_LOCKED;
            default -> IamErrorCode.CREDENTIAL_INVALID;
        };
    }

    /** 写 SSO 登录拒绝审计（不含令牌）。 */
    private void auditSsoFailure(AccountPo account, ClientPo client, String reason) {
        audit.writeTenantEvent("LOGIN_FAILURE", account.getId(), account.getUsername(), client.getClientId(),
                "DENIED", "{\"mode\":\"sso\",\"reason\":\"" + reason + "\"}");
    }

    /** OIDC Token 端点响应中回调需要的字段。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record OidcTokenResponse(@JsonProperty("id_token") String idToken) {
    }

    /**
     * 登出：标记本地会话终态、写审计并返回 Keycloak end_session 端点 URL。
     *
     * @param request 登出请求
     * @return Keycloak end_session URL
     */
    public String logout(LogoutRequest request) {
        ClientPo client = clientMapper().selectOne(new LambdaQueryWrapper<ClientPo>()
                .eq(ClientPo::getStatus, "ENABLED")
                .likeRight(ClientPo::getPostLogoutRedirectUris, "["));
        String clientHint = client == null ? "" : client.getClientId();
        // 跳转地址必须命中该客户端白名单，禁止开放跳转
        requireLogoutRedirect(client, request.postLogoutRedirectUri());
        SsoSessionPo revokedSession = transactions.execute(() -> {
            SsoSessionPo session = locateSession(request.sid(), request.idTokenHint());
            if (session != null) {
                Instant now = Instant.now();
                // 终态字段必须成对（CHECK 约束）
                session.setStatus(SsoSessionStatus.LOGGED_OUT.name());
                session.setLogoutReason("USER_LOGOUT");
                session.setLogoutAt(now);
                sessionMapper().updateById(session);
                events.publish(IamEventTypes.SESSION_REVOKED, session.getTenantId(), session.getAccountId(),
                        new SessionRevokedPayload(session.getAccountId(), session.getSid(), "USER_LOGOUT", now));
            }
            audit.writeTenantEvent("SSO_LOGOUT", session == null ? null : session.getAccountId(),
                    null, clientHint, "SUCCESS", "{\"postLogoutRedirectWhitelisted\":true}");
            return session;
        });
        if (revokedSession != null) {
            tokenRevocations.revokeAccountTokens(revokedSession.getTenantId(), revokedSession.getAccountId(),
                    revokedSession.getLogoutAt());
        }
        String authorizationUri = properties.getAuth().getAuthorizationUri();
        String endSession;
        if (authorizationUri.endsWith("/authorize")) {
            endSession = authorizationUri.substring(0, authorizationUri.length() - "authorize".length()) + "logout";
        } else if (authorizationUri.endsWith("/auth")) {
            endSession = authorizationUri.substring(0, authorizationUri.length() - "auth".length()) + "logout";
        } else {
            endSession = authorizationUri.endsWith("/") ? authorizationUri + "logout" : authorizationUri + "/logout";
        }
        return endSession + "?post_logout_redirect_uri=" + encode(request.postLogoutRedirectUri());
    }

    /**
     * /auth/me：返回当前主体摘要与权限码（authenticated-self）。
     *
     * @param principal 已认证主体（framework-security 构造）
     * @return 主体视图
     */
    public MeView me(com.snail.platform.framework.security.principal.PlatformPrincipal principal) {
        long tenantId = tenantContext.requireTenantId();
        AccountPo account = accounts.requireAccount(tenantId, principal.userId());
        // 令牌 permissions 即当前生效集合；仅做展示，不参与判定
        List<String> permissions = List.copyOf(principal.permissions());
        boolean forceChange = credentials.mustChangePassword(tenantId, principal.userId());
        return new MeView(account.getId(), account.getUsername(), account.getDisplayName(),
                tenantId, principal.legalEntityId(), account.getLocale(), account.getTimeZone(),
                permissions, forceChange, List.of());
    }

    /**
     * 组装令牌声明所需权限码（供内部 claims 端点 / Protocol Mapper 对账使用）。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 生效权限码列表
     */
    public List<String> tokenPermissions(long tenantId, long accountId) {
        return permissionAssembler.assemble(tenantId, accountId, Instant.now());
    }

    /**
     * 校验登出跳转地址命中客户端白名单。
     *
     * @param client 客户端 PO，可空
     * @param postLogoutRedirectUri 跳转地址
     */
    private void requireLogoutRedirect(ClientPo client, String postLogoutRedirectUri) {
        if (client == null || !client.postLogoutRedirectUriList().contains(postLogoutRedirectUri)) {
            throw new BizException(IamErrorCode.CLIENT_NOT_REGISTERED);
        }
    }

    /**
     * 按 sid 或 id_token 摘要定位会话。
     *
     * @param sid 会话标识，可空
     * @param idTokenHint id_token，可空
     * @return 会话 PO，可空
     */
    private SsoSessionPo locateSession(String sid, String idTokenHint) {
        if (sid != null && !sid.isBlank()) {
            return sessionMapper().selectOne(new LambdaQueryWrapper<SsoSessionPo>()
                    .eq(SsoSessionPo::getSid, sid)
                    .eq(SsoSessionPo::getStatus, SsoSessionStatus.ACTIVE.name()));
        }
        if (idTokenHint != null && !idTokenHint.isBlank()) {
            // id_token 不落库，仅以 HMAC 摘要对账
            String hash = crypto.hmacHex(idTokenHint);
            return sessionMapper().selectOne(new LambdaQueryWrapper<SsoSessionPo>()
                    .eq(SsoSessionPo::getIdTokenHash, hash)
                    .eq(SsoSessionPo::getStatus, SsoSessionStatus.ACTIVE.name()));
        }
        return null;
    }

    /**
     * 加载启用状态的客户端；未注册或停用统一拒绝。
     *
     * @param clientId 客户端标识
     * @return 客户端 PO
     */
    private ClientPo requireClient(String clientId) {
        ClientPo client = clientMapper().selectOne(new LambdaQueryWrapper<ClientPo>()
                .eq(ClientPo::getClientId, clientId)
                .eq(ClientPo::getStatus, "ENABLED"));
        if (client == null) {
            throw new BizException(IamErrorCode.CLIENT_NOT_REGISTERED);
        }
        return client;
    }

    /**
     * URL 编码（UTF-8，RFC 3986）。
     *
     * @param value 原始文本
     * @return 编码文本
     */
    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
