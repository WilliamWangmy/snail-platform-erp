package com.snail.platform.hrm.starter;

import static org.assertj.core.api.Assertions.assertThat;

import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.core.clock.SystemSnailClock;
import com.snail.platform.framework.data.audit.AuditActor;
import com.snail.platform.framework.data.audit.SnailMetaObjectHandler;
import com.snail.platform.framework.data.config.SnailDataProperties;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.mybatis.ModuleMapperDefinition;
import com.snail.platform.framework.data.mybatis.MybatisModuleRegistry;
import com.snail.platform.framework.data.schema.ModuleSchemaRegistry;
import com.snail.platform.hrm.application.employee.EmployeeApplicationService;
import com.snail.platform.hrm.application.change.EmployeeChangeApplicationService;
import com.snail.platform.hrm.application.common.HrmNameAssembler;
import com.snail.platform.hrm.application.organization.OrganizationApplicationService;
import com.snail.platform.hrm.application.position.PositionApplicationService;
import com.snail.platform.hrm.application.report.ReportApplicationService;
import com.snail.platform.hrm.config.BusinessDateProvider;
import com.snail.platform.hrm.config.HrmAuditContext;
import com.snail.platform.hrm.config.HrmLocaleSupport;
import com.snail.platform.hrm.config.HrmModule;
import com.snail.platform.hrm.config.HrmProperties;
import com.snail.platform.hrm.config.HrmTenantContext;
import com.snail.platform.hrm.config.HrmTransactions;
import com.snail.platform.hrm.infrastructure.event.HrmEventPublisher;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistence;
import com.snail.platform.hrm.infrastructure.persistence.mapper.organization.OrganizationMapper;
import com.snail.platform.hrm.infrastructure.security.HrmCryptoService;
import com.snail.platform.hrm.infrastructure.web.change.EmployeeChangeController;
import com.snail.platform.hrm.infrastructure.web.employee.EmployeeController;
import com.snail.platform.hrm.infrastructure.web.organization.OrganizationController;
import com.snail.platform.hrm.infrastructure.web.position.PositionController;
import com.snail.platform.hrm.infrastructure.web.report.ReportController;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

/**
 * Starter 自动装配测试：验证 HRM 组件扫描、配置绑定与 Mapper 定义，不连接真实数据库。
 */
class HrmAutoConfigurationTest {

    /**
     * 自动装配后所有服务/控制器/组件可用，且 Mapper 接口不会被 Spring 组件扫描注册为 Bean。
     */
    @Test
    void autoConfigurationRegistersHrmComponentsWithoutRegisteringMappers() {
        HrmModuleFixture fixture = new HrmModuleFixture();
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(HrmAutoConfiguration.class))
                .withPropertyValues(
                        "snail.hrm.business-zone=Asia/Shanghai",
                        "snail.hrm.default-locale=zh-CN",
                        "snail.hrm.crypto.encryption-key=" + base64Key(32),
                        "snail.hrm.crypto.hmac-key=" + base64Key(40),
                        "snail.hrm.crypto.key-version=1")
                .withBean(ModuleDataSourceRegistry.class, () -> fixture.dataSources())
                .withBean(MybatisModuleRegistry.class, () -> fixture.mybatisRegistry())
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(HrmProperties.class);
                    assertThat(context.getBean(HrmProperties.class).getBusinessZone()).isEqualTo("Asia/Shanghai");
                    assertThat(context).hasSingleBean(HrmCryptoService.class);
                    assertThat(context.getBean(HrmCryptoService.class).encryptIdNo("110105199001011234").hash())
                            .hasSize(64);

