package com.snail.platform.iam.application.menu;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.iam.api.dto.menu.MenuCreateRequest;
import com.snail.platform.iam.api.dto.menu.MenuTreeNode;
import com.snail.platform.iam.api.dto.menu.MenuUpdateRequest;
import com.snail.platform.iam.api.dto.menu.MenuView;
import com.snail.platform.iam.api.dto.menu.RoleMenusRequest;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.application.audit.IamAuditJson;
import com.snail.platform.iam.application.permission.IamPermissionAssembler;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.config.IamTransactions;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.menu.MenuMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.menu.MenuRoleMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.RoleMapper;
import com.snail.platform.iam.infrastructure.persistence.po.menu.MenuPo;
import com.snail.platform.iam.infrastructure.persistence.po.menu.MenuRolePo;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePo;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 菜单应用服务：菜单 CRUD、管理端树、我的菜单树与角色-菜单授权（详细设计 §4/§5）。
 *
 * <p>菜单主档为平台级表（退出租户拦截器），角色-菜单授权为租户级行；写操作均落审计。</p>
 */
@Component
public class MenuApplicationService {

    /** 菜单类型：目录。 */
    private static final String TYPE_DIRECTORY = "DIRECTORY";
    /** 菜单类型：页面。 */
    private static final String TYPE_MENU = "MENU";
    /** 菜单类型：按钮。 */
    private static final String TYPE_BUTTON = "BUTTON";

    /** 模块级 Mapper 获取入口。 */
    private final IamPersistence persistence;
    /** 可信租户上下文，角色-菜单授权取租户 ID 用。 */
    private final IamTenantContext tenantContext;
    /** 事务模板。 */
    private final IamTransactions transactions;
    /** 审计写入器。 */
    private final IamAuditWriter audit;
    /** 权限组装器，菜单绑定权限码的注册校验用。 */
    private final IamPermissionAssembler permissionAssembler;
    /** 只读安全上下文门面，取操作者审计用。 */
    private final ObjectProvider<SecurityContextFacade> securityContextProvider;

    /**
     * 创建菜单应用服务。
     *
     * @param persistence 模块级 Mapper 获取入口
     * @param tenantContext 可信租户上下文
     * @param transactions 事务模板
     * @param audit 审计写入器
     * @param permissionAssembler 权限组装器
     * @param securityContextProvider 安全上下文门面提供者
     */
    public MenuApplicationService(IamPersistence persistence,
                                  IamTenantContext tenantContext,
                                  IamTransactions transactions,
                                  IamAuditWriter audit,
                                  IamPermissionAssembler permissionAssembler,
                                  ObjectProvider<SecurityContextFacade> securityContextProvider) {
        this.persistence = persistence;
        this.tenantContext = tenantContext;
        this.transactions = transactions;
        this.audit = audit;
        this.permissionAssembler = permissionAssembler;
        this.securityContextProvider = securityContextProvider;
    }

    /**
     * 管理端全量菜单树：含停用节点，同级按 sort_order 升序。
     *
     * @return 根节点清单
     */
    public List<MenuTreeNode> tree() {
        List<MenuPo> all = menuMapper().selectList(null);
        return buildTree(all.stream().map(this::toView).toList());
    }

