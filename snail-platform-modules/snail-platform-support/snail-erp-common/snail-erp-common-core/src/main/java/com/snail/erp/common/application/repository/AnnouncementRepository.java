package com.snail.erp.common.application.repository;

import com.snail.erp.common.application.notify.model.AnnouncementContentData;
import com.snail.erp.common.application.notify.model.AnnouncementData;
import com.snail.erp.common.application.notify.model.AnnouncementFeedItem;
import com.snail.erp.common.application.notify.model.AnnouncementWithContents;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 公告持久化仓库接口。
 */
public interface AnnouncementRepository {

    /**
     * 按公告编码查询。
     *
     * @param tenantId 租户 ID
     * @param announcementCode 公告编码
     * @return 公告数据，不存在时返回 null
     */
    AnnouncementData selectByCode(long tenantId, String announcementCode);

    /**
     * 新增公告，并回填主键。
     *
     * @param data 公告数据
     */
    void insert(AnnouncementData data);

    /**
     * 按主键查询公告。
     *
     * @param tenantId 租户 ID
     * @param id 公告 ID
     * @return 公告数据，不存在时返回 null
     */
    AnnouncementData selectByIdAndTenant(long tenantId, long id);

    /**
     * 按主键加锁查询公告。
     *
     * @param tenantId 租户 ID
     * @param id 公告 ID
     * @return 公告数据，不存在时返回 null
     */
    AnnouncementData selectByIdAndTenantForUpdate(long tenantId, long id);

    /**
     * 管理端查询公告列表。
     *
     * @param tenantId 租户 ID
     * @param status 状态（可选）
     * @param category 分类（可选）
     * @return 公告及内容列表
     */
    List<AnnouncementWithContents> listAdmin(long tenantId, String status, String category);

    /**
     * 更新可编辑的公告头信息。
     *
     * @return 更新行数
     */
    int updateEditableHeader(long tenantId, long id, String category, String priority, int pinned, String audienceType, Instant publishAt, Instant expireAt, long actorId, String actorName, Instant now, int expectedVersion);

    /**
     * 更新公告发布信息。
     *
     * @return 更新行数
     */
    int updatePublish(long tenantId, long id, String status, Instant publishAt, Instant publishedAt, long publisherId, String publisherName, long actorId, String actorName, Instant now, int expectedVersion);

    /**
     * 按版本号将公告撤回。
     *
     * @return 更新行数
     */
    int casToWithdrawn(long tenantId, long id, long actorId, String actorName, Instant now, int expectedVersion);

    /**
     * 查询用户可见的公告。
     *
     * @return 公告数据，不可见时返回 null
     */
    AnnouncementData selectVisibleById(long tenantId, long userId, long id, Instant now);

    /**
     * 查询用户公告信息流。
     *
     * @return 公告信息流列表
     */
    List<AnnouncementFeedItem> selectFeed(long tenantId, long userId, Instant now, String category, boolean unreadOnly, boolean hasCursor, int cursorPinned, int cursorRank, Instant cursorPublishAt, long cursorId, int limit);

    /**
     * 统计用户可见未读公告数。
     *
     * @return 未读数量
     */
    long countVisibleUnread(long tenantId, long userId, Instant now);

    /**
     * 查询到期的定时发布公告。
     *
     * @return 公告列表
     */
    List<AnnouncementData> selectDueScheduled(long tenantId, Instant now, int limit);

    /**
     * 查询到期的已过期公告。
     *
     * @return 公告列表
     */
    List<AnnouncementData> selectDueExpired(long tenantId, Instant now, int limit);

    /**
     * 按版本号将定时公告发布。
     *
     * @return 更新行数
     */
    int casScheduledToPublished(long tenantId, long id, int expectedVersion, Instant now, long actorId, String actorName);

    /**
     * 按版本号将公告置为过期。
     *
     * @return 更新行数
     */
    int casToExpired(long tenantId, long id, String fromStatus, int expectedVersion, Instant now, long actorId, String actorName);

    /**
     * 查询公告内容列表。
     *
     * @return 内容列表
     */
    List<AnnouncementContentData> listContents(long tenantId, long announcementId);

    /**
     * 按公告分组查询内容。
     *
     * @return 公告 ID 到内容列表的映射
     */
    Map<Long, List<AnnouncementContentData>> groupContents(long tenantId, Collection<Long> announcementIds);

    /**
     * 删除公告内容。
     */
    void deleteContents(long tenantId, long announcementId);

    /**
     * 新增公告内容。
     */
    void insertContent(long tenantId, long announcementId, String locale, String title, String content, Instant now);

    /**
     * 统计公告目标用户数。
     */
    long countTargets(long tenantId, long announcementId);

    /**
     * 查询公告目标用户 ID 列表。
     */
    List<Long> listTargetUserIds(long tenantId, long announcementId);

    /**
     * 删除公告目标用户。
     */
    void deleteTargets(long tenantId, long announcementId);

    /**
     * 新增公告目标用户。
     */
    void insertTarget(long tenantId, long announcementId, long userId, Instant now);

    /**
     * 查询公告附件文件 ID 列表。
     */
    List<Long> listAttachmentFileIds(long tenantId, long announcementId);

    /**
     * 删除公告附件。
     */
    void deleteAttachments(long tenantId, long announcementId);

    /**
     * 新增公告附件。
     */
    void insertAttachment(long tenantId, long announcementId, long fileId, int sortOrder, Instant now);

    /**
     * 查询用户公告已读时间。
     *
     * @return 已读时间，未读时返回 null
     */
    Instant selectReadAt(long tenantId, long announcementId, long userId);

    /**
     * 新增公告已读记录。
     */
    void insertRead(long tenantId, long announcementId, long userId, Instant readAt, Instant createTime);

    /**
     * 统计公告已读人数。
     */
    long countReads(long tenantId, long announcementId);
}
