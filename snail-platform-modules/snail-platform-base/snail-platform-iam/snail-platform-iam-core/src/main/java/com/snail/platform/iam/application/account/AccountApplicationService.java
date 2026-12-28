package com.snail.platform.iam.application.account;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.iam.api.dto.account.AccountCreateRequest;
import com.snail.platform.iam.api.dto.account.AccountQuery;
import com.snail.platform.iam.api.dto.account.AccountUpdateRequest;
import com.snail.platform.iam.api.dto.account.AccountView;
import com.snail.platform.iam.api.enums.AccountStatus;
import com.snail.platform.iam.api.enums.CredentialType;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.api.event.AccountSnapshot;
import com.snail.platform.iam.api.event.IamEventTypes;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.application.audit.IamAuditJson;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.config.IamTransactions;
import com.snail.platform.iam.infrastructure.event.IamEventPublisher;
import com.snail.platform.iam.infrastructure.auth.AccountTokenRevocationStore;
import com.snail.platform.iam.infrastructure.keycloak.KeycloakAdminClient;
import com.snail.platform.iam.infrastructure.convert.AccountConverter;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountCredentialMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountTenantMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountCredentialPo;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountTenantPo;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;

/**
 * 账号应用服务：主档 CRUD、启停用/解锁与租户归属维护（详细设计 §2.1 账号与租户归属）。
 *
 * <p>唯一性校验、主法人唯一性加锁保证都在本服务事务内完成；账号创建不直接暴露密码，
 * 初始凭据与首次激活由 CredentialApplicationService 负责。</p>
 */
@Component
public class AccountApplicationService {

    /** 模块级 Mapper 获取入口，所有 Mapper 经 IAM 专属 SqlSessionTemplate 代理访问。 */
    private final IamPersistence persistence;

    /** 模块事务模板。 */
    private final IamTransactions transactions;
    /** 可信租户上下文。 */
    private final IamTenantContext tenantContext;
    /** 事件发布适配。 */
    private final IamEventPublisher events;
    /** Keycloak Admin 适配。 */
    private final KeycloakAdminClient keycloak;
    /** 账号 PO → 视图映射器。 */
    private final AccountConverter accountConverter;
    /** 审计写入器。 */
    private final IamAuditWriter audit;
    /** 安全上下文门面提供者，取当前操作者主体（ObjectProvider 延迟解析）。 */
    private final ObjectProvider<SecurityContextFacade> securityContextProvider;
    /** 账号令牌吊销存储，停用/锁定后使既有访问令牌立即失效。 */
    private final AccountTokenRevocationStore tokenRevocations;