    /**
     * 当前用户菜单树：按权限码过滤叶子并保留祖先主干（详细设计 §4.2）。
     *
     * @param permissions 当前主体权限码全集
     * @return 可见树节点清单
     */
    public List<MenuTreeNode> myTree(Set<String> permissions) {
        List<MenuPo> all = menuMapper().selectList(new LambdaQueryWrapper<MenuPo>()
                .eq(MenuPo::getStatus, "ENABLED"));
        List<MenuView> views = all.stream().map(this::toView).toList();
        // 叶子过滤：仅保留绑定主体权限码的 MENU/BUTTON；目录由主干上溯反向带入（空目录不出现）
        Map<Long, MenuView> kept = new LinkedHashMap<>();
        for (MenuView view : views) {
            if (!TYPE_DIRECTORY.equals(view.menuType())
                    && view.permissionCode() != null && permissions.contains(view.permissionCode())) {
                kept.put(view.id(), view);
            }
        }
        // 主干上溯：保留节点的全部祖先一并保留，祖先缺失（脏数据）时跳过
        Map<Long, MenuView> byId = new HashMap<>();
        for (MenuView view : views) {
            byId.put(view.id(), view);
        }
        Deque<Long> stack = new ArrayDeque<>();
        for (Long id : kept.keySet()) {
            stack.push(id);
        }
        while (!stack.isEmpty()) {
            Long id = stack.pop();
            MenuView view = byId.get(id);
            Long parentId = view == null ? null : view.parentId();
            if (parentId != null && !kept.containsKey(parentId) && byId.containsKey(parentId)) {
                MenuView parent = byId.get(parentId);
                boolean directory = TYPE_DIRECTORY.equals(parent.menuType());
                boolean permitted = parent.permissionCode() != null && permissions.contains(parent.permissionCode());
                // 仅允许无权限码的目录作为主干；未授权的 MENU/BUTTON 祖先不进入结果，避免泄露其信息。
                if (directory || permitted) {
                    kept.put(parentId, parent);
                    stack.push(parentId);
                }
            }
        }
        return buildTree(new ArrayList<>(kept.values()));
    }

    /**
     * 创建菜单；校验类型-字段联动、编码唯一与权限码注册。
     *
     * @param request 创建请求
     * @return 菜单视图
     */
    public MenuView create(MenuCreateRequest request) {
        validateTypeFields(request.menuType(), request.path(), request.component(), request.permissionCode());
        if (request.parentId() != null) {
            requireMenu(request.parentId());
        }
        MenuPo po = transactions.execute(() -> {
            Long dup = menuMapper().selectCount(new LambdaQueryWrapper<MenuPo>()
                    .eq(MenuPo::getCode, request.code())
                    .eq(MenuPo::getDeleted, 0));
            if (dup != null && dup > 0) {
                throw new BizException(IamErrorCode.MENU_CODE_DUPLICATE);
            }
            MenuPo created = new MenuPo();
            created.setCode(request.code());
            created.setParentId(request.parentId());
            created.setName(request.name());
            created.setMenuType(request.menuType());
            created.setPath(request.path());
            created.setComponent(request.component());
            created.setIcon(request.icon());
            created.setPermissionCode(request.permissionCode());
            created.setSortOrder(request.sortOrder());
            created.setVisible(Boolean.TRUE.equals(request.visible()) ? 1 : 0);
            created.setStatus("ENABLED");
            created.setDeleted(0);
            created.setVersion(0);
            menuMapper().insert(created);
            audit.writePlatformEvent("MENU_CHANGE", operatorId(), operatorSubject(), "SUCCESS",
                    "{\"op\":\"create\",\"menuId\":" + created.getId() + ",\"code\":\""
                            + IamAuditJson.escape(request.code()) + "\",\"menuType\":\""
                            + IamAuditJson.escape(request.menuType()) + "\"}");
            return created;
        });
        return toView(po);
    }

