package com.snail.erp.common.config;

import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.mybatis.MybatisModuleRegistry;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.stereotype.Component;

/**
 * common MyBatis 会话入口；所有 Mapper 都绑定 common 模块自己的逻辑数据源。
 */
@Component
public class CommonPersistence {

    /** MyBatis 模块会话注册表。 */
    private final MybatisModuleRegistry registry;

    /**
     * 创建持久化入口并确认 common 数据源已注册。
     *
     * @param registry MyBatis 模块注册表
     * @param dataSources 模块数据源注册表
     */
    public CommonPersistence(MybatisModuleRegistry registry, ModuleDataSourceRegistry dataSources) {
        dataSources.require(CommonModule.MODULE_ID);
        this.registry = registry;
    }

    /**
     * 取得 common 模块的 SqlSessionTemplate。
     *
     * @return 当前模块会话模板
     */
    public SqlSessionTemplate sqlSession() {
        return registry.require(CommonModule.MODULE_ID).sqlSessionTemplate();
    }

    /**
     * 为 common 模块 Mapper 接口创建代理。
     *
     * @param type Mapper 接口
     * @param <T> Mapper 类型
     * @return Mapper 代理
     */
    public <T> T mapper(Class<T> type) {
        return sqlSession().getMapper(type);
    }
}
