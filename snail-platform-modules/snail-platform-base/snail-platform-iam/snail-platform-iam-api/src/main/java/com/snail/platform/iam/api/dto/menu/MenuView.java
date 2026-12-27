package com.snail.platform.iam.api.dto.menu;

import java.time.Instant;

/**
 * 菜单视图；管理端树节点与详情共用。
 *
 * @param id 菜单 ID
 * @param code 菜单编码
 * @param parentId 父菜单 ID
 * @param name 显示名
 * @param menuType 类型 DIRECTORY/MENU/BUTTON
 * @param path 前端路由路径
 * @param component 前端组件标识
 * @param icon 图标标识
 * @param permissionCode 绑定权限码
 * @param sortOrder 同级排序号
 * @param visible 是否菜单栏可见
 * @param status 状态
 * @param version 乐观锁版本号
 * @param updateTime 最后更新时间
 */
public record MenuView(
        long id,
        String code,
        Long parentId,
        String name,
        String menuType,
        String path,
        String component,
        String icon,
        String permissionCode,
        int sortOrder,
        boolean visible,
        String status,
        int version,
        Instant updateTime) {
}
