package com.snail.platform.hrm.api.event.organization;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import com.snail.platform.hrm.api.enums.common.EnableStatus;
import com.snail.platform.hrm.api.enums.organization.OrganizationType;
import java.util.Map;

/**
 * 组织目录事件快照；不携带员工敏感资料。
 *
 * @param organizationId 组织主键
 * @param code 稳定组织编码
 * @param parentId 当前上级组织 ID，根为空
 * @param orgType 组织类型
 * @param status 启停用状态
 * @param sortOrder 同级排序号
 * @param version 组织行乐观锁版本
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
        Map<String, String> names) {

    /**
     * 冻结名称映射，避免事件载荷被后续修改。
     */
    public OrganizationSnapshot {
        names = names == null ? Map.of() : Map.copyOf(names);
    }
}
