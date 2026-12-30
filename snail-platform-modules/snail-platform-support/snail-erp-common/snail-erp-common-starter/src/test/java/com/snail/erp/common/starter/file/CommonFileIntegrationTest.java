package com.snail.erp.common.starter.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.file.DownloadDisposition;
import com.snail.erp.common.api.file.FileBindCommand;
import com.snail.erp.common.api.file.FileBindingDto;
import com.snail.erp.common.api.file.FileObjectDto;
import com.snail.erp.common.api.file.FileUnbindCommand;
import com.snail.erp.common.api.file.InitUploadRequest;
import com.snail.erp.common.api.file.InitUploadResponse;
import com.snail.erp.common.api.file.PresignedDownload;
import com.snail.erp.common.application.file.FileApplicationService;
import com.snail.erp.common.application.file.ObjectHead;
import com.snail.erp.common.application.file.ObjectMissingException;
import com.snail.erp.common.application.file.ObjectStoragePort;
import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonModule;
import com.snail.erp.common.config.CommonPersistence;
import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.config.CommonTransactions;
import com.snail.erp.common.infrastructure.file.storage.UnavailableObjectStorage;
import com.snail.erp.common.infrastructure.persistence.mapper.file.FileObjectMapper;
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
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * 文件子域集成测试：真实 H2 库 + MyBatis 租户拦截器 + MyBatis-Plus + 内存假存储，
 * 覆盖上传完成、内容魔数校验、绑定幂等、删除拒绝、租户隔离、存储不可用与清理。
 */
class CommonFileIntegrationTest {

    /** 初始租户 ID。 */
    private static final long TENANT = 1L;

    /** 可在测试中切换的可信租户。 */
    private final AtomicReference<Long> tenantRef = new AtomicReference<>(TENANT);
    /** 可推进的测试时钟。 */
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-29T02:00:00Z"));
    /** 内存假对象存储。 */
    private final FakeStorage storage = new FakeStorage();
    /** 被测文件应用服务。 */
    private FileApplicationService fileService;
    /** 持久化入口。 */
    private CommonPersistence persistence;
    /** 事务入口。 */
    private CommonTransactions transactions;
    /** 上下文。 */
    private CommonContext context;
    /** 配置。 */
    private CommonProperties properties;

    /** 初始化 H2 schema、模块数据源、MyBatis 注册表、上下文与文件服务。 */
    @BeforeEach
    void setUp() throws Exception {
        JdbcDataSource primary = new JdbcDataSource();
        primary.setURL("jdbc:h2:mem:common_file_" + UUID.randomUUID()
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
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("common-file-test-schema.sql"));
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
        transactions = new CommonTransactions(dataSources);
        persistence = new CommonPersistence(registry, dataSources);
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("clock", clock);
        beans.addBean("tenantProvider", tenantProvider);
        context = new CommonContext(beans.getBeanProvider(TenantProvider.class),
                new EmptySecurityContext(), beans.getBeanProvider(SnailClock.class));
        properties = new CommonProperties();
        fileService = new FileApplicationService(context, persistence, transactions, storage, properties);
    }

    /** 验证上传完成、幂等、绑定/解绑、下载策略、删除拒绝与清理。 */
    @Test
    void uploadsCompletesBindsAndDeletes() {
        InitUploadResponse init = fileService.initUpload(new InitUploadRequest("report.pdf", 6L, "application/pdf"));
        assertThat(init.fileId()).isPositive();
        assertThat(init.uploadUrl()).isNotBlank();
        assertThat(init.originalName()).isEqualTo("report.pdf");
        String key = storage.lastKey;
        assertThat(key).endsWith(".pdf");
        storage.put(key, "%PDF-1.4 hello".getBytes(StandardCharsets.UTF_8), "application/pdf");

        FileObjectDto completed = fileService.completeUpload(init.fileId());
        assertThat(completed.status()).isEqualTo("AVAILABLE");
        assertThat(completed.availableAt()).isNotNull();
        assertThat(completed.sizeBytes()).isEqualTo(14L);
        // 重复确认幂等
        assertThat(fileService.completeUpload(init.fileId()).status()).isEqualTo("AVAILABLE");

        // 绑定幂等
        fileService.bind(new FileBindCommand(init.fileId(), "SALES_ORDER", "SO-1", null));
        fileService.bind(new FileBindCommand(init.fileId(), "SALES_ORDER", "SO-1", "ATTACHMENT"));
        List<FileBindingDto> bindings = fileService.listByBiz("SALES_ORDER", "SO-1");
        assertThat(bindings).hasSize(1);
        assertThat(bindings.get(0).usageType()).isEqualTo("ATTACHMENT");
        assertThat(bindings.get(0).originalName()).isEqualTo("report.pdf");
        assertThat(bindings.get(0).status()).isEqualTo("AVAILABLE");

        // 存在绑定时删除拒绝
        assertThatThrownBy(() -> fileService.deleteFile(init.fileId()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_FILE_BOUND);

        // 精确解绑并幂等
        fileService.unbind(new FileUnbindCommand(init.fileId(), "SALES_ORDER", "SO-1", "ATTACHMENT"));
        fileService.unbind(new FileUnbindCommand(init.fileId(), "SALES_ORDER", "SO-1", "ATTACHMENT"));
        assertThat(fileService.listByBiz("SALES_ORDER", "SO-1")).isEmpty();

        // 下载预签名与策略
        PresignedDownload download = fileService.presignedDownload(init.fileId(), DownloadDisposition.INLINE);
        assertThat(download.url()).isEqualTo("https://storage.test/get");
        assertThat(download.disposition()).isEqualTo(DownloadDisposition.INLINE);
        assertThat(storage.lastDisposition).isEqualTo("inline");
        assertThat(storage.lastFileName).isEqualTo("report.pdf");

        // 软删除与重复删除幂等
        FileObjectDto deleted = fileService.deleteFile(init.fileId());
        assertThat(deleted.status()).isEqualTo("DELETED");
        assertThat(fileService.deleteFile(init.fileId()).status()).isEqualTo("DELETED");
        assertThat(storage.objects).containsKey(key);
        assertThatThrownBy(() -> fileService.presignedDownload(init.fileId(), null))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_FILE_STATE_CONFLICT);

        // 超过 deleteGrace 后清理任务物理删除对象
        clock.advance(Duration.ofDays(8));
        assertThat(fileService.cleanup()).isEqualTo(1);
        assertThat(storage.objects).doesNotContainKey(key);
        assertThat(fileService.cleanup()).isZero();
    }

