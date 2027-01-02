package com.snail.platform.hrm.infrastructure.web.position;

import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.operationlog.OperationLog;
import com.snail.platform.hrm.api.dto.position.PositionCreateRequest;
import com.snail.platform.hrm.api.dto.position.PositionQuery;
import com.snail.platform.hrm.api.dto.position.PositionSummary;
import com.snail.platform.hrm.api.dto.position.PositionUpdateRequest;
import com.snail.platform.hrm.api.dto.position.PositionView;
import com.snail.platform.hrm.api.dto.common.VersionRequest;
import com.snail.platform.hrm.application.position.PositionApplicationService;
import jakarta.validation.Valid;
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
 * 岗位管理接口：只负责 HTTP 契约适配、参数绑定与权限声明，业务规则委托应用服务。
 */
@RestController
@RequestMapping("/api/v1/hrm/positions")
public class PositionController {

    /** 岗位应用服务。 */
    private final PositionApplicationService positions;

    /**
     * 创建岗位控制器。
     *
     * @param positions 岗位应用服务
     */
    public PositionController(PositionApplicationService positions) {
        this.positions = positions;
    }

    /**
     * 分页查询岗位摘要。
     *
     * <p>GET /api/v1/hrm/positions，权限 hrm:position:view。</p>
     *
     * @param orgId 所属组织过滤，可空
     * @param status 状态过滤，可空
     * @param keyword 编码或名称关键字，可空
     * @param pageNum 页码
     * @param pageSize 每页条数
     * @return 岗位摘要分页结果
     */
    @GetMapping
    @RequiresPermission("hrm:position:view")
    public ApiResponse<PageResult<PositionSummary>> list(@RequestParam(required = false) Long orgId,
                                                         @RequestParam(required = false) String status,
                                                         @RequestParam(required = false) String keyword,
                                                         @RequestParam(required = false) Integer pageNum,
                                                         @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.success(positions.list(new PositionQuery(orgId, status, keyword, pageNum, pageSize)));
    }

    /**
     * 新建岗位，成功返回 201 详情。
     *
     * <p>POST /api/v1/hrm/positions，权限 hrm:position:create。</p>
     *
     * @param request 创建请求
     * @return 201 岗位详情
     */
    @PostMapping
    @RequiresPermission("hrm:position:create")
    @OperationLog(module = "hrm", action = "position:create", targetType = "Position")
    public ResponseEntity<ApiResponse<PositionView>> create(@Valid @RequestBody PositionCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(positions.create(request)));
    }

    /**
     * 查询岗位详情。
     *
     * <p>GET /api/v1/hrm/positions/{id}，权限 hrm:position:view。</p>
     *
     * @param id 岗位 ID
     * @param locale 显式 locale 参数，可空
     * @return 岗位详情
     */
    @GetMapping("/{id}")
    @RequiresPermission("hrm:position:view")
    public ApiResponse<PositionView> get(@PathVariable long id,
                                         @RequestParam(required = false) String locale) {
        return ApiResponse.success(positions.get(id, locale));
    }

    /**
     * 修改岗位名称与排序。
     *
     * <p>PATCH /api/v1/hrm/positions/{id}，权限 hrm:position:update。</p>
     *
     * @param id 岗位 ID
     * @param request 更新请求（带版本）
     * @return 更新后的岗位详情
     */
    @PatchMapping("/{id}")
    @RequiresPermission("hrm:position:update")
    @OperationLog(module = "hrm", action = "position:update", targetType = "Position", targetSpEL = "#a0")
    public ApiResponse<PositionView> update(@PathVariable long id,
                                            @Valid @RequestBody PositionUpdateRequest request) {
        return ApiResponse.success(positions.update(id, request));
    }

    /**
     * 启用岗位。
     *
     * <p>POST /api/v1/hrm/positions/{id}/enable，权限 hrm:position:change-status。</p>
     *
     * @param id 岗位 ID
     * @param request 版本请求
     * @return 当前岗位详情
     */
    @PostMapping("/{id}/enable")
    @RequiresPermission("hrm:position:change-status")
    @OperationLog(module = "hrm", action = "position:enable", targetType = "Position", targetSpEL = "#a0")
    public ApiResponse<PositionView> enable(@PathVariable long id,
                                            @Valid @RequestBody VersionRequest request) {
        return ApiResponse.success(positions.changeStatus(id, true, request));
    }

    /**
     * 停用岗位（需当日无有效任职引用）。
     *
     * <p>POST /api/v1/hrm/positions/{id}/disable，权限 hrm:position:change-status。</p>
     *
     * @param id 岗位 ID
     * @param request 版本请求
     * @return 当前岗位详情
     */
    @PostMapping("/{id}/disable")
    @RequiresPermission("hrm:position:change-status")
    @OperationLog(module = "hrm", action = "position:disable", targetType = "Position", targetSpEL = "#a0")
    public ApiResponse<PositionView> disable(@PathVariable long id,
                                             @Valid @RequestBody VersionRequest request) {
        return ApiResponse.success(positions.changeStatus(id, false, request));
    }
}
