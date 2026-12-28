package com.snail.platform.iam.infrastructure.web.sso;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.iam.api.dto.common.VersionRequest;
import com.snail.platform.iam.api.dto.sso.SessionView;
import com.snail.platform.iam.api.enums.SsoSessionStatus;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.api.event.IamEventTypes;
import com.snail.platform.iam.api.event.SessionRevokedPayload;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.infrastructure.convert.SsoSessionConverter;
import com.snail.platform.iam.config.IamTransactions;
import com.snail.platform.iam.infrastructure.auth.AccountTokenRevocationStore;
import com.snail.platform.iam.infrastructure.event.IamEventPublisher;
import com.snail.platform.iam.infrastructure.keycloak.KeycloakAdminClient;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.sso.SsoSessionMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import com.snail.platform.iam.infrastructure.persistence.po.sso.SsoSessionPo;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;

/**
 * SSO 会话管理接口：会话查询与强制下线（详细设计 §6.5 / §7.4）。
 */
@RestController
@RequestMapping("/api/v1/iam/sso")
public class SsoSessionController {

    /** 模块级 Mapper 获取入口，所有 Mapper 经 IAM 专属 SqlSessionTemplate 代理访问。 */
    private final IamPersistence persistence;

    /** Keycloak 适配。 */
    private final KeycloakAdminClient keycloak;
    /** 事件发布。 */
    private final IamEventPublisher events;
    /** 事务模板。 */
    private final IamTransactions transactions;
    /** 租户上下文。 */
    private final IamTenantContext tenantContext;
    /** 会话 PO → 摘要视图映射器。 */
    private final SsoSessionConverter sessionConverter;
    /** 审计写入器。 */
    private final IamAuditWriter audit;
    /** 安全上下文门面提供者，取当前操作者主体（ObjectProvider 延迟解析）。 */
    private final ObjectProvider<com.snail.platform.framework.security.context.SecurityContextFacade> securityContextProvider;
    /** 账号访问令牌吊销存储。 */
    private final AccountTokenRevocationStore tokenRevocations;

    /**
     * 创建会话控制器。
     *
     * @param keycloak Keycloak 适配
     * @param events 事件发布
     * @param transactions 事务模板
     * @param tenantContext 租户上下文
     * @param sessionConverter 会话映射器
     * @param audit 审计写入器
     * @param securityContextProvider 安全上下文门面提供者
     * @param persistence 模块级 Mapper 获取入口
     * @param tokenRevocations 账号访问令牌吊销存储
     */
    public SsoSessionController(IamPersistence persistence,
                        KeycloakAdminClient keycloak,
                        IamEventPublisher events,
                        IamTransactions transactions,
                        IamTenantContext tenantContext,
                        SsoSessionConverter sessionConverter,
                        IamAuditWriter audit,
                        ObjectProvider<com.snail.platform.framework.security.context.SecurityContextFacade> securityContextProvider,
                        AccountTokenRevocationStore tokenRevocations) {
        this.persistence = persistence;
        this.keycloak = keycloak;
        this.events = events;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.sessionConverter = sessionConverter;
        this.audit = audit;
        this.securityContextProvider = securityContextProvider;
        this.tokenRevocations = tokenRevocations;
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
     * 获取账号 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return AccountMapper 代理
     */
    private AccountMapper accountMapper() {
        return persistence.mapper(AccountMapper.class);
    }

    /**
     * 分页查询账号活跃会话。
     *
     * <p>GET /api/v1/iam/sso/sessions，权限 iam:sso:view。</p>
     *
     * @param accountId 账号过滤，可空
     * @param page 页码
     * @param size 每页条数
     * @return 会话摘要分页
     */
    @GetMapping("/sessions")
    @RequiresPermission("iam:sso:view")
    public ApiResponse<PageResult<SessionView>> list(@RequestParam(required = false) Long accountId,
                                                     @RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        page = Math.max(1, page);
        size = Math.max(1, Math.min(size, 200));
        long tenantId = tenantContext.requireTenantId();
        LambdaQueryWrapper<SsoSessionPo> wrapper = new LambdaQueryWrapper<SsoSessionPo>()
                .eq(SsoSessionPo::getTenantId, tenantId)
                .eq(SsoSessionPo::getStatus, SsoSessionStatus.ACTIVE.name())
                .eq(accountId != null, SsoSessionPo::getAccountId, accountId)
                .orderByDesc(SsoSessionPo::getId);
        IPage<SsoSessionPo> result = sessionMapper().selectPage(Page.of(page, size), wrapper);
        List<SessionView> items = result.getRecords().stream().map(sessionConverter::toView).toList();
        return ApiResponse.success(PageResult.of(items, result.getTotal(), page, size));
    }

    /**
     * 强制下线单会话：本地置 ADMIN_FORCE 终态 + Keycloak 删除会话 + 事件与审计。
     *
     * <p>POST /api/v1/iam/sso/sessions/{id}/revoke，权限 iam:session:revoke。</p>
     *
     * @param id 会话 ID
     * @return 成功响应
     */
    @PostMapping("/sessions/{id}/revoke")
    @RequiresPermission("iam:session:revoke")
    public ApiResponse<Void> revoke(@PathVariable long id) {
        long tenantId = tenantContext.requireTenantId();
        RevokedSession revoked = transactions.execute(() -> {
            SsoSessionPo session = sessionMapper().selectOne(new LambdaQueryWrapper<SsoSessionPo>()
                    .eq(SsoSessionPo::getTenantId, tenantId)
                    .eq(SsoSessionPo::getId, id)
                    .eq(SsoSessionPo::getStatus, SsoSessionStatus.ACTIVE.name()));
            if (session == null) {
                throw new BizException(IamErrorCode.SESSION_NOT_FOUND);
            }
            Instant now = Instant.now();
            // 终态字段成对写入（CHECK 约束）
            session.setStatus(SsoSessionStatus.ADMIN_FORCE.name());
            session.setLogoutReason("ADMIN_FORCE");
            session.setLogoutAt(now);
            sessionMapper().updateById(session);
            AccountPo account = accountMapper().selectOne(new LambdaQueryWrapper<AccountPo>()
                    .eq(AccountPo::getTenantId, tenantId).eq(AccountPo::getId, session.getAccountId()));
            events.publish(IamEventTypes.SESSION_REVOKED, tenantId, session.getAccountId(),
                    new SessionRevokedPayload(session.getAccountId(), session.getSid(), "ADMIN_FORCE", now));
            String operator = securityContextProvider.getIfAvailable() == null ? null
                    : securityContextProvider.getIfAvailable().currentPrincipal()
                            .map(com.snail.platform.framework.security.principal.PlatformPrincipal::displayName)
                            .orElse(null);
            audit.writeTenantEvent("SESSION_FORCE_OFFLINE", session.getAccountId(), operator, null, "SUCCESS",
                    "{\"sessionId\":" + id + ",\"reason\":\"ADMIN_FORCE\"}");
            return new RevokedSession(session.getAccountId(), account == null ? null : account.getKeycloakSub(), now);
        });
        // 事务提交后立即吊销本地访问令牌；Keycloak 未启用或失败不影响本地吊销生效
        tokenRevocations.revokeAccountTokens(tenantId, revoked.accountId(), revoked.revokedAt());
        keycloak.deleteUserSessions(revoked.keycloakSub());
        return ApiResponse.success();
    }

    /** 强制下线事务提交后的联动所需数据。 */
    private record RevokedSession(long accountId, String keycloakSub, Instant revokedAt) {
    }
}
