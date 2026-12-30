package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalAdminAuditMapper;
import com.snail.erp.approval.infrastructure.persistence.po.AdminLogPo;
import com.snail.platform.framework.core.response.PageResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 审批管理端审计日志仓储；负责审计写入与分页查询。
 */
@Component
public class ApprovalAdminAuditRepository {

    /** 审计日志 Mapper 代理。 */
    private final ApprovalAdminAuditMapper mapper;

    public ApprovalAdminAuditRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalAdminAuditMapper.class);
    }

    /**
     * 写入一条管理端操作审计日志。
     *
     * @param log 审计日志持久化对象
     * @return 插入行数
     */
    public int insertLog(AdminLogPo log) {
        return mapper.insertLog(log);
    }

    /**
     * 分页查询租户内审计日志。
     *
     * @param tenantId 可信租户 ID
     * @param action 动作筛选，空白视为不过滤
     * @param page 已规整页码
     * @param size 已规整每页条数
     * @return 审计日志行分页结果，键保持旧接口 snake_case
     */
    public PageResult<Map<String, Object>> page(long tenantId, String action, int page, int size) {
        String actionFilter = action == null || action.isBlank() ? null : action;
        long total = mapper.countLogs(tenantId, actionFilter);
        long offset = (long) (page - 1) * size;
        List<AdminLogPo> rows = mapper.selectLogs(tenantId, actionFilter, size, offset);
        List<Map<String, Object>> items = new ArrayList<>(rows.size());
        for (AdminLogPo row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("operator_id", row.operatorId);
            item.put("action", row.action);
            item.put("target_type", row.targetType);
            item.put("target_id", row.targetId);
            item.put("detail_json", row.detailJson);
            item.put("reason", row.reason);
            item.put("created_at", row.createdAt);
            items.add(item);
        }
        return PageResult.of(items, total, page, size);
    }
}
