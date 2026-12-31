package com.snail.platform.hrm.application.repository;

import com.snail.platform.framework.core.query.PageQuery;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.hrm.application.domain.PositionData;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 岗位主数据仓库端口。
 */
public interface PositionRepository {

    /** 查询单个未删除岗位。 */
    PositionData findById(long tenantId, long id);

    /** 锁定单个未删除岗位。 */
    PositionData lockById(long tenantId, long id);

    /** 按 ID 批量查询未删除岗位。 */
    List<PositionData> findByIds(long tenantId, List<Long> ids);

    /** 统计租户内编码占用的岗位数量。 */
    int countByCode(long tenantId, String code);

    /** 按组织、状态与关键字分页查询岗位。 */
    PageResult<PositionData> page(long tenantId, Long orgId, String status, String keyword, PageQuery query);

    /** 统计指定业务日在该岗位有效的任职数量。 */
    int countEffectiveAssignments(long tenantId, long positionId, LocalDate asOf);

    /** 新增岗位并返回含自增 ID 与审计字段的数据。 */
    PositionData insert(PositionData position);

    /** 乐观锁更新排序号。 */
    int updateBasic(long tenantId, long id, int version, int sortOrder, long updaterId, Instant updateTime);

    /** 乐观锁更新启停用状态。 */
    int updateStatus(long tenantId, long id, int version, String status, long updaterId, Instant updateTime);
}
