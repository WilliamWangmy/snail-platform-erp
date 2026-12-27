package com.snail.platform.iam.api.dto.menu;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 菜单更新请求；code 不可变，类型与字段联动校验在应用层执行。
 *
 * @param name 菜单显示名，可空表示不更新
 * @param parentId 父菜单 ID，可空表示不更新
 * @param path 前端路由路径，可空表示不更新
 * @param component 前端组件标识，可空表示不更新
 * @param icon 图标标识，可空表示不更新
 * @param permissionCode 绑定权限码，可空表示不更新
 * @param sortOrder 同级排序号，可空表示不更新
 * @param visible 是否菜单栏可见，可空表示不更新
 * @param status 状态 ENABLED/DISABLED，可空表示不更新
 * @param version 乐观锁版本号
 */
public record MenuUpdateRequest(
        @Size(min = 1, max = 128) String name,
        Long parentId,
        @Size(max = 255) String path,
        @Size(max = 255) String component,
        @Size(max = 64) String icon,
        @Size(max = 128) String permissionCode,
        @Min(0) @Max(9999) Integer sortOrder,
        Boolean visible,
        @Pattern(regexp = "ENABLED|DISABLED", message = "status must be ENABLED or DISABLED")
        String status,
        @NotNull Integer version) {
}
