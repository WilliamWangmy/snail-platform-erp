package com.snail.erp.common.api.file;

import java.time.Instant;

/**
 * 下载地址响应；url 是短期下载凭据，不得落库、缓存或写入日志。
 *
 * @param fileId 文件对象 ID
 * @param url 预签名 GET 地址
 * @param expiresAt 下载地址过期时间 UTC
 * @param disposition Content-Disposition 策略
 */
public record PresignedDownloadResponse(
        Long fileId,
        String url,
        Instant expiresAt,
        DownloadDisposition disposition) {
}