    /**
     * 创建账号应用服务。
     *
     * @param transactions 事务模板
     * @param tenantContext 租户上下文
     * @param events 事件发布
     * @param keycloak Keycloak 适配
     * @param accountConverter 账号映射器
     * @param audit 审计写入器
     * @param securityContextProvider 安全上下文门面提供者
     * @param tokenRevocations 账号令牌吊销存储
     * @param persistence 模块级 Mapper 获取入口
     */
    public AccountApplicationService(IamPersistence persistence,
                        IamTransactions transactions,
                        IamTenantContext tenantContext,
                        IamEventPublisher events,
                        KeycloakAdminClient keycloak,
                         AccountConverter accountConverter,
                         IamAuditWriter audit,
                         ObjectProvider<SecurityContextFacade> securityContextProvider,
                         AccountTokenRevocationStore tokenRevocations) {
        this.persistence = persistence;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.events = events;
        this.keycloak = keycloak;
        this.accountConverter = accountConverter;
        this.audit = audit;
        this.securityContextProvider = securityContextProvider;
        this.tokenRevocations = tokenRevocations;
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
     * 获取账号租户授权 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return AccountTenantMapper 代理
     */
    private AccountTenantMapper accountTenantMapper() {
        return persistence.mapper(AccountTenantMapper.class);
    }

    /**
     * 获取账号凭据 Mapper 代理，用于向账号视图补充凭据乐观锁版本。
     *
     * @return AccountCredentialMapper 代理
     */
    private AccountCredentialMapper credentialMapper() {
        return persistence.mapper(AccountCredentialMapper.class);
    }

    /**
     * 查询账号当前 PASSWORD 凭据的版本；无凭据时返回 null。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 凭据版本，可空
     */
    private Integer credentialVersion(long tenantId, long accountId) {
        AccountCredentialPo credential = credentialMapper().selectOne(new LambdaQueryWrapper<AccountCredentialPo>()
                .select(AccountCredentialPo::getVersion)
                .eq(AccountCredentialPo::getTenantId, tenantId)
                .eq(AccountCredentialPo::getAccountId, accountId)
                .eq(AccountCredentialPo::getCredentialType, CredentialType.PASSWORD.name()));
        return credential == null || credential.getVersion() == null ? null : credential.getVersion();
    }

    /**
     * 账号视图补充凭据版本，供前端管理员重置密码提交正确的乐观锁版本。
     *
     * @param po 账号 PO
     * @return 账号视图
     */
    private AccountView toView(AccountPo po) {
        long tenantId = tenantContext.requireTenantId();
        return withCredentialVersion(accountConverter.toView(po), credentialVersion(tenantId, po.getId()));
    }

    /**
     * 复制账号视图并附加当前凭据版本，账号主档 version 保持不变。
     *
     * @param view 映射后的账号视图
     * @param credentialVersion PASSWORD 凭据版本，可空
     * @return 带凭据版本的账号视图
     */
    private AccountView withCredentialVersion(AccountView view, Integer credentialVersion) {
        return new AccountView(view.id(), view.tenantId(), view.username(), view.displayName(), view.accountType(),
                view.status(), view.keycloakSub(), view.employeeId(), view.employeeNo(), view.email(), view.locale(),
                view.timeZone(), view.version(), credentialVersion, view.createTime(), view.updateTime());
    }

    /**
     * 批量补充列表账号视图的凭据版本，避免逐行查询。
     *
     * @param accounts 账号 PO 列表
     * @return 账号视图列表
     */
    private List<AccountView> toViews(long tenantId, List<AccountPo> accounts) {
        if (accounts.isEmpty()) {
            return List.of();
        }
        List<Long> accountIds = accounts.stream().map(AccountPo::getId).toList();
        Map<Long, Integer> versions = credentialMapper().selectList(new LambdaQueryWrapper<AccountCredentialPo>()
                        .select(AccountCredentialPo::getAccountId, AccountCredentialPo::getVersion)
                        .eq(AccountCredentialPo::getTenantId, tenantId)
                        .in(AccountCredentialPo::getAccountId, accountIds)
                        .eq(AccountCredentialPo::getCredentialType, CredentialType.PASSWORD.name()))
                .stream()
                .filter(c -> c.getVersion() != null)
                .collect(Collectors.toMap(AccountCredentialPo::getAccountId,
                        AccountCredentialPo::getVersion, (left, right) -> left));
        return accounts.stream()
                .map(po -> withCredentialVersion(accountConverter.toView(po), versions.get(po.getId())))
                .toList();
    }

    /**
     * 手工开户：创建 PENDING_ACTIVATION 账号与可选法人归属，发布 account.created 事件。
     *
     * @param request 创建请求
     * @return 账号视图
     */
    public AccountView create(AccountCreateRequest request) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.execute(() -> {
            // 唯一性预检：登录名 / 员工映射在租户内不得重复
            requireUsernameFree(tenantId, request.username());
            if (request.employeeId() != null) {
                requireEmployeeFree(tenantId, request.employeeId());
            }
            AccountPo po = new AccountPo();
            po.setTenantId(tenantId);
            po.setUsername(request.username());
            po.setDisplayName(request.displayName().trim());
            po.setAccountType(request.accountType().name());
            // 新账号一律待激活，凭据与首次激活由凭据服务接管
            po.setStatus(AccountStatus.PENDING_ACTIVATION.name());
            po.setEmployeeId(request.employeeId());
            po.setEmployeeNo(request.employeeNo());
            po.setEmail(request.email());
            accountMapper().insert(po);
            // 可选法人归属：首条归属即主法人
            if (request.legalEntityId() != null) {
                AccountTenantPo tenantPo = new AccountTenantPo();
                tenantPo.setTenantId(tenantId);
                tenantPo.setAccountId(po.getId());
                tenantPo.setLegalEntityId(request.legalEntityId());
                tenantPo.setIsPrimary(1);
                // DDL chk_account_tenant_status 仅允许 ENABLED/DISABLED
                tenantPo.setStatus("ENABLED");
                accountTenantMapper().insert(tenantPo);
            }
            events.publish(IamEventTypes.ACCOUNT_CREATED, tenantId, po.getId(),
                    new AccountSnapshot(po.getId(), tenantId, po.getStatus(), po.getAccountType(), po.getEmployeeId()));
            audit.writeTenantEvent("ACCOUNT_CREATED", po.getId(), operatorSubject(), null, "SUCCESS",
                    "{\"username\":\"" + IamAuditJson.escape(po.getUsername()) + "\",\"accountType\":\""
                            + IamAuditJson.escape(po.getAccountType()) + "\"}");
            return accountConverter.toView(po);
        });
    }

