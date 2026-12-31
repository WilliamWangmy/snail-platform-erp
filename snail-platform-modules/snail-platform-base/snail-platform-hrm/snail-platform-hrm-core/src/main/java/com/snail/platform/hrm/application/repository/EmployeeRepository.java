package com.snail.platform.hrm.application.repository;

import com.snail.platform.framework.core.query.PageQuery;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.hrm.application.domain.EmployeeData;
import com.snail.platform.hrm.application.domain.EmployeeSummaryData;
import java.time.Instant;
import java.time.LocalDate;

/**
 * 员工主档仓库端口。
 */
public interface EmployeeRepository {

    /** 查询单个未删除员工。 */
    EmployeeData findById(long tenantId, long id);

    /** 锁定员工主行，作为同员工异动写操作互斥锁。 */
    EmployeeData lockById(long tenantId, long id);

    /** 按工号查询未删除员工。 */
    EmployeeData findByEmployeeNo(long tenantId, String employeeNo);

    /** 分页查询基准日有效雇佣且有效主任职的员工摘要。 */
    PageResult<EmployeeSummaryData> page(long tenantId, String keyword, Long orgId, LocalDate asOf, PageQuery query);

    /** 新增员工并返回含自增 ID 与审计字段的数据。 */
    EmployeeData insert(EmployeeData employee);

    /** 乐观锁更新员工规范姓名。 */
    int updateName(long tenantId, long id, int version, String name, long updaterId, Instant updateTime);
}
