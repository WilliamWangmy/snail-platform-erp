package com.snail.platform.hrm.application.repository;

import com.snail.platform.framework.core.query.PageQuery;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.hrm.application.domain.EmployeeChangeData;
import java.time.LocalDate;

/**
 * 只追加异动流水仓库端口。
 */
public interface EmployeeChangeRepository {

    /** 按租户内幂等键查询已成功流水。 */
    EmployeeChangeData findByRequestId(long tenantId, String requestId);

    /** 统计员工指定生效日已有成功流水数量。 */
    int countByEmployeeAndEffectiveDate(long tenantId, long employeeId, LocalDate effectiveDate);

    /** 分页查询员工异动时间线。 */
    PageResult<EmployeeChangeData> page(long tenantId, long employeeId, String changeType,
                                        LocalDate fromDate, LocalDate toDate, PageQuery query);

    /** 追加异动流水并返回含自增 ID 与创建审计字段的数据。 */
    EmployeeChangeData insert(EmployeeChangeData change);
}
