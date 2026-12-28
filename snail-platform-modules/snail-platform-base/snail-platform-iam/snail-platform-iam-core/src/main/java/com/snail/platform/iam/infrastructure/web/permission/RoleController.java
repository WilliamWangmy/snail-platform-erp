package com.snail.platform.iam.infrastructure.web.permission;

import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.iam.api.dto.role.AccountRolesRequest;
import com.snail.platform.iam.api.dto.role.RoleCreateRequest;
import com.snail.platform.iam.api.dto.role.RolePermissionsRequest;
import com.snail.platform.iam.api.dto.role.RoleUpdateRequest;
import com.snail.platform.iam.api.dto.role.RoleView;
import com.snail.platform.iam.api.dto.menu.RoleMenusRequest;
import com.snail.platform.iam.application.menu.MenuApplicationService;
import com.snail.platform.iam.application.permission.RoleApplicationService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 角色与授权管理接口；两级全量覆盖均为高权端点并触发权限变更事件（详细设计 §7.4）。
 */
@RestController
@RequestMapping("/api/v1/iam")
public class RoleController {

    /** 角色应用服务。 */
    private final RoleApplicationService roles;
    /** 菜单应用服务，角色-菜单授权用。 */
    private final MenuApplicationService menus;

    /**
     * 创建角色控制器。
     *
     * @param roles 角色应用服务
     * @param menus 菜单应用服务
     */
    public RoleController(RoleApplicationService roles, MenuApplicationService menus) {
        this.roles = roles;
        this.menus = menus;
    }

    /**
     * 查询角色列表。
     *
     * <p>GET /api/v1/iam/roles，权限 iam:role:view。</p>
     *
     * @return 角色列表
     */
    @GetMapping("/roles")
    @RequiresPermission("iam:role:view")
    public ApiResponse<List<RoleView>> list() {
        return ApiResponse.success(roles.list());
    }

    /**
     * 创建角色。
     *
     * <p>POST /api/v1/iam/roles，权限 iam:role:create。</p>
     *
     * @param request 创建请求
     * @return 角色视图
     */
    @PostMapping("/roles")
    @RequiresPermission("iam:role:create")
    public ApiResponse<RoleView> create(@Valid @RequestBody RoleCreateRequest request) {
        return ApiResponse.success(roles.create(request));
    }

    /**
     * 更新角色（编码不可变）。
     *
     * <p>PATCH /api/v1/iam/roles/{id}，权限 iam:role:update。</p>
     *
     * @param id 角色 ID
     * @param request 更新请求
     * @return 角色视图
     */
    @PatchMapping("/roles/{id}")
    @RequiresPermission("iam:role:update")
    public ApiResponse<RoleView> update(@PathVariable long id, @Valid @RequestBody RoleUpdateRequest request) {
        return ApiResponse.success(roles.update(id, request));
    }

    /**
     * 全量覆盖角色权限码。
     *
     * <p>PUT /api/v1/iam/roles/{id}/permissions，权限 iam:grant:manage。</p>
     *
     * @param id 角色 ID
     * @param request 覆盖请求
     * @return 权限目录版本
     */
    @PutMapping("/roles/{id}/permissions")
    @RequiresPermission("iam:grant:manage")
    public ApiResponse<Long> replacePermissions(@PathVariable long id, @Valid @RequestBody RolePermissionsRequest request) {
        return ApiResponse.success(roles.replacePermissions(id, request));
    }

    /**
     * 查询角色当前已授权权限码，供前端编辑回显。
     *
     * <p>GET /api/v1/iam/roles/{id}/permissions，权限 iam:grant:view。</p>
     *
     * @param id 角色 ID
     * @return 当前权限码集合
     */
    @GetMapping("/roles/{id}/permissions")
    @RequiresPermission("iam:grant:view")
    public ApiResponse<List<String>> getPermissions(@PathVariable long id) {
        return ApiResponse.success(roles.getPermissions(id));
    }

    /**
     * 全量覆盖账号角色。
     *
     * <p>PUT /api/v1/iam/accounts/{id}/roles，权限 iam:grant:manage。</p>
     *
     * @param id 账号 ID
     * @param request 覆盖请求
     * @return 权限目录版本
     */
    @PutMapping("/accounts/{id}/roles")
    @RequiresPermission("iam:grant:manage")
    public ApiResponse<Long> replaceAccountRoles(@PathVariable long id, @Valid @RequestBody AccountRolesRequest request) {
        return ApiResponse.success(roles.replaceAccountRoles(id, request));
    }

    /**
     * 全量覆盖角色-菜单授权；授权后立即影响该角色账号的 /menus/my 下发。
     *
     * <p>PUT /api/v1/iam/roles/{id}/menus，权限 iam:grant:manage。</p>
     *
     * @param id 角色 ID
     * @param request 覆盖请求
     * @return 授权菜单数
     */
    @PutMapping("/roles/{id}/menus")
    @RequiresPermission("iam:grant:manage")
    public ApiResponse<Integer> replaceRoleMenus(@PathVariable long id, @Valid @RequestBody RoleMenusRequest request) {
        return ApiResponse.success(menus.grantRoleMenus(id, request));
    }
}
