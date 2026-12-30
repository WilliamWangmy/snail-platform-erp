package com.snail.platform.iam.application.bootstrap;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.framework.security.task.IdentityScope;
import com.snail.platform.framework.security.task.SystemIdentityManager;
import com.snail.platform.iam.api.dto.account.AccountCreateRequest;
import com.snail.platform.iam.api.dto.account.AccountView;
import com.snail.platform.iam.api.dto.role.AccountRolesRequest;
import com.snail.platform.iam.api.dto.role.RoleCreateRequest;
import com.snail.platform.iam.api.dto.role.RolePermissionsRequest;
import com.snail.platform.iam.api.dto.role.RoleView;
import com.snail.platform.iam.api.enums.AccountType;
import com.snail.platform.iam.api.enums.DataScopeType;
import com.snail.platform.iam.application.account.AccountApplicationService;
import com.snail.platform.iam.application.account.CredentialApplicationService;
import com.snail.platform.iam.application.permission.RoleApplicationService;
import com.snail.platform.iam.config.IamProperties;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.permission.PermissionMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.AccountRoleMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.RoleMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.RolePermissionMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.tenant.TenantMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import com.snail.platform.iam.infrastructure.persistence.po.permission.PermissionPo;
import com.snail.platform.iam.infrastructure.persistence.po.role.AccountRolePo;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePo;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePermissionPo;
import com.snail.platform.iam.infrastructure.persistence.po.tenant.TenantPo;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

/**
 * IAM 启动种子：全新环境首次启动时自动补齐"默认租户 + 平台超级管理员角色 + admin 账号 +
 * 密码凭据 + 角色绑定"，保证开箱即有可登录的超级管理员（详细设计"启动种子"定位）。
 *
 * <p>核心约定：</p>
 * <ul>
 *   <li>全部条目幂等补缺：按编码/登录名逐项预检，存在即跳过，绝不覆盖既有数据；</li>
 *   <li>密码凭据必须经 {@link CredentialApplicationService#createInitialPassword} 真实信封加密落库，
 *       严禁以 SQL 直插凭据（信封含随机 IV，无法伪造）；</li>
 *   <li>数据写入在 {@link SystemIdentityManager} 打开的系统主体租户作用域内执行，
 *       未配置系统主体时整个种子流程跳过并告警，不阻断应用启动；</li>
 *   <li>初始密码默认强制首登改密（受 snail.iam.password.force-change-on-first-login 控制），
 *       生产环境应通过环境变量覆盖 snail.iam.bootstrap.admin-password 并尽快改密。</li>
 * </ul>
 */
@Component
public class IamBootstrapSeeder implements ApplicationRunner, Ordered {

    /** 种子安全日志：只记录编码类标识，绝不输出密码明文或密文。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(IamBootstrapSeeder.class);

    /** IAM 配置，提供启动种子开关与目标编码。 */
    private final IamProperties properties;
    /** 系统主体管理器：为种子写入打开受控租户作用域。 */
    private final SystemIdentityManager identityManager;
    /** IAM 持久化门面：幂等预检与平台级租户写入。 */
    private final IamPersistence persistence;
    /** 账号应用服务：复用开户链路的唯一性校验、事件发布与审计。 */
    private final AccountApplicationService accounts;
    /** 凭据应用服务：初始密码经真实信封加密落库。 */
    private final CredentialApplicationService credentials;
    /** 角色应用服务：复用建色/授权/绑定链路与审计。 */
    private final RoleApplicationService roles;

    /**
     * 创建启动种子执行器。
     *
     * @param properties IAM 配置
     * @param identityManager 系统主体管理器
     * @param persistence IAM 持久化门面
     * @param accounts 账号应用服务
     * @param credentials 凭据应用服务
     * @param roles 角色应用服务
     */
    public IamBootstrapSeeder(IamProperties properties, SystemIdentityManager identityManager,
                              IamPersistence persistence, AccountApplicationService accounts,
                              CredentialApplicationService credentials, RoleApplicationService roles) {
        this.properties = properties;
        this.identityManager = identityManager;
        this.persistence = persistence;
        this.accounts = accounts;
        this.credentials = credentials;
        this.roles = roles;
    }

