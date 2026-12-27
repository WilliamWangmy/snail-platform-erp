package com.snail.platform.iam.application.audit;

import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.infrastructure.persistence.mapper.audit.AuditLogMapper;
import com.snail.platform.iam.infrastructure.persistence.po.audit.AuditLogPo;
import java.time.Instant;
import org.springframework.stereotype.Component;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;

/**
 * IAM 审计写入器；审计与业务写入同事务，detail 只写受控摘要（详细设计 §4.7）。
 *
 * <p>平台级动作 tenant_id 记 NULL（V3 迁移已放开约束），租户级动作显式写入租户 ID；
 * 本表已退出租户拦截器，租户级读取必须由查询方显式追加 tenant_id 谓词。</p>
 */
@Component
public class IamAuditWriter {

    /** 模块级 Mapper 获取入口，所有 Mapper 经 IAM 专属 SqlSessionTemplate 代理访问。 */
    private final IamPersistence persistence;

    /** 可信租户上下文，租户级动作取租户 ID 用。 */
    private final IamTenantContext tenantContext;

    /**
     * 创建审计写入器。
     *
     * @param tenantContext 可信租户上下文
     * @param persistence 模块级 Mapper 获取入口
     */
    public IamAuditWriter(IamPersistence persistence,
                        IamTenantContext tenantContext) {
        this.persistence = persistence;
        this.tenantContext = tenantContext;
    }

    /**
     * 获取审计日志 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return AuditLogMapper 代理
     */
    private AuditLogMapper auditLogMapper() {
        return persistence.mapper(AuditLogMapper.class);
    }

    /**
     * 写入租户级审计（登录、改密、授权变更等）。
     *
     * @param eventType 事件类型
     * @param accountId 账号 ID，可空
     * @param subject 主体标识，可空
     * @param clientId 客户端标识，可空
     * @param result 结果（SUCCESS/FAILURE/DENIED）
     * @param detail 受控摘要 JSON，禁止令牌/密码/敏感载荷
     */
    public void writeTenantEvent(String eventType, Long accountId, String subject,
                                 String clientId, String result, String detail) {
        // 租户级审计必须带租户 ID；认证入口（permit-path）可能尚无租户上下文，容忍缺失记 NULL
        Long tenantId = null;
        try {
            tenantId = tenantContext.requireTenantId();
        } catch (RuntimeException ignored) {
            // permit-path 场景无租户上下文，审计按平台级记录
        }
        insert(eventType, tenantId, accountId, subject, clientId, result, detail);
    }

    /**
     * 写入平台级审计（客户端/权限码/发行方等平台表管理变更），tenant_id 记 NULL。
     *
     * @param eventType 事件类型
     * @param accountId 操作者账号 ID，可空
     * @param subject 操作者主体标识
     * @param result 结果
     * @param detail 受控摘要 JSON
     */
    public void writePlatformEvent(String eventType, Long accountId, String subject,
                                   String result, String detail) {
        insert(eventType, null, accountId, subject, null, result, detail);
    }

    /**
     * 组装并插入审计行；occurred_at 与落库时刻取同一 UTC 时刻。
     *
     * @param eventType 事件类型
     * @param tenantId 租户 ID，可空
     * @param accountId 账号 ID，可空
     * @param subject 主体标识，可空
     * @param clientId 客户端标识，可空
     * @param result 结果
     * @param detail 受控摘要
     */
    private void insert(String eventType, Long tenantId, Long accountId, String subject,
                        String clientId, String result, String detail) {
        AuditLogPo po = new AuditLogPo();
        po.setTenantId(tenantId);
        po.setEventType(eventType);
        // 审计主体类型按是否存在账号 ID 粗分；精确类型由调用方 detail 承载
        po.setPrincipalType(accountId == null ? "CLIENT" : "USER");
        po.setAccountId(accountId);
        po.setSubject(subject);
        po.setClientId(clientId);
        // traceId 只取链路上下文，不参与判定
        po.setTraceId(TraceContext.get());
        po.setResult(result);
        po.setDetail(detail);
        po.setOccurredAt(Instant.now());
        // 审计表无 creator/updater 审计列，不参与审计填充，落库时刻在此显式写入
        po.setCreatedAt(po.getOccurredAt());
        auditLogMapper().insert(po);
    }
}
