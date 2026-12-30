package com.snail.erp.common.api.notify;

import java.time.Instant;

/**
 * 模板版本摘要。
 *
 * @param id 版本主键
 * @param versionNo 版本号
 * @param status DRAFT/PUBLISHED/RETIRED
 * @param publishedById 发布人 ID，可空
 * @param publishedByName 发布人姓名快照，可空
 * @param publishedAt 发布时间 UTC，可空
 * @param updateTime 更新时间 UTC
 */
public record TemplateVersionSummaryDto(
        Long id,
        Integer versionNo,
        String status,
        Long publishedById,
        String publishedByName,
        Instant publishedAt,
        Instant updateTime) {
}
