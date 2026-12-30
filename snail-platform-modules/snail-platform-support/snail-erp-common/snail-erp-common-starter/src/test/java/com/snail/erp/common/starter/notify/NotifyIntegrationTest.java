package com.snail.erp.common.starter.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.erp.common.api.dto.CursorPageResult;
import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.file.DownloadDisposition;
import com.snail.erp.common.api.file.FileBindCommand;
import com.snail.erp.common.api.file.FileBindingDto;
import com.snail.erp.common.api.file.FileFacade;
import com.snail.erp.common.api.file.FileUnbindCommand;
import com.snail.erp.common.api.file.PresignedDownload;
import com.snail.erp.common.api.notify.AnnouncementAdminDetailDto;
import com.snail.erp.common.api.notify.AnnouncementContentRequest;
import com.snail.erp.common.api.notify.AnnouncementStatsDto;
import com.snail.erp.common.api.notify.AnnouncementSummaryDto;
import com.snail.erp.common.api.notify.CreateTemplateRequest;
import com.snail.erp.common.api.notify.CreateTemplateVersionRequest;
import com.snail.erp.common.api.notify.DeliveryDto;
import com.snail.erp.common.api.notify.InboxMessageDetailDto;
import com.snail.erp.common.api.notify.InboxMessageDto;
import com.snail.erp.common.api.notify.MessageRef;
import com.snail.erp.common.api.notify.MyAnnouncementDetailDto;
import com.snail.erp.common.api.notify.NotifyPreferenceDto;
import com.snail.erp.common.api.notify.NotifyTemplateDetailDto;
import com.snail.erp.common.api.notify.NotifyTemplateDto;
import com.snail.erp.common.api.notify.PreferenceItemRequest;
import com.snail.erp.common.api.notify.ReadResponse;
import com.snail.erp.common.api.notify.SendNotificationCommand;
import com.snail.erp.common.api.notify.SendNotificationResult;
import com.snail.erp.common.api.notify.TemplateContentRequest;
import com.snail.erp.common.api.notify.TemplateVersionDto;
import com.snail.erp.common.api.notify.UnreadSummaryDto;
import com.snail.erp.common.api.notify.UpdatePreferencesRequest;
import com.snail.erp.common.api.notify.UpdateTemplateVersionRequest;
import com.snail.erp.common.api.notify.UpsertAnnouncementRequest;
import com.snail.erp.common.application.notify.AnnouncementApplicationService;
import com.snail.erp.common.application.notify.NotificationApplicationService;
import com.snail.erp.common.application.notify.NotificationDispatchService;
import com.snail.erp.common.application.notify.NotificationInboxService;
import com.snail.erp.common.application.notify.NotificationRetryService;
import com.snail.erp.common.application.notify.NotificationScheduler;
import com.snail.erp.common.application.notify.NotifyLinkValidator;
import com.snail.erp.common.application.notify.NotifyPreferenceService;
import com.snail.erp.common.application.notify.NotifyTemplateApplicationService;
import com.snail.erp.common.application.notify.TemplateRenderer;
import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonModule;
import com.snail.erp.common.config.CommonPersistence;
import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.config.CommonTransactions;
import com.snail.erp.common.infrastructure.event.CommonEventPublisher;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyDeliveryMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyInboxMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyMessageMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyDeliveryPo;
import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.error.ErrorCode;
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
import com.snail.platform.framework.event.publish.EventPublisherFactory;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.principal.PrincipalType;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * 通知/公告子域端到端集成测试：真实 H2 库 + MyBatis-Plus 租户拦截器 + 真实应用服务与 Mapper，
 * 覆盖模板发布、发送幂等与投递入箱、收件箱流转、跨用户隔离、公告清洗与已读统计、发送校验边界。
 */
class NotifyIntegrationTest {

    /** 测试租户 ID。 */
    private static final long TENANT = 1L;
    /** 收件用户 A。 */
    private static final long USER_A = 101L;
    /** 收件用户 B。 */
    private static final long USER_B = 102L;
    /** 模板变量 schema。 */
    private static final String SCHEMA = "{\"name\":{}}";

    /** 可在测试中切换的可信租户。 */
    private final AtomicReference<Long> tenantRef = new AtomicReference<>(TENANT);
    /** 可推进的测试时钟。 */
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-29T02:00:00Z"));
    /** 可在测试中切换登录用户的安全上下文。 */
    private final MutableSecurityContext security = new MutableSecurityContext();
    /** 持久化入口。 */
    private CommonPersistence persistence;
    /** 上下文。 */
    private CommonContext context;
    /** 模板应用服务。 */
    private NotifyTemplateApplicationService templateService;
    /** 通知发送应用服务。 */
    private NotificationApplicationService notificationService;
    /** 通知投递分发服务。 */
    private NotificationDispatchService dispatchService;
    /** 收件箱应用服务。 */
    private NotificationInboxService inboxService;
    /** 公告应用服务。 */
    private AnnouncementApplicationService announcementService;
    /** 通知调度器。 */
    private NotificationScheduler scheduler;
    /** 投递重试服务。 */
    private NotificationRetryService retryService;
    /** 通知偏好服务。 */
    private NotifyPreferenceService preferenceService;

