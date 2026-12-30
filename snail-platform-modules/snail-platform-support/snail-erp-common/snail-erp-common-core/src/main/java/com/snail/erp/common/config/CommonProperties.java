package com.snail.erp.common.config;

import java.time.Duration;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * common 模块配置，前缀 {@code snail.common}；默认值对齐详细设计 V0.1。
 */
@ConfigurationProperties(prefix = "snail.common")
public class CommonProperties {

    /** 编号子域配置。 */
    private Id id = new Id();
    /** 文件子域配置。 */
    private File file = new File();
    /** 通知子域配置。 */
    private Notify notify = new Notify();
    /** 本地调度兜底配置。 */
    private Scheduling scheduling = new Scheduling();

    /** @return 编号配置 */
    public Id getId() {
        return id;
    }

    /** @param id 编号配置 */
    public void setId(Id id) {
        this.id = id;
    }

    /** @return 文件配置 */
    public File getFile() {
        return file;
    }

    /** @param file 文件配置 */
    public void setFile(File file) {
        this.file = file;
    }

    /** @return 通知配置 */
    public Notify getNotify() {
        return notify;
    }

    /** @param notify 通知配置 */
    public void setNotify(Notify notify) {
        this.notify = notify;
    }

    /** @return 调度配置 */
    public Scheduling getScheduling() {
        return scheduling;
    }

    /** @param scheduling 调度配置 */
    public void setScheduling(Scheduling scheduling) {
        this.scheduling = scheduling;
    }

    /**
     * 本地调度配置；默认关闭，启用时必须显式配置可执行的租户列表。
     */
    public static class Scheduling {
        /** 是否启动进程内调度线程。 */
        private boolean enabled;
        /** 允许调度任务执行的租户 ID 列表；系统主体需具备对应租户权限。 */
        private List<Long> tenantIds = new ArrayList<>();
        /** 应用启动后首次执行的延迟。 */
        private Duration initialDelay = Duration.ofSeconds(30);
        /** 文件清理执行间隔。 */
        private Duration fileCleanupInterval = Duration.ofHours(1);

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public List<Long> getTenantIds() {
            return tenantIds;
        }

        public void setTenantIds(List<Long> tenantIds) {
            this.tenantIds = tenantIds;
        }

        public Duration getInitialDelay() {
            return initialDelay;
        }

        public void setInitialDelay(Duration initialDelay) {
            this.initialDelay = initialDelay;
        }

        public Duration getFileCleanupInterval() {
            return fileCleanupInterval;
        }

        public void setFileCleanupInterval(Duration fileCleanupInterval) {
            this.fileCleanupInterval = fileCleanupInterval;
        }
    }

    /**
     * 编号配置。
     */
    public static class Id {
        /** 日期段使用的业务时区。 */
        private ZoneId businessZone = ZoneId.of("Asia/Shanghai");
        /** 创建规则默认号段步长。 */
        private int defaultStepSize = 100;
        /** 单次批量取号上限。 */
        private int maxBatchSize = 1000;
        /** 号段水位剩余比例低于该值时异步预取。 */
        private int prefetchThresholdPercent = 20;
        /** 单次号段分配数据库等待超时毫秒数。 */
        private long allocateTimeoutMs = 3000;
        /** 启动预热规则编码列表。 */
        private List<String> preheatRuleCodes = new ArrayList<>();

        public ZoneId getBusinessZone() {
            return businessZone;
        }

        public void setBusinessZone(ZoneId businessZone) {
            this.businessZone = businessZone;
        }

        public int getDefaultStepSize() {
            return defaultStepSize;
        }

        public void setDefaultStepSize(int defaultStepSize) {
            this.defaultStepSize = defaultStepSize;
        }

        public int getMaxBatchSize() {
            return maxBatchSize;
        }

        public void setMaxBatchSize(int maxBatchSize) {
            this.maxBatchSize = maxBatchSize;
        }

        public int getPrefetchThresholdPercent() {
            return prefetchThresholdPercent;
        }

        public void setPrefetchThresholdPercent(int prefetchThresholdPercent) {
            this.prefetchThresholdPercent = prefetchThresholdPercent;
        }

        public long getAllocateTimeoutMs() {
            return allocateTimeoutMs;
        }

        public void setAllocateTimeoutMs(long allocateTimeoutMs) {
            this.allocateTimeoutMs = allocateTimeoutMs;
        }

        public List<String> getPreheatRuleCodes() {
            return preheatRuleCodes;
        }

        public void setPreheatRuleCodes(List<String> preheatRuleCodes) {
            this.preheatRuleCodes = preheatRuleCodes;
        }
    }