    /**
     * 更新菜单；code 不可变，父节点变更须过环校验，乐观锁更新。
     *
     * @param id 菜单 ID
     * @param request 更新请求
     * @return 菜单视图
     */
    public MenuView update(long id, MenuUpdateRequest request) {
        return transactions.execute(() -> {
            MenuPo po = requireMenu(id);
            // 父节点变更：目标必须存在且为目录，且不得落在自身子树内（防环）
            if (request.parentId() != null && !request.parentId().equals(po.getParentId())) {
                MenuPo parent = requireMenu(request.parentId());
                if (!TYPE_DIRECTORY.equals(parent.getMenuType())) {
                    throw new BizException(IamErrorCode.REQUEST_INVALID);
                }
                if (isDescendant(id, request.parentId())) {
                    throw new BizException(IamErrorCode.MENU_CYCLIC_PARENT);
                }
                po.setParentId(request.parentId());
            }
            // 类型-字段联动：以合并后的字段集校验（menuType 创建后不可变）
            String path = request.path() != null ? request.path() : po.getPath();
            String component = request.component() != null ? request.component() : po.getComponent();
            String permissionCode = request.permissionCode() != null ? request.permissionCode() : po.getPermissionCode();
            validateTypeFields(po.getMenuType(), path, component, permissionCode);
            if (request.name() != null) {
                po.setName(request.name());
            }
            po.setPath(path);
            po.setComponent(component);
            po.setPermissionCode(permissionCode);
            if (request.icon() != null) {
                po.setIcon(request.icon());
            }
            if (request.sortOrder() != null) {
                po.setSortOrder(request.sortOrder());
            }
            if (request.visible() != null) {
                po.setVisible(Boolean.TRUE.equals(request.visible()) ? 1 : 0);
            }
            if (request.status() != null) {
                po.setStatus(request.status());
            }
            po.setVersion(request.version());
            if (menuMapper().updateById(po) == 0) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            audit.writePlatformEvent("MENU_CHANGE", operatorId(), operatorSubject(), "SUCCESS",
                    "{\"op\":\"update\",\"menuId\":" + id + ",\"code\":\""
                            + IamAuditJson.escape(po.getCode()) + "\"}");
            return toView(po);
        });
    }

    /**
     * 逻辑删除菜单；存在子节点或仍被角色授权引用时拒绝。
     *
     * @param id 菜单 ID
     * @param version 乐观锁版本号
     */
    public void delete(long id, Integer version) {
        transactions.execute(() -> {
            MenuPo po = requireMenu(id);
            Long children = menuMapper().selectCount(new LambdaQueryWrapper<MenuPo>()
                    .eq(MenuPo::getParentId, id));
            if (children != null && children > 0) {
                throw new BizException(IamErrorCode.MENU_HAS_CHILDREN);
            }
            Long granted = menuRoleMapper().selectCount(new LambdaQueryWrapper<MenuRolePo>()
                    .eq(MenuRolePo::getMenuId, id));
            if (granted != null && granted > 0) {
                throw new BizException(IamErrorCode.MENU_HAS_CHILDREN);
            }
            if (version == null || !version.equals(po.getVersion())) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            // 逻辑删除保留 deleted=1 的历史行，删除前先把 code 改写为含主键的墓碑值，
            // 释放 uk_menu_code，允许后续重建同编码菜单。
            String originalCode = po.getCode();
            po.setCode(tombstoneCode(originalCode, id));
            po.setVersion(version);
            if (menuMapper().updateById(po) == 0) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            menuMapper().deleteById(id);
            audit.writePlatformEvent("MENU_CHANGE", operatorId(), operatorSubject(), "SUCCESS",
                    "{\"op\":\"delete\",\"menuId\":" + id + ",\"code\":\""
                            + IamAuditJson.escape(originalCode) + "\"}");
            return null;
        });
    }

