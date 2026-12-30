package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalAdminInstanceMapper;
import com.snail.erp.approval.infrastructure.persistence.po.InstancePo;
import com.snail.platform.framework.core.response.PageResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 审批管理端实例仓储；封装实例管理查询并保持旧接口 snake_case 行结构。
 */
@Component
public class ApprovalAdminInstanceRepository {

    /** 实例查询 Mapper 代理。 */
    private final ApprovalAdminInstanceMapper mapper;

    public ApprovalAdminInstanceRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalAdminInstanceMapper.class);
    }

    /**
     * 分页查询租户内实例管理字段。
     *
     * @param tenantId 可信租户 ID
     * @param status 实例状态筛选，空白视为不过滤
     * @param keyword 原始关键字，空白视为不过滤
     * @param page 已规整页码
     * @param size 已规整每页条数
     * @return 实例行分页结果
     */
    public PageResult<Map<String, Object>> page(long tenantId, String status, String keyword, int page, int size) {
        String keywordFilter = keyword == null || keyword.isBlank() ? null : "%" + keyword.trim() + "%";
        String statusFilter = status == null || status.isBlank() ? null : status;
        long total = mapper.countInstances(tenantId, statusFilter, keywordFilter);
        long offset = (long) (page - 1) * size;
        List<InstancePo> rows = mapper.selectInstances(tenantId, statusFilter, keywordFilter, size, offset);
        List<Map<String, Object>> items = new ArrayList<>(rows.size());
        for (InstancePo row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("business_type", row.businessType);
            item.put("business_key", row.businessKey);
            item.put("business_title", row.businessTitle);
            item.put("model_key", row.modelKey);
            item.put("definition_id", row.definitionId);
            item.put("definition_version", row.definitionVersion);
            item.put("process_instance_id", row.processInstanceId);
            item.put("start_user_id", row.startUserId);
            item.put("start_user_name", row.startUserName);
            item.put("status", row.status);
            item.put("status_reason", row.statusReason);
            item.put("start_time", row.startTime);
            item.put("end_time", row.endTime);
            item.put("finish_action", row.finishAction);
            items.add(item);
        }
        return PageResult.of(items, total, page, size);
    }

    /**
     * 统计租户内运行中与已挂起的实例数量。
     *
     * @param tenantId 可信租户 ID
     * @return 活跃实例数
     */
    public long countActive(long tenantId) {
        return mapper.countActive(tenantId);
    }
}
