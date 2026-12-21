package com.snail.platform.hrm.core.application;

import com.snail.platform.hrm.api.dto.DepartmentDto;
import com.snail.platform.hrm.api.facade.HrmFacade;
import com.snail.platform.hrm.core.domain.Department;
import java.util.List;
import java.util.Optional;

/**
 * HrmFacade 进程内实现：将 Facade 契约委托给部门应用服务。
 *
 * <p>单体装配时本实现直接注册为 Bean；拆分部署时由远程适配层按同一契约
 * 生成代理，调用方无感知切换。DTO 与领域模型在此层完成双向转换。</p>
 */
public class HrmFacadeImpl implements HrmFacade {

    /** 部门应用服务，承载业务规则与事务。 */
    private final DepartmentService departmentService;

    /**
     * 构建 Facade 实现实例。
     *
     * @param departmentService 部门应用服务
     */
    public HrmFacadeImpl(DepartmentService departmentService) {
        this.departmentService = departmentService;
    }

    /**
     * 创建部门并转换为对外 DTO。
     *
     * @param request 部门创建请求
     * @return 含主键的部门 DTO
     */
    @Override
    public DepartmentDto createDepartment(DepartmentDto request) {
        // 请求对象必填，缺失直接失败
        if (request == null) {
            throw new IllegalArgumentException("Department request is required");
        }
        // 委托应用服务执行校验与持久化
        Department saved = departmentService.create(request.code(), request.name(), request.parentCode());
        // 领域模型转 DTO 返回
        return toDto(saved);
    }

    /**
     * 按编码查询部门并转换为 DTO。
     *
     * @param code 部门编码
     * @return 命中的部门 DTO；不存在时返回空 Optional
     */
    @Override
    public Optional<DepartmentDto> findDepartmentByCode(String code) {
        // 委托应用服务查询后做模型转换
        return departmentService.findByCode(code).map(this::toDto);
    }

    /**
     * 查询全部部门并转换为 DTO 列表。
     *
     * @return 部门 DTO 列表；无数据时返回空列表
     */
    @Override
    public List<DepartmentDto> listDepartments() {
        // 逐个转换领域模型为 DTO
        return departmentService.listAll().stream().map(this::toDto).toList();
    }

    /**
     * 领域模型转 DTO 的唯一转换点。
     *
     * @param department 部门领域模型
     * @return 部门 DTO
     */
    private DepartmentDto toDto(Department department) {
        // 字段一一对应，无业务逻辑
        return new DepartmentDto(department.id(), department.code(), department.name(),
                department.parentCode());
    }
}
