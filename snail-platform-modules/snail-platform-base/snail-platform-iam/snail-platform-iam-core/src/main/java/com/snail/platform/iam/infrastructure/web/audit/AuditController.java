package com.snail.platform.iam.infrastructure.web.audit;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.iam.api.dto.audit.AuditView;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.domain.model.AuditLogQuery;
import com.snail.platform.iam.domain.repository.AuditLogRepository;
import java.time.Instant;
import java.util.Locale;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 审计查询接口：租户级查询显式追加 tenant_id 谓词，平台级查询走 event_type + 时间（详细设计 §4.7）。
 */
@RestController
@RequestMapping("/api/v1/iam/audit-logs")
public class AuditController {

    /** 审计日志持久化仓库。 */
    private final AuditLogRepository auditLogRepository;

    /** 租户上下文。 */
    private final IamTenantContext tenantContext;

    /**
     * 创建审计控制器。
     *
     * @param auditLogRepository 审计日志持久化仓库
     * @param tenantContext 租户上下文
     */
    public AuditController(AuditLogRepository auditLogRepository, IamTenantContext tenantContext) {
        this.auditLogRepository = auditLogRepository;
        this.tenantContext = tenantContext;
    }

    /**
     * 分页查询脱敏审计（detail 为受控摘要，前端原样展示）。
     *
     * <p>GET /api/v1/iam/audit-logs，权限 iam:audit:view。scope=platform 时按 event_type
     * 界定平台级查询范围（此时 event_type 必填），其余场景固定租户谓词禁止全表导出。</p>
     *
     * @param eventType 事件类型过滤，可空
     * @param accountId 账号过滤，可空
     * @param from 开始时间，可空
     * @param to 结束时间，可空
     * @param subjectKeyword 主体标识模糊过滤，可空
     * @param scope 查询范围 tenant/platform，默认 tenant
     * @param page 页码
     * @param size 每页条数
     * @return 审计分页
     */
    @GetMapping
    @RequiresPermission("iam:audit:view")
    public ApiResponse<PageResult<AuditView>> list(@RequestParam(required = false) String eventType,
                                                   @RequestParam(required = false) Long accountId,
                                                   @RequestParam(required = false) Instant from,
                                                   @RequestParam(required = false) Instant to,
                                                   @RequestParam(required = false) String subjectKeyword,
                                                   @RequestParam(defaultValue = "tenant") String scope,
                                                   @RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        page = Math.max(1, page);
        size = Math.max(1, Math.min(size, 200));
        String normalizedScope = scope == null ? "tenant" : scope.trim().toLowerCase(Locale.ROOT);
        if (!"tenant".equals(normalizedScope) && !"platform".equals(normalizedScope)) {
            throw new BizException(IamErrorCode.REQUEST_INVALID);
        }
        boolean platformScope = "platform".equals(normalizedScope);
        Long tenantId = null;
        if (platformScope) {
            // 平台级查询必须以事件类型界定范围，杜绝无谓词全表导出
            if (eventType == null || eventType.isBlank()) {
                throw new BizException(IamErrorCode.REQUEST_INVALID);
            }
        } else {
            // 租户级查询必须绑定当前租户，禁止无谓词全表导出
            tenantId = tenantContext.requireTenantId();
        }
        AuditLogQuery query = new AuditLogQuery(eventType, accountId, from, to, subjectKeyword,
                tenantId, platformScope, page, size);
        return ApiResponse.success(auditLogRepository.page(query));
    }
}
