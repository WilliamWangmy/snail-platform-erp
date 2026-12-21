package com.snail.preset.trade;

import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 简单进销存产品 装配级数据库迁移配置。
 *
 * <p>组合内含迁移脚本的模块各自拥有独立 Schema（一服务一 Schema），
 * 而 Spring Boot 的 Flyway 自动配置只支持单一实例，无法按 Schema 分治；
 * 因此本装配应用关闭自动配置（spring.flyway.enabled=false），
 * 为每个含迁移的模块显式创建独立 Flyway 实例：
 * 各实例在归属 Schema 内维护自己的迁移历史表，互不干扰。</p>
 *
 * <p>不含迁移脚本的模块（iam、mdm、inventory）在此阶段无需实例；
 * 后续模块补充迁移时，在此按同样方式追加即可。</p>
 */
@Configuration(proxyBeanMethods = false)
public class TradeAppMigrationConfig {

    /**
     * 通用支撑服务（common）模块的迁移实例。
     *
     * <p>创建 snail_erp_common Schema 并执行其迁移脚本
     * （number_sequence 编号序列表）；迁移历史表置于该 Schema 内。</p>
     *
     * @param dataSource 装配应用的数据源
     * @return 配置完成的 Flyway 实例（Bean 初始化阶段自动执行 migrate）
     */
    @Bean(initMethod = "migrate")
    public Flyway commonFlyway(DataSource dataSource) {
        return Flyway.configure()
                // 复用装配应用数据源，迁移在连接级默认权限下执行
                .dataSource(dataSource)
                // 迁移脚本位置与 common 模块 snail-module.yml 的 migrations 声明一致
                .locations("classpath:db/migration/snail_erp_common")
                // 归属 Schema：不存在时由 Flyway 自动创建
                .schemas("snail_erp_common")
                // 迁移历史表放在归属 Schema 内，与其他模块隔离
                .defaultSchema("snail_erp_common")
                .load();
    }

    /**
     * 采购管理（purchase）模块的迁移实例。
     *
     * <p>创建 snail_erp_purchase Schema 并执行其迁移脚本
     * （purchase_order 采购单表）；迁移历史表置于该 Schema 内。</p>
     *
     * @param dataSource 装配应用的数据源
     * @return 配置完成的 Flyway 实例（Bean 初始化阶段自动执行 migrate）
     */
    @Bean(initMethod = "migrate")
    public Flyway purchaseFlyway(DataSource dataSource) {
        return Flyway.configure()
                // 复用装配应用数据源
                .dataSource(dataSource)
                // 迁移脚本位置与 purchase 模块 snail-module.yml 的 migrations 声明一致
                .locations("classpath:db/migration/snail_erp_purchase")
                // 归属 Schema：不存在时由 Flyway 自动创建
                .schemas("snail_erp_purchase")
                // 迁移历史表放在归属 Schema 内
                .defaultSchema("snail_erp_purchase")
                .load();
    }
}
