package com.snail.erp.common.api.file;

import java.time.Instant;

/**
 * 业务绑定文件视图，仅暴露展示所需元数据。
 *
 * @param fileId 文件对象 ID
 * @param originalName 原始文件名
 * @param extension 规范化小写扩展名
 * @param contentType 校验后的 Media Type
 * @param sizeBytes 文件大小（字节）
 * @param usageType 用途编码
 * @param status 文件状态
 * @param boundAt 绑定时间 UTC
 */
public record FileBindingDto(
        Long fileId,
        String originalName,
        String extension,
        String contentType,
        Long sizeBytes,
        String usageType,
        String status,
        Instant boundAt) {
}
