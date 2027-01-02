package com.snail.platform.hrm.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.data.audit.AuditActor;
import com.snail.platform.framework.data.audit.AuditActorProvider;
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
import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.config.EventModuleResources;
import com.snail.platform.framework.event.config.SnailEventProperties;
import com.snail.platform.framework.event.context.EventTenantContext;
import com.snail.platform.framework.event.publish.EventPublisherFactory;
import com.snail.platform.framework.event.serial.EventJsonCodec;
import com.snail.platform.framework.event.subscribe.EventSubscriptionRegistry;
import com.snail.platform.framework.i18n.I18nMessageResolver;
import com.snail.platform.framework.i18n.SupportedLocaleMatcher;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.permission.PermissionChecker;
import com.snail.platform.hrm.api.dto.employee.AssignmentView;
import com.snail.platform.hrm.api.dto.change.EmployeeChangeResult;
import com.snail.platform.hrm.api.dto.employee.EmployeeProfileSummary;
import com.snail.platform.hrm.api.dto.employee.EmployeeProfileView;
import com.snail.platform.hrm.api.dto.employee.EmployeeUpdateRequest;
import com.snail.platform.hrm.api.dto.employee.EmployeeView;
import com.snail.platform.hrm.api.dto.employee.EmploymentView;
import com.snail.platform.hrm.api.dto.change.OffboardRequest;
import com.snail.platform.hrm.api.dto.change.OnboardRequest;
import com.snail.platform.hrm.api.dto.report.OrgHeadcount;
import com.snail.platform.hrm.api.dto.organization.OrganizationCreateRequest;
import com.snail.platform.hrm.api.dto.organization.OrganizationMoveRequest;
import com.snail.platform.hrm.api.dto.organization.OrganizationNode;
import com.snail.platform.hrm.api.dto.organization.OrganizationUpdateRequest;
import com.snail.platform.hrm.api.dto.organization.OrganizationView;
import com.snail.platform.hrm.api.dto.position.PositionCreateRequest;
import com.snail.platform.hrm.api.dto.position.PositionQuery;
import com.snail.platform.hrm.api.dto.position.PositionSummary;
import com.snail.platform.hrm.api.dto.position.PositionUpdateRequest;
import com.snail.platform.hrm.api.dto.position.PositionView;
import com.snail.platform.hrm.api.dto.report.ProbationDueQuery;
import com.snail.platform.hrm.api.dto.employee.ProfileInput;
import com.snail.platform.hrm.api.dto.employee.ProfileUpsertRequest;
import com.snail.platform.hrm.api.dto.change.RegularizeRequest;
import com.snail.platform.hrm.api.dto.change.RehireRequest;
import com.snail.platform.hrm.api.dto.report.RosterQuery;
import com.snail.platform.hrm.api.dto.report.RosterRow;
import com.snail.platform.hrm.api.dto.report.SubordinateQuery;
import com.snail.platform.hrm.api.dto.change.TransferRequest;
import com.snail.platform.hrm.api.dto.common.VersionRequest;
import com.snail.platform.hrm.api.enums.change.ChangeType;
import com.snail.platform.hrm.api.enums.employee.EmploymentStatus;
import com.snail.platform.hrm.api.enums.employee.EmploymentType;
import com.snail.platform.hrm.api.enums.common.EnableStatus;
import com.snail.platform.hrm.api.enums.organization.OrganizationType;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import com.snail.platform.hrm.application.change.EmployeeChangeApplicationService;
import com.snail.platform.hrm.application.common.HrmNameAssembler;
import com.snail.platform.hrm.application.datascope.HrmDataScopeResolver;
import com.snail.platform.hrm.application.employee.EmployeeApplicationService;
import com.snail.platform.hrm.application.organization.OrganizationApplicationService;
import com.snail.platform.hrm.application.position.PositionApplicationService;
import com.snail.platform.hrm.application.repository.AssignmentRepository;
import com.snail.platform.hrm.application.repository.EmployeeChangeRepository;
import com.snail.platform.hrm.application.repository.EmployeeProfileRepository;
import com.snail.platform.hrm.api.dto.employee.EmployeeQuery;
import com.snail.platform.hrm.application.domain.EmployeeSummaryData;
import com.snail.platform.hrm.application.repository.EmployeeRepository;
import com.snail.platform.hrm.application.repository.EmploymentRepository;
import com.snail.platform.hrm.application.repository.I18nNameRepository;
import com.snail.platform.hrm.application.repository.OrganizationRepository;
import com.snail.platform.hrm.application.repository.PositionRepository;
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
import com.snail.platform.hrm.infrastructure.persistence.repository.AssignmentRepositoryImpl;
import com.snail.platform.hrm.infrastructure.persistence.repository.EmployeeChangeRepositoryImpl;
import com.snail.platform.hrm.infrastructure.persistence.repository.EmployeeProfileRepositoryImpl;
import com.snail.platform.hrm.infrastructure.persistence.repository.EmployeeRepositoryImpl;
import com.snail.platform.hrm.infrastructure.persistence.repository.EmploymentRepositoryImpl;
import com.snail.platform.hrm.infrastructure.persistence.repository.I18nNameRepositoryImpl;
import com.snail.platform.hrm.infrastructure.persistence.repository.OrganizationRepositoryImpl;
import com.snail.platform.hrm.infrastructure.persistence.repository.PositionRepositoryImpl;
import com.snail.platform.hrm.infrastructure.security.HrmCryptoService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * HRM 应用服务与持久化集成测试（H2 MySQL 兼容模式）：验证事务、幂等重放、日期半开口径、
 * 汇报保护、敏感资料加密与 Outbox 事件同事务，不代表真实 MySQL/Keycloak/MQ 验收。
 */
class HrmApplicationIntegrationTest {

    private static final long TENANT = 7L;
    private static final LocalDate DAY1 = LocalDate.of(2026, 12, 25);

