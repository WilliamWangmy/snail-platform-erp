package com.snail.platform.hrm.api.facade;

import com.snail.platform.hrm.api.dto.DepartmentDto;
import java.util.List;
import java.util.Optional;

/**
 * 组织人事 Facade 契约：模块间同步调用的唯一入口。
 *
 * <p>单体装配时由 hrm-core 提供进程内实现；拆分部署时由远程适配层
 * 依据本契约生成代理，实现"逻辑边界固定、物理部署可变"。</p>
 */
public interface HrmFacade {

    /**
     * 创建部门。
     *
     * @param request 部门创建请求；编码必填且不允许重复
     * @return 保存成功后的部门数据（含数据库主键）
     */
    DepartmentDto createDepartment(DepartmentDto request);

    /**
     * 按编码查询部门。
     *
     * @param code 部门编码
     * @return 命中的部门；不存在时返回空 Optional
     */
    Optional<DepartmentDto> findDepartmentByCode(String code);

    /**
     * 查询全部部门。
     *
     * @return 部门列表；无数据时返回空列表
     */
    List<DepartmentDto> listDepartments();
}
