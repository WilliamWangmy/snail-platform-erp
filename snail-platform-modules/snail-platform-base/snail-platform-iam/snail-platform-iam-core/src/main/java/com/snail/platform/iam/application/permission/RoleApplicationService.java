package com.snail.platform.iam.application.permission;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.iam.api.dto.role.AccountRolesRequest;
import com.snail.platform.iam.api.dto.role.RoleCreateRequest;
import com.snail.platform.iam.api.dto.role.RolePermissionsRequest;
import com.snail.platform.iam.api.dto.role.RoleUpdateRequest;
import com.snail.platform.iam.api.dto.role.RoleView;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.api.event.IamEventTypes;
import com.snail.platform.iam.api.event.PermissionChangedPayload;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.application.audit.IamAuditJson;
import com.snail.platform.iam.config.IamProperties;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.config.IamTransactions;
import com.snail.platform.iam.domain.model.AccountData;
import com.snail.platform.iam.domain.model.RoleData;
import com.snail.platform.iam.infrastructure.event.IamEventPublisher;
import com.snail.platform.iam.infrastructure.auth.AccountTokenRevocationStore;
import com.snail.platform.iam.domain.repository.AccountRepository;
import com.snail.platform.iam.domain.repository.AccountRoleRepository;
import com.snail.platform.iam.domain.repository.RolePermissionRepository;
import com.snail.platform.iam.domain.repository.RoleRepository;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 角色应用服务：角色 CRUD 与两级全量覆盖授权（角色→权限码、账号→角色），
 * 变更发布 PERMISSION_CHANGED 事件驱动令牌刷新（详细设计 §6.6）。
 */
@Component
public class RoleApplicationService {

    /** 角色持久化仓库。 */
    private final RoleRepository roleRepository;
    /** 角色权限授权仓库。 */
    private final RolePermissionRepository rolePermissionRepository;
    /** 账号角色授权仓库。 */
    private final AccountRoleRepository accountRoleRepository;
    /** 账号持久化仓库。 */
    private final AccountRepository accountRepository;

    /** 权限组装器（目录校验）。 */
    private final IamPermissionAssembler permissionAssembler;
    /** 事务模板。 */
    private final IamTransactions transactions;
    /** 租户上下文。 */
    private final IamTenantContext tenantContext;
    /** 事件发布。 */
    private final IamEventPublisher events;
    /** IAM 配置（目录版本）。 */
    private final IamProperties properties;
    /** 审计写入器。 */
    private final IamAuditWriter audit;
    /** 安全上下文门面提供者，取当前操作者主体（ObjectProvider 延迟解析）。 */
    private final ObjectProvider<SecurityContextFacade> securityContextProvider;
    /** 账号令牌吊销存储，权限或角色变化后使受影响账号旧令牌失效。 */
    private final AccountTokenRevocationStore tokenRevocations;
    /** 权限变更版本序列，保证同一进程内严格单调递增。 */
    private final AtomicLong permissionVersion = new AtomicLong();

    /**
     * 创建角色应用服务。
     *
     * @param permissionAssembler 权限组装器
     * @param transactions 事务模板
     * @param tenantContext 租户上下文
     * @param events 事件发布
     * @param properties IAM 配置
     * @param audit 审计写入器
     * @param securityContextProvider 安全上下文门面提供者
     * @param tokenRevocations 账号令牌吊销存储
     * @param roleRepository 角色持久化仓库
     * @param rolePermissionRepository 角色权限授权仓库
     * @param accountRoleRepository 账号角色授权仓库
     * @param accountRepository 账号持久化仓库
     */
    public RoleApplicationService(RoleRepository roleRepository,
                        RolePermissionRepository rolePermissionRepository,
                        AccountRoleRepository accountRoleRepository,
                        AccountRepository accountRepository,
                        IamPermissionAssembler permissionAssembler,
                        IamTransactions transactions,
                        IamTenantContext tenantContext,
                        IamEventPublisher events,
                        IamProperties properties,
                         IamAuditWriter audit,
                         ObjectProvider<SecurityContextFacade> securityContextProvider,
                         AccountTokenRevocationStore tokenRevocations) {
        this.roleRepository = roleRepository;
        this.rolePermissionRepository = rolePermissionRepository;
        this.accountRoleRepository = accountRoleRepository;
        this.accountRepository = accountRepository;
        this.permissionAssembler = permissionAssembler;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.events = events;
        this.properties = properties;
        this.audit = audit;
        this.securityContextProvider = securityContextProvider;
        this.tokenRevocations = tokenRevocations;
    }