    /** 初始化 H2 schema、模块数据源、MyBatis 注册表、上下文与通知/公告服务。 */
    @BeforeEach
    void setUp() throws Exception {
        JdbcDataSource primary = new JdbcDataSource();
        primary.setURL("jdbc:h2:mem:common_notify_" + UUID.randomUUID()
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
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("common-notify-test-schema.sql"));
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
        persistence = new CommonPersistence(registry, dataSources);
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("clock", clock);
        beans.addBean("tenantProvider", tenantProvider);
        context = new CommonContext(beans.getBeanProvider(TenantProvider.class),
                security, beans.getBeanProvider(SnailClock.class));
        CommonProperties properties = new CommonProperties();
        TemplateRenderer renderer = new TemplateRenderer(properties);
        CommonEventPublisher publisher = new CommonEventPublisher(
                beans.getBeanProvider(EventPublisherFactory.class), beans.getBeanProvider(SnailClock.class));
        templateService = new NotifyTemplateApplicationService(persistence, transactions, context, properties,
                renderer);
        notificationService = new NotificationApplicationService(persistence, transactions, context, properties,
                renderer, new NotifyLinkValidator(properties), publisher);
        dispatchService = new NotificationDispatchService(persistence, transactions, context, properties);
        inboxService = new NotificationInboxService(persistence, transactions, context);
        announcementService = new AnnouncementApplicationService(persistence, transactions, context, properties,
                new EmptyFileFacade());
        scheduler = new NotificationScheduler(persistence, transactions, context, properties, publisher,
                dispatchService);
        retryService = new NotificationRetryService(persistence, transactions, context, publisher);
        preferenceService = new NotifyPreferenceService(persistence, transactions, context);
        security.login(USER_A);
    }

    /** 模板创建、版本发布、未发布版本拒绝发送、已发布版本不可改、停用/启用与重复编码冲突。 */
    @Test
    void templatePublishAndVersionLifecycle() {
        // 创建模板头，初始为草稿且无生效版本
        NotifyTemplateDto template = templateService.create(
                new CreateTemplateRequest("NOTIFY_TPL", "IN_APP", "BUSINESS", "订单通知模板"));
        assertThat(template.status()).isEqualTo("DRAFT");
        assertThat(template.activeVersion()).isNull();
        long templateId = template.id();

        // 同编码同通道重复创建被拒绝
        assertBizError(() -> templateService.create(
                new CreateTemplateRequest("NOTIFY_TPL", "IN_APP", "BUSINESS", "重复模板")),
                CommonErrorCode.COMMON_NOTIFY_TEMPLATE_CODE_CONFLICT);

        // 创建 v1 草稿：尚未发布，发送被拒绝
        TemplateVersionDto v1 = templateService.createVersion(templateId, new CreateTemplateVersionRequest(
                SCHEMA, List.of(new TemplateContentRequest("zh-CN", "订单 ${name} 已支付",
                        "您好 ${name}，订单已支付。"))));
        assertThat(v1.status()).isEqualTo("DRAFT");
        assertThat(v1.versionNo()).isEqualTo(1);
        assertBizError(() -> notificationService.send(
                cmd("NOTIFY_TPL", List.of(USER_A), "TPL-D0", null, Map.of("name", "Alice"))),
                CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_ACTIVE);

        // 发布 v1 后模板启用，已发布版本不可再修改
        TemplateVersionDto published = templateService.publish(templateId, 1);
        assertThat(published.status()).isEqualTo("PUBLISHED");
        NotifyTemplateDetailDto detail = templateService.get(templateId);
        assertThat(detail.status()).isEqualTo("ENABLED");
        assertThat(detail.activeVersion()).isEqualTo(1);
        assertBizError(() -> templateService.updateVersion(templateId, 1,
                new UpdateTemplateVersionRequest(SCHEMA, List.of(
                        new TemplateContentRequest("zh-CN", "篡改 ${name}", "篡改正文 ${name}")))),
                CommonErrorCode.COMMON_NOTIFY_VERSION_IMMUTABLE);

        // 创建 v2 草稿不影响生效版本：发送仍渲染 v1
        TemplateVersionDto v2 = templateService.createVersion(templateId, new CreateTemplateVersionRequest(
                SCHEMA, List.of(new TemplateContentRequest("zh-CN", "订单 ${name} 已升级",
                        "您好 ${name}，订单已升级处理。"))));
        assertThat(v2.versionNo()).isEqualTo(2);
        assertThat(templateService.get(templateId).activeVersion()).isEqualTo(1);
        long messageIdV1 = firstMessageId(notificationService.send(
                cmd("NOTIFY_TPL", List.of(USER_A), "TPL-D1", "/orders/1", Map.of("name", "Alice"))));
        dispatchService.dispatch(messageIdV1);
        assertThat(inboxItem(messageIdV1).title()).isEqualTo("订单 Alice 已支付");
        assertThat(inboxDetail(inboxItem(messageIdV1).id()).content()).isEqualTo("您好 Alice，订单已支付。");

        // 发布 v2 后新发送渲染 v2
        templateService.publish(templateId, 2);
        assertThat(templateService.get(templateId).activeVersion()).isEqualTo(2);
        long messageIdV2 = firstMessageId(notificationService.send(
                cmd("NOTIFY_TPL", List.of(USER_A), "TPL-D2", "/orders/2", Map.of("name", "Bob"))));
        dispatchService.dispatch(messageIdV2);
        assertThat(inboxItem(messageIdV2).title()).isEqualTo("订单 Bob 已升级");
        assertThat(inboxDetail(inboxItem(messageIdV2).id()).content()).isEqualTo("您好 Bob，订单已升级处理。");

        // 停用后发送被拒绝，重新启用后恢复
        assertThat(templateService.disable(templateId).status()).isEqualTo("DISABLED");
        assertBizError(() -> notificationService.send(
                cmd("NOTIFY_TPL", List.of(USER_A), "TPL-D3", null, Map.of("name", "Carol"))),
                CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_ACTIVE);
        assertThat(templateService.enable(templateId).status()).isEqualTo("ENABLED");
        assertThat(notificationService.send(
                cmd("NOTIFY_TPL", List.of(USER_A), "TPL-D4", null, Map.of("name", "Carol")))
                .messages()).hasSize(1);
    }

