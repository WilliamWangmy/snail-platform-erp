package com.snail.platform.hrm.api.dto.organization;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import com.snail.platform.hrm.api.enums.common.EnableStatus;
import com.snail.platform.hrm.api.enums.organization.OrganizationType;
import java.time.Instant;
import java.util.Map;

/**
 * 组织管理详情。
 *
 * @param id 组织 ID
 * @param code 组织编码
 * @param parentId 上级组织 ID
 * @param orgType 组织类型
 * @param status 状态
 * @param sortOrder 排序号
 * @param version 行版本
 * @param names 全部官方名称映射
 * @param displayName 按当前 Locale 解析的显示名称
 * @param creatorId 创建人 ID
 * @param creatorName 创建人姓名快照
 * @param createTime 创建时间（UTC）
 * @param updaterId 更新人 ID
 * @param updateTime 更新时间（UTC）
 */
public record OrganizationView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String code,
        @JsonSerialize(using = ToStringSerializer.class) Long parentId,
        OrganizationType orgType,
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
    public OrganizationView {
        names = names == null ? Map.of() : Map.copyOf(names);
    }
}
