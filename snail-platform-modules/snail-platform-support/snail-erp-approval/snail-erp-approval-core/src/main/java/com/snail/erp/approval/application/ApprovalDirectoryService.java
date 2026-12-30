package com.snail.erp.approval.application;

import com.snail.erp.approval.api.spi.ApprovalDirectoryPort;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 审批选人、角色与组织负责人目录服务。
 *
 * <p>优先使用宿主提供的 {@link ApprovalDirectoryPort}；未提供时回退到同库 IAM 快照表，
 * 这样审批模块在独立部署且未装配 IAM 时仍保持可插拔。</p>
 */
@Service
public class ApprovalDirectoryService {

    private final ApprovalJdbc db;
    private final ObjectProvider<ApprovalDirectoryPort> directoryPort;

    public ApprovalDirectoryService(ApprovalJdbc db, ObjectProvider<ApprovalDirectoryPort> directoryPort) {
        this.db = db;
        this.directoryPort = directoryPort;
    }

    /** 按关键字查询可选用户。 */
    public List<Map<String, Object>> searchUsers(String keyword, int limit) {
        db.requirePermission("erp:approval:task:read");
        ApprovalDirectoryPort port = directoryPort.getIfAvailable();
        if (port != null) {
            return port.searchUsers(keyword, limit);
        }
        int max = Math.min(Math.max(limit, 1), 100);
        String like = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return db.jdbc().query(
                "SELECT id, username, display_name, employee_no, email, mobile"
                        + " FROM snail_platform_iam.iam_account"
                        + " WHERE tenant_id = ? AND deleted = 0 AND status = 'ACTIVE'"
                        + " AND (username LIKE ? OR display_name LIKE ? OR employee_no LIKE ?)"
                        + " ORDER BY display_name LIMIT ?",
                (rs, n) -> ApprovalRows.map(rs, n), db.tenantId(), like, like, like, max);
    }

    /** 查询当前租户可用角色。 */
    public List<Map<String, Object>> roles() {
        db.requirePermission("erp:approval:task:read");
        ApprovalDirectoryPort port = directoryPort.getIfAvailable();
        if (port != null) {
            return port.roles();
        }
        return db.jdbc().query(
                "SELECT id, code, name, role_type, status FROM snail_platform_iam.iam_role"
                        + " WHERE tenant_id = ? AND status = 'ACTIVE' ORDER BY name",
                (rs, n) -> ApprovalRows.map(rs, n), db.tenantId());
    }

    /** 按组织关键字查询组织及其负责人信息（无负责人映射时返回组织节点）。 */
    public List<Map<String, Object>> orgLeaders(String keyword) {
        db.requirePermission("erp:approval:task:read");
        ApprovalDirectoryPort port = directoryPort.getIfAvailable();
        if (port != null) {
            return port.orgLeaders(keyword);
        }
        String like = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return db.jdbc().query(
                "SELECT org_id, parent_org_id, org_type, code, org_name, materialized_path"
                        + " FROM snail_platform_iam.iam_org_snapshot"
                        + " WHERE tenant_id = ? AND deleted = 0 AND status = 'ENABLED'"
                        + " AND (org_name LIKE ? OR code LIKE ?) ORDER BY materialized_path LIMIT 100",
                (rs, n) -> ApprovalRows.map(rs, n), db.tenantId(), like, like);
    }