    /** 同一 dedupeKey 幂等发送、dispatch 生成投递与收件箱且重复分发幂等、已读/归档/删除与未读数变化。 */
    @Test
    void sendDedupeDispatchAndInboxLifecycle() {
        createPublishedTemplate("NOTIFY_FLOW");
        SendNotificationCommand command = cmd("NOTIFY_FLOW", List.of(USER_A), "FLOW-DEDUPE", "/orders/1",
                Map.of("name", "Alice"));

        // 首次发送返回 PENDING 消息并生成一条投递记录
        SendNotificationResult first = notificationService.send(command);
        assertThat(first.messages()).hasSize(1);
        MessageRef ref = first.messages().get(0);
        assertThat(ref.messageId()).isPositive();
        assertThat(ref.channel()).isEqualTo("IN_APP");
        assertThat(ref.locale()).isEqualTo("zh-CN");
        assertThat(ref.status()).isEqualTo("PENDING");
        assertThat(persistence.mapper(NotifyDeliveryMapper.class).selectList(null)).hasSize(1);
        assertThat(persistence.mapper(NotifyInboxMapper.class).selectList(null)).isEmpty();

        // 相同 dedupeKey 重复发送返回同一 messageId，不重复生成消息与投递
        SendNotificationResult second = notificationService.send(command);
        assertThat(second.messages()).hasSize(1);
        assertThat(second.messages().get(0).messageId()).isEqualTo(ref.messageId());
        assertThat(second.messages().get(0).status()).isEqualTo("PENDING");
        assertThat(persistence.mapper(NotifyDeliveryMapper.class).selectList(null)).hasSize(1);

        // dispatch 将 PENDING 投递入箱并标记 SENT，重复 dispatch 不产生重复收件箱行
        dispatchService.dispatch(ref.messageId());
        assertThat(persistence.mapper(NotifyDeliveryMapper.class).selectList(null).get(0).getStatus())
                .isEqualTo("SENT");
        CursorPageResult<InboxMessageDto> page = inboxService.listMyNotifications(false, null, null, 20);
        assertThat(page.items()).hasSize(1);
        InboxMessageDto item = page.items().get(0);
        assertThat(item.messageId()).isEqualTo(ref.messageId());
        assertThat(item.title()).isEqualTo("订单 Alice 已支付");
        assertThat(item.linkUrl()).isEqualTo("/orders/1");
        assertThat(item.category()).isEqualTo("BUSINESS");
        assertThat(item.read()).isFalse();
        dispatchService.dispatch(ref.messageId());
        assertThat(inboxService.listMyNotifications(false, null, null, 20).items()).hasSize(1);
        assertThat(persistence.mapper(NotifyInboxMapper.class).selectList(null)).hasSize(1);

        // 未读数：1 条未读通知
        UnreadSummaryDto unread = inboxService.unreadSummary();
        assertThat(unread.notificationUnread()).isEqualTo(1L);
        assertThat(unread.announcementUnread()).isZero();
        assertThat(unread.totalUnread()).isEqualTo(1L);

        // 详情可见完整内容，markRead 幂等保留首次已读时间并清零未读
        InboxMessageDetailDto detail = inboxService.getMyNotification(item.id());
        assertThat(detail.content()).isEqualTo("您好 Alice，订单已支付。");
        assertThat(detail.read()).isFalse();
        InboxMessageDto read = inboxService.markRead(item.id());
        assertThat(read.read()).isTrue();
        assertThat(read.readAt()).isEqualTo(clock.now());
        assertThat(inboxService.unreadSummary().notificationUnread()).isZero();
        assertThat(inboxService.listMyNotifications(true, null, null, 20).items()).isEmpty();
        clock.advance(Duration.ofMinutes(1));
        assertThat(inboxService.markRead(item.id()).readAt()).isEqualTo(read.readAt());

        // archive 后从列表消失但详情仍可查看
        InboxMessageDto archived = inboxService.archive(item.id());
        assertThat(archived.id()).isEqualTo(item.id());
        assertThat(inboxService.listMyNotifications(false, null, null, 20).items()).isEmpty();
        assertThat(inboxService.getMyNotification(item.id()).read()).isTrue();

        // delete 软删除并支持重复删除幂等；删除后详情/列表均不可见
        inboxService.delete(item.id());
        inboxService.delete(item.id());
        assertThat(inboxService.listMyNotifications(false, null, null, 20).items()).isEmpty();
        assertBizError(() -> inboxService.getMyNotification(item.id()),
                CommonErrorCode.COMMON_NOTIFY_MESSAGE_NOT_FOUND);
    }

