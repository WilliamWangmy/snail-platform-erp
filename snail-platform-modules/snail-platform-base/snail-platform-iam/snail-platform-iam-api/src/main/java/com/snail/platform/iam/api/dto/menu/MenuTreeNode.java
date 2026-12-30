package com.snail.platform.iam.api.dto.menu;

import java.util.ArrayList;
import java.util.List;

/**
 * 菜单树节点；管理端全量树与我的菜单树共用结构。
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
 * @param version 乐观锁版本号，供管理端编辑提交 PATCH 使用
 * @param children 子节点，按 sort_order 升序
 */
public record MenuTreeNode(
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
        List<MenuTreeNode> children) {

    /**
     * 创建可变子节点列表的树节点，供组树时逐级挂载。
     *
     * @return 携带空子列表的树节点
     */
    public static MenuTreeNode emptyChildren(MenuView view) {
        return new MenuTreeNode(view.id(), view.code(), view.parentId(), view.name(), view.menuType(),
                view.path(), view.component(), view.icon(), view.permissionCode(),
                view.sortOrder(), view.visible(), view.status(), view.version(), new ArrayList<>());
    }

    /**
     * 附加子节点。
     *
     * @param child 子树节点
     */
    public void addChild(MenuTreeNode child) {
        this.children.add(child);
    }
}
