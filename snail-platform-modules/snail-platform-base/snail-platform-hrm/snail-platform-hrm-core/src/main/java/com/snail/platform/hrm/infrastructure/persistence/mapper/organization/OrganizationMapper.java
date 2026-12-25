package com.snail.platform.hrm.infrastructure.persistence.mapper.organization;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.organization.OrganizationPo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 组织与名称关联的租户内数据访问；写操作带租户、版本与可信审计参数。
 */
@Mapper
public interface OrganizationMapper extends BaseMapper<OrganizationPo> {

    /** 按租户查询全部未删除组织，按排序号与 ID 稳定排序。 */
    List<OrganizationPo> selectAllByTenant(@Param("tenantId") long tenantId);

    /** 锁定租户内全部未删除组织行，作为组织树写操作的互斥手段。 */
    List<OrganizationPo> selectAllForUpdate(@Param("tenantId") long tenantId);

    /** 按 ID 批量查询未删除组织，供名称/法人装配。 */
    List<OrganizationPo> selectCurrentByIds(@Param("tenantId") long tenantId, @Param("ids") List<Long> ids);

    /** 按 ID 升序锁定目标组织行，避免并发停用与新引用交错。 */
    List<OrganizationPo> selectCurrentByIdsForUpdate(@Param("tenantId") long tenantId, @Param("ids") List<Long> ids);

    /** 按租户查询单个未删除组织。 */
    OrganizationPo selectCurrentById(@Param("tenantId") long tenantId, @Param("id") long id);

    /** 按租户锁定单个未删除组织。 */
    OrganizationPo selectCurrentByIdForUpdate(@Param("tenantId") long tenantId, @Param("id") long id);

    /** 统计组织下启用岗位数量。 */
    int countEnabledPositions(@Param("tenantId") long tenantId, @Param("orgId") long orgId);

    /** 统计指定业务日在该组织有效（半开区间）的任职数量。 */
    int countEffectiveAssignments(@Param("tenantId") long tenantId, @Param("orgId") long orgId,
                                  @Param("asOf") LocalDate asOf);

    /** 统计该组织作为雇佣法人且尚未结束的雇佣数量。 */
    int countActiveLegalEntityEmployments(@Param("tenantId") long tenantId, @Param("orgId") long orgId);

    /** 乐观锁更新组织排序号与更新审计。 */
    int updateBasic(@Param("tenantId") long tenantId, @Param("id") long id, @Param("version") int version,
                    @Param("sortOrder") int sortOrder, @Param("updaterId") long updaterId,
                    @Param("updateTime") Instant updateTime, @Param("et") Object et);

    /** 乐观锁更新组织父节点、排序号与更新审计。 */
    int updateMove(@Param("tenantId") long tenantId, @Param("id") long id, @Param("version") int version,
                   @Param("parentId") Long parentId, @Param("sortOrder") int sortOrder,
                   @Param("updaterId") long updaterId, @Param("updateTime") Instant updateTime, @Param("et") Object et);

    /** 乐观锁更新组织启停用状态与更新审计。 */
    int updateStatus(@Param("tenantId") long tenantId, @Param("id") long id, @Param("version") int version,
                     @Param("status") String status, @Param("updaterId") long updaterId,
                     @Param("updateTime") Instant updateTime, @Param("et") Object et);
}
