package com.snail.platform.hrm.infrastructure.persistence.mapper.employee;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.EmploymentPo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 雇佣关系数据访问；同员工写操作在持有员工主行锁后按 ID 升序加载。
 */
@Mapper
public interface EmploymentMapper extends BaseMapper<EmploymentPo> {

    /** 按租户查询单个未删除雇佣。 */
    EmploymentPo selectCurrentById(@Param("tenantId") long tenantId, @Param("id") long id);

    /** 查询员工全部雇佣历史，按开始日与 ID 倒序。 */
    List<EmploymentPo> selectByEmployeeId(@Param("tenantId") long tenantId, @Param("employeeId") long employeeId);

    /** 按 ID 升序锁定员工全部雇佣行。 */
    List<EmploymentPo> selectByEmployeeIdForUpdate(@Param("tenantId") long tenantId,
                                                   @Param("employeeId") long employeeId);

    /** 统计当前异动目标雇佣之前是否存在历史雇佣，用于区分首次入职与再次入职流水。 */
    int countPriorEmployments(@Param("tenantId") long tenantId, @Param("employeeId") long employeeId,
                              @Param("toEmploymentId") long toEmploymentId);

    /** 乐观锁更新雇佣状态与结束日（转正时结束日保持为空）。 */
    int updateStatusAndEndDate(@Param("tenantId") long tenantId, @Param("id") long id,
                               @Param("version") int version, @Param("status") String status,
                               @Param("endDate") LocalDate endDate, @Param("updaterId") long updaterId,
                               @Param("updateTime") Instant updateTime, @Param("et") Object et);
}
