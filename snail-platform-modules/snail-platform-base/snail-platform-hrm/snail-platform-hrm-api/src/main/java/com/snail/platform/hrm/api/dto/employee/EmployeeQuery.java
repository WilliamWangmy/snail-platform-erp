package com.snail.platform.hrm.api.dto.employee;

import com.snail.platform.framework.core.query.PageQuery;
import java.time.LocalDate;

/**
 * 当前有效员工分页查询条件。
 *
 * @param keyword 工号或姓名关键字，可空
 * @param orgId 当前主任职组织过滤，可空
 * @param asOf 查询基准日，空时使用服务端业务日
 * @param pageNum 页码
 * @param pageSize 每页条数
 */
public record EmployeeQuery(String keyword, Long orgId, LocalDate asOf, Integer pageNum, Integer pageSize)
        implements PageQuery {
}
