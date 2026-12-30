package com.snail.erp.common.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.id.CreateNumberRuleRequest;
import com.snail.erp.common.api.id.IssuedNumber;
import com.snail.erp.common.api.id.NumberRuleDto;
import com.snail.erp.common.api.id.PreviewNumberResponse;
import com.snail.erp.common.api.id.UpdateNumberRuleRequest;
import com.snail.erp.common.application.id.IdService;
import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonModule;
import com.snail.erp.common.config.CommonPersistence;
import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.config.CommonTransactions;
import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.data.audit.AuditActor;
import com.snail.platform.framework.data.audit.SnailMetaObjectHandler;
import com.snail.platform.framework.data.config.SnailDataProperties;
import com.snail.platform.framework.data.datasource.ModuleDataAccess;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.mybatis.ModuleMapperDefinition;
import com.snail.platform.framework.data.mybatis.MybatisModuleRegistry;
import com.snail.platform.framework.data.schema.ModuleSchemaRegistry;
import com.snail.platform.framework.data.tenant.SnailTenantLineHandler;
import com.snail.platform.framework.data.tenant.TenantProvider;
import com.snail.platform.framework.data.tenant.TenantTablePolicy;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * 编号子域集成测试：真实 H2 库 + MyBatis 租户拦截器 + MyBatis-Plus，验证号段、批量、预览、隔离与状态。
 */
class CommonIdIntegrationTest {

    /** 初始租户 ID。 */
    private static final long TENANT = 1L;
    /** 业务时区，与默认配置一致。 */
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    /** 可在测试中切换的可信租户。 */
    private final AtomicReference<Long> tenantRef = new AtomicReference<>(TENANT);
    /** 固定时刻时钟，业务日期为 2026-12-29。 */
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-29T02:00:00Z"));
    /** 被测编号服务。 */
    private IdService idService;

    /** 初始化 H2 schema、模块数据源、MyBatis 注册表、上下文与编号服务。 */
    @BeforeEach
    void setUp() throws Exception {
        JdbcDataSource primary = new JdbcDataSource();
        primary.setURL("jdbc:h2:mem:common_id_" + UUID.randomUUID()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        primary.setUser("sa");
        try (var connection = primary.getConnection(); var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA IF NOT EXISTS snail_erp_common");
        }
        SnailDataProperties dataProps = new SnailDataProperties();
        DeploymentReport report = new DeploymentReport("common-test", "none", "none",
                List.of(CommonModule.MODULE_ID),
                List.of(new ModuleMetadata(CommonModule.MODULE_ID, "Common", null, null, null,
                        List.of("snail_erp_common"), null)),
                List.of(), List.of(), List.of(), List.of("snail_erp_common"),
                Map.of(CommonModule.MODULE_ID, List.of("snail_erp_common")), List.of(), Set.of(), Set.of());
        ModuleSchemaRegistry schemas = new ModuleSchemaRegistry(report, dataProps);
        ModuleDataSourceRegistry dataSources = new ModuleDataSourceRegistry(schemas, dataProps, primary);
        ModuleDataAccess access = dataSources.require(CommonModule.MODULE_ID);
        try (var connection = access.dataSource().getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("common-id-test-schema.sql"));
        }
        TenantProvider tenantProvider = tenantRef::get;
        SnailMetaObjectHandler metaObjectHandler =
                new SnailMetaObjectHandler(clock, () -> new AuditActor(0L, "system"));
        SnailTenantLineHandler tenantHandler =
                new SnailTenantLineHandler(tenantProvider, new TenantTablePolicy(List.of()));
        MybatisModuleRegistry registry = new MybatisModuleRegistry(dataSources,
                List.of(new ModuleMapperDefinition(CommonModule.MODULE_ID,
                        List.of("com.snail.erp.common.infrastructure.persistence.mapper"),
                        List.of("classpath*:mapper/common/**/*.xml"), List.of())),
                metaObjectHandler, tenantHandler);
        CommonTransactions transactions = new CommonTransactions(dataSources);
        CommonPersistence persistence = new CommonPersistence(registry, dataSources);
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("clock", clock);
        beans.addBean("tenantProvider", tenantProvider);
        CommonContext context = new CommonContext(beans.getBeanProvider(TenantProvider.class),
                new EmptySecurityContext(), beans.getBeanProvider(SnailClock.class));
        idService = new IdService(persistence, transactions, context, new CommonProperties());
    }

    /** 验证跨号段连续发号、批量返回数量与编号渲染。 */
    @Test
    void issuesContinuousNumbersAcrossSegments() {
        NumberRuleDto rule = idService.create(new CreateNumberRuleRequest(
                "SALES_ORDER", "销售订单编号", "SALES", "SO-", "", "yyyyMMdd", 4, "DAY", 5));
        String day = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZONE).format(clock.now());

