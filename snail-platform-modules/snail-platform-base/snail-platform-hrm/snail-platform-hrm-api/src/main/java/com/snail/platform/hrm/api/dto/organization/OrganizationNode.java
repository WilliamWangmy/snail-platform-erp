package com.snail.platform.hrm.api.dto.organization;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import com.snail.platform.hrm.api.enums.common.EnableStatus;
import com.snail.platform.hrm.api.enums.organization.OrganizationType;
import java.util.List;

/**
 * 组织树节点快照；children 只包含当前结果集中可见的下级节点。
 *
 * @param id 组织 ID
 * @param code 组织编码
 * @param parentId 上级组织 ID，根为 null
 * @param orgType 组织类型
 * @param status 启停用状态
 * @param sortOrder 同级排序号
 * @param version 行版本
 * @param displayName 按请求 Locale 回退后的显示名称
 * @param children 子节点列表
 */
public record OrganizationNode(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long parentId,
        OrganizationType orgType,
        EnableStatus status,
        int sortOrder,
        int version,
        String displayName,
        List<OrganizationNode> children) {

    /**
     * 冻结子节点列表。
     */
    public OrganizationNode {
        children = children == null ? List.of() : List.copyOf(children);
    }
}