    /**
     * 文件配置。
     */
    public static class File {
        /** 单文件最大字节数。 */
        private long maxSizeBytes = 104857600L;
        /** 上传预签名地址有效期。 */
        private Duration uploadUrlTtl = Duration.ofMinutes(15);
        /** 下载预签名地址有效期。 */
        private Duration downloadUrlTtl = Duration.ofMinutes(5);
        /** INIT 状态上传会话过期时间。 */
        private Duration initExpire = Duration.ofHours(24);
        /** 未绑定文件保留时间。 */
        private Duration unboundRetention = Duration.ofDays(7);
        /** 已删除对象保留期。 */
        private Duration deleteGrace = Duration.ofDays(7);
        /** 清理任务每批数量。 */
        private int cleanupBatchSize = 200;
        /** 允许上传的扩展名。 */
        private List<String> allowedExtensions = new ArrayList<>(List.of(
                "pdf", "png", "jpg", "jpeg", "gif", "webp", "bmp", "txt", "csv",
                "xlsx", "xls", "docx", "doc", "pptx", "ppt", "zip"));
        /** 图片最大像素数。 */
        private long maxImagePixels = 100_000_000L;
        /** S3 兼容对象存储配置。 */
        private Storage storage = new Storage();

        public long getMaxSizeBytes() {
            return maxSizeBytes;
        }

        public void setMaxSizeBytes(long maxSizeBytes) {
            this.maxSizeBytes = maxSizeBytes;
        }

        public Duration getUploadUrlTtl() {
            return uploadUrlTtl;
        }

        public void setUploadUrlTtl(Duration uploadUrlTtl) {
            this.uploadUrlTtl = uploadUrlTtl;
        }

        public Duration getDownloadUrlTtl() {
            return downloadUrlTtl;
        }

        public void setDownloadUrlTtl(Duration downloadUrlTtl) {
            this.downloadUrlTtl = downloadUrlTtl;
        }

        public Duration getInitExpire() {
            return initExpire;
        }

        public void setInitExpire(Duration initExpire) {
            this.initExpire = initExpire;
        }

        public Duration getUnboundRetention() {
            return unboundRetention;
        }

        public void setUnboundRetention(Duration unboundRetention) {
            this.unboundRetention = unboundRetention;
        }

        public Duration getDeleteGrace() {
            return deleteGrace;
        }

        public void setDeleteGrace(Duration deleteGrace) {
            this.deleteGrace = deleteGrace;
        }

        public int getCleanupBatchSize() {
            return cleanupBatchSize;
        }

        public void setCleanupBatchSize(int cleanupBatchSize) {
            this.cleanupBatchSize = cleanupBatchSize;
        }

        public List<String> getAllowedExtensions() {
            return allowedExtensions;
        }

        public void setAllowedExtensions(List<String> allowedExtensions) {
            this.allowedExtensions = allowedExtensions;
        }

        public long getMaxImagePixels() {
            return maxImagePixels;
        }

        public void setMaxImagePixels(long maxImagePixels) {
            this.maxImagePixels = maxImagePixels;
        }

        public Storage getStorage() {
            return storage;
        }

        public void setStorage(Storage storage) {
            this.storage = storage;
        }
    }

    /**
     * S3 兼容对象存储配置；enabled=false 时文件上传/下载返回不可用错误。
     */
    public static class Storage {
        /** 是否启用对象存储。 */
        private boolean enabled;
        /** 对象存储协议，P0 仅支持 s3。 */
        private String provider = "s3";
        /** 服务端点；启用对象存储时必填。 */
        private String endpoint;
        /** 签名区域。 */
        private String region;
        /** 访问密钥 ID。 */
        private String accessKey;
        /** 访问密钥 Secret。 */
        private String secretKey;
        /** 路径风格访问开关。 */
        private boolean pathStyleAccess = true;
        /** 默认桶名。 */
        private String bucket;
        /** 对象 Key 前缀。 */
        private String keyPrefix = "common";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getEndpoint() {
            return endpoint;
        }

        public void setEndpoint(String endpoint) {
            this.endpoint = endpoint;
        }

        public String getRegion() {
            return region;
        }

        public void setRegion(String region) {
            this.region = region;
        }

        public String getAccessKey() {
            return accessKey;
        }

        public void setAccessKey(String accessKey) {
            this.accessKey = accessKey;
        }

        public String getSecretKey() {
            return secretKey;
        }

        public void setSecretKey(String secretKey) {
            this.secretKey = secretKey;
        }

        public boolean isPathStyleAccess() {
            return pathStyleAccess;
        }

        public void setPathStyleAccess(boolean pathStyleAccess) {
            this.pathStyleAccess = pathStyleAccess;
        }

        public String getBucket() {
            return bucket;
        }

        public void setBucket(String bucket) {
            this.bucket = bucket;
        }

        public String getKeyPrefix() {
            return keyPrefix;
        }

        public void setKeyPrefix(String keyPrefix) {
            this.keyPrefix = keyPrefix;
        }
    }

