package com.snail.platform.iam.application.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.dto.auth.LoginRequest;
import com.snail.platform.iam.api.dto.auth.LoginResponse;
import com.snail.platform.iam.api.enums.AccountStatus;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.application.account.CredentialApplicationService;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.application.permission.IamPermissionAssembler;
import com.snail.platform.iam.application.tenant.TenantLoginPolicyService;
import com.snail.platform.iam.config.IamProperties;
import com.snail.platform.iam.infrastructure.auth.PlatformTokenIssuer;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountCredentialMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountTenantMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.tenant.TenantMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountCredentialPo;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountTenantPo;
import com.snail.platform.iam.infrastructure.persistence.po.tenant.TenantPo;
import com.snail.platform.iam.infrastructure.security.IamCryptoService;
import com.snail.platform.framework.security.task.IdentityScope;
import com.snail.platform.framework.security.task.SystemIdentityManager;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;

/**
 * 账号密码登录应用服务：租户消歧 → 登录状态机 → 平台令牌签发（详细设计 §4）。
 *
 * <p>失败统一返回 IAM_CREDENTIAL_INVALID 防账号枚举；密码只在信封解密比对的内存中出现，
 * 不落日志与审计。</p>
 */
@Component
public class PasswordLoginService {

    /** 模块级 Mapper 获取入口。 */
    private final IamPersistence persistence;
    /** 凭据服务：失败计数、锁定、过期标记与强改密判定。 */
    private final CredentialApplicationService credentials;
    /** 租户登录策略服务。 */
    private final TenantLoginPolicyService policyService;
    /** 权限组装器，正常令牌 claims 使用。 */
    private final IamPermissionAssembler permissionAssembler;
    /** 审计写入器。 */
    private final IamAuditWriter audit;
    /** 平台令牌签发器。 */
    private final PlatformTokenIssuer tokenIssuer;
    /** 信封加解密服务，凭据比对用。 */
    private final IamCryptoService crypto;
    /** IAM 配置。 */
    private final IamProperties properties;
    /** 系统身份管理器：permit 登录无令牌，凭系统主体作用域跨租户查询。 */
    private final SystemIdentityManager identityManager;
    /** 登录尝试限流器。 */
    private final LoginRateLimiter rateLimiter;
    /** 惰性生成并复用的合法密文，供不存在账号的等价耗时伪校验解密。 */
    private volatile byte[] decoyCipher;

    /**
     * 创建账号密码登录应用服务。
     *
     * @param persistence 模块级 Mapper 获取入口
     * @param credentials 凭据服务
     * @param policyService 租户登录策略服务
     * @param permissionAssembler 权限组装器
     * @param audit 审计写入器
     * @param tokenIssuer 平台令牌签发器
     * @param crypto 信封加解密服务
     * @param properties IAM 配置
     * @param identityManager 系统身份管理器
     * @param rateLimiter 登录尝试限流器
     */
    public PasswordLoginService(IamPersistence persistence,
                                CredentialApplicationService credentials,
                                TenantLoginPolicyService policyService,
                                IamPermissionAssembler permissionAssembler,
                                IamAuditWriter audit,
                                PlatformTokenIssuer tokenIssuer,
                                 IamCryptoService crypto,
                                 IamProperties properties,
                                 SystemIdentityManager identityManager,
                                 LoginRateLimiter rateLimiter) {
        this.persistence = persistence;
        this.credentials = credentials;
        this.policyService = policyService;
        this.permissionAssembler = permissionAssembler;
        this.audit = audit;
        this.tokenIssuer = tokenIssuer;
        this.crypto = crypto;
        this.properties = properties;
        this.identityManager = identityManager;
        this.rateLimiter = rateLimiter;
    }