    /** 跨用户隔离：另一用户不能读取或操作他人收件箱消息，且不会改变原用户消息状态。 */
    @Test
    void inboxIsolatesUsers() {
        createPublishedTemplate("NOTIFY_ISOLATION");
        long messageId = firstMessageId(notificationService.send(
                cmd("NOTIFY_ISOLATION", List.of(USER_A), "ISO-1", null, Map.of("name", "Alice"))));
        dispatchService.dispatch(messageId);
        CursorPageResult<InboxMessageDto> pageA = inboxService.listMyNotifications(false, null, null, 20);
        assertThat(pageA.items()).hasSize(1);
        long inboxId = pageA.items().get(0).id();

        // 切换到用户 B：列表为空、无未读、对用户 A 的消息 ID 全部按不存在拒绝
        security.login(USER_B);
        assertThat(inboxService.listMyNotifications(false, null, null, 20).items()).isEmpty();
        assertThat(inboxService.unreadSummary().totalUnread()).isZero();
        assertBizError(() -> inboxService.getMyNotification(inboxId),
                CommonErrorCode.COMMON_NOTIFY_MESSAGE_NOT_FOUND);
        assertBizError(() -> inboxService.markRead(inboxId), CommonErrorCode.COMMON_NOTIFY_MESSAGE_NOT_FOUND);
        assertBizError(() -> inboxService.archive(inboxId), CommonErrorCode.COMMON_NOTIFY_MESSAGE_NOT_FOUND);
        assertBizError(() -> inboxService.delete(inboxId), CommonErrorCode.COMMON_NOTIFY_MESSAGE_NOT_FOUND);

        // 切回用户 A：消息仍为未读且未归档/未删除
        security.login(USER_A);
        CursorPageResult<InboxMessageDto> pageA2 = inboxService.listMyNotifications(true, null, null, 20);
        assertThat(pageA2.items()).hasSize(1);
        assertThat(pageA2.items().get(0).id()).isEqualTo(inboxId);
        assertThat(pageA2.items().get(0).read()).isFalse();
        assertThat(inboxService.unreadSummary().notificationUnread()).isEqualTo(1L);
    }

