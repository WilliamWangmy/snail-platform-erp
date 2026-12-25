package com.snail.platform.hrm.api.dto.position;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import com.snail.platform.hrm.api.enums.common.EnableStatus;
import java.time.Instant;
import java.util.Map;

/**
 * 岗位管理详情。
 *
 * @param id 岗位 ID
 * @param orgId 所属组织 ID
 * @param orgName 所属组织显示名称
 * @param code 岗位编码
 * @param status 状态
 * @param sortOrder 排序号
 * @param version 行版本
 * @param names 全部官方名称映射
 * @param displayName 按当前 Locale 解析的显示名称
 * @param creatorId 创建人 ID
 * @param creatorName 创建人姓名快照
 * @param createTime 创建时间
 * @param updaterId 更新人 ID
 * @param updateTime 更新时间
 */
public record PositionView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @JsonSerialize(using = ToStringSerializer.class) Long orgId,
        String orgName,
        String code,
        EnableStatus status,
        int sortOrder,
        int version,
        Map<String, String> names,
        String displayName,
        @JsonSerialize(using = ToStringSerializer.class) Long creatorId,
        String creatorName,
        Instant createTime,
        @JsonSerialize(using = ToStringSerializer.class) Long updaterId,
        Instant updateTime) {

    /**
     * 冻结名称映射。
     */
    public PositionView {
        names = names == null ? Map.of() : Map.copyOf(names);
    }
}