    /**
     * 账号密码登录主流程。
     *
     * @param request 登录请求
     * @param clientIp 客户端 IP 摘要，审计用
     * @return 登录响应
     */
    public LoginResponse login(LoginRequest request, String clientIp) {
        // 功能开关前置于一切查询：关闭时端点语义上不对外暴露
        if (!properties.getToken().isEnabled()) {
            throw new BizException(IamErrorCode.LOGIN_DISABLED);
        }
        rateLimiter.checkAndRecord(clientIp, request.username());
        // 消歧：permit 登录无令牌，候选检索按租户逐个以系统主体作用域执行（租户拦截器要求具体租户 ID）
        AccountPo account = resolveAccount(request);
        // 状态机全程绑定目标租户作用域：凭据读写、失败计数与权限组装均为租户表访问
        try (IdentityScope scope = identityManager.openForTenant(account.getTenantId())) {
            TenantPo tenant = requireTenant(account.getTenantId());
            // 模式开关 → 账号状态 → 锁定 → 凭据 → 密码
            policyService.requireLocalLoginEnabled(tenant);
            requireUsableStatus(account, clientIp);
            AccountCredentialPo credential = requireCredential(account, clientIp);
            verifyOrThrow(credential, request.password(), account, clientIp);
            LoginResponse response = issueToken(account, tenant, "PASSWORD", "password");
            rateLimiter.reset(clientIp, request.username());
            return response;
        }
    }

    /**
     * 消歧目标账号：tenantCode 缺省按用户名跨租户检索候选。
     *
     * @param request 登录请求
     * @return 唯一目标账号
     */
    private AccountPo resolveAccount(LoginRequest request) {
        List<AccountPo> candidates = collectCandidates(request.username());
        if (request.tenantCode() != null && !request.tenantCode().isBlank()) {
            // 显式租户直接过滤，命中即唯一目标，不触发消歧流程
            TenantPo tenant = tenantMapper().selectOne(new LambdaQueryWrapper<TenantPo>()
                    .eq(TenantPo::getCode, request.tenantCode()));
            return candidates.stream()
                    .filter(a -> tenant != null && tenant.getId().equals(a.getTenantId()))
                    .findFirst()
                    .orElseGet(() -> rejectUnknownIdentity(request));
        }
        if (candidates.isEmpty()) {
            return rejectUnknownIdentity(request);
        }
        if (candidates.size() > 1) {
            // 跨租户重名：不回候选列表防租户枚举，前端携 tenantCode 重试
            throw new BizException(IamErrorCode.TENANT_SELECTION_REQUIRED);
        }
        return candidates.get(0);
    }

    /**
     * 跨租户收集用户名候选：租户拦截器要求具体租户 ID，按租户逐个以系统主体作用域检索。
     *
     * <p>租户为个位数至几十个量级，逐租户索引查询成本可接受；登录名到租户的冗余
     * 反查索引列 P1 优化，不在登录路径引入。</p>
     *
     * @param username 登录名
     * @return 全部租户下的候选账号
     */
    private List<AccountPo> collectCandidates(String username) {
        List<AccountPo> candidates = new java.util.ArrayList<>();
        for (TenantPo tenant : tenantMapper().selectList(null)) {
            // 单租户作用域内查询，租户拦截器自动追加 tenant_id 谓词
            try (IdentityScope scope = identityManager.openForTenant(tenant.getId())) {
                candidates.addAll(accountMapper().selectList(new LambdaQueryWrapper<AccountPo>()
                        .eq(AccountPo::getUsername, username)));
            }
        }
        return candidates;
    }

    /**
     * 身份不可知拒绝：账号不存在分支执行等价耗时伪校验以抑制时序侧信道。
     *
     * @param request 登录请求
     * @return 永不返回，恒抛出
     */
    private AccountPo rejectUnknownIdentity(LoginRequest request) {
        pseudoVerify(request.password());
        throw new BizException(IamErrorCode.CREDENTIAL_INVALID);
    }

    /**
     * 等价耗时伪校验：解密合法信封密文 + 常量时间比较，耗时形态与真实校验对齐。
     *
     * @param submittedPassword 用户提交的密码
     */
    private void pseudoVerify(String submittedPassword) {
        byte[] cipher = decoyCipher;
        if (cipher == null) {
            synchronized (this) {
                if (decoyCipher == null) {
                    byte[] seed = new byte[24];
                    ThreadLocalRandom.current().nextBytes(seed);
                    decoyCipher = crypto.encryptSecret(java.util.Base64.getEncoder().encodeToString(seed)).cipher();
                }
                cipher = decoyCipher;
            }
        }
        try {
            // 使用真实合法密文走完整 AES-GCM 解密，避免随机字节在格式解析处早退
            String decoy = crypto.decryptSecret(cipher);
            MessageDigest.isEqual(decoy.getBytes(StandardCharsets.UTF_8),
                    (submittedPassword == null ? "" : submittedPassword).getBytes(StandardCharsets.UTF_8));
        } catch (RuntimeException ignored) {
            // 解密失败仅吞掉异常，结果不参与登录判定
        }
    }