    /**
     * 通知配置。
     */
    public static class Notify {
        /** 默认 Locale。 */
        private String defaultLocale = "zh-CN";
        /** 支持的内容 Locale 列表。 */
        private List<String> supportedLocales = new ArrayList<>(List.of("zh-CN", "en-US"));
        /** 单次消息最大接收人数。 */
        private int maxRecipientsPerRequest = 500;
        /** 单条消息内容最大字符数。 */
        private int maxMessageContentLength = 32768;
        /** 公告内容最大字符数。 */
        private int maxAnnouncementContentLength = 262144;
        /** 公告最大附件数。 */
        private int maxAnnouncementAttachments = 10;
        /** 站内跳转链接最大长度。 */
        private int maxLinkLength = 512;
        /** 消息保留天数。 */
        private int retentionDays = 180;
        /** 单批投递扫描数量。 */
        private int dispatchBatchSize = 200;
        /** 投递扫描间隔。 */
        private Duration dispatchScanInterval = Duration.ofSeconds(30);
        /** 最大重试次数。 */
        private int maxRetryAttempts = 5;
        /** 重试退避序列。 */
        private List<Duration> retryBackoff = new ArrayList<>(List.of(
                Duration.ofSeconds(30), Duration.ofMinutes(2), Duration.ofMinutes(10),
                Duration.ofMinutes(30), Duration.ofHours(2)));
        /** 公告状态扫描间隔。 */
        private Duration announcementScanInterval = Duration.ofSeconds(60);
        /** 公告链接允许的 scheme。 */
        private List<String> allowedLinkSchemes = new ArrayList<>(List.of("https"));
        /** 公告链接允许的 host 白名单；外部 http/https 绝对链接必须显式命中，空列表表示仅允许站内相对路径。 */
        private List<String> allowedLinkHosts = new ArrayList<>();

        public String getDefaultLocale() {
            return defaultLocale;
        }

        public void setDefaultLocale(String defaultLocale) {
            this.defaultLocale = defaultLocale;
        }

        public List<String> getSupportedLocales() {
            return supportedLocales;
        }

        public void setSupportedLocales(List<String> supportedLocales) {
            this.supportedLocales = supportedLocales;
        }

        public int getMaxRecipientsPerRequest() {
            return maxRecipientsPerRequest;
        }

        public void setMaxRecipientsPerRequest(int maxRecipientsPerRequest) {
            this.maxRecipientsPerRequest = maxRecipientsPerRequest;
        }

        public int getMaxMessageContentLength() {
            return maxMessageContentLength;
        }

        public void setMaxMessageContentLength(int maxMessageContentLength) {
            this.maxMessageContentLength = maxMessageContentLength;
        }

        public int getMaxAnnouncementContentLength() {
            return maxAnnouncementContentLength;
        }

        public void setMaxAnnouncementContentLength(int maxAnnouncementContentLength) {
            this.maxAnnouncementContentLength = maxAnnouncementContentLength;
        }

        public int getMaxAnnouncementAttachments() {
            return maxAnnouncementAttachments;
        }

        public void setMaxAnnouncementAttachments(int maxAnnouncementAttachments) {
            this.maxAnnouncementAttachments = maxAnnouncementAttachments;
        }

        public int getMaxLinkLength() {
            return maxLinkLength;
        }

        public void setMaxLinkLength(int maxLinkLength) {
            this.maxLinkLength = maxLinkLength;
        }

        public int getRetentionDays() {
            return retentionDays;
        }

        public void setRetentionDays(int retentionDays) {
            this.retentionDays = retentionDays;
        }

        public int getDispatchBatchSize() {
            return dispatchBatchSize;
        }

        public void setDispatchBatchSize(int dispatchBatchSize) {
            this.dispatchBatchSize = dispatchBatchSize;
        }

        public Duration getDispatchScanInterval() {
            return dispatchScanInterval;
        }

        public void setDispatchScanInterval(Duration dispatchScanInterval) {
            this.dispatchScanInterval = dispatchScanInterval;
        }

        public int getMaxRetryAttempts() {
            return maxRetryAttempts;
        }

        public void setMaxRetryAttempts(int maxRetryAttempts) {
            this.maxRetryAttempts = maxRetryAttempts;
        }

        public List<Duration> getRetryBackoff() {
            return retryBackoff;
        }

        public void setRetryBackoff(List<Duration> retryBackoff) {
            this.retryBackoff = retryBackoff;
        }

        public Duration getAnnouncementScanInterval() {
            return announcementScanInterval;
        }

        public void setAnnouncementScanInterval(Duration announcementScanInterval) {
            this.announcementScanInterval = announcementScanInterval;
        }

        public List<String> getAllowedLinkSchemes() {
            return allowedLinkSchemes;
        }

        public void setAllowedLinkSchemes(List<String> allowedLinkSchemes) {
            this.allowedLinkSchemes = allowedLinkSchemes;
        }

        public List<String> getAllowedLinkHosts() {
            return allowedLinkHosts;
        }

        public void setAllowedLinkHosts(List<String> allowedLinkHosts) {
            this.allowedLinkHosts = allowedLinkHosts;
        }
    }
}
