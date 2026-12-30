package com.snail.erp.common.api.notify;

/**
 * 公告附件视图，仅暴露展示所需元数据，不返回存储键与下载地址。
 *
 * @param fileId 文件对象 ID
 * @param originalName 原始文件名
 * @param sizeBytes 文件大小（字节）
 * @param contentType 校验后的 Media Type
 */
public record AnnouncementFileDto(Long fileId, String originalName, Long sizeBytes, String contentType) {
}
