package com.snail.erp.approval.api.spi;

import java.util.List;
import java.util.Map;

/** 组织目录端口，租户隔离由宿主实现保证。 */
public interface ApprovalDirectoryPort {

    /** 按关键字检索用户。 */
    List<Map<String, Object>> searchUsers(String keyword, int limit);

    /** 查询角色。 */
    List<Map<String, Object>> roles();

    /** 查询组织负责人。 */
    List<Map<String, Object>> orgLeaders(String keyword);

    /**
     * 查询账号当前有效的角色组 ID，用于解析 BPMN candidateGroups。
     * 默认返回空集合，宿主可覆盖以对接自身权限模型。
     */
    default List<String> userGroupIds(String userId) {
        return List.of();
    }

    /**
     * 解析角色组当前有效成员的用户 ID，用于节点抄送等系统侧收件人解析。
     * 默认返回空集合，宿主可覆盖以对接自身组织权限模型。
     */
    default List<String> groupMembers(List<String> groupIds) {
        return List.of();
    }
}