    /** 公告草稿不可见、内容 XSS 清洗、发布后 myFeed/myDetail 可见、markRead 统计与撤回后不可见。 */
    @Test
    void announcementLifecycleSanitizesContentAndTracksRead() {
        String dirtyContent = "<p>正文</p><script>alert(1)</script>"
                + "<img src=\"x\" onerror=\"alert(1)\"><a href=\"javascript:alert(2)\">链接</a>";
        AnnouncementAdminDetailDto created = announcementService.createAnnouncement(
                new UpsertAnnouncementRequest("ANN_FLOW", "NOTICE", "HIGH", true, "ALL", null, null, null,
                        List.of(new AnnouncementContentRequest("zh-CN", "系统公告", dirtyContent)), List.of()));
        assertThat(created.status()).isEqualTo("DRAFT");
        long announcementId = created.id();

        // 带 HTML 标签的公告标题被拒绝（标题必须为纯文本）
        assertBizError(() -> announcementService.createAnnouncement(
                new UpsertAnnouncementRequest("ANN_BAD_TITLE", "NOTICE", "NORMAL", false, "ALL", null, null, null,
                        List.of(new AnnouncementContentRequest("zh-CN", "<b>标题</b>", "<p>正文</p>")),
                        List.of())),
                CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID);

        // 草稿状态：管理端可见，但 myFeed 无数据、myDetail 不可见、不计未读
        assertThat(announcementService.getAdminDetail(announcementId).status()).isEqualTo("DRAFT");
        assertThat(announcementService.myFeed(false, null, null, 20).items()).isEmpty();
        assertBizError(() -> announcementService.myDetail(announcementId),
                CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_NOT_VISIBLE);
        assertThat(inboxService.unreadSummary().announcementUnread()).isZero();

        // 发布后 myFeed/myDetail 可见，脚本/事件属性/javascript 协议链接被清洗
        AnnouncementAdminDetailDto published = announcementService.publish(announcementId);
        assertThat(published.status()).isEqualTo("PUBLISHED");
        assertThat(published.publishedAt()).isEqualTo(clock.now());
        CursorPageResult<AnnouncementSummaryDto> feed = announcementService.myFeed(false, null, null, 20);
        assertThat(feed.items()).hasSize(1);
        assertThat(feed.items().get(0).id()).isEqualTo(announcementId);
        assertThat(feed.items().get(0).title()).isEqualTo("系统公告");
        assertThat(feed.items().get(0).pinned()).isTrue();
        assertThat(feed.items().get(0).read()).isFalse();
        MyAnnouncementDetailDto detail = announcementService.myDetail(announcementId);
        assertThat(detail.title()).isEqualTo("系统公告");
        assertThat(detail.content()).contains("<p>正文</p>");
        assertThat(detail.content()).doesNotContain("<script", "onerror", "javascript:");
        assertThat(detail.read()).isFalse();
        assertThat(detail.files()).isEmpty();
        assertThat(inboxService.unreadSummary().announcementUnread()).isEqualTo(1L);

        // 重复发布被状态机拒绝
        assertBizError(() -> announcementService.publish(announcementId),
                CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_STATE_CONFLICT);

        // markRead 记录首次已读时间并幂等，ALL 受众公告统计只给已读人数
        ReadResponse read = announcementService.markRead(announcementId);
        assertThat(read.announcementId()).isEqualTo(announcementId);
        assertThat(read.readAt()).isEqualTo(clock.now());
        assertThat(inboxService.unreadSummary().announcementUnread()).isZero();
        assertThat(announcementService.myFeed(false, null, null, 20).items().get(0).read()).isTrue();
        assertThat(announcementService.myDetail(announcementId).read()).isTrue();
        AnnouncementStatsDto stats = announcementService.stats(announcementId);
        assertThat(stats.readCount()).isEqualTo(1L);
        assertThat(stats.targetCount()).isNull();
        assertThat(stats.readRate()).isNull();
        clock.advance(Duration.ofMinutes(1));
        assertThat(announcementService.markRead(announcementId).readAt()).isEqualTo(read.readAt());
        assertThat(announcementService.stats(announcementId).readCount()).isEqualTo(1L);

        // 撤回后 myFeed/myDetail 不可见
        AnnouncementAdminDetailDto withdrawn = announcementService.withdraw(announcementId);
        assertThat(withdrawn.status()).isEqualTo("WITHDRAWN");
        assertThat(withdrawn.withdrawnAt()).isNotNull();
        assertThat(announcementService.myFeed(false, null, null, 20).items()).isEmpty();
        assertBizError(() -> announcementService.myDetail(announcementId),
                CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_NOT_VISIBLE);
        assertBizError(() -> announcementService.markRead(announcementId),
                CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_NOT_VISIBLE);
    }

    /** 定时公告：到点前不可见，到点由调度置 PUBLISHED 且仅目标用户可见，已读统计含目标数与比率，过期后不可见。 */
    @Test
    void scheduledAnnouncementPublishesAtDueTimeAndTracksTargetAudience() {
        Instant start = clock.now();
        AnnouncementAdminDetailDto created = announcementService.createAnnouncement(
                new UpsertAnnouncementRequest("ANN_SCHED", "NOTICE", "NORMAL", false, "USER", List.of(USER_A),
                        start.plusSeconds(60), start.plusSeconds(180),
                        List.of(new AnnouncementContentRequest("zh-CN", "定向公告", "<p>正文</p>")), List.of()));
        assertThat(announcementService.publish(created.id()).status()).isEqualTo("SCHEDULED");
        assertThat(announcementService.publishDueAnnouncements()).isZero();
        assertThat(announcementService.myFeed(false, null, null, 20).items()).isEmpty();

        clock.advance(Duration.ofSeconds(60));
        assertThat(announcementService.publishDueAnnouncements()).isEqualTo(1);
        assertThat(announcementService.getAdminDetail(created.id()).status()).isEqualTo("PUBLISHED");
        assertThat(announcementService.myFeed(false, null, null, 20).items()).hasSize(1);

        // USER 受众之外的用户列表为空，详情按不可见拒绝
        security.login(USER_B);
        assertThat(announcementService.myFeed(false, null, null, 20).items()).isEmpty();
        assertBizError(() -> announcementService.myDetail(created.id()),
                CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_NOT_VISIBLE);

        security.login(USER_A);
        announcementService.markRead(created.id());
        AnnouncementStatsDto stats = announcementService.stats(created.id());
        assertThat(stats.readCount()).isEqualTo(1L);
        assertThat(stats.targetCount()).isEqualTo(1L);
        assertThat(stats.readRate()).isEqualByComparingTo("1");

        clock.advance(Duration.ofSeconds(120));
        assertThat(announcementService.expireDueAnnouncements()).isEqualTo(1);
        assertThat(announcementService.getAdminDetail(created.id()).status()).isEqualTo("EXPIRED");
        assertThat(announcementService.myFeed(false, null, null, 20).items()).isEmpty();
    }