    /**
     * 全量覆盖角色-菜单授权：校验角色与菜单后清空重插，乐观锁防并发（详细设计 §3.2）。
     *
     * @param roleId 角色 ID
     * @param request 覆盖请求
     * @return 授权菜单数
     */
    public int grantRoleMenus(long roleId, RoleMenusRequest request) {
        long tenantId = tenantContext.requireTenantId();
        return transactions.execute(() -> {
            RolePo role = requireRole(tenantId, roleId);
            List<Long> menuIds = request.menuIds().stream().distinct().sorted().toList();
            // 全部菜单必须存在且启用；MENU/BUTTON 绑定的权限码不校验主体，授权即信任角色既有权限
            Map<Long, MenuPo> menus = new HashMap<>();
            for (Long menuId : menuIds) {
                menus.put(menuId, requireMenu(menuId));
            }
            menus.values().forEach(m -> {
                if (!"ENABLED".equals(m.getStatus())) {
                    throw new BizException(IamErrorCode.MENU_NOT_FOUND);
                }
            });
            role.setVersion(request.version());
            if (roleMapper().updateById(role) == 0) {
                throw new BizException(IamErrorCode.VERSION_CONFLICT);
            }
            Long revoked = menuRoleMapper().selectCount(new LambdaQueryWrapper<MenuRolePo>()
                    .eq(MenuRolePo::getTenantId, tenantId)
                    .eq(MenuRolePo::getRoleId, roleId));
            menuRoleMapper().delete(new LambdaQueryWrapper<MenuRolePo>()
                    .eq(MenuRolePo::getTenantId, tenantId)
                    .eq(MenuRolePo::getRoleId, roleId));
            for (Long menuId : menuIds) {
                MenuRolePo grant = new MenuRolePo();
                grant.setTenantId(tenantId);
                grant.setRoleId(roleId);
                grant.setMenuId(menuId);
                grant.setGranterId(operatorId() == null ? 0L : operatorId());
                grant.setGrantTime(Instant.now());
                menuRoleMapper().insert(grant);
            }
            audit.writeTenantEvent("ROLE_MENU_CHANGE", operatorId(), operatorSubject(), null, "SUCCESS",
                    "{\"roleId\":" + roleId + ",\"grantedCount\":" + menuIds.size()
                    + ",\"revokedCount\":" + (revoked == null ? 0 : revoked) + "}");
            return menuIds.size();
        });
    }

    /**
     * 加载菜单；不存在或已删除抛 404 语义错误。
     *
     * @param id 菜单 ID
     * @return 菜单 PO
     */
    private MenuPo requireMenu(long id) {
        MenuPo po = menuMapper().selectById(id);
        if (po == null) {
            throw new BizException(IamErrorCode.MENU_NOT_FOUND);
        }
        return po;
    }

    /**
     * 加载角色；不存在或跨租户不可见抛 404 语义错误。
     *
     * @param tenantId 租户 ID
     * @param roleId 角色 ID
     * @return 角色 PO
     */
    private RolePo requireRole(long tenantId, long roleId) {
        RolePo po = roleMapper().selectOne(new LambdaQueryWrapper<RolePo>()
                .eq(RolePo::getTenantId, tenantId)
                .eq(RolePo::getId, roleId));
        if (po == null) {
            throw new BizException(IamErrorCode.ROLE_NOT_FOUND);
        }
        return po;
    }

    /**
     * 判断 target 是否为 id 的子孙节点：从 target 沿父链上溯，命中 id 即成环。
     *
     * @param id 自身菜单 ID
     * @param target 待挂载的父节点 ID
     * @return true 表示 target 在自身子树内
     */
    private boolean isDescendant(long id, long target) {
        Long cursor = target;
        while (cursor != null) {
            if (cursor == id) {
                return true;
            }
            MenuPo po = menuMapper().selectById(cursor);
            cursor = po == null ? null : po.getParentId();
        }
        return false;
    }

    /**
     * 为逻辑删除的菜单生成不超过列宽的全局唯一墓碑编码。
     *
     * @param code 原菜单编码
     * @param id 菜单主键
     * @return 墓碑编码
     */
    private String tombstoneCode(String code, long id) {
        String suffix = "#del#" + id;
        int maxBase = 64 - suffix.length();
        String base = code.length() > maxBase ? code.substring(0, maxBase) : code;
        return base + suffix;
    }

