package com.snail.erp.common.api.notify;

import java.time.Instant;
import java.util.List;

/**
 * 公告管理端详情：含全部语言内容、受众目标、附件与发布信息。
 *
 * @param id 公告 ID
 * @param announcementCode 公告编码
 * @param category 分类
 * @param priority 优先级
 * @param pinned 是否置顶
 * @param status 公告状态
 * @param audienceType ALL/USER
 * @param publishAt 计划/实际生效时间，可空
 * @param expireAt 过期时间，可空
 * @param publishedAt 实际发布时刻，可空
 * @param withdrawnAt 撤回时刻，可空
 * @param publisherId 发布人 ID，可空
 * @param publisherName 发布人姓名快照，可空
 * @param withdrawerId 撤回人 ID，可空
 * @param withdrawerName 撤回人姓名快照，可空
 * @param creatorId 创建人 ID
 * @param creatorName 创建人姓名快照
 * @param createTime 创建时间 UTC
 * @param updaterId 最后更新人 ID
 * @param updaterName 最后更新人姓名快照
 * @param updateTime 更新时间 UTC
 * @param version 乐观锁版本号
 * @param contents 全部语言内容（顺序按 locale）
 * @param targetUserIds 显式受众用户 ID 列表（ALL 时为空）
 * @param files 附件列表（按排序号）
 */
public record AnnouncementAdminDetailDto(
        Long id,
        String announcementCode,
        String category,
        String priority,
        boolean pinned,
        String status,
        String audienceType,
        Instant publishAt,
        Instant expireAt,
        Instant publishedAt,
        Instant withdrawnAt,
        Long publisherId,
        String publisherName,
        Long withdrawerId,
        String withdrawerName,
        Long creatorId,
        String creatorName,
        Instant createTime,
        Long updaterId,
        String updaterName,
        Instant updateTime,
        Integer version,
        List<AnnouncementContentDto> contents,
        List<Long> targetUserIds,
        List<AnnouncementFileDto> files) {
}
