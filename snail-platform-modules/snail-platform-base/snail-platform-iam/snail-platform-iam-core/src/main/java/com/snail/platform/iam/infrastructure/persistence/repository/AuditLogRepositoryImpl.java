package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.AuditLogRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.iam.api.dto.audit.AuditView;
import com.snail.platform.iam.domain.model.AuditLogEntry;
import com.snail.platform.iam.domain.model.AuditLogQuery;
import com.snail.platform.iam.infrastructure.convert.AuditConverter;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.audit.AuditLogMapper;
import com.snail.platform.iam.infrastructure.persistence.po.audit.AuditLogPo;
import java.util.List;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

/**
 * 审计日志持久化仓库：封装审计写入与平台/租户范围分页查询。
 */
@Repository
public class AuditLogRepositoryImpl implements AuditLogRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;
    /** 审计 PO → 视图转换器。 */
    private final AuditConverter auditConverter;

    /**
     * 创建审计日志仓库。
     *
     * @param persistence IAM 模块持久化入口
     * @param auditConverter 审计视图转换器
     */
    public AuditLogRepositoryImpl(IamPersistence persistence, AuditConverter auditConverter) {
        this.persistence = persistence;
        this.auditConverter = auditConverter;
    }

    /**
     * 插入一条审计日志。
     *
     * @param entry 审计写入参数
     */
    public void insert(AuditLogEntry entry) {
        AuditLogPo po = new AuditLogPo();
        po.setTenantId(entry.tenantId());
        po.setEventType(entry.eventType());
        po.setPrincipalType(entry.principalType());
        po.setAccountId(entry.accountId());
        po.setSubject(entry.subject());
        po.setClientId(entry.clientId());
        po.setTraceId(entry.traceId());
        po.setResult(entry.result());
        po.setDetail(entry.detail());
        po.setOccurredAt(entry.occurredAt());
        po.setCreatedAt(entry.createdAt());
        persistence.mapper(AuditLogMapper.class).insert(po);
    }

    /**
     * 按平台/租户范围分页查询审计日志，按发生时间与主键倒序。
     *
     * @param query 查询条件
     * @return 审计视图分页结果
     */
    public PageResult<AuditView> page(AuditLogQuery query) {
        LambdaQueryWrapper<AuditLogPo> wrapper = new LambdaQueryWrapper<>();
        if (query.platformScope()) {
            wrapper.eq(AuditLogPo::getEventType, query.eventType())
                    .isNull(AuditLogPo::getTenantId);
        } else {
            wrapper.eq(AuditLogPo::getTenantId, query.tenantId())
                    .eq(StringUtils.hasText(query.eventType()), AuditLogPo::getEventType, query.eventType());
        }
        wrapper.eq(query.accountId() != null, AuditLogPo::getAccountId, query.accountId())
                .like(StringUtils.hasText(query.subjectKeyword()), AuditLogPo::getSubject, query.subjectKeyword())
                .ge(query.from() != null, AuditLogPo::getOccurredAt, query.from())
                .le(query.to() != null, AuditLogPo::getOccurredAt, query.to())
                .orderByDesc(AuditLogPo::getOccurredAt)
                .orderByDesc(AuditLogPo::getId);
        IPage<AuditLogPo> result = persistence.mapper(AuditLogMapper.class)
                .selectPage(Page.of(query.page(), query.size()), wrapper);
        List<AuditView> items = result.getRecords().stream().map(auditConverter::toView).toList();
        return PageResult.of(items, result.getTotal(), query.page(), query.size());
    }
}
