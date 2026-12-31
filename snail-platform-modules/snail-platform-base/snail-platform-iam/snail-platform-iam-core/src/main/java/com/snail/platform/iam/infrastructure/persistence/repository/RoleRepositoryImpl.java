package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.RoleRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.iam.api.dto.role.RoleView;
import com.snail.platform.iam.domain.model.RoleData;
import com.snail.platform.iam.infrastructure.convert.RoleConverter;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.RoleMapper;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePo;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * 角色持久化仓库：封装角色主档读写与 PO → 领域数据/视图转换。
 */
@Repository
public class RoleRepositoryImpl implements RoleRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;
    /** 角色 PO → 视图转换器。 */
    private final RoleConverter roleConverter;

    /**
     * 创建角色仓库。
     *
     * @param persistence IAM 模块持久化入口
     * @param roleConverter 角色视图转换器
     */
    public RoleRepositoryImpl(IamPersistence persistence, RoleConverter roleConverter) {
        this.persistence = persistence;
        this.roleConverter = roleConverter;
    }

    /**
     * 按租户与主键查询未删除角色。
     *
     * @param tenantId 租户 ID
     * @param id 角色 ID
     * @return 角色数据；不存在或跨租户返回 null
     */
    public RoleData findInTenant(long tenantId, long id) {
        return toData(persistence.mapper(RoleMapper.class).selectOne(new LambdaQueryWrapper<RolePo>()
                .eq(RolePo::getTenantId, tenantId)
                .eq(RolePo::getId, id)
                .eq(RolePo::getDeleted, 0)));
    }

    /**
     * 按租户与编码查询未删除角色。
     *
     * @param tenantId 租户 ID
     * @param code 角色编码
     * @return 角色数据；不存在返回 null
     */
    public RoleData findByTenantAndCode(long tenantId, String code) {
        return toData(persistence.mapper(RoleMapper.class).selectOne(new LambdaQueryWrapper<RolePo>()
                .eq(RolePo::getTenantId, tenantId)
                .eq(RolePo::getCode, code)
                .eq(RolePo::getDeleted, 0)));
    }

    /**
     * 判断角色编码在租户内是否已存在（未删除角色）。
     *
     * @param tenantId 租户 ID
     * @param code 角色编码
     * @return true 表示已存在
     */
    public boolean existsCode(long tenantId, String code) {
        Long count = persistence.mapper(RoleMapper.class).selectCount(new LambdaQueryWrapper<RolePo>()
                .eq(RolePo::getTenantId, tenantId)
                .eq(RolePo::getCode, code)
                .eq(RolePo::getDeleted, 0));
        return count != null && count > 0;
    }

    /**
     * 插入角色并回填主键。
     *
     * @param data 角色数据
     * @return 带主键的角色数据
     */
    public RoleData insert(RoleData data) {
        RolePo po = toPo(data);
        persistence.mapper(RoleMapper.class).insert(po);
        return toData(po);
    }

    /**
     * 以期望版本整行更新角色（@Version 乐观锁），返回是否更新成功。
     *
     * @param data 角色数据
     * @param expectedVersion 期望版本
     * @return true 表示影响 1 行
     */
    public boolean updateOptimistic(RoleData data, int expectedVersion) {
        RolePo po = toPo(data);
        po.setVersion(expectedVersion);
        return persistence.mapper(RoleMapper.class).updateById(po) == 1;
    }

    /**
     * 查询租户全部未删除角色，按编码升序。
     *
     * @param tenantId 租户 ID
     * @return 角色数据列表
     */
    public List<RoleData> listByTenantOrderByCode(long tenantId) {
        return persistence.mapper(RoleMapper.class).selectList(new LambdaQueryWrapper<RolePo>()
                        .eq(RolePo::getTenantId, tenantId)
                        .eq(RolePo::getDeleted, 0)
                        .orderByAsc(RolePo::getCode)).stream()
                .map(RoleRepositoryImpl::toData).toList();
    }

    /**
     * 按主键集合查询租户内启用角色。
     *
     * @param tenantId 租户 ID
     * @param roleIds 角色 ID 集合
     * @return 角色数据列表
     */
    public List<RoleData> listEnabledByIds(long tenantId, Collection<Long> roleIds) {
        return persistence.mapper(RoleMapper.class).selectList(new LambdaQueryWrapper<RolePo>()
                        .eq(RolePo::getTenantId, tenantId)
                        .eq(RolePo::getStatus, "ENABLED")
                        .in(RolePo::getId, roleIds)).stream()
                .map(RoleRepositoryImpl::toData).toList();
    }

    /**
     * 角色数据转视图。
     *
     * @param data 角色数据
     * @return 角色视图
     */
    public RoleView toView(RoleData data) {
        return roleConverter.toView(toPo(data));
    }

    private static RoleData toData(RolePo po) {
        if (po == null) {
            return null;
        }
        RoleData data = new RoleData();
        data.setId(po.getId());
        data.setTenantId(po.getTenantId());
        data.setCode(po.getCode());
        data.setName(po.getName());
        data.setDataScopeDefault(po.getDataScopeDefault());
        data.setStatus(po.getStatus());
        data.setCreatorId(po.getCreatorId());
        data.setCreatorName(po.getCreatorName());
        data.setCreateTime(po.getCreateTime());
        data.setUpdaterId(po.getUpdaterId());
        data.setUpdateTime(po.getUpdateTime());
        data.setDeleted(po.getDeleted());
        data.setVersion(po.getVersion());
        return data;
    }

    private static RolePo toPo(RoleData data) {
        RolePo po = new RolePo();
        po.setId(data.getId());
        po.setTenantId(data.getTenantId());
        po.setCode(data.getCode());
        po.setName(data.getName());
        po.setDataScopeDefault(data.getDataScopeDefault());
        po.setStatus(data.getStatus());
        po.setCreatorId(data.getCreatorId());
        po.setCreatorName(data.getCreatorName());
        po.setCreateTime(data.getCreateTime());
        po.setUpdaterId(data.getUpdaterId());
        po.setUpdateTime(data.getUpdateTime());
        po.setDeleted(data.getDeleted());
        po.setVersion(data.getVersion());
        return po;
    }
}
