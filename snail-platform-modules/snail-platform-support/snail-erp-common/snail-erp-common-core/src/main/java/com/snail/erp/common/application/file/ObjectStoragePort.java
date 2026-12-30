package com.snail.erp.common.application.file;

import com.snail.erp.common.api.file.DownloadDisposition;
import java.time.Duration;

/**
 * 对象存储端口：业务服务只依赖预签名、元数据与读取能力，不直接接触 S3 SDK。
 * 实现不得在异常信息或日志中输出密钥、预签名 URL 或完整对象 Key。
 */
public interface ObjectStoragePort {

    /**
     * 生成短时上传预签名地址。
     *
     * @param key 对象 Key
     * @param contentType 声明的 Media Type
     * @param maxSize 单文件最大字节数，由完成确认阶段依据 HEAD 强制校验
     * @param ttl 地址有效期
     * @return 预签名 PUT 地址
     */
    String presignPut(String key, String contentType, long maxSize, Duration ttl);

    /**
     * 生成短时下载预签名地址，并指定响应头 Content-Disposition。
     *
     * @param key 对象 Key
     * @param downloadFileName 下载文件名
     * @param disposition 响应头策略
     * @param ttl 地址有效期
     * @return 预签名 GET 地址
     */
    String presignGet(String key, String downloadFileName, DownloadDisposition disposition, Duration ttl);

    /**
     * 查询对象元数据。
     *
     * @param key 对象 Key
     * @return 对象元数据；对象不存在时返回 null
     */
    ObjectHead head(String key);

    /**
     * 读取对象开头若干字节用于魔数校验。
     *
     * @param key 对象 Key
     * @param maxBytes 最多读取字节数
     * @return 读取到的前缀字节
     */
    byte[] readPrefix(String key, int maxBytes);

    /**
     * 读取完整对象，供图片解码校验；调用方需先校验大小上限。
     *
     * @param key 对象 Key
     * @param maxBytes 允许读取的最大字节数
     * @return 对象完整字节
     */
    byte[] readBytes(String key, long maxBytes);

    /**
     * 幂等删除对象。
     *
     * @param key 对象 Key
     */
    void delete(String key);

    /**
     * 当前默认存储桶名。
     *
     * @return 存储桶名
     */
    String bucket();
}
