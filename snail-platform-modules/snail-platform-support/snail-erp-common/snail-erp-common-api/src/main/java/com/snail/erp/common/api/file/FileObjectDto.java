package com.snail.erp.common.api.file;

import java.time.Instant;

/**
 * 文件对象元数据视图，不包含存储桶、对象 Key 与预签名地址。
 *
 * @param fileId 文件对象 ID
 * @param originalName 原始文件名
 * @param extension 规范化小写扩展名
 * @param contentType 校验后的 Media Type
 * @param sizeBytes 文件大小（字节）
 * @param status INIT/AVAILABLE/REJECTED/DELETED
 * @param availableAt 完成确认时间 UTC
 * @param uploaderId 上传人 ID
 * @param createTime 创建时间 UTC
 */
public record FileObjectDto(
        Long fileId,
        String originalName,
        String extension,
        String contentType,
        Long sizeBytes,
        String status,
        Instant availableAt,
        Long uploaderId,
        Instant createTime) {
}
