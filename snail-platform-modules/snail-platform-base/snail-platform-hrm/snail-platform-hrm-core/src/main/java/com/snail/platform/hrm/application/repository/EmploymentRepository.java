package com.snail.platform.hrm.application.repository;

import com.snail.platform.hrm.application.domain.EmploymentData;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 雇佣关系仓库端口。
 */
public interface EmploymentRepository {

    /** 查询单个未删除雇佣。 */
    EmploymentData findById(long tenantId, long id);

    /** 查询员工全部雇佣历史。 */
    List<EmploymentData> findByEmployeeId(long tenantId, long employeeId);

    /** 按 ID 升序锁定员工全部雇佣。 */
    List<EmploymentData> lockByEmployeeId(long tenantId, long employeeId);

    /** 统计目标雇佣之前的历史雇佣数量。 */
    int countPriorEmployments(long tenantId, long employeeId, long toEmploymentId);

    /** 新增雇佣并返回含自增 ID 与审计字段的数据。 */
    EmploymentData insert(EmploymentData employment);

    /** 乐观锁更新雇佣状态与结束日。 */
    int updateStatusAndEndDate(long tenantId, long id, int version, String status, LocalDate endDate,
                               long updaterId, Instant updateTime);
}
