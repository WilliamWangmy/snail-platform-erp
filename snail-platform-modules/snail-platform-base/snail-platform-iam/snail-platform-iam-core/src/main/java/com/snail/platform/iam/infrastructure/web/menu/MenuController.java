package com.snail.platform.iam.infrastructure.web.menu;

import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.permission.NoPermissionRequired;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.iam.api.dto.menu.MenuCreateRequest;
import com.snail.platform.iam.api.dto.menu.MenuTreeNode;
import com.snail.platform.iam.api.dto.menu.MenuUpdateRequest;
import com.snail.platform.iam.api.dto.menu.MenuView;
import com.snail.platform.iam.application.menu.MenuApplicationService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 菜单管理控制器：管理端 CRUD 与当前用户菜单树（详细设计 §6.1）。
 */
@RestController
@RequestMapping("/api/v1/iam/menus")
public class MenuController {

    /** 菜单应用服务。 */
    private final MenuApplicationService menus;
    /** 只读安全上下文门面，我的菜单树取主体权限码用。 */
    private final ObjectProvider<SecurityContextFacade> securityContexts;

    /**
     * 创建菜单控制器。
     *
     * @param menus 菜单应用服务
     * @param securityContexts 安全上下文门面提供者
     */
    public MenuController(MenuApplicationService menus,
                          ObjectProvider<SecurityContextFacade> securityContexts) {
        this.menus = menus;
        this.securityContexts = securityContexts;
    }

    /**
     * 管理端全量菜单树（含停用节点）。
     *
     * <p>GET /api/v1/iam/menus/tree，权限 iam:menu:view。</p>
     *
     * @return 根节点清单
     */
    @GetMapping("/tree")
    @RequiresPermission("iam:menu:view")
    public ApiResponse<List<MenuTreeNode>> tree() {
        return ApiResponse.success(menus.tree());
    }

    /**
     * 当前用户菜单树：按主体权限码过滤叶子并保留主干，前端动态路由数据源。
     *
     * <p>GET /api/v1/iam/menus/my（authenticated-self，不声明权限码）。</p>
     *
     * @return 可见树节点清单
     */
    @NoPermissionRequired
    @GetMapping("/my")
    public ApiResponse<List<MenuTreeNode>> my() {
        // 主体缺失（未认证）时交由安全层拒绝；此端点在过滤链之后可达则必有主体
        SecurityContextFacade facade = securityContexts.getIfAvailable();
        if (facade == null || facade.currentPrincipal().isEmpty()) {
            return ApiResponse.success(List.of());
        }
        return ApiResponse.success(menus.myTree(facade.currentPrincipal().get().permissions()));
    }

    /**
     * 创建菜单。
     *
     * <p>POST /api/v1/iam/menus，权限 iam:menu:create。</p>
     *
     * @param request 创建请求
     * @return 菜单视图
     */
    @PostMapping
    @RequiresPermission("iam:menu:create")
    public ApiResponse<MenuView> create(@Valid @RequestBody MenuCreateRequest request) {
        return ApiResponse.success(menus.create(request));
    }

    /**
     * 更新菜单（code 不可变，乐观锁）。
     *
     * <p>PATCH /api/v1/iam/menus/{id}，权限 iam:menu:update。</p>
     *
     * @param id 菜单 ID
     * @param request 更新请求
     * @return 菜单视图
     */
    @PatchMapping("/{id}")
    @RequiresPermission("iam:menu:update")
    public ApiResponse<MenuView> update(@PathVariable long id, @Valid @RequestBody MenuUpdateRequest request) {
        return ApiResponse.success(menus.update(id, request));
    }

    /**
     * 逻辑删除菜单（有子节点或被授权引用时拒绝）。
     *
     * <p>DELETE /api/v1/iam/menus/{id}，权限 iam:menu:delete。</p>
     *
     * @param id 菜单 ID
     * @param version 乐观锁版本号
     * @return 成功响应
     */
    @DeleteMapping("/{id}")
    @RequiresPermission("iam:menu:delete")
    public ApiResponse<Void> delete(@PathVariable long id, @RequestParam Integer version) {
        menus.delete(id, version);
        return ApiResponse.success();
    }
}
