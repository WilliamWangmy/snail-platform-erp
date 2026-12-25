package com.snail.platform.hrm.api.dto.report;

import com.snail.platform.framework.core.query.PageQuery;
import java.time.LocalDate;

/**
 * 某日花名册分页查询条件。
 *
 * @param asOf 花名册日期，空时使用业务日
 * @param orgId 组织过滤，可空
 * @param includeSubtree 是否包含当前组织子树，默认 false
 * @param includeProbation 是否包含试用状态，默认 true
 * @param pageNum 页码
 * @param pageSize 每页条数
 */
public record RosterQuery(LocalDate asOf, Long orgId, Boolean includeSubtree, Boolean includeProbation,
                          Integer pageNum, Integer pageSize) implements PageQuery {
}
