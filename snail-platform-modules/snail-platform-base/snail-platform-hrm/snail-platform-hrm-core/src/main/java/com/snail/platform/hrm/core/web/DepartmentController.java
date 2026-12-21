package com.snail.platform.hrm.core.web;

import com.snail.platform.hrm.api.dto.DepartmentDto;
import com.snail.platform.hrm.core.application.DepartmentService;
import com.snail.platform.hrm.core.domain.Department;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 部门 REST 控制器：hrm 服务的最小 HTTP 接口，供 M0-3 组合冒烟验证。
 *
 * <p>委托应用服务完成业务处理；路由前缀 /hrm/departments 与服务域对应。
 * 响应体直接使用 api 层 DTO，不暴露领域模型。</p>
 */
@RestController
@RequestMapping("/hrm/departments")
public class DepartmentController {

    /** 部门应用服务。 */
    private final DepartmentService departmentService;

    /**
     * 构建控制器实例。
     *
     * @param departmentService 部门应用服务
     */
    public DepartmentController(DepartmentService departmentService) {
        this.departmentService = departmentService;
    }

    /**
     * 创建部门。
     *
     * @param request 请求体：编码与名称必填，上级编码可空
     * @return 创建成功后的部门 DTO（含主键）
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DepartmentDto create(@RequestBody DepartmentDto request) {
        // 委托应用服务执行校验与持久化
        Department saved = departmentService.create(request.code(), request.name(), request.parentCode());
        // 领域模型转 DTO 返回
        return new DepartmentDto(saved.id(), saved.code(), saved.name(), saved.parentCode());
    }

    /**
     * 按编码查询部门。
     *
     * @param code 路径中的部门编码
     * @return 部门 DTO；不存在时返回 404
     */
    @GetMapping("/{code}")
    public DepartmentDto getByCode(@PathVariable String code) {
        // 查询未命中时返回 404，不做静默兜底
        Department department = departmentService.findByCode(code)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Department not found: " + code));
        // 领域模型转 DTO 返回
        return new DepartmentDto(department.id(), department.code(), department.name(),
                department.parentCode());
    }

    /**
     * 查询全部部门。
     *
     * @return 部门 DTO 列表；无数据时返回空数组
     */
    @GetMapping
    public List<DepartmentDto> list() {
        // 逐个转换为 DTO 后返回
        return departmentService.listAll().stream()
                .map(department -> new DepartmentDto(department.id(), department.code(),
                        department.name(), department.parentCode()))
                .toList();
    }
}
