package com.snail.platform.framework.data.audit;

import com.snail.platform.framework.data.datasource.ModuleDataAccess;
import java.time.Instant;

/**
 * 受控审计维护上下文。由 {@link AuditMaintenanceExecutor} 校验参数与可信主体后创建并传给维护动作，
 * 提供可信主体、统一时刻和目标模块访问入口；调用方应将这里的值显式写入审计列，不得用请求参数替代。
 *
 * @param moduleId 被维护的模块 id
 * @param access 该模块的数据访问入口
 * @param operator 当前可信操作者
 * @param occurredAt 本次维护使用的统一 UTC 时刻
 * @param purpose 经批准的维护用途
 * @param reason 申请该用途的原因
 */
public record AuditMaintenanceContext(
        String moduleId,
        ModuleDataAccess access,
        AuditActor operator,
        Instant occurredAt,
        String purpose,
        String reason) {}
