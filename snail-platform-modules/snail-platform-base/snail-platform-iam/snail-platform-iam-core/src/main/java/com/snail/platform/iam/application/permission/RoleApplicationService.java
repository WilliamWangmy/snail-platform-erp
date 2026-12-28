package com.snail.platform.iam.application.permission;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
import com.snail.platform.iam.infrastructure.convert.RoleConverter;
import com.snail.platform.iam.infrastructure.event.IamEventPublisher;
import com.snail.platform.iam.infrastructure.auth.AccountTokenRevocationStore;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.AccountRoleMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.RoleMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.RolePermissionMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import com.snail.platform.iam.infrastructure.persistence.po.role.AccountRolePo;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePo;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePermissionPo;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;

/**
 * 角色应用服务：角色 CRUD 与两级全量覆盖授权（角色→权限码、账号→角色），
 * 变更发布 PERMISSION_CHANGED 事件驱动令牌刷新（详细设计 §6.6）。
 */
@Component
public class RoleApplicationService {

    /** 模块级 Mapper 获取入口，所有 Mapper 经 IAM 专属 SqlSessionTemplate 代理访问。 */
    private final IamPersistence persistence;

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
    /** 角色 PO → 视图映射器。 */
    private final RoleConverter roleConverter;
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
     * @param roleConverter 角色映射器
     * @param audit 审计写入器
     * @param securityContextProvider 安全上下文门面提供者
     * @param tokenRevocations 账号令牌吊销存储
     * @param persistence 模块级 Mapper 获取入口
     */
    public RoleApplicationService(IamPersistence persistence,
                        IamPermissionAssembler permissionAssembler,
                        IamTransactions transactions,
                        IamTenantContext tenantContext,
                        IamEventPublisher events,
                        IamProperties properties,
                         RoleConverter roleConverter,
                         IamAuditWriter audit,
                         ObjectProvider<SecurityContextFacade> securityContextProvider,
                         AccountTokenRevocationStore tokenRevocations) {
        this.persistence = persistence;
                    this.permissionAssembler = permissionAssembler;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.events = events;
        this.properties = properties;
        this.roleConverter = roleConverter;
        this.audit = audit;
        this.securityContextProvider = securityContextProvider;
        this.tokenRevocations = tokenRevocations;
    }

    /**
     * 获取角色 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return RoleMapper 代理
     */
    private RoleMapper roleMapper() {
        return persistence.mapper(RoleMapper.class);
    }

    /**
     * 获取角色权限 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return RolePermissionMapper 代理
     */
    private RolePermissionMapper rolePermissionMapper() {
        return persistence.mapper(RolePermissionMapper.class);
    }

