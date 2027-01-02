package com.snail.platform.hrm.infrastructure.web.employee;

import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.operationlog.OperationLog;
import com.snail.platform.hrm.api.dto.employee.AssignmentView;
import com.snail.platform.hrm.api.dto.change.ChangeQuery;
import com.snail.platform.hrm.api.dto.change.ChangeView;
import com.snail.platform.hrm.api.dto.employee.EmployeeProfileSummary;
import com.snail.platform.hrm.api.dto.employee.EmployeeProfileView;
import com.snail.platform.hrm.api.dto.employee.EmployeeQuery;
import com.snail.platform.hrm.api.dto.employee.EmployeeSummary;
import com.snail.platform.hrm.api.dto.employee.EmployeeUpdateRequest;
import com.snail.platform.hrm.api.dto.employee.EmployeeView;
import com.snail.platform.hrm.api.dto.employee.EmploymentView;
import com.snail.platform.hrm.api.dto.employee.ProfileUpsertRequest;
import com.snail.platform.hrm.api.enums.change.ChangeType;
import com.snail.platform.hrm.application.employee.EmployeeApplicationService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 员工档案、敏感资料与历史查询接口；敏感资料读写分别声明独立权限。
 */
@RestController
@RequestMapping("/api/v1/hrm/employees")
public class EmployeeController {

    /** 员工应用服务。 */
    private final EmployeeApplicationService employees;

    /**
     * 创建员工控制器。
     *
     * @param employees 员工应用服务
     */
    public EmployeeController(EmployeeApplicationService employees) {
        this.employees = employees;
    }

    /**
     * 分页查询指定基准日有效员工摘要。
     *
     * <p>GET /api/v1/hrm/employees，权限 hrm:employee:view。</p>
     *
     * @param keyword 工号或姓名关键字，可空
     * @param orgId 当前主任职组织过滤，可空
     * @param asOf 基准日，空时使用业务日
     * @param pageNum 页码
     * @param pageSize 每页条数
     * @return 员工摘要分页结果
     */
    @GetMapping
    @RequiresPermission("hrm:employee:view")
    public ApiResponse<PageResult<EmployeeSummary>> list(@RequestParam(required = false) String keyword,
                                                         @RequestParam(required = false) Long orgId,
                                                         @RequestParam(required = false) LocalDate asOf,
                                                         @RequestParam(required = false) Integer pageNum,
                                                         @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.success(employees.list(new EmployeeQuery(keyword, orgId, asOf, pageNum, pageSize)));
    }

    /**
     * 查询员工基本档案详情（不含敏感资料）。
     *
     * <p>GET /api/v1/hrm/employees/{id}，权限 hrm:employee:view。</p>
     *
     * @param id 员工 ID
     * @return 员工详情
     */
    @GetMapping("/{id}")
    @RequiresPermission("hrm:employee:view")
    public ApiResponse<EmployeeView> get(@PathVariable long id) {
        return ApiResponse.success(employees.get(id));
    }

    /**
     * 维护员工规范姓名，成功返回新版本。
     *
     * <p>PATCH /api/v1/hrm/employees/{id}，权限 hrm:employee:update-basic。</p>
     *
     * @param id 员工 ID
     * @param request 更新请求（带版本）
     * @return 更新后的员工详情
     */
    @PatchMapping("/{id}")
    @RequiresPermission("hrm:employee:update-basic")
    @OperationLog(module = "hrm", action = "employee:update-basic", targetType = "Employee", targetSpEL = "#a0")
    public ApiResponse<EmployeeView> updateBasic(@PathVariable long id,
                                                 @Valid @RequestBody EmployeeUpdateRequest request) {
        return ApiResponse.success(employees.updateBasic(id, request));
    }

    /**
     * 查询解密后的敏感资料详情；调用记录不含字段值的审计日志。
     *
     * <p>GET /api/v1/hrm/employees/{id}/profile，权限 hrm:employee-profile:view。</p>
     *
     * @param id 员工 ID
     * @return 敏感资料视图
     */
    @GetMapping("/{id}/profile")
    @RequiresPermission("hrm:employee-profile:view")
    public ApiResponse<EmployeeProfileView> getProfile(@PathVariable long id) {
        return ApiResponse.success(employees.getProfile(id));
    }

    /**
     * 新增或更新敏感资料（全量替换，证件号落库前加密并生成独立 HMAC）。
     *
     * <p>PUT /api/v1/hrm/employees/{id}/profile，权限 hrm:employee-profile:update。</p>
     *
     * @param id 员工 ID
     * @param request 资料写入请求
     * @return 脱敏摘要
     */
    @PutMapping("/{id}/profile")
    @RequiresPermission("hrm:employee-profile:update")
    @OperationLog(module = "hrm", action = "employee-profile:update", targetType = "EmployeeProfile",
            targetSpEL = "#a0", mask = {"mobile", "email", "idNo"})
    public ApiResponse<EmployeeProfileSummary> upsertProfile(@PathVariable long id,
                                                             @Valid @RequestBody ProfileUpsertRequest request) {
        return ApiResponse.success(employees.upsertProfile(id, request));
    }

    /**
     * 查询员工全部雇佣记录。
     *
     * <p>GET /api/v1/hrm/employees/{id}/employments，权限 hrm:employee:view。</p>
     *
     * @param id 员工 ID
     * @return 雇佣记录列表
     */
    @GetMapping("/{id}/employments")
    @RequiresPermission("hrm:employee:view")
    public ApiResponse<List<EmploymentView>> employments(@PathVariable long id) {
        return ApiResponse.success(employees.employments(id));
    }

    /**
     * 查询员工任职历史；传 asOf 时仅返回该日有效主任职。
     *
     * <p>GET /api/v1/hrm/employees/{id}/assignments，权限 hrm:employee:view。</p>
     *
     * @param id 员工 ID
     * @param asOf 有效日期，可空
     * @return 任职记录列表
     */
    @GetMapping("/{id}/assignments")
    @RequiresPermission("hrm:employee:view")
    public ApiResponse<List<AssignmentView>> assignments(@PathVariable long id,
                                                         @RequestParam(required = false) LocalDate asOf) {
        return ApiResponse.success(employees.assignments(id, asOf));
    }

    /**
     * 分页查询员工已生效异动历史。
     *
     * <p>GET /api/v1/hrm/employees/{id}/changes，权限 hrm:change:view。</p>
     *
     * @param id 员工 ID
     * @param changeType 异动类型过滤，可空
     * @param fromDate 生效日起始日（含），可空
     * @param toDate 生效日结束日（含），可空
     * @param pageNum 页码
     * @param pageSize 每页条数
     * @return 异动流水分页结果
     */
    @GetMapping("/{id}/changes")
    @RequiresPermission("hrm:change:view")
    public ApiResponse<PageResult<ChangeView>> changes(@PathVariable long id,
                                                       @RequestParam(required = false) ChangeType changeType,
                                                       @RequestParam(required = false) LocalDate fromDate,
                                                       @RequestParam(required = false) LocalDate toDate,
                                                       @RequestParam(required = false) Integer pageNum,
                                                       @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.success(
                employees.changes(id, new ChangeQuery(changeType, fromDate, toDate, pageNum, pageSize)));
    }
}
