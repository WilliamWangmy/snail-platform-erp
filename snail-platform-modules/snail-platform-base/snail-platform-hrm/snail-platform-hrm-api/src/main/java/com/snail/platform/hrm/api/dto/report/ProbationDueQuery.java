package com.snail.platform.hrm.api.dto.report;

import com.snail.platform.framework.core.query.PageQuery;
import java.time.LocalDate;

/**
 * 试用期到期人员查询条件；dueFrom 与 dueTo 必填且为闭区间。
 *
 * @param dueFrom 试用期结束日起始日
 * @param dueTo 试用期结束日结束日
 * @param orgId 当前主任职组织过滤，可空
 * @param pageNum 页码
 * @param pageSize 每页条数
 */
public record ProbationDueQuery(LocalDate dueFrom, LocalDate dueTo, Long orgId, Integer pageNum, Integer pageSize)
        implements PageQuery {
}
