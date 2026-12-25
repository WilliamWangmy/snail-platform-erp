package com.snail.platform.hrm.api.event.position;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import com.snail.platform.hrm.api.enums.common.EnableStatus;
import java.util.Map;

/**
 * 岗位目录事件快照；不携带员工任职数据。
 *
 * @param positionId 岗位主键
 * @param orgId 所属组织 ID
 * @param code 稳定岗位编码
 * @param status 启停用状态
 * @param sortOrder 组织内排序号
 * @param version 岗位行乐观锁版本
 * @param names 已维护的官方名称映射（locale → name）
 */
public record PositionSnapshot(
        @JsonSerialize(using = ToStringSerializer.class) Long positionId,
        @JsonSerialize(using = ToStringSerializer.class) Long orgId,
        String code,
        EnableStatus status,
        int sortOrder,
        int version,
        Map<String, String> names) {

    /**
     * 冻结名称映射，保证事件载荷不可变。
     */
    public PositionSnapshot {
        names = names == null ? Map.of() : Map.copyOf(names);
    }
}
