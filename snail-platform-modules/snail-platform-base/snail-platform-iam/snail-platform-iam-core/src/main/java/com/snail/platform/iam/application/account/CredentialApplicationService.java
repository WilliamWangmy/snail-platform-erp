package com.snail.platform.iam.application.account;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.enums.AccountStatus;
import com.snail.platform.iam.api.enums.CredentialType;
import com.snail.platform.iam.api.enums.ForcedChangeReason;
import com.snail.platform.iam.api.enums.PasswordSetSource;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.api.event.IamEventTypes;
import com.snail.platform.iam.api.event.PasswordChangedPayload;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.config.IamTransactions;
import com.snail.platform.iam.domain.PasswordPolicy;
import com.snail.platform.iam.infrastructure.event.IamEventPublisher;
import com.snail.platform.iam.infrastructure.keycloak.KeycloakAdminClient;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountCredentialMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.PasswordHistoryMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountCredentialPo;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import com.snail.platform.iam.infrastructure.persistence.po.account.PasswordHistoryPo;
import com.snail.platform.iam.infrastructure.security.IamCryptoService;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import org.springframework.stereotype.Component;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;

/**
 * 凭据应用服务：初始凭据创建、本人改密、管理员重置、失败锁定与强改密状态机（详细设计 §4.2 / §6.1 / §6.2）。
 *
 * <p>方案 A：IAM 托管密码策略与凭据；明文密码只在方法参数中瞬时存在，
 * 落库只有密文信封与 HMAC-SHA256 摘要。</p>
 */
@Component
public class CredentialApplicationService {

    /** 模块级 Mapper 获取入口，所有 Mapper 经 IAM 专属 SqlSessionTemplate 代理访问。 */
    private final IamPersistence persistence;

    /** 密码策略。 */
    private final PasswordPolicy passwordPolicy;
    /** 加密组件。 */
    private final IamCryptoService crypto;
    /** 事务模板。 */
    private final IamTransactions transactions;
    /** 租户上下文。 */
    private final IamTenantContext tenantContext;
    /** 事件发布。 */
    private final IamEventPublisher events;
    /** Keycloak 适配。 */
    private final KeycloakAdminClient keycloak;
    /** 审计写入器。 */
    private final IamAuditWriter audit;
    /** 账号应用服务：首次改密激活与锁定状态回收（同事务复用模块事务）。 */
    private final AccountApplicationService accounts;
    /** 安全随机发生器（生成临时密码）。 */
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * 创建凭据应用服务。
     *
     * @param passwordPolicy 密码策略
     * @param crypto 加密组件
     * @param transactions 事务模板
     * @param tenantContext 租户上下文
     * @param events 事件发布
     * @param keycloak Keycloak 适配
     * @param audit 审计写入器
     * @param persistence 模块级 Mapper 获取入口
     * @param accounts 账号应用服务
     */
    public CredentialApplicationService(IamPersistence persistence,
                        PasswordPolicy passwordPolicy,
                        IamCryptoService crypto,
                        IamTransactions transactions,
                        IamTenantContext tenantContext,
                        IamEventPublisher events,
                        KeycloakAdminClient keycloak,
                        IamAuditWriter audit,
                        AccountApplicationService accounts) {
        this.persistence = persistence;
                    this.passwordPolicy = passwordPolicy;
        this.crypto = crypto;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.events = events;
        this.keycloak = keycloak;
        this.audit = audit;
        this.accounts = accounts;
    }

    /**
     * 获取账号凭据 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return AccountCredentialMapper 代理
     */
    private AccountCredentialMapper credentialMapper() {
        return persistence.mapper(AccountCredentialMapper.class);
    }