                    for (Class<?> type : List.of(
                            OrganizationApplicationService.class, PositionApplicationService.class,
                            EmployeeApplicationService.class, EmployeeChangeApplicationService.class,
                            ReportApplicationService.class, OrganizationController.class, PositionController.class,
                            EmployeeController.class, EmployeeChangeController.class, ReportController.class,
                            HrmPersistence.class, HrmNameAssembler.class, HrmTransactions.class,
                            HrmTenantContext.class, HrmLocaleSupport.class, HrmAuditContext.class,
                            BusinessDateProvider.class, HrmEventPublisher.class)) {
                        assertThat(context).as("bean %s", type.getSimpleName()).hasSingleBean(type);
                    }

                    ModuleMapperDefinition definition = context.getBean(ModuleMapperDefinition.class);
                    assertThat(definition.moduleId()).isEqualTo(HrmModule.MODULE_ID);
                    assertThat(definition.basePackages())
                            .containsExactly("com.snail.platform.hrm.infrastructure.persistence.mapper");
                    assertThat(definition.mapperLocations()).containsExactly("classpath*:mapper/hrm/**/*.xml");
                    assertThat(context.getBeansOfType(OrganizationMapper.class))
                            .as("Mapper 只由框架 MyBatis 注册表管理，不应成为 Spring Bean")
                            .isEmpty();
                });
    }

    /**
     * 构建不连接数据库的模块数据源与 MyBatis 注册表，供自动装配容器启动使用。
     */
    private static final class HrmModuleFixture {

        private static final String SCHEMA = "snail_platform_hrm";

        private final ModuleDataSourceRegistry dataSources = createDataSources();
        private final MybatisModuleRegistry mybatisRegistry = createMybatisRegistry(dataSources);

        /** 返回测试模块数据源注册表。 */
        ModuleDataSourceRegistry dataSources() {
            return dataSources;
        }

        /** 返回测试 MyBatis 模块注册表。 */
        MybatisModuleRegistry mybatisRegistry() {
            return mybatisRegistry;
        }

        /** 创建不执行建表的内存 H2 模块数据源注册表。 */
        private static ModuleDataSourceRegistry createDataSources() {
            JdbcDataSource primary = new JdbcDataSource();
            primary.setURL("jdbc:h2:mem:hrm_starter_" + System.nanoTime() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
            primary.setUser("sa");
            SnailDataProperties dataProperties = new SnailDataProperties();
            DeploymentReport report = new DeploymentReport("hrm-starter-test", "none", "none",
                    List.of(HrmModule.MODULE_ID),
                    List.of(new ModuleMetadata(HrmModule.MODULE_ID, "HRM", null, null, null,
                            List.of(SCHEMA), null)),
                    List.of(), List.of(), List.of(), List.of(SCHEMA),
                    Map.of(HrmModule.MODULE_ID, List.of(SCHEMA)), List.of(), Set.of(), Set.of());
            ModuleSchemaRegistry schemas = new ModuleSchemaRegistry(report, dataProperties);
            return new ModuleDataSourceRegistry(schemas, dataProperties, primary);
        }

        /** 装配 HRM Mapper 扫描包与查询 XML 位置。 */
        private static MybatisModuleRegistry createMybatisRegistry(ModuleDataSourceRegistry dataSources) {
            SnailClock clock = SystemSnailClock.INSTANCE;
            SnailMetaObjectHandler metaObjectHandler =
                    new SnailMetaObjectHandler(clock, () -> new AuditActor(1L, "tester"));
            ModuleMapperDefinition definition = new ModuleMapperDefinition(
                    HrmModule.MODULE_ID,
                    List.of("com.snail.platform.hrm.infrastructure.persistence.mapper"),
                    List.of("classpath*:mapper/hrm/**/*.xml"),
                    List.of());
            return new MybatisModuleRegistry(dataSources, List.of(definition), metaObjectHandler, null);
        }
    }

    /**
     * 生成指定字节长度的 Base64 测试密钥。
     */
    private static String base64Key(int length) {
        byte[] raw = new byte[length];
        for (int i = 0; i < length; i++) {
            raw[i] = (byte) (i + 11);
        }
        return Base64.getEncoder().encodeToString(raw);
    }
}
