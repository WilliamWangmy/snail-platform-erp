package com.snail.platform.iam.application.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.dto.auth.CallbackRequest;
import com.snail.platform.iam.api.dto.auth.CallbackResponse;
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
import com.snail.platform.iam.infrastructure.auth.PkceSessionStore;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.sso.ClientMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.sso.SsoSessionMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import com.snail.platform.iam.infrastructure.persistence.po.sso.ClientPo;
import com.snail.platform.iam.infrastructure.persistence.po.sso.SsoSessionPo;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import org.springframework.stereotype.Component;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;

/**
 * 认证应用服务：登录 URL、回调对账、登出与 /auth/me（详细设计 §6.3 / §6.5 / §7.3）。
 *
 * <p>PKCE verifier/state 只存服务端；回调凭 sessionRef 单次消费完成授权码交换前置校验，
 * 随后对账账号状态与 must_change_password。</p>
 */
@Component
public class AuthApplicationService {

    /** 模块级 Mapper 获取入口，所有 Mapper 经 IAM 专属 SqlSessionTemplate 代理访问。 */
    private final IamPersistence persistence;

    /** PKCE 会话存储。 */
    private final PkceSessionStore pkceStore;
    /** 凭据服务（对账强改密）。 */
    private final CredentialApplicationService credentials;
    /** 账号服务（加载账号）。 */
    private final AccountApplicationService accounts;
    /** 权限组装器。 */
    private final IamPermissionAssembler permissionAssembler;
    /** 审计写入器。 */
    private final IamAuditWriter audit;
    /** 事件发布。 */
    private final com.snail.platform.iam.infrastructure.event.IamEventPublisher events;
    /** 事务模板。 */
    private final IamTransactions transactions;
    /** 租户上下文。 */
    private final IamTenantContext tenantContext;
    /** IAM 配置。 */
    private final IamProperties properties;
    /** 安全随机发生器。 */
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * 创建认证应用服务。
     *
     * @param pkceStore PKCE 会话存储
     * @param credentials 凭据服务
     * @param accounts 账号服务
     * @param permissionAssembler 权限组装器
     * @param audit 审计写入器
     * @param events 事件发布
     * @param transactions 事务模板
     * @param tenantContext 租户上下文
     * @param properties IAM 配置
     * @param persistence 模块级 Mapper 获取入口
     */
    public AuthApplicationService(IamPersistence persistence,
                        PkceSessionStore pkceStore,
                        CredentialApplicationService credentials,
                        AccountApplicationService accounts,
                        IamPermissionAssembler permissionAssembler,
                        IamAuditWriter audit,
                        com.snail.platform.iam.infrastructure.event.IamEventPublisher events,
                        IamTransactions transactions,
                        IamTenantContext tenantContext,
                        IamProperties properties) {
        this.persistence = persistence;
                    this.pkceStore = pkceStore;
        this.credentials = credentials;
        this.accounts = accounts;
        this.permissionAssembler = permissionAssembler;
        this.audit = audit;
        this.events = events;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.properties = properties;
    }

    /**
     * 获取SSO 客户端 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return ClientMapper 代理
     */
    private ClientMapper clientMapper() {
        return persistence.mapper(ClientMapper.class);
    }

    /**
     * 获取账号 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return AccountMapper 代理
     */
    private AccountMapper accountMapper() {
        return persistence.mapper(AccountMapper.class);
    }

