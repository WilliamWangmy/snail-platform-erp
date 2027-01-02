package com.snail.platform.hrm.infrastructure.web.change;

import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.operationlog.OperationLog;
import com.snail.platform.hrm.api.dto.change.EmployeeChangeResult;
import com.snail.platform.hrm.api.dto.change.OffboardRequest;
import com.snail.platform.hrm.api.dto.change.OnboardRequest;
import com.snail.platform.hrm.api.dto.change.RegularizeRequest;
import com.snail.platform.hrm.api.dto.change.RehireRequest;
import com.snail.platform.hrm.api.dto.change.TransferRequest;
import com.snail.platform.hrm.application.change.EmployeeChangeApplicationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 已生效人事异动创建接口：统一要求 Idempotency-Key；首次成功返回 201，幂等重放返回 200。
 */
@RestController
@RequestMapping("/api/v1/hrm/employee-changes")
public class EmployeeChangeController {

    /** 异动应用服务。 */
    private final EmployeeChangeApplicationService changes;

    /**
     * 创建异动控制器。
     *
     * @param changes 异动应用服务
     */
    public EmployeeChangeController(EmployeeChangeApplicationService changes) {
        this.changes = changes;
    }

    /**
     * 首次入职。
     *
     * <p>POST /api/v1/hrm/employee-changes/onboard，权限 hrm:change:create。</p>
     *
     * @param idempotencyKey 幂等键请求头
     * @param request 入职请求
     * @return 首次 201 / 重放 200
     */
    @PostMapping("/onboard")
    @RequiresPermission("hrm:change:create")
    @OperationLog(module = "hrm", action = "change:onboard", targetType = "Employee")
    public ResponseEntity<ApiResponse<EmployeeChangeResult>> onboard(
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody OnboardRequest request) {
        return respond(changes.onboard(idempotencyKey, request));
    }

    /**
     * 再次入职。
     *
     * <p>POST /api/v1/hrm/employee-changes/rehire，权限 hrm:change:create。</p>
     *
     * @param idempotencyKey 幂等键请求头
     * @param request 再入职请求
     * @return 首次 201 / 重放 200
     */
    @PostMapping("/rehire")
    @RequiresPermission("hrm:change:create")
    @OperationLog(module = "hrm", action = "change:rehire", targetType = "Employee", targetSpEL = "#a1.employeeId")
    public ResponseEntity<ApiResponse<EmployeeChangeResult>> rehire(
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RehireRequest request) {
        return respond(changes.rehire(idempotencyKey, request));
    }

    /**
     * 转正。
     *
     * <p>POST /api/v1/hrm/employee-changes/regularize，权限 hrm:change:create。</p>
     *
     * @param idempotencyKey 幂等键请求头
     * @param request 转正请求
     * @return 首次 201 / 重放 200
     */
    @PostMapping("/regularize")
    @RequiresPermission("hrm:change:create")
    @OperationLog(module = "hrm", action = "change:regularize", targetType = "Employee", targetSpEL = "#a1.employeeId")
    public ResponseEntity<ApiResponse<EmployeeChangeResult>> regularize(
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RegularizeRequest request) {
        return respond(changes.regularize(idempotencyKey, request));
    }

    /**
     * 调动。
     *
     * <p>POST /api/v1/hrm/employee-changes/transfer，权限 hrm:change:create。</p>
     *
     * @param idempotencyKey 幂等键请求头
     * @param request 调动请求（reportToAssignmentId 需显式出现）
     * @return 首次 201 / 重放 200
     */
    @PostMapping("/transfer")
    @RequiresPermission("hrm:change:create")
    @OperationLog(module = "hrm", action = "change:transfer", targetType = "Employee", targetSpEL = "#a1.employeeId")
    public ResponseEntity<ApiResponse<EmployeeChangeResult>> transfer(
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        return respond(changes.transfer(idempotencyKey, request));
    }

    /**
     * 离职。
     *
     * <p>POST /api/v1/hrm/employee-changes/offboard，权限 hrm:change:create。</p>
     *
     * @param idempotencyKey 幂等键请求头
     * @param request 离职请求
     * @return 首次 201 / 重放 200
     */
    @PostMapping("/offboard")
    @RequiresPermission("hrm:change:create")
    @OperationLog(module = "hrm", action = "change:offboard", targetType = "Employee", targetSpEL = "#a1.employeeId")
    public ResponseEntity<ApiResponse<EmployeeChangeResult>> offboard(
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody OffboardRequest request) {
        return respond(changes.offboard(idempotencyKey, request));
    }

    /**
     * 按幂等重放标记映射 HTTP 状态码。
     *
     * @param result 异动结果
     * @return 首次 201、重放 200 的统一响应
     */
    private static ResponseEntity<ApiResponse<EmployeeChangeResult>> respond(EmployeeChangeResult result) {
        // 幂等重放返回 200，首次创建返回 201。
        HttpStatus status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(ApiResponse.success(result));
    }
}
