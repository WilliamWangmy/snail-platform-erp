package com.snail.platform.hrm.api.dto.position;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import com.snail.platform.hrm.api.enums.common.EnableStatus;

/**
 * 岗位列表摘要。
 *
 * @param id 岗位 ID
 * @param orgId 所属组织 ID
 * @param orgName 所属组织按 Locale 解析后的名称
 * @param code 岗位编码
 * @param status 状态
 * @param sortOrder 组织内排序号
 * @param displayName 岗位显示名称
 * @param version 行版本
 */
public record PositionSummary(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long orgId,
        String orgName,
        String code,
        EnableStatus status,
        int sortOrder,
        String displayName,
        int version) {
}