    /** 发送校验边界：空收件人、收件人超上限、空白名单下外部/协议相对/危险协议链接、变量缺失与多余。 */
    @Test
    void sendRejectsInvalidRecipientsLinksAndVariables() {
        // 收件人为空直接拒绝
        assertBizError(() -> notificationService.send(
                cmd("NOTIFY_BOUNDARY", List.of(), "BND-E", null, Map.of("name", "Alice"))),
                CommonErrorCode.COMMON_NOTIFY_RECIPIENTS_EMPTY);

        // 超过默认单次 500 收件人上限被拒绝
        List<Long> tooMany = IntStream.rangeClosed(1, 501).mapToObj(i -> (long) i).toList();
        assertBizError(() -> notificationService.send(
                cmd("NOTIFY_BOUNDARY", tooMany, "BND-L", null, Map.of("name", "Alice"))),
                CommonErrorCode.COMMON_NOTIFY_RECIPIENT_LIMIT_EXCEEDED);

        createPublishedTemplate("NOTIFY_BOUNDARY");

        // 默认 allowedLinkSchemes 仅 https、allowedLinkHosts 为空：外部绝对链接一律拒绝
        assertBizError(() -> notificationService.send(
                cmd("NOTIFY_BOUNDARY", List.of(USER_A), "BND-H1", "https://evil.example.com/x",
                        Map.of("name", "Alice"))),
                CommonErrorCode.COMMON_NOTIFY_LINK_NOT_ALLOWED);
        assertBizError(() -> notificationService.send(
                cmd("NOTIFY_BOUNDARY", List.of(USER_A), "BND-H2", "http://example.com/x",
                        Map.of("name", "Alice"))),
                CommonErrorCode.COMMON_NOTIFY_LINK_NOT_ALLOWED);
        // 协议相对地址与危险协议被拒绝，超长链接被拒绝
        assertBizError(() -> notificationService.send(
                cmd("NOTIFY_BOUNDARY", List.of(USER_A), "BND-H3", "//evil.example.com/x",
                        Map.of("name", "Alice"))),
                CommonErrorCode.COMMON_NOTIFY_LINK_NOT_ALLOWED);
        assertBizError(() -> notificationService.send(
                cmd("NOTIFY_BOUNDARY", List.of(USER_A), "BND-H4", "javascript:alert(1)",
                        Map.of("name", "Alice"))),
                CommonErrorCode.COMMON_NOTIFY_LINK_NOT_ALLOWED);
        assertBizError(() -> notificationService.send(
                cmd("NOTIFY_BOUNDARY", List.of(USER_A), "BND-H5", "/" + "a".repeat(512),
                        Map.of("name", "Alice"))),
                CommonErrorCode.COMMON_NOTIFY_LINK_NOT_ALLOWED);

        // 模板变量缺失、传入未声明变量均被拒绝
        assertBizError(() -> notificationService.send(
                cmd("NOTIFY_BOUNDARY", List.of(USER_A), "BND-V1", "/orders/1", Map.of())),
                CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID);
        assertBizError(() -> notificationService.send(
                cmd("NOTIFY_BOUNDARY", List.of(USER_A), "BND-V2", "/orders/1",
                        Map.of("name", "Alice", "extra", "X"))),
                CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID);

        // 校验失败的调用均未落库任何消息、投递或收件箱
        assertThat(persistence.mapper(NotifyDeliveryMapper.class).selectList(null)).isEmpty();
        assertThat(persistence.mapper(NotifyInboxMapper.class).selectList(null)).isEmpty();

        // 合法站内相对链接可正常发送并渲染
        SendNotificationResult ok = notificationService.send(
                cmd("NOTIFY_BOUNDARY", List.of(USER_A), "BND-OK", "/orders/9", Map.of("name", "Alice")));
        assertThat(ok.messages()).hasSize(1);
        assertThat(ok.messages().get(0).status()).isEqualTo("PENDING");
    }

    /** 定时发送：到点前不投递，到点后由调度扫描置 PENDING、完成分发并入箱。 */
    @Test
    void scheduledSendWaitsForDueTimeAndThenDispatches() {
        createPublishedTemplate("NOTIFY_SCHEDULED");
        Instant scheduledAt = clock.now().plusSeconds(60);
        SendNotificationResult sent = notificationService.send(new SendNotificationCommand(
                "NOTIFY_SCHEDULED", "IN_APP", List.of(USER_A), "zh-CN", Map.of("name", "Alice"),
                null, "NORMAL", "ORDER", "ORD-1", "SCHED-DEDUPE", scheduledAt, scheduledAt.plusSeconds(60)));
        MessageRef ref = sent.messages().get(0);
        assertThat(ref.status()).isEqualTo("SCHEDULED");

        // 未到计划时间：扫描不推进，收件箱为空
        assertThat(scheduler.scanDueMessages()).isZero();
        assertThat(persistence.mapper(NotifyMessageMapper.class)
                .selectByIdAndTenant(TENANT, ref.messageId()).getStatus()).isEqualTo("SCHEDULED");
        assertThat(inboxService.listMyNotifications(false, null, null, 20).items()).isEmpty();

        // 到点后：扫描将消息置 PENDING 并分发，重复扫描不再生成投递
        clock.advance(Duration.ofSeconds(60));
        assertThat(scheduler.scanDueMessages()).isEqualTo(1);
        assertThat(persistence.mapper(NotifyMessageMapper.class)
                .selectByIdAndTenant(TENANT, ref.messageId()).getStatus()).isEqualTo("SENT");
        assertThat(inboxService.listMyNotifications(false, null, null, 20).items()).hasSize(1);
        assertThat(scheduler.scanDueMessages()).isZero();
        assertThat(inboxService.listMyNotifications(false, null, null, 20).items()).hasSize(1);
    }

