package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalAdminDefinitionMapper;
import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalAdminDefinitionMapper.DefinitionRow;
import com.snail.erp.approval.infrastructure.persistence.po.DefinitionPo;
import com.snail.platform.framework.core.response.PageResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 审批管理端流程定义仓储；封装 Mapper 调用并保持历史接口的 snake_case 行结构。
 */
@Component
public class ApprovalAdminDefinitionRepository {

    /** 流程定义 Mapper 代理。 */
    private final ApprovalAdminDefinitionMapper mapper;

    public ApprovalAdminDefinitionRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalAdminDefinitionMapper.class);
    }

    /**
     * 分页查询租户内流程定义。
     *
     * @param tenantId 可信租户 ID
     * @param keyword 原始关键字，空白视为不过滤
     * @param status 状态筛选，空白视为不过滤
     * @param page 已规整页码
     * @param size 已规整每页条数
     * @return 定义行分页结果，行键保持旧接口 snake_case
     */
    public PageResult<Map<String, Object>> page(long tenantId, String keyword, String status, int page, int size) {
        String keywordFilter = keyword == null || keyword.isBlank() ? null : "%" + keyword.trim() + "%";
        String statusFilter = status == null || status.isBlank() ? null : status;
        long total = mapper.countDefinitions(tenantId, keywordFilter, statusFilter);
        long offset = (long) (page - 1) * size;
        List<DefinitionRow> rows = mapper.selectDefinitions(tenantId, keywordFilter, statusFilter, size, offset);
        List<Map<String, Object>> items = new ArrayList<>(rows.size());
        for (DefinitionRow row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("model_id", row.modelId);
            item.put("model_key", row.modelKey);
            item.put("name", row.name);
            item.put("process_definition_id", row.processDefinitionId);
            item.put("version_no", row.versionNo);
            item.put("status", row.status);
            item.put("published_by", row.publishedBy);
            item.put("published_at", row.publishedAt);
            item.put("created_at", row.createdAt);
            items.add(item);
        }
        return PageResult.of(items, total, page, size);
    }

    /**
     * 按主键与租户查询流程定义。
     *
     * @param tenantId 可信租户 ID
     * @param id 定义主键
     * @return 定义或 null
     */
    public DefinitionPo findDefinition(long tenantId, long id) {
        return mapper.selectByIdAndTenant(tenantId, id);
    }

    /**
     * 按主键与租户更新流程定义状态。
     *
     * @param tenantId 可信租户 ID
     * @param id 定义主键
     * @param status 目标状态
     * @return 更新行数
     */
    public int updateStatus(long tenantId, long id, String status) {
        return mapper.updateStatus(tenantId, id, status);
    }
}
