package com.snail.platform.hrm.application.repository;

import com.snail.platform.hrm.application.domain.OrganizationData;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 组织主数据仓库端口：业务层仅通过语义化方法读写组织，不感知持久化实现。
 */
public interface OrganizationRepository {

    /** 查询租户内全部未删除组织。 */
    List<OrganizationData> findAll(long tenantId);

    /** 锁定租户内全部未删除组织。 */
    List<OrganizationData> lockAll(long tenantId);

    /** 查询单个未删除组织。 */
    OrganizationData findById(long tenantId, long id);

    /** 锁定单个未删除组织。 */
    OrganizationData lockById(long tenantId, long id);

    /** 按 ID 批量查询未删除组织。 */
    List<OrganizationData> findByIds(long tenantId, List<Long> ids);

    /** 按 ID 批量锁定未删除组织。 */
    List<OrganizationData> lockByIds(long tenantId, List<Long> ids);

    /** 查询指定组织类型的未删除组织 ID，按 ID 升序。 */
    List<Long> findIdsByOrgType(long tenantId, String orgType);

    /** 新增组织并返回含自增 ID 与审计字段的数据。 */
    OrganizationData insert(OrganizationData organization);

    /** 乐观锁更新排序号。 */
    int updateBasic(long tenantId, long id, int version, int sortOrder, long updaterId, Instant updateTime);

    /** 乐观锁更新父节点与排序号。 */
    int updateMove(long tenantId, long id, int version, Long parentId, int sortOrder, long updaterId,
                   Instant updateTime);

    /** 乐观锁更新启停用状态。 */
    int updateStatus(long tenantId, long id, int version, String status, long updaterId, Instant updateTime);

    /** 统计组织下启用岗位数量。 */
    int countEnabledPositions(long tenantId, long orgId);

    /** 统计指定业务日在该组织有效的任职数量。 */
    int countEffectiveAssignments(long tenantId, long orgId, LocalDate asOf);

    /** 统计该组织作为雇佣法人且未结束的雇佣数量。 */
    int countActiveLegalEntityEmployments(long tenantId, long orgId);
}
