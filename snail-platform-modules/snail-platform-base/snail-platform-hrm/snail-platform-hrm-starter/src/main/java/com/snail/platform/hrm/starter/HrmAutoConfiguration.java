package com.snail.platform.hrm.starter;

import com.snail.platform.hrm.api.facade.HrmFacade;
import com.snail.platform.hrm.core.application.DepartmentService;
import com.snail.platform.hrm.core.application.HrmFacadeImpl;
import com.snail.platform.hrm.core.infrastructure.DepartmentRepository;
import com.snail.platform.hrm.core.web.DepartmentController;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 组织人事系统 Starter 自动装配入口。
 *
 * <p>装配链路：JdbcTemplate（由 Spring Boot JDBC 自动配置提供）→ 部门仓储 →
 * 部门应用服务 → Facade 实现；同时注册 REST 控制器。
 * 全部 Bean 使用 {@code @ConditionalOnMissingBean}，允许装配方按需覆盖。</p>
 */
@AutoConfiguration
@ConditionalOnClass(JdbcTemplate.class)
public class HrmAutoConfiguration {

    /**
     * 注册部门仓储。
     *
     * @param jdbcTemplate JDBC 模板（Spring Boot 自动配置提供的 Bean）
     * @param schema       hrm 模块归属 Schema，来自装配组合配置
     * @return 绑定当前数据源的部门仓储
     */
    @Bean
    @ConditionalOnMissingBean
    public DepartmentRepository departmentRepository(
            JdbcTemplate jdbcTemplate,
            @Value("${snail.module.schema.snail-platform-hrm:}") String schema) {
        // 仓储无状态，仅持有 JdbcTemplate 与 Schema 限定
        return new DepartmentRepository(jdbcTemplate, schema);
    }

    /**
     * 注册部门应用服务。
     *
     * @param repository 部门仓储
     * @return 承载业务校验与事务的应用服务
     */
    @Bean
    @ConditionalOnMissingBean
    public DepartmentService departmentService(DepartmentRepository repository) {
        // 应用服务依赖仓储完成读写
        return new DepartmentService(repository);
    }

    /**
     * 注册 HrmFacade 契约的进程内实现。
     *
     * @param departmentService 部门应用服务
     * @return 面向模块间调用的 Facade Bean，契约类型为 HrmFacade
     */
    @Bean
    @ConditionalOnMissingBean(HrmFacade.class)
    public HrmFacade hrmFacade(DepartmentService departmentService) {
        // 以契约接口类型暴露，调用方只依赖 api 包
        return new HrmFacadeImpl(departmentService);
    }

    /**
     * 注册部门 REST 控制器。
     *
     * @param departmentService 部门应用服务
     * @return 暴露 /hrm/departments 接口的控制器
     */
    @Bean
    @ConditionalOnMissingBean
    public DepartmentController departmentController(DepartmentService departmentService) {
        // 控制器与应用服务共用同一业务入口
        return new DepartmentController(departmentService);
    }
}
