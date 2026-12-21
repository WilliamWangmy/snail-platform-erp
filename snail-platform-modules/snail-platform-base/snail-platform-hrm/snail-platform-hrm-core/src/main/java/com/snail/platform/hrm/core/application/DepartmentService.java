package com.snail.platform.hrm.core.application;

import com.snail.platform.hrm.core.domain.Department;
import com.snail.platform.hrm.core.infrastructure.DepartmentRepository;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

/**
 * 部门应用服务：组织人事域的写入口与查询编排。
 *
 * <p>负责业务校验（编码必填、唯一性、上级存在性）与事务边界，
 * Facade 实现与 Web 控制器均委托本服务，不直接触达仓储。</p>
 */
public class DepartmentService {

    /** 部门仓储，由 Starter 装配注入。 */
    private final DepartmentRepository repository;

    /**
     * 构建应用服务实例。
     *
     * @param repository 部门仓储
     */
    public DepartmentService(DepartmentRepository repository) {
        this.repository = repository;
    }

    /**
     * 创建部门。
     *
     * <p>校验顺序：编码必填 → 名称必填 → 编码未占用 → 上级部门存在；
     * 全部通过后插入并回填主键。</p>
     *
     * @param code 部门编码，必填
     * @param name 部门名称，必填
     * @param parentCode 上级部门编码；顶级部门传 null
     * @return 已持久化的部门领域对象
     */
    @Transactional
    public Department create(String code, String name, String parentCode) {
        // 编码是业务唯一标识，缺失即请求非法
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Department code is required");
        }
        // 名称是展示必填项，缺失即请求非法
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Department name is required");
        }
        // 编码唯一性校验：已存在则拒绝创建
        if (repository.findByCode(code).isPresent()) {
            throw new IllegalStateException("Department code already exists: " + code);
        }
        // 指定上级时必须存在，防止悬挂引用
        if (parentCode != null && !parentCode.isBlank() && repository.findByCode(parentCode).isEmpty()) {
            throw new IllegalStateException("Parent department not found: " + parentCode);
        }
        // 组装领域模型并持久化；id 由仓储回填
        Department toSave = new Department(null, code, name,
                parentCode == null || parentCode.isBlank() ? null : parentCode);
        long id = repository.insert(toSave);
        // 返回携带主键的完整领域对象
        return new Department(id, toSave.code(), toSave.name(), toSave.parentCode());
    }

    /**
     * 按编码查询部门。
     *
     * @param code 部门编码
     * @return 命中的部门；不存在时返回空 Optional
     */
    public java.util.Optional<Department> findByCode(String code) {
        // 直接委托仓储查询
        return repository.findByCode(code);
    }

    /**
     * 查询全部部门。
     *
     * @return 部门列表；无数据时返回空列表
     */
    public List<Department> listAll() {
        // 直接委托仓储查询
        return repository.findAll();
    }
}