    /**
     * 获取密码历史 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return PasswordHistoryMapper 代理
     */
    private PasswordHistoryMapper historyMapper() {
        return persistence.mapper(PasswordHistoryMapper.class);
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
     * 开户时创建初始密码凭据：置 FIRST_LOGIN 强改密标记、写初始历史摘要、同步 Keycloak Required Action。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @param initialPassword 初始临时密码（调用方生成，不返回前端）
     * @return Keycloak 用户 id（未启用 Admin API 时为 null）
     */
    public String createInitialPassword(long tenantId, long accountId, String initialPassword) {
        return transactions.execute(() -> {
            passwordPolicy.validateStrength(initialPassword);
            IamCryptoService.EncryptedSecret secret = crypto.encryptSecret(initialPassword);
            Instant now = Instant.now();
            AccountCredentialPo po = new AccountCredentialPo();
            po.setTenantId(tenantId);
            po.setAccountId(accountId);
            po.setCredentialType(CredentialType.PASSWORD.name());
            po.setStatus("ACTIVE");
            po.setSecretCipher(secret.cipher());
            po.setSecretHash(secret.hash());
            po.setKeyVersion(secret.keyVersion());
            // 初始密码一律强制下次登录修改
            po.setMustChangePassword(1);
            po.setForcedChangeReason(ForcedChangeReason.FIRST_LOGIN.name());
            po.setPasswordSetSource(PasswordSetSource.INITIAL.name());
            po.setFailedAttempts(0);
            // 初始设置即消费版本 0，落库版本为 1；后续轮换/重置必须携带 >=1 的期望版本
            po.setVersion(1);
            po.setCreateTime(now);
            po.setUpdateTime(now);
            credentialMapper().insert(po);
            // 初始摘要进入历史链，作为防复用窗口起点
            PasswordHistoryPo history = new PasswordHistoryPo();
            history.setTenantId(tenantId);
            history.setAccountId(accountId);
            history.setCredentialId(po.getId());
            history.setSecretHash(secret.hash());
            history.setKeyVersion(secret.keyVersion());
            history.setChangeSource(PasswordSetSource.INITIAL.name());
            history.setChangedAt(now);
            historyMapper().insert(history);
            audit.writeTenantEvent("PASSWORD_INITIAL_SET", accountId, null, null, "SUCCESS",
                    "{\"accountId\":" + accountId + ",\"source\":\"INITIAL\"}");
            // Keycloak 联动：创建用户并置 UPDATE_PASSWORD Required Action（未启用时降级）
            AccountPo account = accountMapper().selectById(accountId);
            String keycloakSub = keycloak.createUserWithRequiredAction(
                    account.getUsername(), account.getEmail(), account.getDisplayName(), initialPassword);
            if (keycloakSub != null && !keycloakSub.isBlank()) {
                // 回写 Keycloak 主体标识，后续 SSO 回调按 sub 精确对账
                int expectedVersion = account.getVersion() == null ? 0 : account.getVersion();
                if (accountMapper().updateKeycloakSub(tenantId, accountId, expectedVersion, keycloakSub,
                        account.getUpdaterId(), now) != 1) {
                    throw new BizException(com.snail.platform.iam.api.error.IamErrorCode.VERSION_CONFLICT);
                }
            }
            return keycloakSub;
        });
    }

    /**
     * 本人改密（authenticated-self）：校验旧密码、强度与历史防复用，轮换凭据并清除强改密标记。
     *
     * @param accountId 目标账号 ID（调用方已校验与令牌 uid 一致）
     * @param oldPassword 旧密码
     * @param newPassword 新密码
     * @return true=改密成功
     */
    public boolean changePassword(long accountId, String oldPassword, String newPassword) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.execute(() -> {
            // 加锁读取凭据，串行化并发改密
            AccountCredentialPo credential = requireCredentialForUpdate(tenantId, accountId);
            verifyOldPassword(credential, oldPassword);
            passwordPolicy.validateStrength(newPassword);
            passwordPolicy.validateNotReused(newPassword, recentHashes(tenantId, accountId));
            rotate(credential, newPassword, PasswordSetSource.USER, null);
            audit.writeTenantEvent("PASSWORD_CHANGE", accountId, null, null, "SUCCESS",
                    "{\"accountId\":" + accountId + ",\"source\":\"USER\"}");
            publishPasswordChanged(tenantId, accountId, "USER_CHANGE");
            // 首次改密成功后在同一事务内激活账号（PENDING_ACTIVATION → ACTIVE）
            accounts.activateIfPending(accountId);
            return true;
        });
    }

