package com.snail.erp.common.infrastructure.file.storage;

import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.file.DownloadDisposition;
import com.snail.erp.common.application.file.ObjectHead;
import com.snail.erp.common.application.file.ObjectMissingException;
import com.snail.erp.common.application.file.ObjectStoragePort;
import com.snail.erp.common.config.CommonProperties;
import com.snail.platform.framework.core.error.BizException;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * 基于 AWS SDK v2 的 S3 兼容对象存储适配器；配置缺失时启动失败，但不输出密钥与地址。
 */
public class S3ObjectStorageAdapter implements ObjectStoragePort, AutoCloseable {

    /** 日志仅记录动作与异常类型，不记录对象 Key、URL 或密钥。 */
    private static final Logger log = LoggerFactory.getLogger(S3ObjectStorageAdapter.class);

    /** 默认桶。 */
    private final String bucket;
    /** 同步客户端。 */
    private final S3Client s3Client;
    /** 预签名器。 */
    private final S3Presigner s3Presigner;

    /**
     * 根据存储配置创建适配器；启用时必须提供 endpoint、region、bucket、accessKey、secretKey，且 provider 仅支持 s3。
     *
     * @param storage 存储配置
     */
    public S3ObjectStorageAdapter(CommonProperties.Storage storage) {
        if (storage == null) {
            throw new IllegalStateException("文件对象存储配置缺失");
        }
        if (storage.getProvider() != null && !"s3".equalsIgnoreCase(storage.getProvider().trim())) {
            throw new IllegalStateException("snail.common.file.storage.provider 仅支持 s3");
        }
        StringBuilder missing = new StringBuilder();
        requireText(storage.getEndpoint(), "snail.common.file.storage.endpoint", missing);
        requireText(storage.getRegion(), "snail.common.file.storage.region", missing);
        requireText(storage.getBucket(), "snail.common.file.storage.bucket", missing);
        requireText(storage.getAccessKey(), "snail.common.file.storage.access-key", missing);
        requireText(storage.getSecretKey(), "snail.common.file.storage.secret-key", missing);
        if (missing.length() > 0) {
            // 仅列出缺失的配置项名称，绝不输出配置值
            throw new IllegalStateException("文件对象存储配置缺失: " + missing);
        }
        this.bucket = storage.getBucket().trim();
        Region region = Region.of(storage.getRegion().trim());
        AwsCredentialsProvider credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(storage.getAccessKey().trim(), storage.getSecretKey()));
        S3Configuration configuration = S3Configuration.builder()
                .pathStyleAccessEnabled(storage.isPathStyleAccess()).build();
        S3ClientBuilder clientBuilder = S3Client.builder()
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(configuration);
        S3Presigner.Builder presignerBuilder = S3Presigner.builder()
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(configuration);
        if (storage.getEndpoint() != null && !storage.getEndpoint().isBlank()) {
            URI endpoint = URI.create(storage.getEndpoint().trim());
            clientBuilder.endpointOverride(endpoint);
            presignerBuilder.endpointOverride(endpoint);
        }
        this.s3Client = clientBuilder.build();
        this.s3Presigner = presignerBuilder.build();
    }

    /**
     * 生成预签名 PUT 地址；maxSize 仅在完成确认阶段依据 HEAD 强制校验，不在签名中锁定 Content-Length，
     * 以免客户端声明大小与实际上传大小不一致时无法完成上传。
     */
    @Override
    public String presignPut(String key, String contentType, long maxSize, Duration ttl) {
        try {
            PutObjectRequest putObject = PutObjectRequest.builder()
                    .bucket(bucket).key(key).contentType(contentType).build();
            PutObjectPresignRequest request = PutObjectPresignRequest.builder()
                    .signatureDuration(ttl).putObjectRequest(putObject).build();
            return s3Presigner.presignPutObject(request).url().toString();
        } catch (RuntimeException ex) {
            throw storageError("生成上传预签名", ex);
        }
    }

    /** 生成预签名 GET 地址并覆盖响应头 Content-Disposition。 */
    @Override
    public String presignGet(String key, String downloadFileName, DownloadDisposition disposition, Duration ttl) {
        try {
            GetObjectRequest getObject = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(key)
                    .responseContentDisposition(buildDisposition(disposition, downloadFileName))
                    .build();
            GetObjectPresignRequest request = GetObjectPresignRequest.builder()
                    .signatureDuration(ttl).getObjectRequest(getObject).build();
            return s3Presigner.presignGetObject(request).url().toString();
        } catch (RuntimeException ex) {
            throw storageError("生成下载预签名", ex);
        }
    }

    /** 查询对象 HEAD；404 视为对象不存在返回 null。 */
    @Override
    public ObjectHead head(String key) {
        try {
            HeadObjectResponse response = s3Client.headObject(
                    HeadObjectRequest.builder().bucket(bucket).key(key).build());
            long length = response.contentLength() == null ? 0L : response.contentLength();
            return new ObjectHead(length, response.contentType());
        } catch (NoSuchKeyException ex) {
            return null;
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                return null;
            }
            throw storageError("查询对象元数据", ex);
        } catch (RuntimeException ex) {
            throw storageError("查询对象元数据", ex);
        }
    }

    /** 按字节范围读取对象前缀，最多返回 maxBytes 字节。 */
    @Override
    public byte[] readPrefix(String key, int maxBytes) {
        if (maxBytes <= 0) {
            return new byte[0];
        }
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucket).key(key).range("bytes=0-" + (maxBytes - 1)).build();
        try (ResponseInputStream<GetObjectResponse> stream = s3Client.getObject(request)) {
            // 即使服务端忽略 Range 返回全量，也只读取上限字节数
            return stream.readNBytes(maxBytes);
        } catch (NoSuchKeyException ex) {
            throw new ObjectMissingException("对象不存在");
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                throw new ObjectMissingException("对象不存在");
            }
            throw storageError("读取对象前缀", ex);
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof BizException) {
                throw (BizException) ex;
            }
            throw storageError("读取对象前缀", ex);
        }
    }

    /** 读取完整对象，超出 maxBytes 时拒绝，供图片解码校验。 */
    @Override
    public byte[] readBytes(String key, long maxBytes) {
        if (maxBytes <= 0) {
            return new byte[0];
        }
        GetObjectRequest request = GetObjectRequest.builder().bucket(bucket).key(key).build();
        try (ResponseInputStream<GetObjectResponse> stream = s3Client.getObject(request)) {
            int limit = (int) Math.min(maxBytes, Integer.MAX_VALUE - 8);
            byte[] data = stream.readNBytes(limit);
            if (stream.read() != -1) {
                // 实际内容超过调用方允许上限，不继续读取
                throw new BizException(CommonErrorCode.COMMON_FILE_STORAGE_ERROR);
            }
            return data;
        } catch (NoSuchKeyException ex) {
            throw new ObjectMissingException("对象不存在");
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                throw new ObjectMissingException("对象不存在");
            }
            throw storageError("读取对象内容", ex);
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof BizException) {
                throw (BizException) ex;
            }
            throw storageError("读取对象内容", ex);
        }
    }

    /** 幂等删除对象；对象不存在也视为成功。 */
    @Override
    public void delete(String key) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
        } catch (RuntimeException ex) {
            throw storageError("删除对象", ex);
        }
    }

    /** 返回默认桶名。 */
    @Override
    public String bucket() {
        return bucket;
    }

    /** 关闭底层客户端，避免连接池泄漏。 */
    @Override
    public void close() {
        try {
            s3Presigner.close();
        } finally {
            s3Client.close();
        }
    }

    /**
     * 组装 Content-Disposition 响应头，文件名按 RFC 5987 使用 UTF-8 编码。
     *
     * @param disposition 响应头策略
     * @param fileName 下载文件名
     * @return Content-Disposition 头值
     */
    private String buildDisposition(DownloadDisposition disposition, String fileName) {
        DownloadDisposition actual = disposition == null ? DownloadDisposition.ATTACHMENT : disposition;
        String name = fileName == null || fileName.isBlank() ? "download" : fileName;
        String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
        return actual.value() + "; filename*=UTF-8''" + encoded;
    }

    /**
     * 检查必须配置非空，缺失时仅记录配置项名称。
     *
     * @param value 配置值
     * @param propertyName 配置项名称
     * @param missing 缺失项收集器
     */
    private static void requireText(String value, String propertyName, StringBuilder missing) {
        if (value == null || value.isBlank()) {
            if (missing.length() > 0) {
                missing.append(", ");
            }
            missing.append(propertyName);
        }
    }

    /**
     * 统一将存储异常映射为 COMMON_FILE_STORAGE_ERROR，日志不包含对象 Key、URL 与异常消息。
     *
     * @param action 动作名称
     * @param ex 原始异常
     * @return 业务异常
     */
    private BizException storageError(String action, Exception ex) {
        Integer status = ex instanceof S3Exception ? ((S3Exception) ex).statusCode() : null;
        log.warn("S3 操作失败 action={} status={} exception={}", action, status, ex.getClass().getSimpleName());
        return new BizException(CommonErrorCode.COMMON_FILE_STORAGE_ERROR);
    }
}
