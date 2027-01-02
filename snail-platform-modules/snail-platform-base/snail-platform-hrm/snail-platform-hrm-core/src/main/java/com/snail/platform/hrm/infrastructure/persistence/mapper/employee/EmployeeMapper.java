package com.snail.platform.hrm.infrastructure.persistence.mapper.employee;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.EmployeePo;
import com.snail.platform.hrm.infrastructure.persistence.row.employee.EmployeeSummaryRow;
import java.time.Instant;
import java.time.LocalDate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 员工自然人主档数据访问；工号租户内唯一，再次入职复用同一行。
 */
@Mapper
public interface EmployeeMapper extends BaseMapper<EmployeePo> {

    /** 按租户查询单个未删除员工。 */
    EmployeePo selectCurrentById(@Param("tenantId") long tenantId, @Param("id") long id);

    /** 按租户锁定员工主行，作为同员工异动写操作互斥锁。 */
    EmployeePo selectCurrentByIdForUpdate(@Param("tenantId") long tenantId, @Param("id") long id);

    /** 按工号查询未删除员工，用于首次入职唯一性检查。 */
    EmployeePo selectByEmployeeNo(@Param("tenantId") long tenantId, @Param("employeeNo") String employeeNo);

    /** 分页查询基准日有效雇佣且有效主任职的员工摘要；scopedOrgIds 为数据权限组织范围（可空）。 */
    IPage<EmployeeSummaryRow> selectEmployeePage(IPage<EmployeeSummaryRow> page,
                                                 @Param("tenantId") long tenantId,
                                                 @Param("keyword") String keyword,
                                                 @Param("orgId") Long orgId,
                                                 @Param("scopedOrgIds") java.util.Set<Long> scopedOrgIds,
                                                 @Param("asOf") LocalDate asOf);

    /** 查询员工基准日有效主任职的组织 ID；无有效任职返回 null。 */
    Long selectCurrentPrimaryOrgId(@Param("tenantId") long tenantId,
                                   @Param("employeeId") long employeeId,
                                   @Param("asOf") LocalDate asOf);

    /** 乐观锁更新员工规范姓名与更新审计。 */
    int updateName(@Param("tenantId") long tenantId, @Param("id") long id, @Param("version") int version,
                   @Param("name") String name, @Param("updaterId") long updaterId,
                   @Param("updateTime") Instant updateTime, @Param("et") Object et);
}