    /**
     * 查询账号详情。
     *
     * @param id 账号 ID
     * @return 账号视图
     * @throws BizException 不存在或跨租户不可见时抛出 IAM_ACCOUNT_NOT_FOUND
     */
    public AccountView get(long id) {
        long tenantId = tenantContext.requireTenantId();
        return toView(requireAccount(tenantId, id));
    }

    /**
     * 分页查询账号摘要列表。
     *
     * @param query 查询条件
     * @return 分页结果
     */
    public PageResult<AccountView> list(AccountQuery query) {
        long tenantId = tenantContext.requireTenantId();
        int page = query.pageNum() == null ? 1 : query.pageNum();
        int size = query.pageSize() == null ? 20 : query.pageSize();
        LambdaQueryWrapper<AccountPo> wrapper = new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenantId)
                .eq(query.status() != null && !query.status().isBlank(), AccountPo::getStatus, query.status())
                .eq(query.accountType() != null && !query.accountType().isBlank(),
                        AccountPo::getAccountType, query.accountType())
                .orderByAsc(AccountPo::getId);
        // 关键字命中登录名 / 显示名 / 员工号 / sub 四个等值与模糊列
        if (query.keyword() != null && !query.keyword().isBlank()) {
            String kw = query.keyword().trim();
            wrapper.and(w -> w.like(AccountPo::getUsername, kw)
                    .or().like(AccountPo::getDisplayName, kw)
                    .or().like(AccountPo::getEmployeeNo, kw)
                    .or().like(AccountPo::getKeycloakSub, kw));
        }
        IPage<AccountPo> result = accountMapper().selectPage(Page.of(page, size), wrapper);
        List<AccountView> items = toViews(tenantId, result.getRecords());
        return PageResult.of(items, result.getTotal(), page, size);
    }

    /**
     * 更新账号基础信息（显示名/语言/时区），乐观锁冲突返回 409。
     *
     * @param id 账号 ID
     * @param request 更新请求
     * @return 更新后的账号视图
     */
    public AccountView update(long id, AccountUpdateRequest request) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.execute(() -> {
            requireAccount(tenantId, id);
            Instant now = Instant.now();
            int updated = accountMapper().updateProfile(tenantId, id, request.version(),
                    request.displayName().trim(), request.locale(), request.timeZone(), operatorId(), now);
            if (updated == 0) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            AccountPo refreshed = requireAccount(tenantId, id);
            audit.writeTenantEvent("ACCOUNT_UPDATED", id, operatorSubject(), null, "SUCCESS",
                    "{\"displayName\":\"" + IamAuditJson.escape(request.displayName().trim()) + "\"}");
            return toView(refreshed);
        });
    }

    /**
     * 启用账号：状态转 ACTIVE 并联动 Keycloak 启用用户。
     *
     * @param id 账号 ID
     * @param version 期望版本
     * @return 更新后的账号视图
     */
    public AccountView enable(long id, Integer version) {
        return changeStatus(id, version, AccountStatus.ACTIVE);
    }

    /**
     * 改密后激活：待激活账号完成首次改密即转 ACTIVE（详细设计 §6.1）。
     *
     * <p>幂等：非 PENDING_ACTIVATION 状态直接返回，不改状态不写审计。</p>
     *
     * @param id 账号 ID
     */
    public void activateIfPending(long id) {
        long tenantId = tenantContext.requireTenantId();
        AccountPo po = requireAccount(tenantId, id);
        if (!AccountStatus.PENDING_ACTIVATION.name().equals(po.getStatus())) {
            return;
        }
        changeStatus(id, po.getVersion(), AccountStatus.ACTIVE);
    }

    /**
     * 停用账号：状态转 DISABLED 并联动 Keycloak 禁用用户。
     *
     * @param id 账号 ID
     * @param version 期望版本
     * @return 更新后的账号视图
     */
    public AccountView disable(long id, Integer version) {
        return changeStatus(id, version, AccountStatus.DISABLED);
    }

    /**
     * 解锁账号：状态转 ACTIVE、清零凭据失败计数并联动 Keycloak 启用（锁定为临时状态）。
     *
     * @param id 账号 ID
     * @param version 期望版本
     * @param credentialService 凭据服务（清零失败计数）
     * @return 更新后的账号视图
     */
    public AccountView unlock(long id, Integer version,
                              CredentialApplicationService credentialService) {
        // 状态与凭据计数必须同事务提交，避免只解锁账号或只清零计数的半成功状态
        return transactions.execute(() -> {
            AccountView view = changeStatus(id, version, AccountStatus.ACTIVE);
            credentialService.clearLockOnUnlock(view.id());
            return view;
        });
    }

    /**
     * 状态变更通用流程：乐观锁更新 + Keycloak 联动 + 状态变化事件。
     *
     * @param id 账号 ID
     * @param version 期望版本
     * @param target 目标状态
     * @return 更新后的账号视图
     */
    private AccountView changeStatus(long id, Integer version, AccountStatus target) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.execute(() -> {
            AccountPo po = requireAccount(tenantId, id);
            Instant now = Instant.now();
            int updated = accountMapper().updateStatus(tenantId, id, version, target.name(), operatorId(), now);
            if (updated == 0) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            // Keycloak 联动失败不回滚状态（降级路径返回 null），由审计与对账收敛
            keycloak.setUserEnabled(po.getKeycloakSub(), target == AccountStatus.ACTIVE);
            if (target != AccountStatus.ACTIVE) {
                // 停用/锁定/待激活状态不允许继续使用既有访问令牌
                tokenRevocations.revokeAccountTokens(tenantId, id, now);
            }
            events.publish(IamEventTypes.ACCOUNT_STATUS_CHANGED, tenantId, id,
                    new AccountSnapshot(id, tenantId, target.name(), po.getAccountType(), po.getEmployeeId()));
            audit.writeTenantEvent("ACCOUNT_STATUS_CHANGED", id, operatorSubject(), null, "SUCCESS",
                    "{\"status\":\"" + target.name() + "\"}");
            return toView(requireAccount(tenantId, id));
        });
    }

    /**
     * 取当前操作者显示名作为审计主体；上下文缺失（系统任务等）记空。
     *
     * @return 操作者显示名，可空
     */
    private String operatorSubject() {
        SecurityContextFacade security = securityContextProvider.getIfAvailable();
        if (security == null) {
            return null;
        }
        return security.currentPrincipal().map(PlatformPrincipal::displayName).orElse(null);
    }

    /**
     * 取当前操作者账号 ID 用于审计列回填；上下文缺失（系统任务等）记空。
     *
     * @return 操作者账号 ID，可空
     */
    private Long operatorId() {
        SecurityContextFacade security = securityContextProvider.getIfAvailable();
        if (security == null) {
            return null;
        }
        return security.currentPrincipal().map(PlatformPrincipal::userId).orElse(null);
    }

    /**
     * 按租户加载账号，跨租户或不存在统一拒绝。
     *
     * @param tenantId 租户 ID
     * @param id 账号 ID
     * @return 账号 PO
     */
    public AccountPo requireAccount(long tenantId, long id) {
        AccountPo po = accountMapper().selectOne(new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenantId)
                .eq(AccountPo::getId, id)
                .eq(AccountPo::getDeleted, 0));
        if (po == null) {
            throw new BizException(IamErrorCode.ACCOUNT_NOT_FOUND);
        }
        return po;
    }
    /**
     * 校验登录名租户内可用。
     *
     * @param tenantId 租户 ID
     * @param username 登录名
     */
    private void requireUsernameFree(long tenantId, String username) {
        Long count = accountMapper().selectCount(new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenantId)
                .eq(AccountPo::getUsername, username)
                .eq(AccountPo::getDeleted, 0));
        if (count != null && count > 0) {
            throw new BizException(IamErrorCode.ACCOUNT_DUPLICATE);
        }
    }

    /**
     * 校验员工映射租户内可用（同一员工再次入职复用账号由事件消费侧处理）。
     *
     * @param tenantId 租户 ID
     * @param employeeId 员工 ID
     */
    private void requireEmployeeFree(long tenantId, long employeeId) {
        Long count = accountMapper().selectCount(new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenantId)
                .eq(AccountPo::getEmployeeId, employeeId)
                .eq(AccountPo::getDeleted, 0));
        if (count != null && count > 0) {
            throw new BizException(IamErrorCode.ACCOUNT_DUPLICATE);
        }
    }
}
