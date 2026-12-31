package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.PermissionRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.iam.api.dto.permission.PermissionView;
import com.snail.platform.iam.domain.model.PermissionData;
import com.snail.platform.iam.infrastructure.convert.PermissionConverter;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.permission.PermissionMapper;
import com.snail.platform.iam.infrastructure.persistence.po.permission.PermissionPo;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;

/**
 * 权限码目录持久化仓库：封装权限码注册、目录查询与启用权限码集合查询。
 */
@Repository
public class PermissionRepositoryImpl implements PermissionRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;
    /** 权限码 PO → 视图转换器。 */
    private final PermissionConverter permissionConverter;

    /**
     * 创建权限码仓库。
     *
     * @param persistence IAM 模块持久化入口
     * @param permissionConverter 权限码视图转换器
     */
    public PermissionRepositoryImpl(IamPersistence persistence, PermissionConverter permissionConverter) {
        this.persistence = persistence;
        this.permissionConverter = permissionConverter;
    }

    /**
     * 判断权限码是否已注册（未删除）。
     *
     * @param permissionCode 权限码
     * @return true 表示已存在
     */
    public boolean existsByCode(String permissionCode) {
        Long count = persistence.mapper(PermissionMapper.class).selectCount(new LambdaQueryWrapper<PermissionPo>()
                .eq(PermissionPo::getPermissionCode, permissionCode));
        return count != null && count > 0;
    }

    /**
     * 插入权限码并回填主键。
     *
     * @param data 权限码数据
     * @return 带主键的权限码数据
     */
    public PermissionData insert(PermissionData data) {
        PermissionPo po = toPo(data);
        persistence.mapper(PermissionMapper.class).insert(po);
        data.setId(po.getId());
        return data;
    }

    /**
     * 查询全域权限码目录视图，按权限码升序。
     *
     * @return 权限码视图列表
     */
    public List<PermissionView> listViewsOrderByCode() {
        return persistence.mapper(PermissionMapper.class).selectList(new LambdaQueryWrapper<PermissionPo>()
                        .orderByAsc(PermissionPo::getPermissionCode)).stream()
                .map(permissionConverter::toView).toList();
    }

    /**
     * 查询全部未删除权限码（不区分启停，启动种子判断缺失码使用）。
     *
     * @return 权限码集合
     */
    public Set<String> listAllCodes() {
        return persistence.mapper(PermissionMapper.class).selectList(null).stream()
                .map(PermissionPo::getPermissionCode).collect(Collectors.toSet());
    }

    /**
     * 查询启用权限码（不区分租户），启动种子授予管理员角色使用。
     *
     * @return 启用权限码集合
     */
    public Set<String> listEnabledCodes() {
        return persistence.mapper(PermissionMapper.class).selectList(new LambdaQueryWrapper<PermissionPo>()
                        .eq(PermissionPo::getDeleted, 0).eq(PermissionPo::getStatus, "ENABLED")).stream()
                .map(PermissionPo::getPermissionCode).collect(Collectors.toSet());
    }

    /**
     * 查询给定权限码中处于启用状态的注册码。
     *
     * @param codes 待校验权限码集合
     * @return 命中的启用权限码集合
     */
    public Set<String> listEnabledCodesIn(Collection<String> codes) {
        return persistence.mapper(PermissionMapper.class).selectList(new LambdaQueryWrapper<PermissionPo>()
                        .eq(PermissionPo::getStatus, "ENABLED")
                        .in(PermissionPo::getPermissionCode, codes)).stream()
                .map(PermissionPo::getPermissionCode).collect(Collectors.toSet());
    }

    /**
     * 权限码数据转视图。
     *
     * @param data 权限码数据
     * @return 权限码视图
     */
    public PermissionView toView(PermissionData data) {
        return permissionConverter.toView(toPo(data));
    }

    private static PermissionPo toPo(PermissionData data) {
        PermissionPo po = new PermissionPo();
        po.setId(data.getId());
        po.setPermissionCode(data.getPermissionCode());
        po.setDomain(data.getDomain());
        po.setResource(data.getResource());
        po.setAction(data.getAction());
        po.setDescription(data.getDescription());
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
