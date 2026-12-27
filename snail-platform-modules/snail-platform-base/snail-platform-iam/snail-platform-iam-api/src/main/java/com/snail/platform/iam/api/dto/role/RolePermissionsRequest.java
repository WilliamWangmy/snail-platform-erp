package com.snail.platform.iam.api.dto.role;

import com.snail.platform.iam.api.enums.DataScopeType;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 角色权限全量覆盖请求；PUT 语义，整体覆盖角色当前权限码集合并触发权限变更事件。
 *
 * @param version 角色乐观锁版本
 * @param permissionCodes 全量权限码集合；空集表示清空角色权限（允许）
 */
public record RolePermissionsRequest(
        @NotNull Integer version,
        @NotEmpty List<String> permissionCodes) {
}