    /** 偏好：关闭分类后不创建投递；全部被过滤返回收件人为空；强制分类不可关闭；仅其余收件人收到消息。 */
    @Test
    void preferencesFilterFutureDeliveriesAndProtectMandatoryCategories() {
        createPublishedTemplate("NOTIFY_PREF");
        assertThat(preferenceService.getMyPreferences())
                .filteredOn(p -> "SYSTEM".equals(p.category()))
                .singleElement()
                .satisfies(p -> {
                    assertThat(p.inAppEnabled()).isTrue();
                    assertThat(p.mandatory()).isTrue();
                });
        assertBizError(() -> preferenceService.updateMyPreferences(
                new UpdatePreferencesRequest(List.of(new PreferenceItemRequest("SYSTEM", false)))),
                CommonErrorCode.COMMON_NOTIFY_PREFERENCE_IMMUTABLE);
        List<NotifyPreferenceDto> updated = preferenceService.updateMyPreferences(
                new UpdatePreferencesRequest(List.of(new PreferenceItemRequest("BUSINESS", false))));
        assertThat(updated).filteredOn(p -> "BUSINESS".equals(p.category())).singleElement().satisfies(p -> {
            assertThat(p.inAppEnabled()).isFalse();
            assertThat(p.mandatory()).isFalse();
        });

        // 唯一收件人关闭 BUSINESS 后没有实际投递对象，不落消息/投递
        assertBizError(() -> notificationService.send(
                cmd("NOTIFY_PREF", List.of(USER_A), "PREF-D1", null, Map.of("name", "Alice"))),
                CommonErrorCode.COMMON_NOTIFY_RECIPIENTS_EMPTY);
        assertThat(persistence.mapper(NotifyDeliveryMapper.class).selectList(null)).isEmpty();

        // A 被过滤、B 默认开启：只给 B 创建投递，且仅 B 能在收件箱看到消息
        long messageId = firstMessageId(notificationService.send(
                cmd("NOTIFY_PREF", List.of(USER_A, USER_B), "PREF-D2", null, Map.of("name", "Alice"))));
        assertThat(persistence.mapper(NotifyDeliveryMapper.class).selectList(null))
                .extracting(d -> d.recipientUserId)
                .containsExactly(USER_B);
        dispatchService.dispatch(messageId);
        assertThat(inboxService.listMyNotifications(false, null, null, 20).items()).isEmpty();
        security.login(USER_B);
        assertThat(inboxService.listMyNotifications(false, null, null, 20).items()).hasSize(1);
    }

    /** 投递运维重试：FAILED 投递重置为 PENDING 且清除失败信息，分发后恢复投递并入箱；非可重试状态拒绝。 */
    @Test
    void deliveryRetryResetsFailedDeliveryAndRedeliversOnce() {
        createPublishedTemplate("NOTIFY_RETRY");
        long messageId = firstMessageId(notificationService.send(
                cmd("NOTIFY_RETRY", List.of(USER_A), "RETRY-D1", null, Map.of("name", "Alice"))));
        NotifyDeliveryMapper deliveryMapper = persistence.mapper(NotifyDeliveryMapper.class);
        NotifyDeliveryPo pending = deliveryMapper.selectList(null).get(0);
        // 模拟一次失败：PENDING -> SENDING -> FAILED
        assertThat(deliveryMapper.casToSending(TENANT, pending.id, "PENDING", pending.version, clock.now()))
                .isEqualTo(1);
        assertThat(deliveryMapper.markFailed(TENANT, pending.id, "FAILED", null, "模拟失败", clock.now()))
                .isEqualTo(1);

        assertBizError(() -> retryService.retryFailed(Long.MAX_VALUE),
                CommonErrorCode.COMMON_NOTIFY_DELIVERY_NOT_FOUND);
        DeliveryDto retried = retryService.retryFailed(pending.id);
        assertThat(retried.status()).isEqualTo("PENDING");
        assertThat(retried.attemptCount()).isZero();
        assertThat(retried.lastError()).isNull();
        assertThat(retried.nextRetryAt()).isNull();
        // PENDING 已不在可重试状态，再次运维重试被拒绝
        assertBizError(() -> retryService.retryFailed(pending.id),
                CommonErrorCode.COMMON_NOTIFY_DELIVERY_NOT_RETRYABLE);

        dispatchService.dispatch(messageId);
        assertThat(deliveryMapper.selectByIdAndTenant(TENANT, pending.id).getStatus()).isEqualTo("SENT");
        assertThat(inboxService.listMyNotifications(false, null, null, 20).items()).hasSize(1);
    }

