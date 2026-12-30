package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalSmallDirectoryMapper;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalDirectoryAccountNameRow;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalDirectoryOrgRow;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalDirectoryRoleRow;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalDirectoryUserRow;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/** 审批目录同库 IAM 快照仓储：Map 键保持 IAM 原始列名。 */
@Repository
public class ApprovalDirectoryRepository {

    private final ApprovalSmallDirectoryMapper mapper;

    public ApprovalDirectoryRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalSmallDirectoryMapper.class);
    }

    /** 查询当前租户启用账号。 */
    public List<Map<String, Object>> searchUsers(long tenantId, String keyword, int limit) {
        String keywordPattern = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        List<ApprovalDirectoryUserRow> rows = mapper.searchUsers(tenantId, keywordPattern, limit);
        List<Map<String, Object>> result = new ArrayList<>(rows.size());
        for (ApprovalDirectoryUserRow row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("username", row.username);
            item.put("display_name", row.displayName);
            item.put("employee_no", row.employeeNo);
            item.put("email", row.email);
            item.put("mobile", row.mobile);
            result.add(item);
        }
        return result;
    }

    /** 查询当前租户启用角色。 */
    public List<Map<String, Object>> roles(long tenantId) {
        List<ApprovalDirectoryRoleRow> rows = mapper.selectRoles(tenantId);
        List<Map<String, Object>> result = new ArrayList<>(rows.size());
        for (ApprovalDirectoryRoleRow row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("code", row.code);
            item.put("name", row.name);
            item.put("role_type", row.roleType);
            item.put("status", row.status);
            result.add(item);
        }
        return result;
    }

    /** 查询当前租户组织快照。 */
    public List<Map<String, Object>> orgLeaders(long tenantId, String keyword) {
        String keywordPattern = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        List<ApprovalDirectoryOrgRow> rows = mapper.selectOrgLeaders(tenantId, keywordPattern);
        List<Map<String, Object>> result = new ArrayList<>(rows.size());
        for (ApprovalDirectoryOrgRow row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("org_id", row.orgId);
            item.put("parent_org_id", row.parentOrgId);
            item.put("org_type", row.orgType);
            item.put("code", row.code);
            item.put("org_name", row.orgName);
            item.put("materialized_path", row.materializedPath);
            result.add(item);
        }
        return result;
    }

    /** 查询账号在有效期内且已启用的角色组 ID。 */
    public List<String> userGroupIds(long tenantId, String userId) {
        List<String> rows = mapper.selectUserGroupIds(tenantId, userId);
        return rows == null ? new ArrayList<>() : new ArrayList<>(rows);
    }

    /** 展开角色组下的启用账号 ID。 */
    public List<String> groupMemberIds(long tenantId, List<String> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            return new ArrayList<>();
        }
        List<String> rows = mapper.selectGroupMemberIds(tenantId, groupIds);
        return rows == null ? new ArrayList<>() : new ArrayList<>(rows);
    }

    /** 批量查询账号展示名，忽略空白展示名。 */
    public Map<String, String> accountNames(long tenantId, Collection<String> userIds) {
        Map<String, String> result = new LinkedHashMap<>();
        if (userIds == null || userIds.isEmpty()) {
            return result;
        }
        List<ApprovalDirectoryAccountNameRow> rows = mapper.selectAccountNames(tenantId, new ArrayList<>(userIds));
        if (rows == null) {
            return result;
        }
        for (ApprovalDirectoryAccountNameRow row : rows) {
            if (row.name != null && !row.name.isBlank()) {
                result.put(row.id, row.name);
            }
        }
        return result;
    }
}