    private ModuleDataSourceRegistry dataSources;
    private ModuleDataAccess access;
    private HrmTransactions transactions;
    private MutableClock clock;
    private HrmProperties properties;
    private HrmCryptoService crypto;
    private OrganizationApplicationService organizations;
    private PositionApplicationService positions;
    private EmployeeApplicationService employees;
    private EmployeeRepository employeeRepo;
    private EmployeeChangeApplicationService changes;
    private ReportApplicationService reports;
    private AtomicReference<AuditActor> actorRef;
    private AtomicReference<Long> tenantRef;
    private AtomicReference<Boolean> profilePermissionRef;

    /** 初始化 H2 测试库、模块数据源与全部应用服务，并注入可切换租户和权限的测试上下文。 */
    @BeforeEach
    void setUp() throws Exception {
        JdbcDataSource primary = new JdbcDataSource();
        primary.setURL("jdbc:h2:mem:hrm_" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        primary.setUser("sa");
        try (var connection = primary.getConnection(); var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA IF NOT EXISTS snail_platform_hrm");
        }
        SnailDataProperties dataProps = new SnailDataProperties();
        DeploymentReport report = new DeploymentReport("hrm-test", "none", "none",
                List.of(HrmModule.MODULE_ID),
                List.of(new ModuleMetadata(HrmModule.MODULE_ID, "HRM", null, null, null, List.of("snail_platform_hrm"), null)),
                List.of(), List.of(), List.of(), List.of(),
                List.of("snail_platform_hrm"),
                Map.of(HrmModule.MODULE_ID, List.of("snail_platform_hrm")), List.of(), Set.of(), Set.of());
        ModuleSchemaRegistry schemas = new ModuleSchemaRegistry(report, dataProps);
        dataSources = new ModuleDataSourceRegistry(schemas, dataProps, primary);
        access = dataSources.require(HrmModule.MODULE_ID);
        try (var connection = access.dataSource().getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("hrm-test-schema.sql"));
        }

        clock = new MutableClock(DAY1);
        properties = new HrmProperties();
        properties.setBusinessZone("Asia/Shanghai");
        properties.setDefaultLocale(Locale.SIMPLIFIED_CHINESE);
        properties.getCrypto().setEncryptionKey(base64Key(32));
        properties.getCrypto().setHmacKey(base64Key(40));
        properties.getCrypto().setKeyVersion(1);
        properties.afterPropertiesSet();

        actorRef = new AtomicReference<>(new AuditActor(1001L, "HR 管理员"));
        tenantRef = new AtomicReference<>(TENANT);
        profilePermissionRef = new AtomicReference<>(true);

        SnailMetaObjectHandler metaObjectHandler = new SnailMetaObjectHandler(clock, () -> actorRef.get());
        TenantProvider tenantProvider = tenantRef::get;
        SnailTenantLineHandler tenantHandler = new SnailTenantLineHandler(
                tenantProvider, new TenantTablePolicy(List.of()));
        MybatisModuleRegistry registry = new MybatisModuleRegistry(dataSources,
                List.of(new ModuleMapperDefinition(HrmModule.MODULE_ID,
                        List.of("com.snail.platform.hrm.infrastructure.persistence.mapper"),
                        List.of("classpath*:mapper/hrm/**/*.xml"), List.of())),
                metaObjectHandler, tenantHandler);
        transactions = new HrmTransactions(dataSources);
        HrmPersistence persistence = new HrmPersistence(registry);
        OrganizationRepository organizationRepo = new OrganizationRepositoryImpl(persistence);
        PositionRepository positionRepo = new PositionRepositoryImpl(persistence);
        I18nNameRepository i18nNameRepo = new I18nNameRepositoryImpl(persistence);
        employeeRepo = new EmployeeRepositoryImpl(persistence);
        EmploymentRepository employmentRepo = new EmploymentRepositoryImpl(persistence);
        AssignmentRepository assignmentRepo = new AssignmentRepositoryImpl(persistence);
        EmployeeProfileRepository profileRepo = new EmployeeProfileRepositoryImpl(persistence);
        EmployeeChangeRepository changeRepo = new EmployeeChangeRepositoryImpl(persistence);
        HrmNameAssembler names = new HrmNameAssembler(organizationRepo, positionRepo, i18nNameRepo);

        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("clock", clock);
        beans.addBean("tenantProvider", tenantProvider);
        beans.addBean("auditActorProvider", (AuditActorProvider) () -> actorRef.get());
        beans.addBean("permissionChecker", new PermissionChecker() {
            /** 仅允许员工资料更新权限，并受测试开关控制。 */
            @Override
            public boolean hasPermission(String permissionCode) {
                return "hrm:employee-profile:update".equals(permissionCode)
                        && Boolean.TRUE.equals(profilePermissionRef.get());
            }

            /** 逐个复用单权限判断。 */
            @Override
            public boolean hasAllPermissions(java.util.Collection<String> permissionCodes) {
                return permissionCodes.stream().allMatch(this::hasPermission);
            }
        });
        HrmTenantContext tenantContext = new HrmTenantContext(
                beans.getBeanProvider(TenantProvider.class),
                beans.getBeanProvider(SecurityContextFacade.class));
        HrmLocaleSupport localeSupport = new HrmLocaleSupport(
                properties, beans.getBeanProvider(SupportedLocaleMatcher.class));
        BusinessDateProvider dates = new BusinessDateProvider(
                beans.getBeanProvider(SnailClock.class), properties);
        HrmAuditContext audit = new HrmAuditContext(
                beans.getBeanProvider(AuditActorProvider.class), dates);
        crypto = new HrmCryptoService(properties);

        EventModuleResources eventResources = new EventModuleResources(HrmModule.MODULE_ID,
                access.dataSource(), access.jdbcTemplate(), access.transactionManager());
        SnailEventProperties eventProperties = new SnailEventProperties();
        eventProperties.setModules(List.of(HrmModule.MODULE_ID));
        eventProperties.afterPropertiesSet();
        EventTenantContext eventTenantContext = new EventTenantContext() {
            /** 返回当前测试租户 ID。 */
            @Override
            public Optional<Long> currentTenantId() {
                return Optional.ofNullable(tenantRef.get());
            }

            /** 测试场景无需切换消费者租户上下文。 */
            @Override
            public Scope openConsumerScope(EventEnvelope<?> event) {
                return () -> { };
            }
        };
        EventPublisherFactory publisherFactory = new EventPublisherFactory(
                List.of(eventResources), new EventSubscriptionRegistry(List.of()), new EventJsonCodec(),
                eventProperties, eventTenantContext, null, Clock.systemUTC());
        beans.addBean("eventPublisherFactory", publisherFactory);
        HrmEventPublisher events = new HrmEventPublisher(
                beans.getBeanProvider(EventPublisherFactory.class), beans.getBeanProvider(SnailClock.class));

        organizations = new OrganizationApplicationService(
                organizationRepo, i18nNameRepo, names, transactions, tenantContext, localeSupport, audit, dates,
                events);
        positions = new PositionApplicationService(
                positionRepo, organizationRepo, i18nNameRepo, names, transactions, tenantContext, localeSupport,
                audit, dates, events);
        employees = new EmployeeApplicationService(
                employeeRepo, profileRepo, employmentRepo, assignmentRepo, changeRepo, names, transactions,
                tenantContext, localeSupport, audit, dates, events, crypto,
                beans.getBeanProvider(I18nMessageResolver.class),
                new HrmDataScopeResolver(
                        beans.getBeanProvider(com.snail.platform.framework.security.data.DataPermissionService.class),
                        beans.getBeanProvider(SecurityContextFacade.class), organizationRepo));
        changes = new EmployeeChangeApplicationService(
                employeeRepo, employmentRepo, assignmentRepo, profileRepo, changeRepo, organizationRepo,
                positionRepo, transactions, tenantContext, audit, dates, events, crypto,
                beans.getBeanProvider(PermissionChecker.class));
        reports = new ReportApplicationService(assignmentRepo, organizationRepo, transactions, tenantContext, dates);
    }

