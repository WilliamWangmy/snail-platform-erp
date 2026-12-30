package com.snail.erp.common.api.file;

import java.time.Instant;

/**
 * 初始化上传响应；uploadUrl 是短期上传凭据，不得落库、缓存或写入日志。
 *
 * @param fileId 文件对象 ID
 * @param uploadUrl 预签名 PUT 地址
 * @param expiresAt 上传地址过期时间 UTC
 * @param originalName 原始文件名
 */
public record InitUploadResponse(Long fileId, String uploadUrl, Instant expiresAt, String originalName) {
}