    /**
     * 管理员重置：生成一次性临时密码、置 ADMIN_RESET 强改密标记并同步 Keycloak。
     *
     * <p>携带期望版本时执行乐观锁校验：与凭据当前 version 不一致抛 VERSION_CONFLICT，
     * 防止并发/重复提交基于过期状态覆盖凭据。</p>
     *
     * @param accountId 目标账号 ID
     * @param expectedVersion 请求携带的期望凭据版本；null 表示跳过校验（兼容无版本调用）
     * @return 一次性临时密码（仅本次调用返回，禁止存储）
     */
    public String adminReset(long accountId, Integer expectedVersion) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.execute(() -> {
            AccountCredentialPo credential = credentialMapper().selectByAccountForUpdate(tenantId, accountId);
            if (expectedVersion != null) {
                // 凭据缺失视为版本 0（创建路径）；已存在凭据按当前版本比对，防止过期请求覆盖凭据
                int current = credential == null ? 0 : readVersion(credential);
                if (current != expectedVersion) {
                    throw new BizException(IamErrorCode.VERSION_CONFLICT);
                }
            }
            String temporary = randomTemporaryPassword();
            if (credential == null) {
                // 凭据缺失视为首次创建路径，走初始密码流程
                createInitialPassword(tenantId, accountId, temporary);
                return temporary;
            }
            if (!"ACTIVE".equals(credential.getStatus())) {
                throw new BizException(IamErrorCode.CREDENTIAL_INVALID);
            }
            rotate(credential, temporary, PasswordSetSource.ADMIN_RESET, ForcedChangeReason.ADMIN_RESET);
            audit.writeTenantEvent("PASSWORD_ADMIN_RESET", accountId, null, null, "SUCCESS",
                    "{\"accountId\":" + accountId + ",\"source\":\"ADMIN_RESET\"}");
            publishPasswordChanged(tenantId, accountId, "ADMIN_RESET");
            // 联动 Keycloak 置 Required Action；未启用时由 IAM 表状态兜底
            AccountPo account = accountMapper().selectOne(new LambdaQueryWrapper<AccountPo>()
                    .eq(AccountPo::getTenantId, tenantId).eq(AccountPo::getId, accountId));
            if (account != null && account.getKeycloakSub() != null) {
                keycloak.setUserEnabled(account.getKeycloakSub(), true);
            }
            return temporary;
        });
    }

    /**
     * 登录时密码过期检查：过期则置 POLICY_EXPIRED 强改密标记。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return true 表示已触发强改密
     */
    public boolean markExpiredIfNeeded(long tenantId, long accountId) {
        return transactions.execute(() -> {
            AccountCredentialPo credential = credentialMapper().selectOne(new LambdaQueryWrapper<AccountCredentialPo>()
                    .eq(AccountCredentialPo::getTenantId, tenantId)
                    .eq(AccountCredentialPo::getAccountId, accountId)
                    .eq(AccountCredentialPo::getCredentialType, CredentialType.PASSWORD.name()));
            if (credential == null || credential.getMustChangePassword() == 1) {
                return credential != null && credential.getMustChangePassword() == 1;
            }
            if (!passwordPolicy.isExpired(credential.getPasswordChangedAt(), Instant.now())) {
                return false;
            }
            // 过期改走乐观锁轮换：仅翻转强改密标记，不轮换密文
            AccountCredentialPo locked = requireCredentialForUpdate(tenantId, accountId);
            rotate(locked, null, locked.getPasswordSetSource(), ForcedChangeReason.POLICY_EXPIRED);
            return true;
        });
    }

    /**
     * 认证失败计数：达到阈值锁定账号窗口；锁定中抛出 IAM_ACCOUNT_LOCKED。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     */
    public void recordFailure(long tenantId, long accountId) {
        transactions.execute(() -> {
            AccountCredentialPo credential = requireCredentialForUpdate(tenantId, accountId);
            int attempts = (credential.getFailedAttempts() == null ? 0 : credential.getFailedAttempts()) + 1;
            credential.setFailedAttempts(attempts);
            credential.setUpdateTime(Instant.now());
            if (attempts >= passwordPolicy.maxFailedAttempts()) {
                // 达到阈值：置锁定截止时刻并同步账号状态为 LOCKED
                credential.setLockedUntil(passwordPolicy.lockUntil(Instant.now()));
                credentialMapper().updateById(credential);
                AccountPo account = accountMapper().selectOne(new LambdaQueryWrapper<AccountPo>()
                        .eq(AccountPo::getTenantId, tenantId).eq(AccountPo::getId, accountId));
                if (account != null) {
                    if (accountMapper().updateStatus(tenantId, account.getId(), account.getVersion(),
                            AccountStatus.LOCKED.name(), null, Instant.now()) != 1) {
                        throw new BizException(IamErrorCode.VERSION_CONFLICT);
                    }
                }
            } else {
                credentialMapper().updateById(credential);
            }
            return null;
        });
    }

    /**
     * 解锁联动：清零失败计数与锁定时刻（供账号解锁动作调用）。
     *
     * @param accountId 账号 ID
     */
    public void clearLockOnUnlock(long accountId) {
        long tenantId = tenantContext.requireTenantId();
        transactions.execute(() -> {
            // 解锁必须显式置空 locked_until：MP updateById 默认忽略 null 字段，
            // 若走实体更新锁定时刻永远清不掉，解锁后登录仍被判锁定
            credentialMapper().update(null,
                    new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<AccountCredentialPo>()
                            .eq(AccountCredentialPo::getTenantId, tenantId)
                            .eq(AccountCredentialPo::getAccountId, accountId)
                            .set(AccountCredentialPo::getFailedAttempts, 0)
                            .set(AccountCredentialPo::getLockedUntil, null)
                            .set(AccountCredentialPo::getUpdateTime, Instant.now()));
            // 锁定窗口到期或管理员解锁后，账号主档状态必须同步回到 ACTIVE
            AccountPo account = accountMapper().selectOne(new LambdaQueryWrapper<AccountPo>()
                    .eq(AccountPo::getTenantId, tenantId).eq(AccountPo::getId, accountId));
            if (account != null && AccountStatus.LOCKED.name().equals(account.getStatus())) {
                if (accountMapper().updateStatus(tenantId, accountId, account.getVersion(),
                        AccountStatus.ACTIVE.name(), null, Instant.now()) != 1) {
                    throw new BizException(IamErrorCode.VERSION_CONFLICT);
                }
            }
            return null;
        });
    }

    /**
     * 判断账号是否处于强制改密状态（回调对账与 /auth/me 使用）。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return true 表示须先完成改密
     */
    public boolean mustChangePassword(long tenantId, long accountId) {
        AccountCredentialPo credential = credentialMapper().selectOne(new LambdaQueryWrapper<AccountCredentialPo>()
                .eq(AccountCredentialPo::getTenantId, tenantId)
                .eq(AccountCredentialPo::getAccountId, accountId)
                .eq(AccountCredentialPo::getCredentialType, CredentialType.PASSWORD.name()));
        return credential != null && credential.getMustChangePassword() == 1;
    }

    /**
     * 加锁读取当前有效密码凭据；缺失按凭据无效拒绝。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 凭据 PO
     */
    private AccountCredentialPo requireCredentialForUpdate(long tenantId, long accountId) {
        AccountCredentialPo po = credentialMapper().selectByAccountForUpdate(tenantId, accountId);
        if (po == null || !"ACTIVE".equals(po.getStatus())) {
            throw new BizException(IamErrorCode.CREDENTIAL_INVALID);
        }
        return po;
    }

    /**
     * 校验旧密码：解密当前密文比对，失败按 IAM_CREDENTIAL_INVALID 拒绝。
     *
     * @param credential 凭据 PO
     * @param oldPassword 用户提交的旧密码
     */
    private void verifyOldPassword(AccountCredentialPo credential, String oldPassword) {
        String current = crypto.decryptSecret(credential.getSecretCipher());
        // 字符串比较使用常量时间方式，避免时序侧信道
        if (!MessageDigestEquals.equalsUtf8(current, oldPassword)) {
            throw new BizException(IamErrorCode.CREDENTIAL_INVALID);
        }
    }

    /**
     * 轮换凭据：加密新密码、更新凭据行并追加历史摘要。
     *
     * @param credential 凭据 PO（已加锁）
     * @param newPassword 新密码；null 表示仅翻转强改密标记（过期场景）
     * @param source 新密码来源；null 保持原值
     * @param reason 强改密原因；null 表示清除强改密
     */
    private void rotate(AccountCredentialPo credential, String newPassword, Object source, ForcedChangeReason reason) {
        Instant now = Instant.now();
        byte[] cipher = credential.getSecretCipher();
        String hash = credential.getSecretHash();
        int keyVersion = credential.getKeyVersion() == null ? 1 : credential.getKeyVersion();
        if (newPassword != null) {
            IamCryptoService.EncryptedSecret secret = crypto.encryptSecret(newPassword);
            cipher = secret.cipher();
            hash = secret.hash();
            keyVersion = secret.keyVersion();
            // 新摘要进入历史链
            PasswordHistoryPo history = new PasswordHistoryPo();
            history.setTenantId(credential.getTenantId());
            history.setAccountId(credential.getAccountId());
            history.setCredentialId(credential.getId());
            history.setSecretHash(hash);
            history.setKeyVersion(keyVersion);
            history.setChangeSource(source instanceof PasswordSetSource ps ? ps.name() : (String) source);
            history.setChangedAt(now);
            historyMapper().insert(history);
        }
        int mustChange = reason == null ? 0 : 1;
        // CHECK 约束要求 reason 与 must_change 严格成对
        String reasonText = reason == null ? null : reason.name();
        String sourceText = source instanceof PasswordSetSource ps ? ps.name()
                : (source == null ? credential.getPasswordSetSource() : (String) source);
        Instant changedAt = newPassword != null ? now : credential.getPasswordChangedAt();
        Instant expiresAt = newPassword != null
                ? now.plusSeconds((long) passwordPolicy.expiryDays() * 86400L)
                : credential.getPasswordExpiresAt();
        int updated = credentialMapper().rotate(credential.getTenantId(), credential.getId(),
                credential.getId().intValue() >= 0 ? readVersion(credential) : 0,
                cipher, hash, keyVersion, mustChange, reasonText, sourceText, changedAt, expiresAt,
                null, now);
        if (updated == 0) {
            throw new BizException(IamErrorCode.VERSION_CONFLICT);
        }
    }

    /**
     * 读取凭据版本号；凭据表无独立 version 列时以 update_time 兜底（P0 使用 update_time 幂等）。
     *
     * @param credential 凭据 PO
     * @return 版本号
     */
    private int readVersion(AccountCredentialPo credential) {
        // DDL 凭据表有 version 列且已映射；兜底 0（首次轮换时版本为默认 0）
        return credential.getVersion() == null ? 0 : credential.getVersion();
    }

    /**
     * 查询最近历史摘要（越新越靠前），供防复用比对。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 摘要列表
     */
    private List<String> recentHashes(long tenantId, long accountId) {
        return historyMapper().selectRecentHashes(tenantId, accountId, passwordPolicy.historyCount());
    }

    /**
     * 发布密码变更事件。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @param reason 原因编码
     */
    private void publishPasswordChanged(long tenantId, long accountId, String reason) {
        events.publish(IamEventTypes.PASSWORD_CHANGED, tenantId, accountId,
                new PasswordChangedPayload(accountId, reason, Instant.now()));
    }

    /**
     * 生成 16 字节随机临时密码的 Base64url 编码（满足强度策略）。
     *
     * @return 临时密码
     */
    private String randomTemporaryPassword() {
        byte[] bytes = new byte[16];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) + "aA1!";
    }

    /**
     * 常量时间字节数组比较工具类，避免时序侧信道。
     */
    private static final class MessageDigestEquals {

        /**
         * 常量时间比较两个字符串的 UTF-8 字节。
         *
         * @param a 期望值
         * @param b 实际值
         * @return 相等返回 true
         */
        static boolean equalsUtf8(String a, String b) {
            byte[] left = a == null ? new byte[0] : a.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            byte[] right = b == null ? new byte[0] : b.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            return java.security.MessageDigest.isEqual(left, right);
        }

        /** 工具类禁止实例化。 */
        private MessageDigestEquals() {
        }
    }
}
