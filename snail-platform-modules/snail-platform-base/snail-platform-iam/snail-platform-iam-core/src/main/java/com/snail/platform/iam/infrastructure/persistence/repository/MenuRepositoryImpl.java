package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.MenuRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.iam.domain.model.MenuData;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.menu.MenuMapper;
import com.snail.platform.iam.infrastructure.persistence.po.menu.MenuPo;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * 菜单主档持久化仓库：封装菜单查询、编码唯一校验、乐观锁更新与逻辑删除。
 */
@Repository
public class MenuRepositoryImpl implements MenuRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;

    /**
     * 创建菜单仓库。
     *
     * @param persistence IAM 模块持久化入口
     */
    public MenuRepositoryImpl(IamPersistence persistence) {
        this.persistence = persistence;
    }

    /**
     * 查询全部未删除菜单（管理端树与启动种子加载使用，顺序未指定）。
     *
     * @return 菜单数据列表
     */
    public List<MenuData> listAll() {
        return persistence.mapper(MenuMapper.class).selectList(null).stream()
                .map(MenuRepositoryImpl::toData).toList();
    }

    /**
     * 查询启用状态菜单（当前用户菜单树使用）。
     *
     * @return 菜单数据列表
     */
    public List<MenuData> listEnabled() {
        return persistence.mapper(MenuMapper.class).selectList(new LambdaQueryWrapper<MenuPo>()
                        .eq(MenuPo::getStatus, "ENABLED")).stream()
                .map(MenuRepositoryImpl::toData).toList();
    }

    /**
     * 按主键查询未删除菜单。
     *
     * @param id 菜单 ID
     * @return 菜单数据；不存在返回 null
     */
    public MenuData findById(long id) {
        return toData(persistence.mapper(MenuMapper.class).selectById(id));
    }

    /**
     * 判断菜单编码是否已被未删除菜单占用。
     *
     * @param code 菜单编码
     * @return true 表示已占用
     */
    public boolean existsCode(String code) {
        Long count = persistence.mapper(MenuMapper.class).selectCount(new LambdaQueryWrapper<MenuPo>()
                .eq(MenuPo::getCode, code)
                .eq(MenuPo::getDeleted, 0));
        return count != null && count > 0;
    }

    /**
     * 插入菜单并回填主键。
     *
     * @param data 菜单数据
     * @return 带主键的菜单数据
     */
    public MenuData insert(MenuData data) {
        MenuPo po = toPo(data);
        persistence.mapper(MenuMapper.class).insert(po);
        return toData(po);
    }

    /**
     * 以期望版本整行更新菜单（@Version 乐观锁），返回是否更新成功。
     *
     * @param data 菜单数据
     * @param expectedVersion 期望版本
     * @return true 表示影响 1 行
     */
    public boolean updateOptimistic(MenuData data, int expectedVersion) {
        MenuPo po = toPo(data);
        po.setVersion(expectedVersion);
        return persistence.mapper(MenuMapper.class).updateById(po) == 1;
    }

    /**
     * 逻辑删除菜单（deleted 置 1）。
     *
     * @param id 菜单 ID
     */
    public void deleteById(long id) {
        persistence.mapper(MenuMapper.class).deleteById(id);
    }

    /**
     * 统计指定菜单的子菜单数量（未删除）。
     *
     * @param parentId 父菜单 ID
     * @return 子菜单数量
     */
    public long countChildren(long parentId) {
        Long count = persistence.mapper(MenuMapper.class).selectCount(new LambdaQueryWrapper<MenuPo>()
                .eq(MenuPo::getParentId, parentId));
        return count == null ? 0 : count;
    }

    private static MenuData toData(MenuPo po) {
        if (po == null) {
            return null;
        }
        MenuData data = new MenuData();
        data.setId(po.getId());
        data.setCode(po.getCode());
        data.setParentId(po.getParentId());
        data.setName(po.getName());
        data.setMenuType(po.getMenuType());
        data.setPath(po.getPath());
        data.setComponent(po.getComponent());
        data.setIcon(po.getIcon());
        data.setPermissionCode(po.getPermissionCode());
        data.setSortOrder(po.getSortOrder());
        data.setVisible(po.getVisible());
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

    private static MenuPo toPo(MenuData data) {
        MenuPo po = new MenuPo();
        po.setId(data.getId());
        po.setCode(data.getCode());
        po.setParentId(data.getParentId());
        po.setName(data.getName());
        po.setMenuType(data.getMenuType());
        po.setPath(data.getPath());
        po.setComponent(data.getComponent());
        po.setIcon(data.getIcon());
        po.setPermissionCode(data.getPermissionCode());
        po.setSortOrder(data.getSortOrder());
        po.setVisible(data.getVisible());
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
