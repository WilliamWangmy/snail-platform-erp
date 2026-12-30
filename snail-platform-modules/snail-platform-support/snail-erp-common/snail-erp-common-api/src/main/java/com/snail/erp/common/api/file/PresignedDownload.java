package com.snail.erp.common.api.file;

import java.time.Instant;

/**
 * 短时预签名下载结果；URL 是短期凭据，不得落库、缓存或写入日志。
 *
 * @param url 预签名 GET 地址
 * @param expiresAt 过期时间 UTC
 * @param disposition 响应头策略
 */
public record PresignedDownload(String url, Instant expiresAt, DownloadDisposition disposition) {
}
