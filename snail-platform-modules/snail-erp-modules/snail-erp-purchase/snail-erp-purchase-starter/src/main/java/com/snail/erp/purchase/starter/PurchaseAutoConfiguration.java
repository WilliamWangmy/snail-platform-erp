package com.snail.erp.purchase.starter;

import com.snail.erp.common.api.facade.NumberingFacade;
import com.snail.erp.purchase.api.facade.PurchaseFacade;
import com.snail.erp.purchase.application.PurchaseFacadeImpl;
import com.snail.erp.purchase.application.PurchaseOrderService;
import com.snail.erp.purchase.infrastructure.PurchaseOrderRepository;
import com.snail.erp.purchase.web.PurchaseOrderController;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 采购管理系统 Starter 自动装配入口。
 *
 * <p>装配链路：JdbcTemplate（由 Spring Boot JDBC 自动配置提供）→ 采购单仓储 →
 * 采购单应用服务（依赖通用支撑服务的编号契约）→ Facade 实现；
 * 同时注册 REST 控制器。全部 Bean 使用 {@code @ConditionalOnMissingBean}，
 * 允许装配方按需覆盖。</p>
 */
@AutoConfiguration
@ConditionalOnClass(JdbcTemplate.class)
public class PurchaseAutoConfiguration {

    /**
     * 注册采购单仓储。
     *
     * @param jdbcTemplate JDBC 模板（Spring Boot 自动配置提供的 Bean）
     * @param schema       purchase 模块归属 Schema，来自装配组合配置
     * @return 绑定当前数据源的采购单仓储
     */
    @Bean
    @ConditionalOnMissingBean
    public PurchaseOrderRepository purchaseOrderRepository(
            JdbcTemplate jdbcTemplate,
            @Value("${snail.module.schema.snail-erp-purchase:}") String schema) {
        // 仓储无状态，仅持有 JdbcTemplate 与 Schema 限定
        return new PurchaseOrderRepository(jdbcTemplate, schema);
    }

    /**
     * 注册采购单应用服务。
     *
     * <p>编号契约 {@link NumberingFacade} 由通用支撑服务 Starter 提供；
     * 组合中缺少 common 模块时此 Bean 创建失败，装配校验会在启动阶段拦截。</p>
     *
     * @param repository      采购单仓储
     * @param numberingFacade 编号服务契约
     * @return 承载业务校验与事务的应用服务
     */
    @Bean
    @ConditionalOnMissingBean
    public PurchaseOrderService purchaseOrderService(PurchaseOrderRepository repository,
                                                     NumberingFacade numberingFacade) {
        // 应用服务依赖仓储与编号契约完成业务闭环
        return new PurchaseOrderService(repository, numberingFacade);
    }

    /**
     * 注册 PurchaseFacade 契约的进程内实现。
     *
     * @param orderService 采购单应用服务
     * @return 面向模块间调用的 Facade Bean，契约类型为 PurchaseFacade
     */
    @Bean
    @ConditionalOnMissingBean(PurchaseFacade.class)
    public PurchaseFacade purchaseFacade(PurchaseOrderService orderService) {
        // 以契约接口类型暴露，调用方只依赖 api 包
        return new PurchaseFacadeImpl(orderService);
    }

    /**
     * 注册采购单 REST 控制器。
     *
     * @param orderService 采购单应用服务
     * @return 暴露 /purchase/orders 接口的控制器
     */
    @Bean
    @ConditionalOnMissingBean
    public PurchaseOrderController purchaseOrderController(PurchaseOrderService orderService) {
        // 控制器与应用服务共用同一业务入口
        return new PurchaseOrderController(orderService);
    }
}
