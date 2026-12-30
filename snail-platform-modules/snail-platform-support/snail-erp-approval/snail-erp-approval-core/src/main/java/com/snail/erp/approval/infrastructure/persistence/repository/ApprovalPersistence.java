package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.mybatis.MybatisModuleRegistry;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.stereotype.Component;

/**
 * 审批模块 MyBatis 会话入口，绑定审批模块自己的逻辑数据源。
 */
@Component
public class ApprovalPersistence {

    private static final String MODULE_ID = "snail-erp-approval";

    private final MybatisModuleRegistry registry;

    public ApprovalPersistence(MybatisModuleRegistry registry, ModuleDataSourceRegistry dataSources) {
        dataSources.require(MODULE_ID);
        this.registry = registry;
    }

    /** 当前审批模块的 SqlSession 模板。 */
    public SqlSessionTemplate sqlSession() {
        return registry.require(MODULE_ID).sqlSessionTemplate();
    }

    /** 获取审批模块 Mapper 代理。 */
    public <T> T mapper(Class<T> type) {
        return sqlSession().getMapper(type);
    }
}
