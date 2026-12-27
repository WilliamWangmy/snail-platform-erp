package com.snail.platform.iam.infrastructure.web.permission;

import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.iam.api.dto.permission.PermissionRegisterRequest;
import com.snail.platform.iam.api.dto.permission.PermissionView;
import com.snail.platform.iam.application.permission.PermissionApplicationService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 权限码目录接口：目录查询可向 BFF/前端暴露，注册为高权端点（详细设计 §7.2）。
 */
@RestController
@RequestMapping("/api/v1/iam/permissions")
public class PermissionController {

    /** 权限码应用服务。 */
    private final PermissionApplicationService permissions;

    /**
     * 创建权限码控制器。
     *
     * @param permissions 权限码应用服务
     */
    public PermissionController(PermissionApplicationService permissions) {
        this.permissions = permissions;
    }

    /**
     * 查询全域权限码目录。
     *
     * <p>GET /api/v1/iam/permissions，权限 iam:permission:view。</p>
     *
     * @return 权限码列表
     */
    @GetMapping
    @RequiresPermission("iam:permission:view")
    public ApiResponse<List<PermissionView>> list() {
        return ApiResponse.success(permissions.list());
    }

    /**
     * 注册权限码（创建后不可改，仅支持启停）。
     *
     * <p>POST /api/v1/iam/permissions，权限 iam:permission:register。</p>
     *
     * @param request 注册请求
     * @return 权限码视图
     */
    @PostMapping
    @RequiresPermission("iam:permission:register")
    public ApiResponse<PermissionView> register(@Valid @RequestBody PermissionRegisterRequest request) {
        return ApiResponse.success(permissions.register(request));
    }
}
