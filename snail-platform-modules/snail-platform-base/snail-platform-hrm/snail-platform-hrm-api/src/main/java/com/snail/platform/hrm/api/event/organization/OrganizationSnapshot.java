package com.snail.platform.hrm.api.event.organization;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import com.snail.platform.hrm.api.enums.common.EnableStatus;
import com.snail.platform.hrm.api.enums.organization.OrganizationType;
import java.util.Map;

/**
 * 组织目录事件快照；不携带员工敏感资料。
 *
 * <p>legalEntityId 与 materializedPath 由生产方在发布时按组织树现值计算，
 * 供 IAM 组织快照投影直接落库，消费方无需回查生产方组织树。</p>
 *
 * @param organizationId 组织主键
 * @param code 稳定组织编码
 * @param parentId 当前上级组织 ID，根为空
 * @param orgType 组织类型
 * @param status 启停用状态
 * @param sortOrder 同级排序号
 * @param version 组织行乐观锁版本
 * @param legalEntityId 所属法人组织 ID（自身或最近 LEGAL_ENTITY 祖先），租户根非法人时为空
 * @param materializedPath 物化路径，形如 /1/5/12/（含自身），供部门子树前缀匹配
 * @param names 已维护的官方名称映射（locale → name）
 */
public record OrganizationSnapshot(
        @JsonSerialize(using = ToStringSerializer.class) Long organizationId,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long parentId,
        OrganizationType orgType,
        EnableStatus status,
        int sortOrder,
        int version,
        @JsonSerialize(using = ToStringSerializer.class) Long legalEntityId,
        String materializedPath,
        Map<String, String> names) {

    /**
     * 冻结名称映射，避免事件载荷被后续修改。
     */
    public OrganizationSnapshot {
        names = names == null ? Map.of() : Map.copyOf(names);
    }
}
