package com.snail.platform.framework.data.mybatis;

import java.util.List;
import java.util.Objects;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionTemplate;

/**
 * 单个模块的 MyBatis-Plus 持久化上下文，所有 Mapper 只可经该模块模板访问其逻辑数据源。
 *
 * @param moduleId 模块 id
 * @param sqlSessionFactory 该模块独立的会话工厂
 * @param sqlSessionTemplate 参与该模块 Spring 事务的会话模板
 * @param mapperTypes 已注册的 Mapper 接口
 */
public record ModuleMybatisContext(
        String moduleId,
        SqlSessionFactory sqlSessionFactory,
        SqlSessionTemplate sqlSessionTemplate,
        List<Class<?>> mapperTypes) {

    /**
     * 校验必填上下文组件并冻结 Mapper 列表；mapperTypes 为 null 时归为空列表。
     *
     * @throws NullPointerException moduleId、sqlSessionFactory 或 sqlSessionTemplate 为空
     */
    public ModuleMybatisContext {
        Objects.requireNonNull(moduleId, "moduleId");
        Objects.requireNonNull(sqlSessionFactory, "sqlSessionFactory");
        Objects.requireNonNull(sqlSessionTemplate, "sqlSessionTemplate");
        // 防御性拷贝已注册 Mapper，避免外部列表修改影响上下文
        mapperTypes = mapperTypes == null ? List.of() : List.copyOf(mapperTypes);
    }
}
