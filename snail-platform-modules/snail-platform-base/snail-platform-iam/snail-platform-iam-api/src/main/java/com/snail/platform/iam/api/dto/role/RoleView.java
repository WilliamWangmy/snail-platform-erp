package com.snail.platform.iam.api.dto.role;

import com.snail.platform.iam.api.enums.DataScopeType;
import java.time.Instant;

/**
 * 角色视图；dataScopeDefault 仅是创建角色时的默认范围，实际判定以数据权限规则为准。
 *
 * @param id 角色 ID
 * @param tenantId 租户 ID
 * @param code 角色编码，租户内唯一且不可变
 * @param name 显示名
 * @param dataScopeDefault 默认数据范围类型
 * @param status 启停用状态（ENABLED/DISABLED）
 * @param version 乐观锁版本
 * @param createTime 创建时间，UTC
 */
public record RoleView(
        Long id,
        Long tenantId,
        String code,
        String name,
        DataScopeType dataScopeDefault,
        String status,
        Integer version,
        Instant createTime) {
}