    /**
     * 执行种子补缺：确保默认租户、超级管理员角色、admin 账号、密码凭据、角色绑定与
     * 全部已注册权限码授权就位。任一子步骤失败即抛出，阻止应用以不可登录状态静默启动。
     *
     * @param args 应用启动参数，本执行器不使用
     */
    @Override
    public void run(ApplicationArguments args) {
        IamProperties.Bootstrap cfg = properties.getBootstrap();
        if (!cfg.isEnabled()) {
            LOGGER.info("iam bootstrap seeder skipped: snail.iam.bootstrap.enabled=false");
            return;
        }
        if (!identityManager.isConfigured()) {
            // 系统主体是受控写入的前提；缺失时放弃补缺并告警，让运维显式决策而非匿名落库。
            LOGGER.warn("iam bootstrap seeder skipped: snail.security.system-principal is not configured");
            return;
        }
        // 默认租户与租户内数据分两段写入：租户属平台级主档，须在系统全局作用域内补缺；
        // 租户内数据（账号/角色/绑定/授权）在绑定目标租户的作用域内补缺。
        TenantPo tenant;
        try (IdentityScope scope = identityManager.openGlobal()) {
            tenant = ensureTenant(cfg);
        }
        try (IdentityScope scope = identityManager.openForTenant(tenant.getId())) {
            Long accountId = ensureAdminAccount(cfg, tenant);
            Long roleId = ensureAdminRole(cfg, tenant);
            ensureAccountRoleBinding(cfg, tenant, accountId, roleId);
            ensureAllPermissionsGranted(tenant, cfg.getAdminRoleCode());
        } catch (RuntimeException failure) {
            // 种子失败必须显式暴露：静默继续将产生一个无超管、无法运维的系统。
            LOGGER.error("iam bootstrap seeder failed: tenant={}", tenant.getCode(), failure);
            throw failure;
        }
        LOGGER.info("iam bootstrap seeder completed: tenant={}, admin={}, role={}",
                tenant.getCode(), cfg.getAdminUsername(), cfg.getAdminRoleCode());
    }

    /**
     * 确保默认租户存在：iam_tenant 为平台级表（免租户拦截），可直接按编码预检后插入；
     * 新租户默认开启本地密码登录并处于启用态，保证密码登录链路可用。
     *
     * @param cfg 种子配置
     * @return 已就位的默认租户
     */
    private TenantPo ensureTenant(IamProperties.Bootstrap cfg) {
        TenantPo existing = persistence.mapper(TenantMapper.class).selectOne(new LambdaQueryWrapper<TenantPo>()
                .eq(TenantPo::getCode, cfg.getTenantCode())
                .eq(TenantPo::getDeleted, 0));
        if (existing != null) {
            if (existing.getDefaultLegalEntityId() == null && cfg.getDefaultLegalEntityId() != null) {
                // 历史引导租户可能未绑定默认法人：JWT 契约要求 legal_entity_id 为正整数，
                // 仅补空值，不覆盖运维显式配置的法人。
                existing.setDefaultLegalEntityId(cfg.getDefaultLegalEntityId());
                existing.setUpdaterId(0L);
                existing.setUpdateTime(Instant.now());
                persistence.mapper(TenantMapper.class).updateById(existing);
                LOGGER.info("iam bootstrap tenant default legal entity set: code={}, legalEntityId={}",
                        existing.getCode(), cfg.getDefaultLegalEntityId());
            }
            return existing;
        }
        Instant now = Instant.now();
        TenantPo po = new TenantPo();
        po.setCode(cfg.getTenantCode());
        po.setName(cfg.getTenantName());
        // 默认租户直接启用，且开启本地密码登录（登录策略校验以此为准）
        po.setStatus("ENABLED");
        po.setLocalLoginEnabled(1);
        po.setDefaultLegalEntityId(cfg.getDefaultLegalEntityId());
        po.setCreatorId(0L);
        po.setCreatorName("bootstrap");
        po.setCreateTime(now);
        po.setUpdaterId(0L);
        po.setUpdateTime(now);
        persistence.mapper(TenantMapper.class).insert(po);
        LOGGER.info("iam bootstrap tenant created: code={}", cfg.getTenantCode());
        return po;
    }

