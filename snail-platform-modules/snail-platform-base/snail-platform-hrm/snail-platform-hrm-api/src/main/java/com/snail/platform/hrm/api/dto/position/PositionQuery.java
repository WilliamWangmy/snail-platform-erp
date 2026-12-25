package com.snail.platform.hrm.api.dto.position;

import com.snail.platform.framework.core.query.PageQuery;

/**
 * 岗位分页查询条件。
 *
 * @param orgId 所属组织过滤，可空
 * @param status 启停用状态过滤，可空
 * @param keyword 编码或名称关键字，可空
 * @param pageNum 页码
 * @param pageSize 每页条数
 */
public record PositionQuery(Long orgId, String status, String keyword, Integer pageNum, Integer pageSize)
        implements PageQuery {
}
