package com.snail.platform.iam.application.audit;

import com.snail.platform.framework.web.operationlog.OperationLogRecord;
import com.snail.platform.framework.web.operationlog.OperationLogSink;
import com.snail.platform.iam.config.IamTenantContext;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 操作日志默认 Sink：将框架切面记录写入 iam_audit_log（event_type=OPERATION，详细设计 §4.3）。
 *
 * <p>租户上下文存在时记租户级审计（tenant_id 取上下文），平台级动作记平台级审计（tenant_id 为 NULL）；
 * detail 为受控摘要 JSON，禁止敏感载荷。</p>
 */
@Component
public class IamOperationLogSink implements OperationLogSink {

    /** 操作日志事件类型。 */
    private static final String EVENT_TYPE = "OPERATION";

    /** 审计写入器。 */
    private final IamAuditWriter audit;
    /** 可信租户上下文，判定租户级/平台级用。 */
    private final IamTenantContext tenantContext;
    /** 共享 Jackson 3 序列化器，detail 组装用。 */
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * 创建操作日志 Sink。
     *
     * @param audit 审计写入器
     * @param tenantContext 可信租户上下文
     */
    public IamOperationLogSink(IamAuditWriter audit, IamTenantContext tenantContext) {
        this.audit = audit;
        this.tenantContext = tenantContext;
    }

    /**
     * 发布操作日志：组装受控 detail 后按租户上下文选择写入通道。
     *
     * @param record 切面记录
     */
    @Override
    public void publish(OperationLogRecord record) {
        String detail = mapper.writeValueAsString(java.util.Map.of(
                "module", record.module(),
                "action", record.action(),
                "targetType", record.targetType() == null ? "" : record.targetType(),
                "targetId", record.targetId() == null ? "" : record.targetId(),
                "args", record.args() == null ? "" : record.args(),
                "elapsedMs", record.elapsedMs(),
                "failureHint", record.failureHint() == null ? "" : record.failureHint(),
                "traceId", record.traceId() == null ? "" : record.traceId()));
        boolean tenantScoped;
        try {
            tenantContext.requireTenantId();
            tenantScoped = true;
        } catch (RuntimeException ignored) {
            // 平台级动作无租户上下文，按平台级审计记录
            tenantScoped = false;
        }
        if (tenantScoped) {
            audit.writeTenantEvent(EVENT_TYPE, record.operatorAccountId(), record.operatorName(),
                    null, record.result(), detail);
        } else {
            audit.writePlatformEvent(EVENT_TYPE, record.operatorAccountId(),
                    record.operatorName(), record.result(), detail);
        }
    }
}
