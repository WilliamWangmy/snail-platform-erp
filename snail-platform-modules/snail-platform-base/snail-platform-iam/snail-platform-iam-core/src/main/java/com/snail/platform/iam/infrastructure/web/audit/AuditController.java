package com.snail.platform.iam.infrastructure.web.audit;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.iam.api.dto.audit.AuditView;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.infrastructure.convert.AuditConverter;
import com.snail.platform.iam.infrastructure.persistence.mapper.audit.AuditLogMapper;
import com.snail.platform.iam.infrastructure.persistence.po.audit.AuditLogPo;
import java.time.Instant;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;

/**
 * 审计查询接口：租户级查询显式追加 tenant_id 谓词，平台级查询走 event_type + 时间（详细设计 §4.7）。
 */
@RestController
@RequestMapping("/api/v1/iam/audit-logs")
public class AuditController {

    /** 模块级 Mapper 获取入口，所有 Mapper 经 IAM 专属 SqlSessionTemplate 代理访问。 */
    private final IamPersistence persistence;

    /** 租户上下文。 */
    private final IamTenantContext tenantContext;
    /** 审计 PO → 视图映射器。 */
    private final AuditConverter auditConverter;

    /**
     * 创建审计控制器。
     *
     * @param tenantContext 租户上下文
     * @param auditConverter 审计映射器
     * @param persistence 模块级 Mapper 获取入口
     */
    public AuditController(IamPersistence persistence,
                        IamTenantContext tenantContext,
                        AuditConverter auditConverter) {
        this.persistence = persistence;
        this.tenantContext = tenantContext;
        this.auditConverter = auditConverter;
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
     * 分页查询脱敏审计（detail 为受控摘要，前端原样展示）。
     *
     * <p>GET /api/v1/iam/audit-logs，权限 iam:audit:view。</p>
     *
     * @param eventType 事件类型过滤，可空
     * @param accountId 账号过滤，可空
     * @param from 开始时间，可空
     * @param to 结束时间，可空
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
                                                   @RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        long tenantId = tenantContext.requireTenantId();
        LambdaQueryWrapper<AuditLogPo> wrapper = new LambdaQueryWrapper<AuditLogPo>()
                // 租户级查询显式追加 tenant_id 谓词，禁止无谓词全表导出
                .eq(AuditLogPo::getTenantId, tenantId)
                .eq(eventType != null && !eventType.isBlank(), AuditLogPo::getEventType, eventType)
                .eq(accountId != null, AuditLogPo::getAccountId, accountId)
                .ge(from != null, AuditLogPo::getOccurredAt, from)
                .le(to != null, AuditLogPo::getOccurredAt, to)
                .orderByDesc(AuditLogPo::getOccurredAt)
                .orderByDesc(AuditLogPo::getId);
        IPage<AuditLogPo> result = auditLogMapper().selectPage(Page.of(page, size), wrapper);
        List<AuditView> items = result.getRecords().stream().map(auditConverter::toView).toList();
        return ApiResponse.success(PageResult.of(items, result.getTotal(), page, size));
    }
}