    /** 创建并发布默认中文模板（标题/正文引用 name 变量），返回模板 ID。 */
    private long createPublishedTemplate(String templateCode) {
        NotifyTemplateDto template = templateService.create(
                new CreateTemplateRequest(templateCode, "IN_APP", "BUSINESS", "集成测试模板"));
        templateService.createVersion(template.id(), new CreateTemplateVersionRequest(
                SCHEMA, List.of(new TemplateContentRequest("zh-CN", "订单 ${name} 已支付",
                        "您好 ${name}，订单已支付。"))));
        templateService.publish(template.id(), 1);
        return template.id();
    }

    /** 构造默认站内信发送命令（站内信通道、中文、NORMAL 优先级、固定业务类型）。 */
    private static SendNotificationCommand cmd(String templateCode, List<Long> recipients, String dedupeKey,
                                               String linkUrl, Map<String, Object> variables) {
        return new SendNotificationCommand(templateCode, "IN_APP", recipients, "zh-CN", variables, linkUrl,
                "NORMAL", "ORDER", "ORD-1", dedupeKey, null, null);
    }

    /** 断言业务异常的错误码与期望一致。 */
    private static void assertBizError(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call)
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(expected);
    }

    /** 取出唯一消息 ID。 */
    private static long firstMessageId(SendNotificationResult result) {
        assertThat(result.messages()).hasSize(1);
        return result.messages().get(0).messageId();
    }

    /** 当前登录用户收件箱中按 messageId 查找条目。 */
    private InboxMessageDto inboxItem(long messageId) {
        return inboxService.listMyNotifications(false, null, null, 20).items().stream()
                .filter(item -> item.messageId().equals(messageId))
                .findFirst()
                .orElseThrow();
    }

    /** 查看当前登录用户收件箱详情。 */
    private InboxMessageDetailDto inboxDetail(long inboxId) {
        return inboxService.getMyNotification(inboxId);
    }

    /** 可在测试中切换登录用户的安全上下文。 */
    private static final class MutableSecurityContext implements SecurityContextFacade {
        /** 当前登录主体。 */
        private final AtomicReference<PlatformPrincipal> principal = new AtomicReference<>();

        /** 以指定用户登录。 */
        void login(long userId) {
            principal.set(new PlatformPrincipal(PrincipalType.USER, userId, "user-" + userId, "test-issuer",
                    "User " + userId, TENANT, 1L, "test-client", Instant.parse("2030-01-01T00:00:00Z"),
                    Set.of(), Set.of()));
        }

        /** 当前登录主体。 */
        @Override
        public Optional<PlatformPrincipal> currentPrincipal() {
            return Optional.ofNullable(principal.get());
        }

        /** 当前可信租户。 */
        @Override
        public Optional<Long> currentTenantId() {
            return Optional.of(TENANT);
        }

        /** 当前可信法人。 */
        @Override
        public Optional<Long> currentLegalEntityId() {
            return Optional.of(1L);
        }

        /** 测试不校验权限。 */
        @Override
        public boolean hasPermission(String permissionCode) {
            return true;
        }

        /** 测试不校验权限。 */
        @Override
        public boolean hasAllPermissions(Collection<String> permissionCodes) {
            return true;
        }
    }

    /** 公告测试用文件契约桩：子域不产生附件，不触发绑定/解绑。 */
    private static final class EmptyFileFacade implements FileFacade {
        /** 无已绑定文件。 */
        @Override
        public List<FileBindingDto> listByBiz(String bizType, String bizId) {
            return List.of();
        }

        /** 测试不使用附件绑定。 */
        @Override
        public void bind(FileBindCommand command) {
            throw new UnsupportedOperationException("not used in notify tests");
        }

        /** 测试不使用附件解绑。 */
        @Override
        public void unbind(FileUnbindCommand command) {
            throw new UnsupportedOperationException("not used in notify tests");
        }

        /** 测试不使用按业务解绑。 */
        @Override
        public void unbindByBiz(String bizType, String bizId) {
            throw new UnsupportedOperationException("not used in notify tests");
        }

        /** 测试不生成下载地址。 */
        @Override
        public PresignedDownload presignedDownload(Long fileId, DownloadDisposition disposition) {
            throw new UnsupportedOperationException("not used in notify tests");
        }
    }

    /** 可推进的测试时钟。 */
    private static final class MutableClock implements SnailClock {
        /** 当前 UTC 时刻。 */
        private Instant instant;

        /** 创建固定时刻时钟。 */
        MutableClock(Instant instant) {
            this.instant = instant;
        }

        /** 推进时钟。 */
        void advance(Duration duration) {
            this.instant = instant.plus(duration);
        }

        /** 返回当前时刻。 */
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
            return LocalDate.ofInstant(instant, targetZone);
        }
    }
}