        IssuedNumber first = idService.next("SALES_ORDER");
        assertThat(first.number()).isEqualTo("SO-" + day + "0001");
        assertThat(first.sequence()).isEqualTo(1L);
        assertThat(first.cycleKey()).isEqualTo(day);

        List<IssuedNumber> batch = idService.batchNext("SALES_ORDER", 3);
        assertThat(batch).extracting(IssuedNumber::sequence).containsExactly(2L, 3L, 4L);
        assertThat(batch).extracting(IssuedNumber::number)
                .containsExactly("SO-" + day + "0002", "SO-" + day + "0003", "SO-" + day + "0004");
        assertThat(idService.next("SALES_ORDER").sequence()).isEqualTo(5L);
        // 第一段 1..5 用尽后应从数据库水位续分 6..10，而不是重新从 1 开始。
        assertThat(idService.next("SALES_ORDER").sequence()).isEqualTo(6L);
        assertThat(rule.seqLength()).isEqualTo(4);
    }

    /** 验证预览不占用序列、按周期查询水位以及租户隔离。 */
    @Test
    void previewDoesNotConsumeAndTenantIsolationHolds() {
        NumberRuleDto rule = idService.create(new CreateNumberRuleRequest(
                "PURCHASE_ORDER", "采购订单编号", "PURCHASE", "PO-", "", "yyyyMMdd", 4, "DAY", 5));
        idService.next("PURCHASE_ORDER");

        PreviewNumberResponse preview = idService.preview(rule.id(), 3);
        assertThat(preview.samples()).extracting(sample -> sample.sequence()).containsExactly(2L, 3L, 4L);
        assertThat(idService.next("PURCHASE_ORDER").sequence()).isEqualTo(2L);
        assertThat(idService.segmentUsage(rule.id(), null).allocatedMax()).isEqualTo(5L);

        tenantRef.set(2L);
        assertThatThrownBy(() -> idService.next("PURCHASE_ORDER"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_ID_RULE_NOT_FOUND);
        assertThatThrownBy(() -> idService.get(rule.id()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_ID_RULE_NOT_FOUND);
    }

    /** 验证版本冲突、更新、停用与重新启用。 */
    @Test
    void updatesWithVersionAndHonoursEnableStatus() {
        NumberRuleDto rule = idService.create(new CreateNumberRuleRequest(
                "STOCK_IN", "入库单编号", "INVENTORY", "IN-", "", "yyyyMMdd", 4, "DAY", 2));
        assertThatThrownBy(() -> idService.update(rule.id(), new UpdateNumberRuleRequest("入库单", 2, 99)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(com.snail.platform.framework.core.error.CommonErrorCode.CONFLICT);

        NumberRuleDto updated = idService.update(rule.id(),
                new UpdateNumberRuleRequest("入库单", 4, rule.version()));
        assertThat(updated.stepSize()).isEqualTo(4);
        assertThat(updated.version()).isEqualTo(rule.version() + 1);

        NumberRuleDto disabled = idService.disable(rule.id());
        assertThat(disabled.status()).isEqualTo("DISABLED");
        assertThatThrownBy(() -> idService.next("STOCK_IN"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_ID_RULE_DISABLED);

        NumberRuleDto enabled = idService.enable(rule.id());
        assertThat(enabled.status()).isEqualTo("ENABLED");
        assertThat(idService.next("STOCK_IN").sequence()).isEqualTo(1L);
    }

    /** 无登录主体的测试用安全上下文；租户由 TenantProvider 提供。 */
    private static final class EmptySecurityContext implements SecurityContextFacade {
        /** 无主体。 */
        @Override
        public Optional<PlatformPrincipal> currentPrincipal() {
            return Optional.empty();
        }

        /** 无租户。 */
        @Override
        public Optional<Long> currentTenantId() {
            return Optional.empty();
        }

        /** 无法人。 */
        @Override
        public Optional<Long> currentLegalEntityId() {
            return Optional.empty();
        }

        /** 测试不校验权限。 */
        @Override
        public boolean hasPermission(String permissionCode) {
            return false;
        }

        /** 测试不校验权限。 */
        @Override
        public boolean hasAllPermissions(Collection<String> permissionCodes) {
            return false;
        }
    }

    /** 固定时刻的可变测试时钟。 */
    private static final class MutableClock implements SnailClock {
        /** 当前 UTC 时刻。 */
        private final Instant instant;

        /**
         * 创建固定时刻时钟。
         *
         * @param instant UTC 时刻
         */
        MutableClock(Instant instant) {
            this.instant = instant;
        }

        /** 返回固定时刻。 */
        @Override
        public Instant now() {
            return instant;
        }

        /** 系统时区固定 UTC。 */
        @Override
        public ZoneId zone() {
            return ZoneOffset.UTC;
        }

        /** 按目标时区换算业务日期。 */
        @Override
        public LocalDate today(ZoneId targetZone) {
            return LocalDate.ofInstant(now(), targetZone);
        }
    }
}
