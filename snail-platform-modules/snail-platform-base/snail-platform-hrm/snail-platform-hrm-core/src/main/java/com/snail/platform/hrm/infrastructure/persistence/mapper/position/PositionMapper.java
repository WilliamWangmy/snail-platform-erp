package com.snail.platform.hrm.infrastructure.persistence.mapper.position;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.snail.platform.hrm.infrastructure.persistence.po.position.PositionPo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 岗位主数据租户内数据访问；更新带乐观锁版本与可信审计参数。
 */
@Mapper
public interface PositionMapper extends BaseMapper<PositionPo> {

    /** 按租户查询单个未删除岗位。 */
    PositionPo selectCurrentById(@Param("tenantId") long tenantId, @Param("id") long id);

    /** 按租户锁定单个未删除岗位。 */
    PositionPo selectCurrentByIdForUpdate(@Param("tenantId") long tenantId, @Param("id") long id);

    /** 按 ID 批量查询未删除岗位，供员工摘要批量装配。 */
    List<PositionPo> selectCurrentByIds(@Param("tenantId") long tenantId, @Param("ids") List<Long> ids);

    /** 统计租户内编码占用的岗位数量。 */
    int countByCode(@Param("tenantId") long tenantId, @Param("code") String code);

    /** 按组织、状态与关键字分页查询岗位，固定按排序号与 ID 排序。 */
    IPage<PositionPo> selectPageByFilter(IPage<PositionPo> page,
                                         @Param("tenantId") long tenantId,
                                         @Param("orgId") Long orgId,
                                         @Param("status") String status,
                                         @Param("keyword") String keyword);

    /** 统计指定业务日在该岗位有效（半开区间）的任职数量。 */
    int countEffectiveAssignments(@Param("tenantId") long tenantId, @Param("positionId") long positionId,
                                  @Param("asOf") LocalDate asOf);

    /** 乐观锁更新岗位排序号与更新审计。 */
    int updateBasic(@Param("tenantId") long tenantId, @Param("id") long id, @Param("version") int version,
                    @Param("sortOrder") int sortOrder, @Param("updaterId") long updaterId,
                    @Param("updateTime") Instant updateTime, @Param("et") Object et);

    /** 乐观锁更新岗位启停用状态与更新审计。 */
    int updateStatus(@Param("tenantId") long tenantId, @Param("id") long id, @Param("version") int version,
                     @Param("status") String status, @Param("updaterId") long updaterId,
                     @Param("updateTime") Instant updateTime, @Param("et") Object et);
}
