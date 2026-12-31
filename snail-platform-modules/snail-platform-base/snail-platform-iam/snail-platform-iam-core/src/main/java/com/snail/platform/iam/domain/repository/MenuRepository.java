package com.snail.platform.iam.domain.repository;

import com.snail.platform.iam.domain.model.MenuData;
import java.util.List;

/**
 * MenuRepository 领域仓库端口（实现位于基础设施持久层）。
 * 菜单主档持久化仓库：封装菜单查询、编码唯一校验、乐观锁更新与逻辑删除。
 */
public interface MenuRepository {

    public List<MenuData> listAll();

    public List<MenuData> listEnabled();

    public MenuData findById(long id);

    public boolean existsCode(String code);

    public MenuData insert(MenuData data);

    public boolean updateOptimistic(MenuData data, int expectedVersion);

    public void deleteById(long id);

    public long countChildren(long parentId);

}