    /** 当前账号的有效角色组 ID；宿主端口未返回时回退到同库 IAM 账号角色关系。 */
    public List<String> userGroupIds(String userId) {
        ApprovalDirectoryPort port = directoryPort.getIfAvailable();
        if (port != null) {
            List<String> fromPort = port.userGroupIds(userId);
            if (fromPort != null && !fromPort.isEmpty()) {
                return fromPort;
            }
        }
        try {
            return new ArrayList<>(db.jdbc().queryForList(
                    "SELECT DISTINCT ar.role_id FROM snail_platform_iam.iam_account_role ar"
                            + " WHERE ar.tenant_id = ? AND ar.account_id = ? AND ar.status = 'ACTIVE' AND ar.deleted = 0"
                            + " AND (ar.valid_from IS NULL OR ar.valid_from <= CURRENT_TIMESTAMP)"
                            + " AND (ar.valid_to IS NULL OR ar.valid_to >= CURRENT_TIMESTAMP)",
                    String.class, db.tenantId(), userId));
        } catch (DataAccessException ex) {
            // 独立部署且无 IAM 同库快照时，候选组由宿主 ApprovalDirectoryPort 提供。
            return List.of();
        }
    }

    /**
     * 解析节点抄送接收人：用户 ID 直接保留，角色组按当前有效成员展开；
     * 返回 用户 ID → 展示名（目录不可用时展示名回退为 ID）。
     */
    public Map<String, String> resolveRecipients(List<String> userIds, List<String> groupIds) {
        Set<String> ids = new LinkedHashSet<>();
        addAllClean(ids, userIds);
        List<String> groups = new ArrayList<>();
        for (String group : groupIds == null ? List.<String>of() : groupIds) {
            if (group != null && !group.isBlank() && !groups.contains(group.trim())) {
                groups.add(group.trim());
            }
        }
        if (!groups.isEmpty()) {
            List<String> fromPort = List.of();
            ApprovalDirectoryPort port = directoryPort.getIfAvailable();
            if (port != null) {
                try {
                    List<String> values = port.groupMembers(groups);
                    if (values != null) {
                        fromPort = values;
                    }
                } catch (RuntimeException ex) {
                    // 目录端口失败时继续尝试同库快照，不影响审批主流程。
                    fromPort = List.of();
                }
            }
            addAllClean(ids, fromPort);
            if (fromPort.isEmpty()) {
                String placeholders = String.join(",", java.util.Collections.nCopies(groups.size(), "?"));
                List<Object> args = new ArrayList<>();
                args.add(db.tenantId());
                args.addAll(groups);
                try {
                    ids.addAll(db.jdbc().queryForList(
                            "SELECT DISTINCT CAST(ar.account_id AS CHAR) FROM snail_platform_iam.iam_account_role ar"
                                    + " JOIN snail_platform_iam.iam_account a ON a.id = ar.account_id AND a.tenant_id = ar.tenant_id"
                                    + " WHERE ar.tenant_id = ? AND ar.role_id IN (" + placeholders + ")"
                                    + " AND ar.status = 'ACTIVE' AND ar.deleted = 0 AND a.deleted = 0 AND a.status = 'ACTIVE'",
                            String.class, args.toArray()));
                } catch (DataAccessException ex) {
                    // 独立部署无同库 IAM 快照时，须由宿主 ApprovalDirectoryPort.groupMembers 提供成员。
                }
            }
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (String id : ids) {
            result.put(id, id);
        }
        if (!ids.isEmpty()) {
            String placeholders = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
            List<Object> args = new ArrayList<>();
            args.add(db.tenantId());
            args.addAll(ids);
            try {
                db.jdbc().query(
                        "SELECT CAST(id AS CHAR) AS id, display_name AS name"
                                + " FROM snail_platform_iam.iam_account WHERE tenant_id = ? AND id IN (" + placeholders + ")",
                        rs -> {
                            String id = rs.getString("id");
                            String name = rs.getString("name");
                            if (name != null && !name.isBlank()) {
                                result.put(id, name);
                            }
                        }, args.toArray());
            } catch (DataAccessException ex) {
                // 展示名回退为用户 ID。
            }
        }
        return result;
    }

    private static void addAllClean(Set<String> target, List<String> values) {
        for (String value : values == null ? List.<String>of() : values) {
            if (value != null && !value.isBlank()) {
                target.add(value.trim());
            }
        }
    }
}