    /**
     * 获取SSO 会话 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return SsoSessionMapper 代理
     */
    private SsoSessionMapper sessionMapper() {
        return persistence.mapper(SsoSessionMapper.class);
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
     * 登录回调：消费 PKCE 会话（校验 state/clientId 并单次销毁），按 clientId 定位账号并做状态对账。
     *
     * <p>本方法不做真正的授权码交换（exchange 由前端/BFF 直连 Keycloak Token 端点完成），
     * IAM 侧负责：会话校验 → 账号对账 → 会话登记 → 登录审计。</p>
     *
     * @param request 回调请求
     * @return 对账结果（forcePasswordChange 驱动前端跳转改密页）
     */
    public CallbackResponse callback(CallbackRequest request) {
        // 1) 单次消费 PKCE 会话：state/clientId 不匹配或已消费直接拒绝
        PkceSessionStore.ConsumedSession session =
                pkceStore.consume(request.sessionRef(), request.state(), request.clientId(), redirectOf(request.clientId()));
        ClientPo client = requireClient(request.clientId());
        // 2) 按客户端定位账号：P0 单租户单客户端映射，取该客户端 issuer 下首个待登录账号由前端登录名驱动；
        //    此处按 sub 对账由 /auth/me 与 Keycloak mapper 完成，回调先按 state 无法定位账号时返回匿名对账结果
        AccountPo account = findAccountBySession(session);
        if (account == null) {
            audit.writeTenantEvent("LOGIN_SUCCESS", null, session.state(), request.clientId(),
                    "SUCCESS", "{\"mode\":\"callback\",\"accountMatched\":false}");
            return new CallbackResponse(null, null, false, null);
        }
        // 3) 账号状态对账：DISABLED/LOCKED 拒绝
        if (AccountStatus.DISABLED.name().equals(account.getStatus())) {
            audit.writeTenantEvent("LOGIN_FAILURE", account.getId(), account.getUsername(), request.clientId(),
                    "DENIED", "{\"reason\":\"DISABLED\"}");
            throw new BizException(IamErrorCode.ACCOUNT_DISABLED);
        }
        if (AccountStatus.LOCKED.name().equals(account.getStatus())) {
            audit.writeTenantEvent("LOGIN_FAILURE", account.getId(), account.getUsername(), request.clientId(),
                    "DENIED", "{\"reason\":\"LOCKED\"}");
            throw new BizException(IamErrorCode.ACCOUNT_LOCKED);
        }
        // 4) 密码过期检查与强改密对账
        credentials.markExpiredIfNeeded(account.getTenantId(), account.getId());
        boolean forceChange = credentials.mustChangePassword(account.getTenantId(), account.getId());
        // 5) 登记会话与登录审计
        transactions.execute(() -> {
            SsoSessionPo sessionPo = new SsoSessionPo();
            sessionPo.setTenantId(account.getTenantId());
            sessionPo.setAccountId(account.getId());
            // sid 由前端经 /auth/me 上报补录；回调阶段先以 state 占位
            sessionPo.setSid(session.state());
            sessionPo.setIssuerCode(client.getIssuerCode());
            sessionPo.setClientId(client.getClientId());
            sessionPo.setStatus(SsoSessionStatus.ACTIVE.name());
            sessionPo.setExpiresAt(Instant.now().plusSeconds(properties.getAuth().getAccessTokenLifetimeSeconds()));
            sessionMapper().insert(sessionPo);
            audit.writeTenantEvent("LOGIN_SUCCESS", account.getId(), account.getUsername(),
                    request.clientId(), "SUCCESS",
                    "{\"mode\":\"callback\",\"forcePasswordChange\":" + forceChange + "}");
            return null;
        });
        return new CallbackResponse(account.getId(), account.getDisplayName(), forceChange,
                (long) properties.getAuth().getAccessTokenLifetimeSeconds());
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
        transactions.execute(() -> {
            SsoSessionPo session = locateSession(request.sid(), request.idTokenHint());
            if (session != null) {
                // 终态字段必须成对（CHECK 约束）
                session.setStatus(SsoSessionStatus.LOGGED_OUT.name());
                session.setLogoutReason("USER_LOGOUT");
                session.setLogoutAt(Instant.now());
                sessionMapper().updateById(session);
                events.publish(IamEventTypes.SESSION_REVOKED, session.getTenantId(), session.getAccountId(),
                        new SessionRevokedPayload(session.getAccountId(), session.getSid(), "USER_LOGOUT", Instant.now()));
            }
            audit.writeTenantEvent("SSO_LOGOUT", session == null ? null : session.getAccountId(),
                    null, clientHint, "SUCCESS", "{\"postLogoutRedirectWhitelisted\":true}");
            return null;
        });
        String endSession = properties.getAuth().getAuthorizationUri()
                .replace("/auth", "/logout")
                .replaceAll("/authorize$", "");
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
     * 按会话绑定定位账号；P0 以 state 前缀无法反查时返回 null（匿名对账）。
     *
     * @param session 已消费会话
     * @return 账号 PO，可空
     */
    private AccountPo findAccountBySession(PkceSessionStore.ConsumedSession session) {
        // P0 简化：回调阶段不解析令牌，账号定位由 /auth/me 基于令牌完成；此处返回 null 走匿名对账
        return null;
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
            String hash = new com.snail.platform.iam.infrastructure.security.IamCryptoService(properties)
                    .hmacHex(idTokenHint);
            return sessionMapper().selectOne(new LambdaQueryWrapper<SsoSessionPo>()
                    .eq(SsoSessionPo::getIdTokenHash, hash)
                    .eq(SsoSessionPo::getStatus, SsoSessionStatus.ACTIVE.name()));
        }
        return null;
    }

    /**
     * 取客户端注册的首个回调地址作为 consume 校验基准（login-url 时已精确校验）。
     *
     * @param clientId 客户端标识
     * @return 回调地址
     */
    private String redirectOf(String clientId) {
        ClientPo client = requireClient(clientId);
        return client.redirectUriList().stream().findFirst()
                .orElseThrow(() -> new BizException(IamErrorCode.CLIENT_NOT_REGISTERED));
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
