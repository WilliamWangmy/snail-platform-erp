package com.snail.platform.iam.api.dto.menu;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 菜单创建请求；类型与字段联动校验在应用层执行（详细设计 §3.2）。
 *
 * @param code 菜单编码，平台内唯一且创建后不可变
 * @param parentId 父菜单 ID，根节点为空
 * @param name 菜单显示名
 * @param menuType 菜单类型：DIRECTORY/MENU/BUTTON
 * @param path 前端路由路径；DIRECTORY/MENU 必填
 * @param component 前端组件标识；MENU 必填
 * @param icon 图标标识，可空
 * @param permissionCode 绑定权限码；DIRECTORY 为空，MENU/BUTTON 必填
 * @param sortOrder 同级排序号，升序
 * @param visible 是否菜单栏可见
 */
public record MenuCreateRequest(
        @NotBlank @Size(max = 64)
        @Pattern(regexp = "[A-Za-z0-9._-]+", message = "code allows letters, digits, dot, underscore, hyphen")
        String code,
        Long parentId,
        @NotBlank @Size(min = 1, max = 128) String name,
        @NotBlank @Pattern(regexp = "DIRECTORY|MENU|BUTTON", message = "menuType must be DIRECTORY, MENU or BUTTON")
        String menuType,
        @Size(max = 255) String path,
        @Size(max = 255) String component,
        @Size(max = 64) String icon,
        @Size(max = 128) String permissionCode,
        @NotNull @Min(0) @Max(9999) Integer sortOrder,
        @NotNull Boolean visible) {
}