    /**
     * 加载目标租户；租户不存在或已删除按账号不可见处理。
     *
     * @param tenantId 租户 ID
     * @return 租户 PO
     */
    private TenantPo requireTenant(long tenantId) {
        TenantPo tenant = tenantMapper().selectById(tenantId);
        if (tenant == null) {
            throw new BizException(IamErrorCode.CREDENTIAL_INVALID);
        }
        return tenant;
    }

    /**
     * 账号状态校验：DISABLED 与 PENDING_ACTIVATION 拒绝并写审计。
     *
     * @param account 目标账号
     * @param clientIp 客户端 IP 摘要
     */
    private void requireUsableStatus(AccountPo account, String clientIp) {
        if (AccountStatus.DISABLED.name().equals(account.getStatus())) {
            auditFailure(account, "DISABLED", clientIp);
            throw new BizException(IamErrorCode.CREDENTIAL_INVALID);
        }
        if (AccountStatus.PENDING_ACTIVATION.name().equals(account.getStatus())) {
            auditFailure(account, "PENDING_ACTIVATION", clientIp);
            throw new BizException(IamErrorCode.CREDENTIAL_INVALID);
        }
    }

    /**
     * 加载 PASSWORD 凭据并校验锁定与存在性。
     *
     * @param account 目标账号
     * @param clientIp 客户端 IP 摘要
     * @return ACTIVE 凭据
     */
    private AccountCredentialPo requireCredential(AccountPo account, String clientIp) {
        AccountCredentialPo credential = credentialMapper().selectOne(new LambdaQueryWrapper<AccountCredentialPo>()
                .eq(AccountCredentialPo::getTenantId, account.getTenantId())
                .eq(AccountCredentialPo::getAccountId, account.getId())
                .eq(AccountCredentialPo::getCredentialType, "PASSWORD"));
        // 凭据缺失或非 ACTIVE 与密码错误同码，不泄露账号凭据状态
        if (credential == null || !"ACTIVE".equals(credential.getStatus())) {
            auditFailure(account, "NO_CREDENTIAL", clientIp);
            throw new BizException(IamErrorCode.CREDENTIAL_INVALID);
        }
        // 锁定校验前置于密码校验，锁定期不消耗解密比较
        if (credential.getLockedUntil() != null && credential.getLockedUntil().isAfter(java.time.Instant.now())) {
            auditFailure(account, "LOCKED", clientIp);
            throw new BizException(IamErrorCode.CREDENTIAL_INVALID);
        }
        return credential;
    }

