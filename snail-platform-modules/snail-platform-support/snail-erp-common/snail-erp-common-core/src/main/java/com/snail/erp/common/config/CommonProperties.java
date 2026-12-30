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

        /** @return 是否启动进程内调度线程 */
        public boolean isEnabled() {
            return enabled;
        }

        /** @param enabled 是否启动进程内调度线程 */
        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        /** @return 允许调度任务执行的租户 ID 列表；系统主体需具备对应租户权限 */
        public List<Long> getTenantIds() {
            return tenantIds;
        }

        /** @param tenantIds 允许调度任务执行的租户 ID 列表；系统主体需具备对应租户权限 */
        public void setTenantIds(List<Long> tenantIds) {
            this.tenantIds = tenantIds;
        }

        /** @return 应用启动后首次执行的延迟 */
        public Duration getInitialDelay() {
            return initialDelay;
        }

        /** @param initialDelay 应用启动后首次执行的延迟 */
        public void setInitialDelay(Duration initialDelay) {
            this.initialDelay = initialDelay;
        }

        /** @return 文件清理执行间隔 */
        public Duration getFileCleanupInterval() {
            return fileCleanupInterval;
        }

        /** @param fileCleanupInterval 文件清理执行间隔 */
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

        /** @return 日期段使用的业务时区 */
        public ZoneId getBusinessZone() {
            return businessZone;
        }

        /** @param businessZone 日期段使用的业务时区 */
        public void setBusinessZone(ZoneId businessZone) {
            this.businessZone = businessZone;
        }

        /** @return 创建规则默认号段步长 */
        public int getDefaultStepSize() {
            return defaultStepSize;
        }

        /** @param defaultStepSize 创建规则默认号段步长 */
        public void setDefaultStepSize(int defaultStepSize) {
            this.defaultStepSize = defaultStepSize;
        }

        /** @return 单次批量取号上限 */
        public int getMaxBatchSize() {
            return maxBatchSize;
        }

        /** @param maxBatchSize 单次批量取号上限 */
        public void setMaxBatchSize(int maxBatchSize) {
            this.maxBatchSize = maxBatchSize;
        }

        /** @return 号段水位剩余比例低于该值时异步预取 */
        public int getPrefetchThresholdPercent() {
            return prefetchThresholdPercent;
        }

        /** @param prefetchThresholdPercent 号段水位剩余比例低于该值时异步预取 */
        public void setPrefetchThresholdPercent(int prefetchThresholdPercent) {
            this.prefetchThresholdPercent = prefetchThresholdPercent;
        }

        /** @return 单次号段分配数据库等待超时毫秒数 */
        public long getAllocateTimeoutMs() {
            return allocateTimeoutMs;
        }

        /** @param allocateTimeoutMs 单次号段分配数据库等待超时毫秒数 */
        public void setAllocateTimeoutMs(long allocateTimeoutMs) {
            this.allocateTimeoutMs = allocateTimeoutMs;
        }

        /** @return 启动预热规则编码列表 */
        public List<String> getPreheatRuleCodes() {
            return preheatRuleCodes;
        }

        /** @param preheatRuleCodes 启动预热规则编码列表 */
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

        /** @return 单文件最大字节数 */
        public long getMaxSizeBytes() {
            return maxSizeBytes;
        }

        /** @param maxSizeBytes 单文件最大字节数 */
        public void setMaxSizeBytes(long maxSizeBytes) {
            this.maxSizeBytes = maxSizeBytes;
        }

        /** @return 上传预签名地址有效期 */
        public Duration getUploadUrlTtl() {
            return uploadUrlTtl;
        }

        /** @param uploadUrlTtl 上传预签名地址有效期 */
        public void setUploadUrlTtl(Duration uploadUrlTtl) {
            this.uploadUrlTtl = uploadUrlTtl;
        }

        /** @return 下载预签名地址有效期 */
        public Duration getDownloadUrlTtl() {
            return downloadUrlTtl;
        }

        /** @param downloadUrlTtl 下载预签名地址有效期 */
        public void setDownloadUrlTtl(Duration downloadUrlTtl) {
            this.downloadUrlTtl = downloadUrlTtl;
        }

        /** @return INIT 状态上传会话过期时间 */
        public Duration getInitExpire() {
            return initExpire;
        }

        /** @param initExpire INIT 状态上传会话过期时间 */
        public void setInitExpire(Duration initExpire) {
            this.initExpire = initExpire;
        }

        /** @return 未绑定文件保留时间 */
        public Duration getUnboundRetention() {
            return unboundRetention;
        }

        /** @param unboundRetention 未绑定文件保留时间 */
        public void setUnboundRetention(Duration unboundRetention) {
            this.unboundRetention = unboundRetention;
        }

        /** @return 已删除对象保留期 */
        public Duration getDeleteGrace() {
            return deleteGrace;
        }

        /** @param deleteGrace 已删除对象保留期 */
        public void setDeleteGrace(Duration deleteGrace) {
            this.deleteGrace = deleteGrace;
        }

        /** @return 清理任务每批数量 */
        public int getCleanupBatchSize() {
            return cleanupBatchSize;
        }

        /** @param cleanupBatchSize 清理任务每批数量 */
        public void setCleanupBatchSize(int cleanupBatchSize) {
            this.cleanupBatchSize = cleanupBatchSize;
        }

        /** @return 允许上传的扩展名 */
        public List<String> getAllowedExtensions() {
            return allowedExtensions;
        }

        /** @param allowedExtensions 允许上传的扩展名 */
        public void setAllowedExtensions(List<String> allowedExtensions) {
            this.allowedExtensions = allowedExtensions;
        }

        /** @return 图片最大像素数 */
        public long getMaxImagePixels() {
            return maxImagePixels;
        }

        /** @param maxImagePixels 图片最大像素数 */
        public void setMaxImagePixels(long maxImagePixels) {
            this.maxImagePixels = maxImagePixels;
        }

        /** @return S3 兼容对象存储配置 */
        public Storage getStorage() {
            return storage;
        }

        /** @param storage S3 兼容对象存储配置 */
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

        /** @return 是否启用对象存储 */
        public boolean isEnabled() {
            return enabled;
        }

        /** @param enabled 是否启用对象存储 */
        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        /** @return 对象存储协议，P0 仅支持 s3 */
        public String getProvider() {
            return provider;
        }

        /** @param provider 对象存储协议，P0 仅支持 s3 */
        public void setProvider(String provider) {
            this.provider = provider;
        }

        /** @return 服务端点；启用对象存储时必填 */
        public String getEndpoint() {
            return endpoint;
        }

        /** @param endpoint 服务端点；启用对象存储时必填 */
        public void setEndpoint(String endpoint) {
            this.endpoint = endpoint;
        }

        /** @return 签名区域 */
        public String getRegion() {
            return region;
        }

        /** @param region 签名区域 */
        public void setRegion(String region) {
            this.region = region;
        }

        /** @return 访问密钥 ID */
        public String getAccessKey() {
            return accessKey;
        }

        /** @param accessKey 访问密钥 ID */
        public void setAccessKey(String accessKey) {
            this.accessKey = accessKey;
        }

        /** @return 访问密钥 Secret */
        public String getSecretKey() {
            return secretKey;
        }

        /** @param secretKey 访问密钥 Secret */
        public void setSecretKey(String secretKey) {
            this.secretKey = secretKey;
        }

        /** @return 路径风格访问开关 */
        public boolean isPathStyleAccess() {
            return pathStyleAccess;
        }

        /** @param pathStyleAccess 路径风格访问开关 */
        public void setPathStyleAccess(boolean pathStyleAccess) {
            this.pathStyleAccess = pathStyleAccess;
        }

        /** @return 默认桶名 */
        public String getBucket() {
            return bucket;
        }

        /** @param bucket 默认桶名 */
        public void setBucket(String bucket) {
            this.bucket = bucket;
        }

        /** @return 对象 Key 前缀 */
        public String getKeyPrefix() {
            return keyPrefix;
        }

        /** @param keyPrefix 对象 Key 前缀 */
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

        /** @return 默认 Locale */
        public String getDefaultLocale() {
            return defaultLocale;
        }

        /** @param defaultLocale 默认 Locale */
        public void setDefaultLocale(String defaultLocale) {
            this.defaultLocale = defaultLocale;
        }

        /** @return 支持的内容 Locale 列表 */
        public List<String> getSupportedLocales() {
            return supportedLocales;
        }

        /** @param supportedLocales 支持的内容 Locale 列表 */
        public void setSupportedLocales(List<String> supportedLocales) {
            this.supportedLocales = supportedLocales;
        }

        /** @return 单次消息最大接收人数 */
        public int getMaxRecipientsPerRequest() {
            return maxRecipientsPerRequest;
        }

        /** @param maxRecipientsPerRequest 单次消息最大接收人数 */
        public void setMaxRecipientsPerRequest(int maxRecipientsPerRequest) {
            this.maxRecipientsPerRequest = maxRecipientsPerRequest;
        }

        /** @return 单条消息内容最大字符数 */
        public int getMaxMessageContentLength() {
            return maxMessageContentLength;
        }

        /** @param maxMessageContentLength 单条消息内容最大字符数 */
        public void setMaxMessageContentLength(int maxMessageContentLength) {
            this.maxMessageContentLength = maxMessageContentLength;
        }

        /** @return 公告内容最大字符数 */
        public int getMaxAnnouncementContentLength() {
            return maxAnnouncementContentLength;
        }

        /** @param maxAnnouncementContentLength 公告内容最大字符数 */
        public void setMaxAnnouncementContentLength(int maxAnnouncementContentLength) {
            this.maxAnnouncementContentLength = maxAnnouncementContentLength;
        }

        /** @return 公告最大附件数 */
        public int getMaxAnnouncementAttachments() {
            return maxAnnouncementAttachments;
        }

        /** @param maxAnnouncementAttachments 公告最大附件数 */
        public void setMaxAnnouncementAttachments(int maxAnnouncementAttachments) {
            this.maxAnnouncementAttachments = maxAnnouncementAttachments;
        }

        /** @return 站内跳转链接最大长度 */
        public int getMaxLinkLength() {
            return maxLinkLength;
        }

        /** @param maxLinkLength 站内跳转链接最大长度 */
        public void setMaxLinkLength(int maxLinkLength) {
            this.maxLinkLength = maxLinkLength;
        }

        /** @return 消息保留天数 */
        public int getRetentionDays() {
            return retentionDays;
        }

        /** @param retentionDays 消息保留天数 */
        public void setRetentionDays(int retentionDays) {
            this.retentionDays = retentionDays;
        }

        /** @return 单批投递扫描数量 */
        public int getDispatchBatchSize() {
            return dispatchBatchSize;
        }

        /** @param dispatchBatchSize 单批投递扫描数量 */
        public void setDispatchBatchSize(int dispatchBatchSize) {
            this.dispatchBatchSize = dispatchBatchSize;
        }

        /** @return 投递扫描间隔 */
        public Duration getDispatchScanInterval() {
            return dispatchScanInterval;
        }

        /** @param dispatchScanInterval 投递扫描间隔 */
        public void setDispatchScanInterval(Duration dispatchScanInterval) {
            this.dispatchScanInterval = dispatchScanInterval;
        }

        /** @return 最大重试次数 */
        public int getMaxRetryAttempts() {
            return maxRetryAttempts;
        }

        /** @param maxRetryAttempts 最大重试次数 */
        public void setMaxRetryAttempts(int maxRetryAttempts) {
            this.maxRetryAttempts = maxRetryAttempts;
        }

        /** @return 重试退避序列 */
        public List<Duration> getRetryBackoff() {
            return retryBackoff;
        }

        /** @param retryBackoff 重试退避序列 */
        public void setRetryBackoff(List<Duration> retryBackoff) {
            this.retryBackoff = retryBackoff;
        }

        /** @return 公告状态扫描间隔 */
        public Duration getAnnouncementScanInterval() {
            return announcementScanInterval;
        }

        /** @param announcementScanInterval 公告状态扫描间隔 */
        public void setAnnouncementScanInterval(Duration announcementScanInterval) {
            this.announcementScanInterval = announcementScanInterval;
        }

        /** @return 公告链接允许的 scheme */
        public List<String> getAllowedLinkSchemes() {
            return allowedLinkSchemes;
        }

        /** @param allowedLinkSchemes 公告链接允许的 scheme */
        public void setAllowedLinkSchemes(List<String> allowedLinkSchemes) {
            this.allowedLinkSchemes = allowedLinkSchemes;
        }

        /** @return 公告链接允许的 host 白名单；外部 http/https 绝对链接必须显式命中，空列表表示仅允许站内相对路径 */
        public List<String> getAllowedLinkHosts() {
            return allowedLinkHosts;
        }

        /** @param allowedLinkHosts 公告链接允许的 host 白名单；外部 http/https 绝对链接必须显式命中，空列表表示仅允许站内相对路径 */
        public void setAllowedLinkHosts(List<String> allowedLinkHosts) {
            this.allowedLinkHosts = allowedLinkHosts;
        }
    }
}