    /**
     * 类型-字段联动校验（详细设计 §3.2 不变量 3）：DIRECTORY 无权限码，MENU/BUTTON 必绑注册权限码。
     *
     * @param menuType 菜单类型
     * @param path 路由路径
     * @param component 组件标识
     * @param permissionCode 权限码
     */
    private void validateTypeFields(String menuType, String path, String component, String permissionCode) {
        boolean hasCode = permissionCode != null && !permissionCode.isBlank();
        switch (menuType) {
            case TYPE_DIRECTORY -> {
                if (path == null || path.isBlank()) {
                    throw new BizException(IamErrorCode.REQUEST_INVALID);
                }
                if (hasCode || (component != null && !component.isBlank())) {
                    throw new BizException(IamErrorCode.REQUEST_INVALID);
                }
            }
            case TYPE_MENU -> {
                if (path == null || path.isBlank() || component == null || component.isBlank() || !hasCode) {
                    throw new BizException(IamErrorCode.REQUEST_INVALID);
                }
                permissionAssembler.requireAllRegistered(List.of(permissionCode));
            }
            case TYPE_BUTTON -> {
                if (!hasCode || (path != null && !path.isBlank()) || (component != null && !component.isBlank())) {
                    throw new BizException(IamErrorCode.REQUEST_INVALID);
                }
                permissionAssembler.requireAllRegistered(List.of(permissionCode));
            }
            default -> throw new BizException(IamErrorCode.REQUEST_INVALID);
        }
    }

    /**
     * 由平铺菜单视图组装树；同级按 sort_order 升序，父节点不在集合内的节点作为根挂载。
     *
     * @param views 菜单视图
     * @return 根节点清单
     */
    private List<MenuTreeNode> buildTree(List<MenuView> views) {
        Map<Long, MenuTreeNode> nodes = new LinkedHashMap<>();
        for (MenuView view : views.stream().sorted(Comparator.comparingInt(MenuView::sortOrder)).toList()) {
            nodes.put(view.id(), MenuTreeNode.emptyChildren(view));
        }
        List<MenuTreeNode> roots = new ArrayList<>();
        for (MenuTreeNode node : nodes.values()) {
            MenuTreeNode parent = node.parentId() == null ? null : nodes.get(node.parentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.addChild(node);
            }
        }
        return roots;
    }

    /**
     * PO 转视图。
     *
     * @param po 菜单 PO
     * @return 菜单视图
     */
    private MenuView toView(MenuPo po) {
        return new MenuView(po.getId(), po.getCode(), po.getParentId(), po.getName(), po.getMenuType(),
                po.getPath(), po.getComponent(), po.getIcon(), po.getPermissionCode(),
                po.getSortOrder() == null ? 0 : po.getSortOrder(), po.getVisible() != null && po.getVisible() == 1,
                po.getStatus(), po.getVersion() == null ? 0 : po.getVersion(), po.getUpdateTime());
    }

    /**
     * 取当前操作者账号 ID；安全上下文缺失（系统动作）时为 null。
     *
     * @return 账号 ID，可空
     */
    private Long operatorId() {
        SecurityContextFacade facade = securityContextProvider.getIfAvailable();
        return facade == null ? null : facade.currentPrincipal().map(PlatformPrincipal::userId).orElse(null);
    }

    /**
     * 取当前操作者主体标识；缺失时记 unknown。
     *
     * @return 显示名，可空
     */
    private String operatorSubject() {
        SecurityContextFacade facade = securityContextProvider.getIfAvailable();
        if (facade == null) {
            return "unknown";
        }
        return facade.currentPrincipal().map(PlatformPrincipal::displayName).orElse("unknown");
    }

    /**
     * 获取菜单 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return MenuMapper 代理
     */
    private MenuMapper menuMapper() {
        return persistence.mapper(MenuMapper.class);
    }

    /**
     * 获取角色-菜单授权 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return MenuRoleMapper 代理
     */
    private MenuRoleMapper menuRoleMapper() {
        return persistence.mapper(MenuRoleMapper.class);
    }

    /**
     * 获取角色 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return RoleMapper 代理
     */
    private RoleMapper roleMapper() {
        return persistence.mapper(RoleMapper.class);
    }
}
