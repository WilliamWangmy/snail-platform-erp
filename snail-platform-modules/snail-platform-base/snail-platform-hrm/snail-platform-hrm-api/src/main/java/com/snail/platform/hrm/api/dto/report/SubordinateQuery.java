package com.snail.platform.hrm.api.dto.report;

import com.snail.platform.framework.core.query.PageQuery;
import java.time.LocalDate;

/**
 * 任职下属分页查询条件。
 *
 * @param asOf 有效日期，空时使用业务日
 * @param pageNum 页码
 * @param pageSize 每页条数
 */
public record SubordinateQuery(LocalDate asOf, Integer pageNum, Integer pageSize) implements PageQuery {
}
