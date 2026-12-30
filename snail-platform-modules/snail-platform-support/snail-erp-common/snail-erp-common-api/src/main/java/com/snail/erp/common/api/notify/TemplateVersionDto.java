package com.snail.erp.common.api.notify;

import java.time.Instant;
import java.util.List;

/**
 * 模板版本完整视图。
 *
 * @param id 版本主键
 * @param templateId 模板头 ID
 * @param versionNo 版本号
 * @param status DRAFT/PUBLISHED/RETIRED
 * @param variableSchema 变量 schema JSON 字符串，可空
 * @param contents 多语言内容列表
 * @param publishedById 发布人 ID，可空
 * @param publishedByName 发布人姓名快照，可空
 * @param publishedAt 发布时间 UTC，可空
 * @param version 乐观锁版本号
 * @param createTime 创建时间 UTC
 * @param updateTime 更新时间 UTC
 */
public record TemplateVersionDto(
        Long id,
        Long templateId,
        Integer versionNo,
        String status,
        String variableSchema,
        List<TemplateContentDto> contents,
        Long publishedById,
        String publishedByName,
        Instant publishedAt,
        Integer version,
        Instant createTime,
        Instant updateTime) {
}
