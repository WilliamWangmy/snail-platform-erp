package com.snail.platform.iam.api.dto.menu;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * 角色-菜单全量覆盖请求；与角色-权限覆盖同构（乐观锁 + 全量替换）。
 *
 * @param version 角色乐观锁版本号
 * @param menuIds 授权菜单 ID 全集
 */
public record RoleMenusRequest(
        @NotNull Integer version,
        @NotEmpty List<Long> menuIds) {
}
