package com.snail.platform.iam.api.dto.permission;

import java.time.Instant;

/**
 * 权限码视图；status=DISABLED 的码不再进入令牌 permissions 组装。
 *
 * @param permissionCode 全域唯一权限码
 * @param description 用途说明
 * @param status 启停状态（ENABLED/DISABLED）
 * @param createTime 注册时间，UTC
 */
public record PermissionView(
        String permissionCode,
        String description,
        String status,
        Instant createTime) {
}