    /**
     * 获取账号角色 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return AccountRoleMapper 代理
     */
    private AccountRoleMapper accountRoleMapper() {
        return persistence.mapper(AccountRoleMapper.class);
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
     * 创建角色。
     *
     * @param request 创建请求
     * @return 角色视图
     */
    public RoleView create(RoleCreateRequest request) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.execute(() -> {
            // 角色编码租户内唯一
            Long count = roleMapper().selectCount(new LambdaQueryWrapper<RolePo>()
                    .eq(RolePo::getTenantId, tenantId)
                    .eq(RolePo::getCode, request.code())
                    .eq(RolePo::getDeleted, 0));
            if (count != null && count > 0) {
                throw new BizException(IamErrorCode.ACCOUNT_DUPLICATE);
            }
            RolePo po = new RolePo();
            po.setTenantId(tenantId);
            po.setCode(request.code());
            po.setName(request.name().trim());
            po.setDataScopeDefault(request.dataScopeDefault().name());
            po.setStatus("ENABLED");
            roleMapper().insert(po);
            audit.writeTenantEvent("ROLE_CREATED", null, operatorSubject(), null, "SUCCESS",
                    "{\"roleId\":" + po.getId() + ",\"code\":\"" + IamAuditJson.escape(po.getCode()) + "\"}");
            return roleConverter.toView(po);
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
            RolePo po = requireRole(tenantId, id);
            po.setName(request.name().trim());
            po.setDataScopeDefault(request.dataScopeDefault().name());
            // 乐观锁：必须把请求携带的期望版本写入实体，@Version 拦截器才会以它作 WHERE 条件
            po.setVersion(request.version());
            // MP 乐观锁注解自动比对 version；0 行视为冲突
            int updated = roleMapper().updateById(po);
            if (updated == 0) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            audit.writeTenantEvent("ROLE_UPDATED", null, operatorSubject(), null, "SUCCESS",
                    "{\"roleId\":" + id + ",\"name\":\"" + IamAuditJson.escape(request.name().trim()) + "\"}");
            return roleConverter.toView(requireRole(tenantId, id));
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
            RolePo role = requireRole(tenantId, roleId);
            // 全部码必须是已注册且启用的权限码
            permissionAssembler.requireAllRegistered(request.permissionCodes());
            // 乐观锁：先比对角色版本
            role.setVersion(request.version());
            if (roleMapper().updateById(role) == 0) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            rolePermissionMapper().deleteByRole(tenantId, roleId);
            for (String code : request.permissionCodes().stream().distinct().sorted().toList()) {
                RolePermissionPo rp = new RolePermissionPo();
                rp.setTenantId(tenantId);
                rp.setRoleId(roleId);
                rp.setPermissionCode(code);
                rolePermissionMapper().insert(rp);
            }
            audit.writeTenantEvent("ROLE_PERMISSIONS_REPLACED", null, operatorSubject(), null, "SUCCESS",
                    "{\"roleId\":" + roleId + ",\"permissions\":" + request.permissionCodes().size() + "}");
            List<Long> affectedAccounts = accountRoleMapper().selectList(new LambdaQueryWrapper<AccountRolePo>()
                            .eq(AccountRolePo::getTenantId, tenantId)
                            .eq(AccountRolePo::getRoleId, roleId))
                    .stream().map(AccountRolePo::getAccountId).distinct().sorted().toList();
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
            AccountPo account = requireAccount(tenantId, accountId);
            account.setVersion(request.version());
            if (accountMapper().updateById(account) == 0) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            // 全量覆盖前校验全部角色存在且启用
            for (Long roleId : request.roleIds().stream().distinct().toList()) {
                RolePo role = requireRole(tenantId, roleId);
                if (!"ENABLED".equals(role.getStatus())) {
                    throw new BizException(IamErrorCode.REQUEST_INVALID);
                }
            }
            accountRoleMapper().deleteByAccount(tenantId, accountId);
            for (Long roleId : request.roleIds().stream().distinct().sorted().toList()) {
                AccountRolePo grant = new AccountRolePo();
                grant.setTenantId(tenantId);
                grant.setAccountId(accountId);
                grant.setRoleId(roleId);
                grant.setStatus("ACTIVE");
                accountRoleMapper().insert(grant);
            }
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
        return roleConverter.toView(requireRole(tenantContext.requireTenantId(), id));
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
            return rolePermissionMapper().selectList(new LambdaQueryWrapper<RolePermissionPo>()
                            .eq(RolePermissionPo::getTenantId, tenantId)
                            .eq(RolePermissionPo::getRoleId, roleId)
                            .orderByAsc(RolePermissionPo::getPermissionCode))
                    .stream()
                    .map(RolePermissionPo::getPermissionCode)
                    .distinct()
                    .sorted()
                    .toList();
        });
    }

    /**
     * 查询租户全部启用角色。
     *
     * @return 角色视图列表
     */
    public List<RoleView> list() {
        long tenantId = tenantContext.requireTenantId();
        return roleMapper().selectList(new LambdaQueryWrapper<RolePo>()
                .eq(RolePo::getTenantId, tenantId)
                .eq(RolePo::getDeleted, 0)
                .orderByAsc(RolePo::getCode)).stream().map(roleConverter::toView).toList();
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
     * @return 账号 PO
     */
    private AccountPo requireAccount(long tenantId, long accountId) {
        AccountPo po = accountMapper().selectOne(new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenantId)
                .eq(AccountPo::getId, accountId));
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
     * @return 角色 PO
     */
    private RolePo requireRole(long tenantId, long id) {
        RolePo po = roleMapper().selectOne(new LambdaQueryWrapper<RolePo>()
                .eq(RolePo::getTenantId, tenantId)
                .eq(RolePo::getId, id)
                .eq(RolePo::getDeleted, 0));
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