    /**
     * 创建角色。
     *
     * @param request 创建请求
     * @return 角色视图
     */
    public RoleView create(RoleCreateRequest request) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.execute(() -> {
            // 角色编码租户内唯一
            if (roleRepository.existsCode(tenantId, request.code())) {
                throw new BizException(IamErrorCode.ACCOUNT_DUPLICATE);
            }
            RoleData data = new RoleData();
            data.setTenantId(tenantId);
            data.setCode(request.code());
            data.setName(request.name().trim());
            data.setDataScopeDefault(request.dataScopeDefault().name());
            data.setStatus("ENABLED");
            RoleData created = roleRepository.insert(data);
            audit.writeTenantEvent("ROLE_CREATED", null, operatorSubject(), null, "SUCCESS",
                    "{\"roleId\":" + created.getId() + ",\"code\":\"" + IamAuditJson.escape(created.getCode()) + "\"}");
            return roleRepository.toView(created);
        });
    }

    /**
     * 更新角色显示名与默认范围（编码不可变）。
     *
     * @param id 角色 ID
     * @param request 更新请求
     * @return 角色视图
     */
    public RoleView update(long id, RoleUpdateRequest request) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.execute(() -> {
            RoleData po = requireRole(tenantId, id);
            po.setName(request.name().trim());
            po.setDataScopeDefault(request.dataScopeDefault().name());
            // MP 乐观锁注解自动比对 version；0 行视为冲突
            if (!roleRepository.updateOptimistic(po, request.version())) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            audit.writeTenantEvent("ROLE_UPDATED", null, operatorSubject(), null, "SUCCESS",
                    "{\"roleId\":" + id + ",\"name\":\"" + IamAuditJson.escape(request.name().trim()) + "\"}");
            return roleRepository.toView(requireRole(tenantId, id));
        });
    }

    /**
     * 全量覆盖角色权限码：校验目录、清空重插并发布权限变更事件。
     *
     * @param roleId 角色 ID
     * @param request 覆盖请求
     * @return 受影响账号数（由事件载荷携带）
     */
    public long replacePermissions(long roleId, RolePermissionsRequest request) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.execute(() -> {
            RoleData role = requireRole(tenantId, roleId);
            // 全部码必须是已注册且启用的权限码
            permissionAssembler.requireAllRegistered(request.permissionCodes());
            // 乐观锁：先比对角色版本
            if (!roleRepository.updateOptimistic(role, request.version())) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            rolePermissionRepository.replacePermissions(tenantId, roleId, request.permissionCodes());
            audit.writeTenantEvent("ROLE_PERMISSIONS_REPLACED", null, operatorSubject(), null, "SUCCESS",
                    "{\"roleId\":" + roleId + ",\"permissions\":" + request.permissionCodes().size() + "}");
            List<Long> affectedAccounts = accountRoleRepository.accountIdsByRole(tenantId, roleId);
            revokeTokens(tenantId, affectedAccounts);
            return publishPermissionChanged(tenantId, affectedAccounts, nextPermissionVersion());
        });
    }

    /**
     * 全量覆盖账号角色：清空重插并发布权限变更事件。
     *
     * @param accountId 账号 ID
     * @param request 覆盖请求
     * @return 受影响账号数
     */
    public long replaceAccountRoles(long accountId, AccountRolesRequest request) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.execute(() -> {
            // 账号必须属于当前租户，并用账号乐观锁串行化授权覆盖。
            AccountData account = requireAccount(tenantId, accountId);
            if (!accountRepository.updateOptimistic(account, request.version())) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            // 全量覆盖前校验全部角色存在且启用
            for (Long roleId : request.roleIds().stream().distinct().toList()) {
                RoleData role = requireRole(tenantId, roleId);
                if (!"ENABLED".equals(role.getStatus())) {
                    throw new BizException(IamErrorCode.REQUEST_INVALID);
                }
            }
            accountRoleRepository.replaceAccountRoles(tenantId, accountId, request.roleIds());
            audit.writeTenantEvent("ACCOUNT_ROLES_REPLACED", accountId, operatorSubject(), null, "SUCCESS",
                    "{\"roles\":" + request.roleIds().size() + "}");
            revokeTokens(tenantId, List.of(accountId));
            return publishPermissionChanged(tenantId, List.of(accountId), nextPermissionVersion());
        });
    }

    /**
     * 查询角色详情。
     *
     * @param id 角色 ID
     * @return 角色视图
     */
    public RoleView get(long id) {
        return roleRepository.toView(requireRole(tenantContext.requireTenantId(), id));
    }

    /**
     * 查询角色当前已授权权限码，供权限编辑回显。
     *
     * @param roleId 角色 ID
     * @return 当前权限码（去重并排序）
     */
    public List<String> getPermissions(long roleId) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.read(() -> {
            requireRole(tenantId, roleId);
            return rolePermissionRepository.findCodes(tenantId, roleId);
        });
    }

    /**
     * 查询租户全部启用角色。
     *
     * @return 角色视图列表
     */
    public List<RoleView> list() {
        long tenantId = tenantContext.requireTenantId();
        return roleRepository.listByTenantOrderByCode(tenantId).stream().map(roleRepository::toView).toList();
    }

    /**
     * 发布权限变更事件并返回目录版本。
     *
     * @param tenantId 租户 ID
     * @param aggregateId 受影响聚合（角色或账号 ID）
     * @return 目录版本（以当前时刻秒计，单调递增）
     */
    private long publishPermissionChanged(long tenantId, List<Long> affectedAccountIds, long version) {
        events.publish(IamEventTypes.PERMISSION_CHANGED, tenantId,
                affectedAccountIds.isEmpty() ? 0L : affectedAccountIds.get(0),
                new PermissionChangedPayload(tenantId, affectedAccountIds, version, Instant.now()));
        return version;
    }

    /**
     * 权限或角色变化后吊销受影响账号的既有访问令牌，避免旧令牌继续携带已收回的权限。
     *
     * @param tenantId 租户 ID
     * @param accountIds 受影响账号 ID
     */
    private void revokeTokens(long tenantId, List<Long> accountIds) {
        Instant revokedBefore = Instant.now();
        for (Long accountId : accountIds) {
            tokenRevocations.revokeAccountTokens(tenantId, accountId, revokedBefore);
        }
    }

    /**
     * 生成进程内严格单调递增的权限变更版本号。
     *
     * @return 新的版本号
     */
    private long nextPermissionVersion() {
        long now = System.currentTimeMillis();
        return permissionVersion.updateAndGet(previous -> Math.max(previous + 1, now));
    }

    /**
     * 加载当前租户内账号，不存在或跨租户统一拒绝。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 账号数据
     */
    private AccountData requireAccount(long tenantId, long accountId) {
        AccountData po = accountRepository.findInTenant(tenantId, accountId);
        if (po == null) {
            throw new BizException(IamErrorCode.ACCOUNT_NOT_FOUND);
        }
        return po;
    }

    /**
     * 加载租户内角色，跨租户或不存在统一拒绝。
     *
     * @param tenantId 租户 ID
     * @param id 角色 ID
     * @return 角色数据
     */
    private RoleData requireRole(long tenantId, long id) {
        RoleData po = roleRepository.findInTenant(tenantId, id);
        if (po == null) {
            throw new BizException(IamErrorCode.ROLE_NOT_FOUND);
        }
        return po;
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
}
