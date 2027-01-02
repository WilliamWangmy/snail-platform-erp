package com.snail.platform.hrm.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import com.snail.platform.framework.core.clock.SnailClock;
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
import com.snail.platform.framework.i18n.I18nMessageResolver;
import com.snail.platform.framework.i18n.I18nProperties;
import com.snail.platform.framework.security.permission.PermissionChecker;
import com.snail.platform.framework.security.web.SnailPermissionInterceptor;
import com.snail.platform.framework.web.error.GlobalWebExceptionHandler;
import com.snail.platform.framework.web.error.SnailErrorWriter;
import com.snail.platform.hrm.application.datascope.HrmDataScopeResolver;
import com.snail.platform.hrm.application.employee.EmployeeApplicationService;
import com.snail.platform.hrm.application.change.EmployeeChangeApplicationService;
import com.snail.platform.hrm.application.common.HrmNameAssembler;
import com.snail.platform.hrm.application.organization.OrganizationApplicationService;
import com.snail.platform.hrm.application.position.PositionApplicationService;
import com.snail.platform.hrm.application.repository.AssignmentRepository;
import com.snail.platform.hrm.application.repository.EmployeeChangeRepository;
import com.snail.platform.hrm.application.repository.EmployeeProfileRepository;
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
import com.snail.platform.hrm.infrastructure.web.change.EmployeeChangeController;
import com.snail.platform.hrm.infrastructure.web.employee.EmployeeController;
import com.snail.platform.hrm.infrastructure.web.organization.OrganizationController;
import com.snail.platform.hrm.infrastructure.web.position.PositionController;
import com.snail.platform.hrm.infrastructure.web.report.ReportController;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

/**
 * HRM HTTP 契约集成测试：使用真实 Controller、参数校验、统一异常处理与权限拦截器，
 * 在 H2（MySQL 兼容模式）上验证 201/200/400/403/404/409 响应、JSON ID 字符串与幂等重放。
 */
class HrmWebIntegrationTest {

    private static final long TENANT = 7L;
    private static final LocalDate DAY1 = LocalDate.of(2026, 12, 25);

    private final Set<String> granted = new HashSet<>();
    private ModuleDataSourceRegistry dataSources;
    private ModuleDataAccess access;
    private MockMvc mockMvc;