    /**
     * 信封解密并常量时间比对密码；失败计数、审计与锁定交给凭据服务。
     *
     * @param credential ACTIVE 凭据
     * @param password 用户提交密码
     * @param account 目标账号
     * @param clientIp 客户端 IP 摘要
     */
    private void verifyOrThrow(AccountCredentialPo credential, String password, AccountPo account, String clientIp) {
        String expected = crypto.decryptSecret(credential.getSecretCipher());
        // MessageDigest.isEqual 为常量时间实现，防时序侧信道
        if (MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                password.getBytes(StandardCharsets.UTF_8))) {
            return;
        }
        // 失败计数达到策略阈值时由凭据服务置 locked_until
        credentials.recordFailure(account.getTenantId(), account.getId());
        auditFailure(account, "INVALID", clientIp);
        throw new BizException(IamErrorCode.CREDENTIAL_INVALID);
    }

    /**
     * 签发令牌：强改密走受限令牌（空权限 + 短 TTL），正常走全量权限令牌。
     *
     * @param account 目标账号
     * @param tenant 目标租户
     * @param auditClientId 审计记录的客户端标识（账号密码登录固定为 PASSWORD，SSO 为真实客户端）
     * @param mode 审计 detail 中的登录模式（password/sso）
     * @return 登录响应
     */
    public LoginResponse issueToken(AccountPo account, TenantPo tenant, String auditClientId, String mode) {
        // 成功登录清零失败计数并解除锁定窗口
        credentials.clearLockOnUnlock(account.getId());
        // 过期检查可能翻转强改密标记，必须先于判定执行
        credentials.markExpiredIfNeeded(account.getTenantId(), account.getId());
        boolean forceChange = credentials.mustChangePassword(account.getTenantId(), account.getId());
        List<String> permissions = forceChange
                ? List.of()
                : permissionAssembler.assemble(account.getTenantId(), account.getId(), java.time.Instant.now());
        int ttl = forceChange
                ? properties.getToken().getRestrictedAccessTtlSeconds()
                : properties.getToken().getAccessTtlSeconds();
        String accessToken = tokenIssuer.issue(new PlatformTokenIssuer.TokenSubject(
                account.getId(), account.getDisplayName(), account.getTenantId(),
                resolveLegalEntityId(account, tenant), permissions, ttl, forceChange));
        audit.writeTenantEvent("LOGIN_SUCCESS", account.getId(), account.getUsername(),
                auditClientId, "SUCCESS", "{\"mode\":\"" + mode + "\",\"forcePasswordChange\":" + forceChange + "}");
        return LoginResponse.bearer(accessToken, ttl, forceChange,
                LoginResponse.summary(account.getId(), account.getUsername(), account.getDisplayName()));
    }

    /**
     * 解析令牌法人 ID：优先主法人绑定，缺省回退租户默认法人。
     *
     * <p>JWT 契约要求 legal_entity_id 为正整数，均缺失时不得签发无效令牌；
     * 全新环境由 HRM/IAM 启动种子补齐默认法人组织与租户默认法人后即可正常登录。</p>
     *
     * @param account 目标账号
     * @param tenant 目标租户
     * @return 法人 ID；均缺失时抛签发错误
     */
    private long resolveLegalEntityId(AccountPo account, TenantPo tenant) {
        AccountTenantPo binding = accountTenantMapper().selectOne(new LambdaQueryWrapper<AccountTenantPo>()
                .eq(AccountTenantPo::getTenantId, account.getTenantId())
                .eq(AccountTenantPo::getAccountId, account.getId())
                .eq(AccountTenantPo::getIsPrimary, 1)
                .eq(AccountTenantPo::getStatus, "ENABLED"));
        if (binding != null && binding.getLegalEntityId() != null) {
            return binding.getLegalEntityId();
        }
        if (tenant.getDefaultLegalEntityId() != null) {
            return tenant.getDefaultLegalEntityId();
        }
        throw new BizException(IamErrorCode.TOKEN_ISSUE_FAILED);
    }

    /**
     * 写登录失败审计（detail 承载拒绝原因，不含密码与令牌）。
     *
     * @param account 目标账号
     * @param reason 拒绝原因：DISABLED/PENDING_ACTIVATION/INVALID/LOCKED
     * @param clientIp 客户端 IP 摘要
     */
    private void auditFailure(AccountPo account, String reason, String clientIp) {
        audit.writeTenantEvent("LOGIN_FAILURE", account.getId(), account.getUsername(),
                "PASSWORD", "DENIED", "{\"mode\":\"password\",\"reason\":\"" + reason
                        + "\",\"clientIp\":\"" + clientIp + "\"}");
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
     * 获取租户 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return TenantMapper 代理
     */
    private TenantMapper tenantMapper() {
        return persistence.mapper(TenantMapper.class);
    }

    /**
     * 获取凭据 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return AccountCredentialMapper 代理
     */
    private AccountCredentialMapper credentialMapper() {
        return persistence.mapper(AccountCredentialMapper.class);
    }

    /**
     * 获取账号租户 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return AccountTenantMapper 代理
     */
    private AccountTenantMapper accountTenantMapper() {
        return persistence.mapper(AccountTenantMapper.class);
    }
}