    /** 关闭测试数据源。 */
    @AfterEach
    void tearDown() {
        if (dataSources != null) {
            dataSources.close();
        }
    }

    /** 验证组织创建、多语言名称与显示名回退、树查询、更新乐观锁冲突与创建事件。 */
    @Test
    void organizationAndPositionLifecycleEnforcesVersionNamesAndEvents() {
        OrganizationView root = organizations.create(new OrganizationCreateRequest(
                "group", Map.of("zh-CN", "集团总部", "en-US", "Group HQ"), OrganizationType.GROUP, null, 0));
        assertThat(root.code()).isEqualTo("GROUP");
        assertThat(root.version()).isZero();
        assertThat(root.names()).containsEntry("zh-CN", "集团总部").containsEntry("en-US", "Group HQ");
        assertThat(root.creatorId()).isEqualTo(1001L);
        assertThat(countEvents("snail.hrm.organization.created.v1")).isEqualTo(1);

        OrganizationView legal = organizations.create(new OrganizationCreateRequest(
                "legal-cn", Map.of("zh-CN", "中国法人"), OrganizationType.LEGAL_ENTITY, root.id(), 1));
        OrganizationView dept = organizations.create(new OrganizationCreateRequest(
                "dept-a", Map.of("zh-CN", "研发部", "en-US", "R&D"), OrganizationType.DEPARTMENT, legal.id(), 0));
        assertThat(organizations.tree(null, false, "en-US").get(0).displayName()).isEqualTo("Group HQ");
        assertThat(organizations.get(legal.id(), "en-US").displayName()).isEqualTo("中国法人");
        // 事件载荷携带生产方计算的法人归属与物化路径，IAM 快照投影免回查组织树。
        String deptPayload = access.jdbcTemplate().queryForObject(
                "SELECT payload FROM outbox_event WHERE event_type = ? AND aggregate_id = ? ORDER BY created_at DESC",
                String.class, "snail.hrm.organization.created.v1", String.valueOf(dept.id()));
        assertThat(deptPayload).contains("\"legalEntityId\":\"" + legal.id() + "\"")
                .contains("\"materializedPath\":\"/" + root.id() + "/" + legal.id() + "/" + dept.id() + "/\"");
        // 根节点为 GROUP 类型、无法人祖先，法人归属为空。
        String rootPayload = access.jdbcTemplate().queryForObject(
                "SELECT payload FROM outbox_event WHERE event_type = ? AND aggregate_id = ? ORDER BY created_at DESC",
                String.class, "snail.hrm.organization.created.v1", String.valueOf(root.id()));
        assertThat(rootPayload).contains("\"legalEntityId\":null")
                .contains("\"materializedPath\":\"/" + root.id() + "/\"");

        List<OrganizationNode> subtree = organizations.tree(root.id(), false, "zh-CN");
        assertThat(subtree).hasSize(1);
        assertThat(subtree.get(0).children()).hasSize(1);
        assertThat(subtree.get(0).children().get(0).children()).hasSize(1);

        OrganizationView updated = organizations.update(root.id(),
                new OrganizationUpdateRequest(root.version(), Map.of("en-US", "Global HQ"), 5));
        assertThat(updated.version()).isEqualTo(1);
        assertThat(updated.sortOrder()).isEqualTo(5);
        assertThat(updated.names()).containsEntry("zh-CN", "集团总部").containsEntry("en-US", "Global HQ");
        assertThatThrownBy(() -> organizations.update(root.id(),
                new OrganizationUpdateRequest(root.version(), Map.of("en-US", "Stale"), 6)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
    }

    /** 验证入职、资料加密与更新、幂等重放/冲突、转正及异动历史查询。 */
    @Test
    void onboardProfileIdempotencyAndLifecycle() {
        OrganizationView legal = organizations.create(new OrganizationCreateRequest(
                "legal", Map.of("zh-CN", "法人公司"), OrganizationType.LEGAL_ENTITY, null, 0));
        OrganizationView dept = organizations.create(new OrganizationCreateRequest(
                "dept", Map.of("zh-CN", "研发部"), OrganizationType.DEPARTMENT, legal.id(), 0));
        PositionView position = positions.create(new PositionCreateRequest(
                dept.id(), "engineer", Map.of("zh-CN", "工程师", "en-US", "Engineer"), 0));
        assertThat(position.status()).isEqualTo(EnableStatus.ENABLED);
        PageResult<PositionSummary> page = positions.list(new PositionQuery(dept.id(), "enabled", "engine", null, null));
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items().get(0).orgName()).isEqualTo("研发部");

        OnboardRequest onboard = new OnboardRequest(DAY1, "E001", "张三", legal.id(), dept.id(), position.id(),
                EmploymentType.FULL_TIME, DAY1.plusDays(90), null, "NEW_HIRE", "  原始备注 ",
                new ProfileInput("M", LocalDate.of(1990, 1, 1), "13800000000", "zhang@example.com",
                        "ID_CARD", "110105199001011234"));
        EmployeeChangeResult first = changes.onboard("onboard-key-1", onboard);
        assertThat(first.replayed()).isFalse();
        assertThat(first.changeType()).isEqualTo(ChangeType.ONBOARD);
        assertThat(first.toStatus()).isEqualTo(EmploymentStatus.PROBATION);
        assertThat(countEvents("snail.hrm.employee.onboarded.v1")).isEqualTo(1);

        EmployeeChangeResult replay = changes.onboard("onboard-key-1", onboard);
        assertThat(replay.replayed()).isTrue();
        assertThat(replay.changeId()).isEqualTo(first.changeId());
        assertThat(countEvents("snail.hrm.employee.onboarded.v1")).isEqualTo(1);

        assertThatThrownBy(() -> changes.onboard("onboard-key-1", new OnboardRequest(DAY1, "E001", "张三",
                legal.id(), dept.id(), position.id(), EmploymentType.PART_TIME, DAY1.plusDays(90), null,
                "NEW_HIRE", null, null)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.CHANGE_IDEMPOTENCY_CONFLICT);

        EmployeeProfileView profile = employees.getProfile(first.employeeId());
        assertThat(profile.idNo()).isEqualTo("110105199001011234");
        assertThat(profile.mobile()).isEqualTo("13800000000");
        String cipherText = access.jdbcTemplate().queryForObject(
                "SELECT CAST(id_no_cipher AS VARCHAR) FROM hrm_employee_profile WHERE employee_id = ?",
                String.class, first.employeeId());
        assertThat(cipherText).doesNotContain("110105199001011234");
        assertThat(access.jdbcTemplate().queryForObject(
                "SELECT id_no_hash FROM hrm_employee_profile WHERE employee_id = ?", String.class,
                first.employeeId())).hasSize(64);

        EmployeeView basic = employees.get(first.employeeId());
        assertThat(basic.employeeNo()).isEqualTo("E001");
        EmployeeView renamed = employees.updateBasic(basic.id(), new EmployeeUpdateRequest(basic.version(), "张三丰"));
        assertThat(renamed.name()).isEqualTo("张三丰");
        assertThat(countEvents("snail.hrm.employee.updated.v1")).isEqualTo(1);

        EmployeeProfileSummary updatedProfile = employees.upsertProfile(basic.id(),
                new ProfileUpsertRequest("M", LocalDate.of(1990, 1, 1), "13900000000", "new@example.com",
                        "PASSPORT", "E12345678", profile.version()));
        assertThat(updatedProfile.version()).isEqualTo(profile.version() + 1);
        assertThat(updatedProfile.idNoMasked()).isEqualTo("****5678");
        assertThat(employees.getProfile(basic.id()).idNo()).isEqualTo("E12345678");

        assertThatThrownBy(() -> employees.upsertProfile(basic.id(),
                new ProfileUpsertRequest(null, null, null, null, "ID_CARD", "X", 0)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
        assertThatThrownBy(() -> employees.upsertProfile(basic.id(),
                new ProfileUpsertRequest(null, null, null, null, "ID_CARD", null, updatedProfile.version())))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.PROFILE_ID_TYPE_REQUIRED);

        assertThatThrownBy(() -> changes.regularize("same-day", new RegularizeRequest(
                basic.id(), DAY1, "CONFIRM", null)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.CHANGE_SAME_DAY_CONFLICT);

        clock.setDate(DAY1.plusDays(1));
        EmployeeChangeResult regularized = changes.regularize("reg-key-1", new RegularizeRequest(
                basic.id(), DAY1.plusDays(1), "CONFIRM", null));
        assertThat(regularized.toStatus()).isEqualTo(EmploymentStatus.ACTIVE);
        assertThat(regularized.fromEmploymentId()).isEqualTo(regularized.toEmploymentId());
        List<EmploymentView> employmentViews = employees.employments(basic.id());
        assertThat(employmentViews.get(0).probationEndDate()).isEqualTo(DAY1.plusDays(90));
        assertThat(employmentViews.get(0).employmentStatus()).isEqualTo(EmploymentStatus.ACTIVE);
        EmployeeChangeResult lateReplay = changes.regularize("reg-key-1", new RegularizeRequest(
                basic.id(), DAY1.plusDays(1), "CONFIRM", null));
        assertThat(lateReplay.replayed()).isTrue();
        assertThat(countEvents("snail.hrm.employee.regularized.v1")).isEqualTo(1);

        PageResult<com.snail.platform.hrm.api.dto.change.ChangeView> history = employees.changes(basic.id(),
                new com.snail.platform.hrm.api.dto.change.ChangeQuery(null, DAY1, DAY1.plusDays(1), 1, 20));
        assertThat(history.total()).isEqualTo(2);
        assertThat(history.items().stream().map(com.snail.platform.hrm.api.dto.change.ChangeView::changeType))
                .containsExactlyInAnyOrder(ChangeType.ONBOARD, ChangeType.REGULARIZE);
    }

    /** 验证调动/离职/再入职的日期与汇报边界，以及花名册、编制和试用期报表口径。 */
    @Test
    void transferOffboardRehireAndReportsRespectHalfOpenDatesAndHierarchy() {
        OrganizationView legal = organizations.create(new OrganizationCreateRequest(
                "legal", Map.of("zh-CN", "法人公司"), OrganizationType.LEGAL_ENTITY, null, 0));
        OrganizationView deptA = organizations.create(new OrganizationCreateRequest(
                "dept-a", Map.of("zh-CN", "部门A"), OrganizationType.DEPARTMENT, legal.id(), 0));
        OrganizationView deptB = organizations.create(new OrganizationCreateRequest(
                "dept-b", Map.of("zh-CN", "部门B"), OrganizationType.DEPARTMENT, legal.id(), 1));
        PositionView posA = positions.create(new PositionCreateRequest(
                deptA.id(), "pos-a", Map.of("zh-CN", "岗位A"), 0));
        PositionView posB = positions.create(new PositionCreateRequest(
                deptB.id(), "pos-b", Map.of("zh-CN", "岗位B"), 0));

        EmployeeChangeResult manager = changes.onboard("mgr-key", new OnboardRequest(DAY1, "M001", "经理",
                legal.id(), deptA.id(), posA.id(), EmploymentType.FULL_TIME, null, null, null, null, null));
        EmployeeChangeResult reportee = changes.onboard("rep-key", new OnboardRequest(DAY1, "E101", "下属",
                legal.id(), deptA.id(), posA.id(), EmploymentType.FULL_TIME, null, manager.toPrimaryAssignmentId(),
                null, null, null));

        assertThatThrownBy(() -> changes.transfer("rep-transfer-same-day", new TransferRequest(
                reportee.employeeId(), DAY1, legal.id(), deptB.id(), posB.id(), null, null, null)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.CHANGE_NOT_ALLOWED);
        clock.setDate(DAY1.plusDays(1));
        assertThatThrownBy(() -> changes.transfer("mgr-transfer", new TransferRequest(
                manager.employeeId(), DAY1.plusDays(1), legal.id(), deptB.id(), posB.id(), null, null, null)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.ASSIGNMENT_HAS_REPORTEES);

        PageResult<SubordinateSummaryRow> subordinatePage = toSubordinateRows(reports.subordinates(
                manager.toPrimaryAssignmentId(), new SubordinateQuery(DAY1.plusDays(1), null, null)));
        assertThat(subordinatePage.total()).isEqualTo(1);
        assertThat(subordinatePage.items().get(0).employeeId()).isEqualTo(reportee.employeeId());

        EmployeeChangeResult transferred = changes.transfer("rep-transfer", new TransferRequest(
                reportee.employeeId(), DAY1.plusDays(1), legal.id(), deptB.id(), posB.id(), null, "MOVE", null));
        assertThat(transferred.changeType()).isEqualTo(ChangeType.TRANSFER);
        assertThat(transferred.fromEmploymentId()).isEqualTo(transferred.toEmploymentId());
        List<AssignmentView> assignments = employees.assignments(reportee.employeeId(), null);
        assertThat(assignments).hasSize(2);
        AssignmentView closed = assignments.stream().filter(a -> a.assignmentId().equals(
                reportee.toPrimaryAssignmentId())).findFirst().orElseThrow();
        assertThat(closed.validTo()).isEqualTo(DAY1.plusDays(1));
        AssignmentView opened = assignments.stream().filter(a -> a.assignmentId().equals(
                transferred.toPrimaryAssignmentId())).findFirst().orElseThrow();
        assertThat(opened.orgId()).isEqualTo(deptB.id());
        assertThat(opened.validFrom()).isEqualTo(DAY1.plusDays(1));
        assertThat(toSubordinateRows(reports.subordinates(manager.toPrimaryAssignmentId(),
                new SubordinateQuery(DAY1.plusDays(1), null, null))).total()).isZero();

        PageResult<RosterRow> roster = reports.roster(
                new RosterQuery(DAY1.plusDays(1), deptB.id(), true, true, 1, 20));
        assertThat(roster.items()).extracting(RosterRow::employeeId).containsExactly(reportee.employeeId());
        assertThat(reports.roster(new RosterQuery(DAY1.plusDays(1), deptA.id(), false, true, 1, 20)).total())
                .isEqualTo(1);
        assertThat(reports.roster(new RosterQuery(DAY1.plusDays(2), null, false, true, 1, 20)).total())
                .isEqualTo(2);

        List<OrgHeadcount> headcount = reports.orgHeadcount(legal.id(), DAY1.plusDays(1), true);
        assertThat(headcount).extracting(OrgHeadcount::orgId).containsExactly(deptA.id(), deptB.id());
        assertThat(headcount).extracting(OrgHeadcount::headcount).containsExactly(1L, 1L);
        assertThat(reports.probationDue(new ProbationDueQuery(DAY1.plusDays(80), DAY1.plusDays(100),
                null, 1, 20)).total()).isZero();
        assertThatThrownBy(() -> reports.probationDue(new ProbationDueQuery(
                DAY1.plusDays(5), DAY1, null, 1, 20)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.CHANGE_INVALID_DATE);

        clock.setDate(DAY1.plusDays(2));
        EmployeeChangeResult offboarded = changes.offboard("mgr-offboard", new OffboardRequest(
                manager.employeeId(), DAY1.plusDays(2), "PERSONAL", null));
        assertThat(offboarded.effectiveDate()).isEqualTo(DAY1.plusDays(3));
        assertThat(offboarded.toStatus()).isEqualTo(EmploymentStatus.LEFT);
        EmploymentView endedEmployment = employees.employments(manager.employeeId()).get(0);
        assertThat(endedEmployment.endDate()).isEqualTo(DAY1.plusDays(3));
        assertThat(endedEmployment.employmentStatus()).isEqualTo(EmploymentStatus.LEFT);
        assertThat(employees.assignments(manager.employeeId(), DAY1.plusDays(2))).hasSize(1);
        assertThat(employees.assignments(manager.employeeId(), DAY1.plusDays(3))).isEmpty();

        clock.setDate(DAY1.plusDays(4));
        assertThatThrownBy(() -> changes.rehire("mgr-rehire-bad-date", new RehireRequest(
                manager.employeeId(), DAY1.plusDays(5), legal.id(), deptA.id(), posA.id(),
                EmploymentType.FULL_TIME, null, null, null, null)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.CHANGE_INVALID_DATE);
        EmployeeChangeResult rehired = changes.rehire("mgr-rehire", new RehireRequest(
                manager.employeeId(), DAY1.plusDays(4), legal.id(), deptA.id(), posA.id(),
                EmploymentType.FULL_TIME, DAY1.plusDays(94), null, "REHIRE", null));
        assertThat(rehired.rehire()).isTrue();
        assertThat(rehired.changeType()).isEqualTo(ChangeType.ONBOARD);
        assertThat(rehired.employeeId()).isEqualTo(manager.employeeId());
        assertThat(rehired.employeeNo()).isEqualTo("M001");
        assertThat(rehired.fromEmploymentId()).isNull();
        assertThat(rehired.toStatus()).isEqualTo(EmploymentStatus.PROBATION);
        assertThat(employees.employments(manager.employeeId())).hasSize(2);
        assertThat(countEvents("snail.hrm.employee.rehired.v1")).isEqualTo(1);
    }

    /** 验证跨法人调动拆分雇佣、经理环路保护、组织/岗位停用引用保护及树过滤。 */
    @Test
    void crossLegalTransferManagerCycleAndMasterDataGuards() {
        OrganizationView legal1 = organizations.create(new OrganizationCreateRequest(
                "legal-one", Map.of("zh-CN", "一号法人"), OrganizationType.LEGAL_ENTITY, null, 0));
        OrganizationView deptA = organizations.create(new OrganizationCreateRequest(
                "dept-a", Map.of("zh-CN", "部门A"), OrganizationType.DEPARTMENT, legal1.id(), 0));
        OrganizationView emptyDept = organizations.create(new OrganizationCreateRequest(
                "dept-empty", Map.of("zh-CN", "空部门"), OrganizationType.DEPARTMENT, legal1.id(), 1));
        PositionView posA = positions.create(new PositionCreateRequest(
                deptA.id(), "pos-a", Map.of("zh-CN", "岗位A"), 0));
        OrganizationView legal2 = organizations.create(new OrganizationCreateRequest(
                "legal-two", Map.of("zh-CN", "二号法人"), OrganizationType.LEGAL_ENTITY, null, 0));
        OrganizationView deptB = organizations.create(new OrganizationCreateRequest(
                "dept-b", Map.of("zh-CN", "部门B"), OrganizationType.DEPARTMENT, legal2.id(), 0));
        PositionView posB = positions.create(new PositionCreateRequest(
                deptB.id(), "pos-b", Map.of("zh-CN", "岗位B"), 0));

        EmployeeChangeResult manager = changes.onboard("mgr-key", new OnboardRequest(DAY1, "M001", "经理",
                legal1.id(), deptA.id(), posA.id(), EmploymentType.FULL_TIME, null, null, null, null, null));
        EmployeeChangeResult reportee = changes.onboard("rep-key", new OnboardRequest(DAY1, "E101", "下属",
                legal1.id(), deptA.id(), posA.id(), EmploymentType.FULL_TIME, null, manager.toPrimaryAssignmentId(),
                null, null, null));

        assertThatThrownBy(() -> organizations.move(legal1.id(),
                new OrganizationMoveRequest(legal1.version(), deptA.id(), 0)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.ORGANIZATION_CYCLE);
        assertThatThrownBy(() -> organizations.changeStatus(deptA.id(), false, new VersionRequest(deptA.version())))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.ORGANIZATION_HAS_REFERENCES);
        assertThatThrownBy(() -> positions.changeStatus(posA.id(), false, new VersionRequest(posA.version())))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.POSITION_HAS_REFERENCES);

        OrganizationView disabled = organizations.changeStatus(emptyDept.id(), false,
                new VersionRequest(emptyDept.version()));
        assertThat(disabled.status()).isEqualTo(EnableStatus.DISABLED);
        assertThat(organizations.changeStatus(emptyDept.id(), false,
                new VersionRequest(disabled.version())).status()).isEqualTo(EnableStatus.DISABLED);
        assertThat(organizations.tree(legal1.id(), false, null).get(0).children()).hasSize(1);
        assertThat(organizations.tree(legal1.id(), true, null).get(0).children()).hasSize(2);

        clock.setDate(DAY1.plusDays(1));
        assertThatThrownBy(() -> changes.transfer("mgr-cycle", new TransferRequest(
                manager.employeeId(), DAY1.plusDays(1), legal1.id(), deptA.id(), posA.id(),
                reportee.toPrimaryAssignmentId(), null, null)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.ASSIGNMENT_MANAGER_CYCLE);

        EmployeeChangeResult crossLegal = changes.transfer("rep-cross", new TransferRequest(
                reportee.employeeId(), DAY1.plusDays(1), legal2.id(), deptB.id(), posB.id(), null, "TRANSFER", null));
        assertThat(crossLegal.fromEmploymentId()).isNotEqualTo(crossLegal.toEmploymentId());
        List<EmploymentView> employments = employees.employments(reportee.employeeId());
        assertThat(employments).hasSize(2);
        EmploymentView oldEmployment = employments.stream().filter(e -> e.employmentId()
                .equals(crossLegal.fromEmploymentId())).findFirst().orElseThrow();
        EmploymentView newEmployment = employments.stream().filter(e -> e.employmentId()
                .equals(crossLegal.toEmploymentId())).findFirst().orElseThrow();
        assertThat(oldEmployment.employmentStatus()).isEqualTo(EmploymentStatus.LEFT);
        assertThat(oldEmployment.endDate()).isEqualTo(DAY1.plusDays(1));
        assertThat(newEmployment.legalEntityId()).isEqualTo(legal2.id());
        assertThat(newEmployment.employmentStatus()).isEqualTo(EmploymentStatus.ACTIVE);
        assertThat(newEmployment.startDate()).isEqualTo(DAY1.plusDays(1));
        List<AssignmentView> assignments = employees.assignments(reportee.employeeId(), DAY1.plusDays(1));
        assertThat(assignments).hasSize(1);
        assertThat(assignments.get(0).orgId()).isEqualTo(deptB.id());
        assertThat(assignments.get(0).assignmentId()).isEqualTo(crossLegal.toPrimaryAssignmentId());
        PageResult<RosterRow> day2Roster = reports.roster(
                new RosterQuery(DAY1.plusDays(1), deptB.id(), false, true, 1, 20));
        assertThat(day2Roster.items()).extracting(RosterRow::legalEntityId).containsExactly(legal2.id());
        assertThat(countEvents("snail.hrm.employee.transferred.v1")).isEqualTo(1);
    }

    /** 验证内嵌资料所需权限、无权限失败不落库，以及业务异常时 Outbox 事件随事务回滚。 */
    @Test
    void embeddedProfileRequiresPermissionAndOutboxJoinsBusinessRollback() {
        OrganizationView legal = organizations.create(new OrganizationCreateRequest(
                "legal-sec", Map.of("zh-CN", "安全法人"), OrganizationType.LEGAL_ENTITY, null, 0));
        OrganizationView dept = organizations.create(new OrganizationCreateRequest(
                "dept-sec", Map.of("zh-CN", "安全部门"), OrganizationType.DEPARTMENT, legal.id(), 0));
        PositionView position = positions.create(new PositionCreateRequest(
                dept.id(), "sec-pos", Map.of("zh-CN", "安全岗位"), 0));

        profilePermissionRef.set(false);
        OnboardRequest withProfile = new OnboardRequest(DAY1, "SEC001", "无权限", legal.id(), dept.id(),
                position.id(), EmploymentType.FULL_TIME, null, null, null, null,
                new ProfileInput("M", null, "13800000000", null, "ID_CARD", "110105199001011234"));
        assertThatThrownBy(() -> changes.onboard("sec-denied", withProfile))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == CommonErrorCode.FORBIDDEN);
        assertThat(access.jdbcTemplate().queryForObject("SELECT COUNT(*) FROM hrm_employee", Long.class)).isZero();
        assertThat(countEvents("snail.hrm.employee.onboarded.v1")).isZero();

        EmployeeChangeResult onboarded = changes.onboard("sec-no-profile", new OnboardRequest(DAY1, "SEC001", "正常",
                legal.id(), dept.id(), position.id(), EmploymentType.FULL_TIME, null, null, null, null, null));
        assertThat(onboarded.employeeId()).isPositive();

        long orgEventsBefore = countEvents("snail.hrm.organization.created.v1");
        assertThatThrownBy(() -> transactions.execute(() -> {
            organizations.create(new OrganizationCreateRequest("rollback", Map.of("zh-CN", "回滚组织"),
                    OrganizationType.DEPARTMENT, legal.id(), 9));
            throw new IllegalStateException("force rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(countEvents("snail.hrm.organization.created.v1")).isEqualTo(orgEventsBefore);
        assertThat(access.jdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM hrm_organization WHERE code = ?", Long.class, "ROLLBACK")).isZero();
    }

    /** 验证租户隔离查询，并允许不同租户使用相同组织编码。 */
    @Test
    void tenantIsolationScopesQueriesAndAllowsSameCodePerTenant() {
        OrganizationView tenant7Org = organizations.create(new OrganizationCreateRequest(
                "shared", Map.of("zh-CN", "租户七组织"), OrganizationType.LEGAL_ENTITY, null, 0));
        assertThat(organizations.tree(null, false, null)).extracting(OrganizationNode::id)
                .containsExactly(tenant7Org.id());
        tenantRef.set(8L);
        assertThat(organizations.tree(null, false, null)).isEmpty();
        assertThatThrownBy(() -> organizations.get(tenant7Org.id(), null))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.ORGANIZATION_NOT_FOUND);
        OrganizationView tenant8Org = organizations.create(new OrganizationCreateRequest(
                "shared", Map.of("zh-CN", "租户八组织"), OrganizationType.LEGAL_ENTITY, null, 0));
        assertThat(tenant8Org.id()).isNotEqualTo(tenant7Org.id());
        assertThat(organizations.get(tenant8Org.id(), null).code()).isEqualTo("SHARED");
        tenantRef.set(7L);
        assertThat(organizations.get(tenant7Org.id(), null).names()).containsEntry("zh-CN", "租户七组织");
    }

    /** 验证报表默认日期、试用期区间上限、缺失组织与汇报查询边界。 */
    @Test
    void reportQueriesHandleDefaultDateProbationSpanAndMissingOrg() {
        OrganizationView legal = organizations.create(new OrganizationCreateRequest(
                "legal-rep", Map.of("zh-CN", "报表法人"), OrganizationType.LEGAL_ENTITY, null, 0));
        OrganizationView dept = organizations.create(new OrganizationCreateRequest(
                "dept-rep", Map.of("zh-CN", "报表部门"), OrganizationType.DEPARTMENT, legal.id(), 0));
        PositionView position = positions.create(new PositionCreateRequest(
                dept.id(), "rep-pos", Map.of("zh-CN", "报表岗位"), 0));
        EmployeeChangeResult onboarded = changes.onboard("rep-onboard", new OnboardRequest(DAY1, "R001", "报表员工",
                legal.id(), dept.id(), position.id(), EmploymentType.FULL_TIME, DAY1.plusDays(30),
                null, null, null, null));

        assertThat(reports.roster(new RosterQuery(null, null, false, true, 1, 20)).total()).isEqualTo(1);
        assertThat(reports.roster(new RosterQuery(DAY1, null, false, false, 1, 20)).total()).isZero();
        assertThat(reports.roster(new RosterQuery(DAY1, 999999L, true, true, 1, 20)).total()).isZero();
        assertThat(reports.roster(new RosterQuery(DAY1, 999999L, false, true, 1, 20)).total()).isZero();
        assertThatThrownBy(() -> reports.probationDue(
                new ProbationDueQuery(DAY1, DAY1.plusDays(367), null, 1, 20)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.CHANGE_INVALID_DATE);
        assertThat(reports.probationDue(
                new ProbationDueQuery(DAY1.plusDays(30), DAY1.plusDays(30), dept.id(), 1, 20)).total()).isEqualTo(1);
        assertThatThrownBy(() -> reports.subordinates(999999L, new SubordinateQuery(DAY1, 1, 20)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.ASSIGNMENT_NOT_FOUND);
        assertThat(reports.subordinates(onboarded.toPrimaryAssignmentId(),
                new SubordinateQuery(DAY1, 1, 20)).total()).isZero();
        List<OrgHeadcount> headcount = reports.orgHeadcount(null, DAY1, true);
        assertThat(headcount).extracting(OrgHeadcount::orgId).contains(dept.id());
        assertThat(headcount).extracting(OrgHeadcount::headcount).contains(1L);
        assertThat(reports.orgHeadcount(999999L, DAY1, true)).isEmpty();
    }

    /** 测试用下属摘要行，仅保留断言关注的字段。 */
    private record SubordinateSummaryRow(Long employeeId, String employeeNo, String employeeName, Long assignmentId,
                                         Long orgId, Long positionId, LocalDate validFrom, Long reportToAssignmentId) {
    }

    /** 将下属摘要 DTO 转为测试记录，便于断言字段。 */
    private PageResult<SubordinateSummaryRow> toSubordinateRows(
            PageResult<com.snail.platform.hrm.api.dto.report.SubordinateSummary> source) {
        return PageResult.of(source.items().stream().map(row -> new SubordinateSummaryRow(row.employeeId(),
                row.employeeNo(), row.employeeName(), row.assignmentId(), row.orgId(), row.positionId(),
                row.validFrom(), row.reportToAssignmentId())).toList(), source.total(), source.page(), source.size());
    }

    /** 统计指定事件类型在 Outbox 中的记录数。 */
    /** 验证员工分页的组织范围过滤（数据权限组织集合）与单员工当前主任职组织查询。 */
    @Test
    void employeePageFiltersByScopedOrgSet() {
        OrganizationView legal = organizations.create(new OrganizationCreateRequest(
                "legal-scope", Map.of("zh-CN", "法人"), OrganizationType.LEGAL_ENTITY, null, 0));
        OrganizationView deptA = organizations.create(new OrganizationCreateRequest(
                "dept-scope-a", Map.of("zh-CN", "部门A"), OrganizationType.DEPARTMENT, legal.id(), 0));
        OrganizationView deptB = organizations.create(new OrganizationCreateRequest(
                "dept-scope-b", Map.of("zh-CN", "部门B"), OrganizationType.DEPARTMENT, legal.id(), 0));
        PositionView posA = positions.create(new PositionCreateRequest(
                deptA.id(), "pos-scope-a", Map.of("zh-CN", "岗位A"), 0));
        PositionView posB = positions.create(new PositionCreateRequest(
                deptB.id(), "pos-scope-b", Map.of("zh-CN", "岗位B"), 0));
        EmployeeChangeResult empA = changes.onboard("scope-onboard-a", new OnboardRequest(DAY1, "E-SCOPE-A", "甲",
                legal.id(), deptA.id(), posA.id(), EmploymentType.FULL_TIME, DAY1.plusDays(90), null,
                "NEW_HIRE", null, null));
        changes.onboard("scope-onboard-b", new OnboardRequest(DAY1, "E-SCOPE-B", "乙",
                legal.id(), deptB.id(), posB.id(), EmploymentType.FULL_TIME, DAY1.plusDays(90), null,
                "NEW_HIRE", null, null));

        EmployeeQuery query = new EmployeeQuery(null, null, DAY1, 1, 20);
        // 受限组织集合只命中部门 A 的员工
        PageResult<EmployeeSummaryData> scoped = employeeRepo.page(
                TENANT, null, null, Set.of(deptA.id()), DAY1, query);
        assertThat(scoped.total()).isEqualTo(1);
        assertThat(scoped.items().get(0).employeeNo()).isEqualTo("E-SCOPE-A");
        // 未限制时两名员工都在
        PageResult<EmployeeSummaryData> all = employeeRepo.page(TENANT, null, null, null, DAY1, query);
        assertThat(all.total()).isEqualTo(2);
        // 单员工当前主任职组织与分页口径一致
        assertThat(employeeRepo.currentPrimaryOrgId(TENANT, empA.employeeId(), DAY1)).isEqualTo(deptA.id());
        assertThat(employeeRepo.currentPrimaryOrgId(TENANT, 999999L, DAY1)).isNull();
    }

    private long countEvents(String eventType) {
        Long count = access.jdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE producer_module = ? AND event_type = ?",
                Long.class, HrmModule.MODULE_ID, eventType);
        return count == null ? 0L : count;
    }

    /** 生成指定字节数的固定内容 Base64 测试密钥。 */
    private static String base64Key(int length) {
        byte[] raw = new byte[length];
        for (int i = 0; i < length; i++) {
            raw[i] = (byte) (i + 11);
        }
        return Base64.getEncoder().encodeToString(raw);
    }

    /**
     * 可推进业务日期的测试时钟；业务时区 UTC，日期换算由 BusinessDateProvider 按 Asia/Shanghai 执行。
     */
    private static final class MutableClock implements SnailClock {
        private final AtomicReference<Instant> instant;

        /** 将时钟初始化为指定业务日的 Asia/Shanghai 10:00。 */
        MutableClock(LocalDate date) {
            this.instant = new AtomicReference<>(date.atStartOfDay(ZoneId.of("Asia/Shanghai"))
                    .plusHours(10).toInstant());
        }

        /** 将当前时刻调整到指定业务日的 Asia/Shanghai 10:00。 */
        void setDate(LocalDate date) {
            instant.set(date.atStartOfDay(ZoneId.of("Asia/Shanghai")).plusHours(10).toInstant());
        }

        /** 返回当前测试时刻。 */
        @Override
        public Instant now() {
            return instant.get();
        }

        /** 系统时钟时区固定为 UTC。 */
        @Override
        public ZoneId zone() {
            return ZoneOffset.UTC;
        }

        /** 按目标时区换算当前业务日期。 */
        @Override
        public LocalDate today(ZoneId targetZone) {
            return LocalDate.ofInstant(now(), targetZone);
        }
    }
}