    /**
     * 确保超级管理员账号存在：开户（复用服务链路）→ 初始密码（真实信封加密）→ 激活转 ACTIVE。
     *
     * @param cfg 种子配置
     * @param tenant 目标租户
     * @return 账号 ID
     */
    private Long ensureAdminAccount(IamProperties.Bootstrap cfg, TenantPo tenant) {
        AccountPo existing = persistence.mapper(AccountMapper.class).selectOne(new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenant.getId())
                .eq(AccountPo::getUsername, cfg.getAdminUsername())
                .eq(AccountPo::getDeleted, 0));
        if (existing != null) {
            // 账号已存在（含人工开户/重置过的场景）：绝不覆盖密码，保持现状即可登录性由运维保障。
            return existing.getId();
        }
        AccountView created = accounts.create(new AccountCreateRequest(cfg.getAdminUsername(),
                cfg.getAdminDisplayName(), AccountType.INTERNAL, null, null, null, null));
        Long accountId = created.id();
        credentials.createInitialPassword(tenant.getId(), accountId, cfg.getAdminPassword());
        // 初始密码就位后立即激活，使账号可直接登录（首登是否强制改密由密码策略决定）。
        accounts.activateIfPending(accountId);
        LOGGER.info("iam bootstrap admin account created: username={}", cfg.getAdminUsername());
        return accountId;
    }

    /**
     * 确保超级管理员角色存在：编码租户内唯一，默认数据范围为租户内全部数据。
     *
     * @param cfg 种子配置
     * @param tenant 目标租户
     * @return 角色 ID
     */
    private Long ensureAdminRole(IamProperties.Bootstrap cfg, TenantPo tenant) {
        RolePo existing = persistence.mapper(RoleMapper.class).selectOne(new LambdaQueryWrapper<RolePo>()
                .eq(RolePo::getTenantId, tenant.getId())
                .eq(RolePo::getCode, cfg.getAdminRoleCode())
                .eq(RolePo::getDeleted, 0));
        if (existing != null) {
            return existing.getId();
        }
        RoleView created = roles.create(new RoleCreateRequest(cfg.getAdminRoleCode(),
                "平台超级管理员", DataScopeType.ALL));
        LOGGER.info("iam bootstrap admin role created: code={}", cfg.getAdminRoleCode());
        return created.id();
    }

    /**
     * 确保超管账号已绑定超管角色：已有绑定时跳过；绑定缺失时按现有绑定集合增量补齐
     * （全量覆盖接口语义，须携带既有角色一起提交，避免误清人工授予的其他角色）。
     *
     * @param cfg 种子配置
     * @param tenant 目标租户
     * @param accountId 超管账号 ID
     * @param roleId 超管角色 ID
     */
    private void ensureAccountRoleBinding(IamProperties.Bootstrap cfg, TenantPo tenant,
                                          Long accountId, Long roleId) {
        List<Long> currentRoleIds = persistence.mapper(AccountRoleMapper.class).selectList(
                        new LambdaQueryWrapper<AccountRolePo>()
                                .eq(AccountRolePo::getTenantId, tenant.getId())
                                .eq(AccountRolePo::getAccountId, accountId))
                .stream().map(AccountRolePo::getRoleId).distinct().toList();
        if (currentRoleIds.contains(roleId)) {
            return;
        }
        AccountPo account = persistence.mapper(AccountMapper.class).selectById(accountId);
        List<Long> merged = new java.util.ArrayList<>(currentRoleIds);
        merged.add(roleId);
        roles.replaceAccountRoles(accountId, new AccountRolesRequest(
                account.getVersion() == null ? 0 : account.getVersion(), merged));
        LOGGER.info("iam bootstrap admin role bound: username={}, role={}",
                cfg.getAdminUsername(), cfg.getAdminRoleCode());
    }

    /**
     * 确保指定角色已授予全部已注册且启用的权限码：差集为空时跳过；
     * 存在缺码时按"已授 + 缺失"全量重放（避免清掉人工授予的非当前注册码）。
     *
     * <p>超管语义 = 启动时点的全部权限码；运行期新注册的权限码在下次重启补授，
     * 或由管理端显式授权。菜单种子注册清单权限码后亦复用本方法补授，避免顺序遗漏。</p>
     *
     * @param tenant 目标租户
     * @param roleCode 目标角色编码
     */
    public void ensureAllPermissionsGranted(TenantPo tenant, String roleCode) {
        RolePo role = persistence.mapper(RoleMapper.class).selectOne(new LambdaQueryWrapper<RolePo>()
                .eq(RolePo::getTenantId, tenant.getId())
                .eq(RolePo::getCode, roleCode)
                .eq(RolePo::getDeleted, 0));
        if (role == null) {
            return;
        }
        Long roleId = role.getId();
        Set<String> registered = persistence.mapper(PermissionMapper.class).selectList(
                        new LambdaQueryWrapper<PermissionPo>()
                                .eq(PermissionPo::getDeleted, 0)
                                .eq(PermissionPo::getStatus, "ENABLED"))
                .stream().map(PermissionPo::getPermissionCode).collect(java.util.stream.Collectors.toSet());
        Set<String> granted = persistence.mapper(RolePermissionMapper.class).selectList(
                        new LambdaQueryWrapper<RolePermissionPo>()
                                .eq(RolePermissionPo::getTenantId, tenant.getId())
                                .eq(RolePermissionPo::getRoleId, roleId))
                .stream().map(RolePermissionPo::getPermissionCode).collect(java.util.stream.Collectors.toSet());
        Set<String> missing = new HashSet<>(registered);
        missing.removeAll(granted);
        if (missing.isEmpty()) {
            return;
        }
        List<String> merged = new java.util.ArrayList<>(granted);
        merged.addAll(missing);
        roles.replacePermissions(roleId, new RolePermissionsRequest(
                role.getVersion() == null ? 0 : role.getVersion(), merged));
        LOGGER.info("iam bootstrap permissions granted: role={}, granted={} missing={}",
                roleCode, granted.size(), missing.size());
    }

    /**
     * 排序在框架 Flyway 迁移执行器（HIGHEST_PRECEDENCE）之后，确保迁移先建好表结构。
     *
     * @return 有序值
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 100;
    }
}