    /** 初始化 H2 库与带权限拦截、统一异常处理的 MockMvc 链路。 */
    @BeforeEach
    void setUp() throws Exception {
        granted.clear();
        JdbcDataSource primary = new JdbcDataSource();
        primary.setURL("jdbc:h2:mem:hrm_web_" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        primary.setUser("sa");
        try (var connection = primary.getConnection(); var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA IF NOT EXISTS snail_platform_hrm");
        }
        SnailDataProperties dataProps = new SnailDataProperties();
        DeploymentReport report = new DeploymentReport("hrm-web-test", "none", "none",
                List.of(HrmModule.MODULE_ID),
                List.of(new ModuleMetadata(HrmModule.MODULE_ID, "HRM", null, null, null,
                        List.of("snail_platform_hrm"), null)),
                List.of(), List.of(), List.of(), List.of(),
                List.of("snail_platform_hrm"),
                Map.of(HrmModule.MODULE_ID, List.of("snail_platform_hrm")), List.of(), Set.of(), Set.of());
        ModuleSchemaRegistry schemas = new ModuleSchemaRegistry(report, dataProps);
        dataSources = new ModuleDataSourceRegistry(schemas, dataProps, primary);
        access = dataSources.require(HrmModule.MODULE_ID);
        try (var connection = access.dataSource().getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("hrm-test-schema.sql"));
        }

        MutableClock clock = new MutableClock(DAY1);
        HrmProperties properties = new HrmProperties();
        properties.setBusinessZone("Asia/Shanghai");
        properties.setDefaultLocale(Locale.SIMPLIFIED_CHINESE);
        properties.getCrypto().setEncryptionKey(base64Key(32));
        properties.getCrypto().setHmacKey(base64Key(40));
        properties.getCrypto().setKeyVersion(1);
        properties.afterPropertiesSet();

        AtomicReference<AuditActor> actorRef = new AtomicReference<>(new AuditActor(1001L, "HR 管理员"));
        AtomicReference<Long> tenantRef = new AtomicReference<>(TENANT);
        SnailMetaObjectHandler metaObjectHandler = new SnailMetaObjectHandler(clock, actorRef::get);
        TenantProvider tenantProvider = tenantRef::get;
        SnailTenantLineHandler tenantHandler =
                new SnailTenantLineHandler(tenantProvider, new TenantTablePolicy(List.of()));
        MybatisModuleRegistry registry = new MybatisModuleRegistry(dataSources,
                List.of(new ModuleMapperDefinition(HrmModule.MODULE_ID,
                        List.of("com.snail.platform.hrm.infrastructure.persistence.mapper"),
                        List.of("classpath*:mapper/hrm/**/*.xml"), List.of())),
                metaObjectHandler, tenantHandler);
        HrmTransactions transactions = new HrmTransactions(dataSources);
        HrmPersistence persistence = new HrmPersistence(registry);
        OrganizationRepository organizationRepo = new OrganizationRepositoryImpl(persistence);
        PositionRepository positionRepo = new PositionRepositoryImpl(persistence);
        I18nNameRepository i18nNameRepo = new I18nNameRepositoryImpl(persistence);
        EmployeeRepository employeeRepo = new EmployeeRepositoryImpl(persistence);
        EmploymentRepository employmentRepo = new EmploymentRepositoryImpl(persistence);
        AssignmentRepository assignmentRepo = new AssignmentRepositoryImpl(persistence);
        EmployeeProfileRepository profileRepo = new EmployeeProfileRepositoryImpl(persistence);
        EmployeeChangeRepository changeRepo = new EmployeeChangeRepositoryImpl(persistence);
        HrmNameAssembler names = new HrmNameAssembler(organizationRepo, positionRepo, i18nNameRepo);

        PermissionChecker permissionChecker = new PermissionChecker() {
            /** 检查权限是否已授予。 */
            @Override
            public boolean hasPermission(String permissionCode) {
                return granted.contains(permissionCode);
            }

            /** 要求权限集合非空且全部已授予。 */
            @Override
            public boolean hasAllPermissions(Collection<String> permissionCodes) {
                return !permissionCodes.isEmpty() && granted.containsAll(permissionCodes);
            }
        };

        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("i18n/messages");
        messageSource.setDefaultEncoding("UTF-8");
        I18nProperties i18nProperties = new I18nProperties();
        i18nProperties.validate();
        I18nMessageResolver resolver = new I18nMessageResolver(messageSource, i18nProperties);
        SnailErrorWriter errorWriter = new SnailErrorWriter(resolver, i18nProperties);
        GlobalWebExceptionHandler exceptionHandler =
                new GlobalWebExceptionHandler(resolver, i18nProperties, errorWriter);

        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("clock", clock);
        beans.addBean("tenantProvider", tenantProvider);
        beans.addBean("auditActorProvider", (AuditActorProvider) actorRef::get);
        beans.addBean("permissionChecker", permissionChecker);
        beans.addBean("i18nMessageResolver", resolver);
        HrmTenantContext tenantContext = new HrmTenantContext(
                beans.getBeanProvider(TenantProvider.class), beans.getBeanProvider(
                        com.snail.platform.framework.security.context.SecurityContextFacade.class));
        HrmLocaleSupport localeSupport = new HrmLocaleSupport(
                properties, beans.getBeanProvider(com.snail.platform.framework.i18n.SupportedLocaleMatcher.class));
        BusinessDateProvider dates = new BusinessDateProvider(beans.getBeanProvider(SnailClock.class), properties);
        HrmAuditContext audit = new HrmAuditContext(beans.getBeanProvider(AuditActorProvider.class), dates);
        HrmCryptoService crypto = new HrmCryptoService(properties);
        HrmEventPublisher events = new HrmEventPublisher(
                beans.getBeanProvider(com.snail.platform.framework.event.publish.EventPublisherFactory.class),
                beans.getBeanProvider(SnailClock.class));

        OrganizationApplicationService organizations = new OrganizationApplicationService(
                organizationRepo, i18nNameRepo, names, transactions, tenantContext, localeSupport, audit, dates,
                events);
        PositionApplicationService positions = new PositionApplicationService(
                positionRepo, organizationRepo, i18nNameRepo, names, transactions, tenantContext, localeSupport,
                audit, dates, events);
        EmployeeApplicationService employees = new EmployeeApplicationService(
                employeeRepo, profileRepo, employmentRepo, assignmentRepo, changeRepo, names, transactions,
                tenantContext, localeSupport, audit, dates, events, crypto,
                beans.getBeanProvider(I18nMessageResolver.class),
                new HrmDataScopeResolver(
                        beans.getBeanProvider(com.snail.platform.framework.security.data.DataPermissionService.class),
                        beans.getBeanProvider(com.snail.platform.framework.security.context.SecurityContextFacade.class),
                        organizationRepo));
        EmployeeChangeApplicationService changes = new EmployeeChangeApplicationService(
                employeeRepo, employmentRepo, assignmentRepo, profileRepo, changeRepo, organizationRepo,
                positionRepo, transactions, tenantContext, audit, dates, events, crypto,
                beans.getBeanProvider(PermissionChecker.class));
        ReportApplicationService reports = new ReportApplicationService(
                assignmentRepo, organizationRepo, transactions, tenantContext, dates);

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new OrganizationController(organizations),
                        new PositionController(positions),
                        new EmployeeController(employees),
                        new EmployeeChangeController(changes),
                        new ReportController(reports))
                .setControllerAdvice(exceptionHandler)
                .addInterceptors(new SnailPermissionInterceptor(permissionChecker, errorWriter))
                .setValidator(validator)
                .build();
    }

    /** 关闭测试数据源。 */
    @AfterEach
    void tearDown() {
        if (dataSources != null) {
            dataSources.close();
        }
    }

    /** 验证组织/岗位/入职/资料/报表接口的字符串 ID、幂等重放、冲突与校验响应。 */
    @Test
    void organizationEmployeeFlowSupportsJsonIdsIdempotencyAndProfile() throws Exception {
        grant("hrm:org:create", "hrm:org:view", "hrm:position:create", "hrm:position:view",
                "hrm:change:create", "hrm:employee:view", "hrm:employee-profile:view",
                "hrm:employee-profile:update", "hrm:report:view");

        MvcResult orgCreated = mockMvc.perform(post("/api/v1/hrm/organizations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"group","names":{"zh-CN":"集团总部"},"orgType":"GROUP","sortOrder":0}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.id").isString())
                .andExpect(jsonPath("$.data.creatorId").isString())
                .andExpect(jsonPath("$.data.code").value("GROUP"))
                .andExpect(jsonPath("$.data.status").value("ENABLED"))
                .andReturn();
        String groupId = JsonPath.read(orgCreated.getResponse().getContentAsString(), "$.data.id");

        MvcResult legalCreated = mockMvc.perform(post("/api/v1/hrm/organizations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"legal","names":{"zh-CN":"法人公司"},"orgType":"LEGAL_ENTITY",
                                 "parentId":"%s","sortOrder":0}
                                """.formatted(groupId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.parentId").value(groupId))
                .andReturn();
        String legalId = JsonPath.read(legalCreated.getResponse().getContentAsString(), "$.data.id");

        MvcResult deptCreated = mockMvc.perform(post("/api/v1/hrm/organizations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"dept","names":{"zh-CN":"研发部"},"orgType":"DEPARTMENT",
                                 "parentId":"%s","sortOrder":0}
                                """.formatted(legalId)))
                .andExpect(status().isCreated())
                .andReturn();
        String deptId = JsonPath.read(deptCreated.getResponse().getContentAsString(), "$.data.id");

        MvcResult posCreated = mockMvc.perform(post("/api/v1/hrm/positions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orgId\":\"" + deptId
                                + "\",\"code\":\"dev\",\"names\":{\"zh-CN\":\"开发\"},\"sortOrder\":0}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").isString())
                .andExpect(jsonPath("$.data.orgId").value(deptId))
                .andReturn();
        String positionId = JsonPath.read(posCreated.getResponse().getContentAsString(), "$.data.id");

        String onboardBody = """
                {"effectiveDate":"2026-12-25","employeeNo":"E001","name":"张三",
                 "legalEntityId":"%s","orgId":"%s","positionId":"%s","employmentType":"FULL_TIME",
                 "probationEndDate":"2027-03-25","reasonCode":"NEW_HIRE",
                 "profile":{"genderCode":"M","mobile":"13800000000","email":"a@example.com",
                            "idType":"ID_CARD","idNo":"110105199001011234"}}
                """.formatted(legalId, deptId, positionId);
        MvcResult first = mockMvc.perform(post("/api/v1/hrm/employee-changes/onboard")
                        .header("Idempotency-Key", "web-onboard-1")
                        .contentType(MediaType.APPLICATION_JSON).content(onboardBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.replayed").value(false))
                .andExpect(jsonPath("$.data.changeType").value("ONBOARD"))
                .andExpect(jsonPath("$.data.toStatus").value("PROBATION"))
                .andExpect(jsonPath("$.data.employeeId").isString())
                .andExpect(jsonPath("$.data.changeId").isString())
                .andReturn();
        String employeeId = JsonPath.read(first.getResponse().getContentAsString(), "$.data.employeeId");
        String changeId = JsonPath.read(first.getResponse().getContentAsString(), "$.data.changeId");

        mockMvc.perform(post("/api/v1/hrm/employee-changes/onboard")
                        .header("Idempotency-Key", "web-onboard-1")
                        .contentType(MediaType.APPLICATION_JSON).content(onboardBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.replayed").value(true))
                .andExpect(jsonPath("$.data.changeId").value(changeId));

        mockMvc.perform(post("/api/v1/hrm/employee-changes/onboard")
                        .header("Idempotency-Key", "web-onboard-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(onboardBody.replace("\"E001\"", "\"E009\"")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("hrm.change.idempotency-conflict"));

        mockMvc.perform(get("/api/v1/hrm/employees/{id}", employeeId).param("asOf", "2026-12-25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").isString())
                .andExpect(jsonPath("$.data.employeeNo").value("E001"))
                .andExpect(jsonPath("$.data.name").value("张三"));

        mockMvc.perform(get("/api/v1/hrm/employees/{id}/profile", employeeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employeeId").isString())
                .andExpect(jsonPath("$.data.idType").value("ID_CARD"))
                .andExpect(jsonPath("$.data.idNo").value("110105199001011234"))
                .andExpect(jsonPath("$.data.mobile").value("13800000000"))
                .andExpect(jsonPath("$.data.version").value(0));

        mockMvc.perform(put("/api/v1/hrm/employees/{id}/profile", employeeId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"genderCode":"M","mobile":"13900000000","email":"new@example.com",
                                 "idType":"PASSPORT","idNo":"E12345678","version":0}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employeeId").isString())
                .andExpect(jsonPath("$.data.idNoMasked").value("****5678"))
                .andExpect(jsonPath("$.data.version").value(1));

        mockMvc.perform(get("/api/v1/hrm/reports/roster")
                        .param("asOf", "2026-12-25").param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].employeeId").isString())
                .andExpect(jsonPath("$.data.items[0].employeeNo").value("E001"))
                .andExpect(jsonPath("$.data.items[0].employmentStatus").value("PROBATION"));

        mockMvc.perform(get("/api/v1/hrm/employees").param("asOf", "2026-12-25").param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").isString());

        mockMvc.perform(post("/api/v1/hrm/employee-changes/transfer")
                        .header("Idempotency-Key", "web-transfer-missing")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId":"%s","effectiveDate":"2026-12-25",
                                 "targetLegalEntityId":"%s","targetOrgId":"%s","targetPositionId":"%s"}
                                """.formatted(employeeId, legalId, deptId, positionId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("hrm.request.invalid"));
    }

    /** 验证权限拦截、404/403/400 错误码、请求校验与日期/幂等键边界。 */
    @Test
    void validationPermissionAndErrorHandlingFollowFrameworkContract() throws Exception {
        String validOnboard = """
                {"effectiveDate":"2026-12-25","employeeNo":"E001","name":"张三",
                 "legalEntityId":"1","orgId":"1","positionId":"1","employmentType":"FULL_TIME"}
                """;

        mockMvc.perform(get("/api/v1/hrm/organizations/tree"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("snail.common.error.forbidden"));

        mockMvc.perform(get("/api/v1/hrm/assignments/1/subordinates"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("snail.common.error.forbidden"));
        grant("hrm:report:view");
        mockMvc.perform(get("/api/v1/hrm/assignments/999999/subordinates"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("hrm.assignment.not-found"));

        grant("hrm:employee-profile:view");
        mockMvc.perform(get("/api/v1/hrm/employees/999999/profile"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("hrm.employee.not-found"));
        mockMvc.perform(put("/api/v1/hrm/employees/999999/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idType\":\"PASSPORT\",\"idNo\":\"E12345678\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("snail.common.error.forbidden"));

        grant("hrm:org:create");
        MvcResult invalid = mockMvc.perform(post("/api/v1/hrm/organizations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"\",\"names\":{},\"orgType\":\"GROUP\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("snail.common.error.validation"))
                .andExpect(jsonPath("$.data.errors[*].field", hasItem("code")))
                .andExpect(jsonPath("$.data.errors[*].field", hasItem("names")))
                .andExpect(jsonPath("$.data.errors[?(@.field=='code')].code").value("hrm.request.invalid"))
                .andExpect(jsonPath("$.data.errors[?(@.field=='code')].message").value("hrm.request.invalid"))
                .andReturn();
        assertThat(invalid.getResponse().getContentAsString()).doesNotContain("Exception");

        mockMvc.perform(post("/api/v1/hrm/organizations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + "X".repeat(65)
                                + "\",\"names\":{\"zh-CN\":\"超长\"},\"orgType\":\"GROUP\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.errors[*].field", hasItem("code")));

        mockMvc.perform(post("/api/v1/hrm/organizations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"X\",\"names\":{\"zh-CN\":\"X\"},\"orgType\":\"NOPE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("snail.web.error.malformed-request"));

        grant("hrm:change:create");
        mockMvc.perform(post("/api/v1/hrm/employee-changes/onboard")
                        .contentType(MediaType.APPLICATION_JSON).content(validOnboard))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("hrm.request.invalid"));
        mockMvc.perform(post("/api/v1/hrm/employee-changes/onboard")
                        .header("Idempotency-Key", "K".repeat(65))
                        .contentType(MediaType.APPLICATION_JSON).content(validOnboard))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("hrm.request.invalid"));

        mockMvc.perform(get("/api/v1/hrm/reports/probation-due")
                        .param("dueFrom", "2026-12-25").param("dueTo", "2025-01-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("hrm.change.invalid-date"));
        mockMvc.perform(get("/api/v1/hrm/reports/roster").param("asOf", "bad-date"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("snail.web.error.malformed-request"));
        mockMvc.perform(get("/api/v1/hrm/reports/roster")
                        .param("asOf", "2026-12-25").param("orgId", "999999")
                        .param("includeSubtree", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    /** 追加授予测试权限。 */
    private void grant(String... permissions) {
        granted.addAll(List.of(permissions));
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
     * 固定业务日期为 Asia/Shanghai 10:00 的可推进测试时钟。
     */
    private static final class MutableClock implements SnailClock {
        private final AtomicReference<Instant> instant;

        /** 将时钟初始化为指定业务日的 Asia/Shanghai 10:00。 */
        MutableClock(LocalDate date) {
            this.instant = new AtomicReference<>(date.atStartOfDay(ZoneId.of("Asia/Shanghai"))
                    .plusHours(10).toInstant());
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