    /** 验证可选 SHA-256 声明在初始化时归一化、完成时可补全或覆盖，以及非法摘要被拒绝。 */
    @Test
    void registersDeclaredSha256OnInitAndComplete() {
        String initialHash = "A".repeat(64);
        InitUploadResponse init = fileService.initUpload(
                new InitUploadRequest("hash.txt", 5L, "text/plain", initialHash));
        FileObjectMapper mapper = persistence.mapper(FileObjectMapper.class);
        assertThat(mapper.selectById(init.fileId()).getSha256()).isEqualTo(initialHash.toLowerCase(Locale.ROOT));
        storage.put(storage.lastKey, "hello".getBytes(StandardCharsets.UTF_8), "text/plain");

        String completedHash = "b".repeat(64);
        fileService.completeUpload(init.fileId(), completedHash);
        assertThat(mapper.selectById(init.fileId()).getSha256()).isEqualTo(completedHash);

        String keptHash = "c".repeat(64);
        InitUploadResponse second = fileService.initUpload(
                new InitUploadRequest("keep.txt", 5L, "text/plain", keptHash));
        storage.put(storage.lastKey, "hello".getBytes(StandardCharsets.UTF_8), "text/plain");
        fileService.completeUpload(second.fileId());
        assertThat(mapper.selectById(second.fileId()).getSha256()).isEqualTo(keptHash);

        assertThatThrownBy(() -> fileService.initUpload(
                new InitUploadRequest("bad.txt", 1L, "text/plain", "xyz")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_VALIDATION_ERROR);
        assertThatThrownBy(() -> fileService.completeUpload(init.fileId(), "xyz"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_VALIDATION_ERROR);
    }

    /** 验证合法图片可完成确认，伪造图片被置 REJECTED 且不可再次确认。 */
    @Test
    void validatesImageContentAndMarksRejected() throws Exception {
        byte[] png = png();
        InitUploadResponse imageInit = fileService.initUpload(new InitUploadRequest("logo.png", (long) png.length, "image/png"));
        storage.put(storage.lastKey, png, "image/png");
        FileObjectDto image = fileService.completeUpload(imageInit.fileId());
        assertThat(image.status()).isEqualTo("AVAILABLE");

        InitUploadResponse fakeInit = fileService.initUpload(new InitUploadRequest("fake.png", 4L, "image/png"));
        storage.put(storage.lastKey, "abcd".getBytes(StandardCharsets.UTF_8), "image/png");
        assertThatThrownBy(() -> fileService.completeUpload(fakeInit.fileId()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_FILE_CONTENT_MISMATCH);
        assertThat(fileService.getFile(fakeInit.fileId()).status()).isEqualTo("REJECTED");
        assertThatThrownBy(() -> fileService.completeUpload(fakeInit.fileId()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_FILE_STATE_CONFLICT);
    }

    /** 验证初始化参数校验错误码。 */
    @Test
    void rejectsInvalidInitRequests() {
        assertThatThrownBy(() -> fileService.initUpload(new InitUploadRequest("evil.exe", 1L, "application/octet-stream")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_FILE_TYPE_NOT_ALLOWED);
        assertThatThrownBy(() -> fileService.initUpload(new InitUploadRequest("../a.txt", 1L, "text/plain")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_VALIDATION_ERROR);
        assertThatThrownBy(() -> fileService.initUpload(new InitUploadRequest("big.pdf",
                properties.getFile().getMaxSizeBytes() + 1, "application/pdf")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_FILE_TOO_LARGE);
        assertThatThrownBy(() -> fileService.initUpload(new InitUploadRequest("a.txt", 1L, "image/png")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_FILE_TYPE_NOT_ALLOWED);
    }

    /** 验证跨租户不可见、不可绑定且不可下载，并验证存储未启用时元数据仍可读。 */
    @Test
    void enforcesTenantIsolationAndStorageUnavailable() {
        InitUploadResponse init = fileService.initUpload(new InitUploadRequest("note.txt", 5L, "text/plain"));
        storage.put(storage.lastKey, "hello".getBytes(StandardCharsets.UTF_8), "text/plain");
        fileService.completeUpload(init.fileId());
        fileService.bind(new FileBindCommand(init.fileId(), "ANNOUNCEMENT", "A-1", null));

        tenantRef.set(2L);
        assertThatThrownBy(() -> fileService.getFile(init.fileId()))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_FILE_NOT_FOUND);
        assertThat(fileService.listByBiz("ANNOUNCEMENT", "A-1")).isEmpty();
        assertThatThrownBy(() -> fileService.bind(new FileBindCommand(init.fileId(), "ANNOUNCEMENT", "A-1", null)))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_FILE_NOT_FOUND);
        assertThatThrownBy(() -> fileService.presignedDownload(init.fileId(), null))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_FILE_NOT_FOUND);

        // 存储未启用：上传初始化返回 STORAGE_UNAVAILABLE，但已存在元数据仍可查询
        tenantRef.set(TENANT);
        FileApplicationService unavailableService = new FileApplicationService(context, persistence,
                transactions, new UnavailableObjectStorage(), properties);
        assertThat(unavailableService.getFile(init.fileId()).status()).isEqualTo("AVAILABLE");
        assertThatThrownBy(() -> unavailableService.initUpload(new InitUploadRequest("a.txt", 1L, "text/plain")))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_FILE_STORAGE_UNAVAILABLE);
    }

    /**
     * 生成合法 PNG 字节。
     *
     * @return PNG 内容
     * @throws Exception 编码失败
     */
    private static byte[] png() throws Exception {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    /** 无登录主体的测试用安全上下文；租户由 TenantProvider 提供，操作人按系统 0 处理。 */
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

    /** 可推进的可变测试时钟。 */
    private static final class MutableClock implements SnailClock {
        /** 当前 UTC 时刻。 */
        private Instant instant;

        /**
         * 创建固定时刻时钟。
         *
         * @param instant UTC 时刻
         */
        MutableClock(Instant instant) {
            this.instant = instant;
        }

        /**
         * 推进时钟。
         *
         * @param duration 推进时长
         */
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
            return LocalDate.ofInstant(now(), targetZone);
        }
    }

    /** 内存假对象存储：记录预签名请求参数并保存对象字节。 */
    private static final class FakeStorage implements ObjectStoragePort {
        /** 对象字节。 */
        private final Map<String, byte[]> objects = new HashMap<>();
        /** 对象类型。 */
        private final Map<String, String> types = new HashMap<>();
        /** 最近一次初始化生成的对象 Key。 */
        private String lastKey;
        /** 最近一次下载策略。 */
        private String lastDisposition;
        /** 最近一次下载文件名。 */
        private String lastFileName;

        /**
         * 写入对象字节与类型。
         *
         * @param key 对象 Key
         * @param bytes 对象字节
         * @param contentType 对象类型
         */
        void put(String key, byte[] bytes, String contentType) {
            objects.put(key, bytes);
            types.put(key, contentType);
        }

        /** 返回固定预签名 PUT 地址并记录 Key。 */
        @Override
        public String presignPut(String key, String contentType, long maxSize, Duration ttl) {
            this.lastKey = key;
            return "https://storage.test/put";
        }

        /** 返回固定预签名 GET 地址并记录文件名与策略。 */
        @Override
        public String presignGet(String key, String downloadFileName, DownloadDisposition disposition, Duration ttl) {
            this.lastFileName = downloadFileName;
            this.lastDisposition = disposition.value();
            return "https://storage.test/get";
        }

        /** 返回对象 HEAD，不存在返回 null。 */
        @Override
        public ObjectHead head(String key) {
            byte[] bytes = objects.get(key);
            return bytes == null ? null : new ObjectHead(bytes.length, types.get(key));
        }

        /** 读取前缀，不存在抛 ObjectMissingException。 */
        @Override
        public byte[] readPrefix(String key, int maxBytes) {
            byte[] bytes = objects.get(key);
            if (bytes == null) {
                throw new ObjectMissingException("对象不存在");
            }
            return Arrays.copyOf(bytes, Math.min(bytes.length, maxBytes));
        }

        /** 读取完整对象，不存在抛 ObjectMissingException。 */
        @Override
        public byte[] readBytes(String key, long maxBytes) {
            byte[] bytes = objects.get(key);
            if (bytes == null) {
                throw new ObjectMissingException("对象不存在");
            }
            return bytes;
        }

        /** 删除对象。 */
        @Override
        public void delete(String key) {
            objects.remove(key);
            types.remove(key);
        }

        /** 返回测试桶名。 */
        @Override
        public String bucket() {
            return "test-bucket";
        }
    }
}
