package com.snail.platform.hrm.infrastructure.web.organization;

import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.operationlog.OperationLog;
import com.snail.platform.hrm.api.dto.organization.OrganizationCreateRequest;
import com.snail.platform.hrm.api.dto.organization.OrganizationMoveRequest;
import com.snail.platform.hrm.api.dto.organization.OrganizationNode;
import com.snail.platform.hrm.api.dto.organization.OrganizationUpdateRequest;
import com.snail.platform.hrm.api.dto.organization.OrganizationView;
import com.snail.platform.hrm.api.dto.common.VersionRequest;
import com.snail.platform.hrm.application.organization.OrganizationApplicationService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 组织管理接口：只负责 HTTP 契约适配、参数绑定与权限声明，业务规则委托应用服务。
 */
@RestController
@RequestMapping("/api/v1/hrm/organizations")
public class OrganizationController {

    /** 组织应用服务。 */
    private final OrganizationApplicationService organizations;

    /**
     * 创建组织控制器。
     *
     * @param organizations 组织应用服务
     */
    public OrganizationController(OrganizationApplicationService organizations) {
        this.organizations = organizations;
    }

    /**
     * 查询组织树；includeDisabled 默认 false，rootId 为空时返回全部根节点。
     *
     * <p>GET /api/v1/hrm/organizations/tree，权限 hrm:org:view。</p>
     *
     * @param rootId 根组织 ID，可空
     * @param includeDisabled 是否包含停用节点
     * @param locale 显式 locale 参数，可空
     * @return 组织树节点列表
     */
    @GetMapping("/tree")
    @RequiresPermission("hrm:org:view")
    public ApiResponse<List<OrganizationNode>> tree(@RequestParam(required = false) Long rootId,
                                                    @RequestParam(defaultValue = "false") boolean includeDisabled,
                                                    @RequestParam(required = false) String locale) {
        return ApiResponse.success(organizations.tree(rootId, includeDisabled, locale));
    }

    /**
     * 新建组织，成功返回 201 详情。
     *
     * <p>POST /api/v1/hrm/organizations，权限 hrm:org:create。</p>
     *
     * @param request 创建请求
     * @return 201 组织详情
     */
    @PostMapping
    @RequiresPermission("hrm:org:create")
    @OperationLog(module = "hrm", action = "org:create", targetType = "Organization")
    public ResponseEntity<ApiResponse<OrganizationView>> create(@Valid @RequestBody OrganizationCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(organizations.create(request)));
    }

    /**
     * 查询单个组织管理详情。
     *
     * <p>GET /api/v1/hrm/organizations/{id}，权限 hrm:org:view。</p>
     *
     * @param id 组织 ID
     * @param locale 显式 locale 参数，可空
     * @return 组织详情
     */
    @GetMapping("/{id}")
    @RequiresPermission("hrm:org:view")
    public ApiResponse<OrganizationView> get(@PathVariable long id,
                                             @RequestParam(required = false) String locale) {
        return ApiResponse.success(organizations.get(id, locale));
    }

    /**
     * 修改组织名称与排序。
     *
     * <p>PATCH /api/v1/hrm/organizations/{id}，权限 hrm:org:update。</p>
     *
     * @param id 组织 ID
     * @param request 更新请求（带版本）
     * @return 更新后的组织详情
     */
    @PatchMapping("/{id}")
    @RequiresPermission("hrm:org:update")
    @OperationLog(module = "hrm", action = "org:update", targetType = "Organization", targetSpEL = "#a0")
    public ApiResponse<OrganizationView> update(@PathVariable long id,
                                                @Valid @RequestBody OrganizationUpdateRequest request) {
        return ApiResponse.success(organizations.update(id, request));
    }

    /**
     * 移动组织到新的上级节点（可移至根层级）。
     *
     * <p>POST /api/v1/hrm/organizations/{id}/move，权限 hrm:org:move。</p>
     *
     * @param id 组织 ID
     * @param request 移动请求（带版本）
     * @return 移动后的组织详情
     */
    @PostMapping("/{id}/move")
    @RequiresPermission("hrm:org:move")
    @OperationLog(module = "hrm", action = "org:move", targetType = "Organization", targetSpEL = "#a0")
    public ApiResponse<OrganizationView> move(@PathVariable long id,
                                              @Valid @RequestBody OrganizationMoveRequest request) {
        return ApiResponse.success(organizations.move(id, request));
    }

    /**
     * 启用组织。
     *
     * <p>POST /api/v1/hrm/organizations/{id}/enable，权限 hrm:org:change-status。</p>
     *
     * @param id 组织 ID
     * @param request 版本请求
     * @return 当前组织详情
     */
    @PostMapping("/{id}/enable")
    @RequiresPermission("hrm:org:change-status")
    @OperationLog(module = "hrm", action = "org:enable", targetType = "Organization", targetSpEL = "#a0")
    public ApiResponse<OrganizationView> enable(@PathVariable long id,
                                                @Valid @RequestBody VersionRequest request) {
        return ApiResponse.success(organizations.changeStatus(id, true, request));
    }

    /**
     * 停用组织（需无启用后代与有效引用）。
     *
     * <p>POST /api/v1/hrm/organizations/{id}/disable，权限 hrm:org:change-status。</p>
     *
     * @param id 组织 ID
     * @param request 版本请求
     * @return 当前组织详情
     */
    @PostMapping("/{id}/disable")
    @RequiresPermission("hrm:org:change-status")
    @OperationLog(module = "hrm", action = "org:disable", targetType = "Organization", targetSpEL = "#a0")
    public ApiResponse<OrganizationView> disable(@PathVariable long id,
                                                 @Valid @RequestBody VersionRequest request) {
        return ApiResponse.success(organizations.changeStatus(id, false, request));
    }
}
