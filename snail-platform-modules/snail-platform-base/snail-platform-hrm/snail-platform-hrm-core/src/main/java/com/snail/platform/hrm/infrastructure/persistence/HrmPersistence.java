package com.snail.platform.hrm.infrastructure.persistence;

import com.snail.platform.framework.data.mybatis.MybatisModuleRegistry;
import com.snail.platform.hrm.config.HrmModule;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.stereotype.Component;

/**
 * HRM 模块 Mapper 获取入口：只从框架为 HRM 模块构建的 SqlSessionTemplate 取代理，不直连其他模块数据源。
 */
@Component
public class HrmPersistence {

    /** HRM 模块专属 SqlSessionTemplate。 */
    private final SqlSessionTemplate sqlSessionTemplate;

    /**
     * 绑定 HRM 模块持久化上下文。
     *
     * @param registry 框架模块 MyBatis 注册表
     */
    public HrmPersistence(MybatisModuleRegistry registry) {
        this.sqlSessionTemplate = registry.require(HrmModule.MODULE_ID).sqlSessionTemplate();
    }

    /**
     * 获取已注册的 Mapper 代理；参与当前 HRM 模块事务。
     *
     * @param mapperType Mapper 接口
     * @param <T> Mapper 类型
     * @return Mapper 代理
     */
    public <T> T mapper(Class<T> mapperType) {
        return sqlSessionTemplate.getMapper(mapperType);
    }
}
