package com.snail.platform.hrm.api.dto.change;

import com.snail.platform.framework.core.query.PageQuery;
import com.snail.platform.hrm.api.enums.change.ChangeType;
import java.time.LocalDate;

/**
 * 员工异动历史分页查询条件。
 *
 * @param changeType 异动类型过滤，可空
 * @param fromDate 生效日起始日（含），可空
 * @param toDate 生效日结束日（含），可空
 * @param pageNum 页码
 * @param pageSize 每页条数
 */
public record ChangeQuery(ChangeType changeType, LocalDate fromDate, LocalDate toDate, Integer pageNum,
                          Integer pageSize) implements PageQuery {
}
