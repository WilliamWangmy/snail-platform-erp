package com.snail.erp.common.infrastructure.persistence.mapper.notify;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyAnnouncementPo;
import com.snail.erp.common.infrastructure.persistence.po.notify.row.AnnouncementFeedRow;
import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 公告主档 Mapper；可见性、排序与状态迁移均在同一条 SQL 内约束租户、用户、时间窗与受众。
 */
@Mapper
public interface NotifyAnnouncementMapper extends BaseMapper<NotifyAnnouncementPo> {

    /**
     * 按主键与租户查询公告。
     *
     * @param tenantId 租户 ID
     * @param id 公告 ID
     * @return 公告或 null
     */
    @Select("SELECT * FROM common_notify_announcement WHERE tenant_id = #{tenantId} AND id = #{id}")
    NotifyAnnouncementPo selectByIdAndTenant(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 按主键与租户加行锁查询，用于编辑、发布与撤回串行化。
     *
     * @param tenantId 租户 ID
     * @param id 公告 ID
     * @return 加锁后的公告或 null
     */
    @Select("SELECT * FROM common_notify_announcement WHERE tenant_id = #{tenantId} AND id = #{id} FOR UPDATE")
    NotifyAnnouncementPo selectByIdAndTenantForUpdate(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 按租户与编码查询公告（编码唯一性冲突定位）。
     *
     * @param tenantId 租户 ID
     * @param announcementCode 公告编码
     * @return 公告或 null
     */
    @Select("SELECT * FROM common_notify_announcement WHERE tenant_id = #{tenantId} "
            + "AND announcement_code = #{announcementCode}")
    NotifyAnnouncementPo selectByCode(@Param("tenantId") long tenantId,
                                      @Param("announcementCode") String announcementCode);

    /**
     * 查询当前用户可见的公告详情主档。
     *
     * @param tenantId 租户 ID
     * @param userId 当前用户 ID
     * @param id 公告 ID
     * @param now 当前时刻
     * @return 可见公告或 null
     */
    @Select("SELECT a.* FROM common_notify_announcement a WHERE a.tenant_id = #{tenantId} AND a.id = #{id} "
            + "AND a.status = 'PUBLISHED' AND a.publish_at <= #{now} "
            + "AND (a.expire_at IS NULL OR a.expire_at > #{now}) "
            + "AND (a.audience_type = 'ALL' OR EXISTS (SELECT 1 FROM common_notify_announcement_target t "
            + "WHERE t.tenant_id = a.tenant_id AND t.announcement_id = a.id AND t.user_id = #{userId}))")
    NotifyAnnouncementPo selectVisibleById(@Param("tenantId") long tenantId, @Param("userId") long userId,
                                           @Param("id") long id, @Param("now") Instant now);

    /**
     * 门户公告游标查询：按 pinned DESC, 优先级权重 DESC, publish_at DESC, id DESC 稳定排序。
     * 游标条件与排序键完全一致，避免翻页重复/漏项。
     *
     * @param tenantId 租户 ID
     * @param userId 当前用户 ID
     * @param now 当前时刻
     * @param category 分类过滤，可为 null
     * @param unreadOnly 是否仅未读
     * @param hasCursor 是否携带游标
     * @param cursorPinned 游标 pinned 值
     * @param cursorRank 游标优先级权重（LOW=1..URGENT=4）
     * @param cursorPublishAt 游标 publish_at
     * @param cursorId 游标公告 ID
     * @param limit 查询条数（通常为 size + 1）
     * @return 公告列表投影行
     */
    @Select("<script>"
            + "SELECT a.id AS id, a.announcement_code AS announcementCode, a.category AS category, "
            + "a.priority AS priority, a.pinned AS pinned, a.publish_at AS publishAt, "
            + "a.expire_at AS expireAt, r.read_at AS readAt "
            + "FROM common_notify_announcement a "
            + "LEFT JOIN common_notify_announcement_read r ON r.announcement_id = a.id "
            + "AND r.tenant_id = a.tenant_id AND r.user_id = #{userId} "
            + "WHERE a.tenant_id = #{tenantId} AND a.status = 'PUBLISHED' AND a.publish_at &lt;= #{now} "
            + "AND (a.expire_at IS NULL OR a.expire_at &gt; #{now}) "
            + "AND (a.audience_type = 'ALL' OR EXISTS (SELECT 1 FROM common_notify_announcement_target t "
            + "WHERE t.tenant_id = a.tenant_id AND t.announcement_id = a.id AND t.user_id = #{userId})) "
            + "<if test='category != null'> AND a.category = #{category} </if>"
            + "<if test='unreadOnly'> AND r.id IS NULL </if>"
            + "<if test='hasCursor'> AND (a.pinned &lt; #{cursorPinned} "
            + "OR (a.pinned = #{cursorPinned} AND (CASE a.priority WHEN 'URGENT' THEN 4 WHEN 'HIGH' THEN 3 "
            + "WHEN 'NORMAL' THEN 2 ELSE 1 END) &lt; #{cursorRank}) "
            + "OR (a.pinned = #{cursorPinned} AND (CASE a.priority WHEN 'URGENT' THEN 4 WHEN 'HIGH' THEN 3 "
            + "WHEN 'NORMAL' THEN 2 ELSE 1 END) = #{cursorRank} AND a.publish_at &lt; #{cursorPublishAt}) "
            + "OR (a.pinned = #{cursorPinned} AND (CASE a.priority WHEN 'URGENT' THEN 4 WHEN 'HIGH' THEN 3 "
            + "WHEN 'NORMAL' THEN 2 ELSE 1 END) = #{cursorRank} AND a.publish_at = #{cursorPublishAt} "
            + "AND a.id &lt; #{cursorId})) </if>"
            + "ORDER BY a.pinned DESC, (CASE a.priority WHEN 'URGENT' THEN 4 WHEN 'HIGH' THEN 3 "
            + "WHEN 'NORMAL' THEN 2 ELSE 1 END) DESC, a.publish_at DESC, a.id DESC LIMIT #{limit}"
            + "</script>")
    List<AnnouncementFeedRow> selectFeed(@Param("tenantId") long tenantId, @Param("userId") long userId,
                                         @Param("now") Instant now, @Param("category") String category,
                                         @Param("unreadOnly") boolean unreadOnly,
                                         @Param("hasCursor") boolean hasCursor,
                                         @Param("cursorPinned") int cursorPinned,
                                         @Param("cursorRank") int cursorRank,
                                         @Param("cursorPublishAt") Instant cursorPublishAt,
                                         @Param("cursorId") long cursorId,
                                         @Param("limit") int limit);

    /**
     * 统计当前用户可见未读公告数（按同一可见条件 NOT EXISTS 已读，避免负数）。
     *
     * @param tenantId 租户 ID
     * @param userId 当前用户 ID
     * @param now 当前时刻
     * @return 未读公告数
     */
    @Select("SELECT COUNT(*) FROM common_notify_announcement a WHERE a.tenant_id = #{tenantId} "
            + "AND a.status = 'PUBLISHED' AND a.publish_at <= #{now} "
            + "AND (a.expire_at IS NULL OR a.expire_at > #{now}) "
            + "AND (a.audience_type = 'ALL' OR EXISTS (SELECT 1 FROM common_notify_announcement_target t "
            + "WHERE t.tenant_id = a.tenant_id AND t.announcement_id = a.id AND t.user_id = #{userId})) "
            + "AND NOT EXISTS (SELECT 1 FROM common_notify_announcement_read r WHERE r.tenant_id = a.tenant_id "
            + "AND r.announcement_id = a.id AND r.user_id = #{userId})")
    long countVisibleUnread(@Param("tenantId") long tenantId, @Param("userId") long userId,
                            @Param("now") Instant now);

    /**
     * 查询到期的定时公告。
     *
     * @param tenantId 租户 ID
     * @param now 当前时刻
     * @param limit 单批数量
     * @return 到期公告列表
     */
    @Select("SELECT * FROM common_notify_announcement WHERE tenant_id = #{tenantId} AND status = 'SCHEDULED' "
            + "AND publish_at IS NOT NULL AND publish_at <= #{now} ORDER BY id ASC LIMIT #{limit}")
    List<NotifyAnnouncementPo> selectDueScheduled(@Param("tenantId") long tenantId, @Param("now") Instant now,
                                                  @Param("limit") int limit);

    /**
     * 查询到期的已发布公告。
     *
     * @param tenantId 租户 ID
     * @param now 当前时刻
     * @param limit 单批数量
     * @return 到期公告列表
     */
    @Select("SELECT * FROM common_notify_announcement WHERE tenant_id = #{tenantId} AND status = 'PUBLISHED' "
            + "AND expire_at IS NOT NULL AND expire_at <= #{now} ORDER BY id ASC LIMIT #{limit}")
    List<NotifyAnnouncementPo> selectDueExpired(@Param("tenantId") long tenantId, @Param("now") Instant now,
                                                @Param("limit") int limit);

    /**
     * CAS 将 SCHEDULED 公告置为 PUBLISHED（定时发布，仅写 published_at）。
     *
     * @param tenantId 租户 ID
     * @param id 公告 ID
     * @param expectedVersion 期望乐观锁版本
     * @param now 当前时刻
     * @param actorId 系统操作者 ID（0）
     * @param actorName 系统操作者姓名
     * @return 更新行数
     */
    @Update("UPDATE common_notify_announcement SET status = 'PUBLISHED', published_at = #{now}, "
            + "update_time = #{now}, updater_id = #{actorId}, updater_name = #{actorName}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND status = 'SCHEDULED' AND version = #{expectedVersion}")
    int casScheduledToPublished(@Param("tenantId") long tenantId, @Param("id") long id,
                                @Param("expectedVersion") int expectedVersion, @Param("now") Instant now,
                                @Param("actorId") long actorId, @Param("actorName") String actorName);

    /**
     * CAS 将公告置为 EXPIRED（定时到期或过期定时任务调用）。
     *
     * @param tenantId 租户 ID
     * @param id 公告 ID
     * @param fromStatus 期望原状态
     * @param expectedVersion 期望乐观锁版本
     * @param now 当前时刻
     * @param actorId 操作者 ID
     * @param actorName 操作者姓名
     * @return 更新行数
     */
    @Update("UPDATE common_notify_announcement SET status = 'EXPIRED', update_time = #{now}, "
            + "updater_id = #{actorId}, updater_name = #{actorName}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND status = #{fromStatus} AND version = #{expectedVersion}")
    int casToExpired(@Param("tenantId") long tenantId, @Param("id") long id, @Param("fromStatus") String fromStatus,
                     @Param("expectedVersion") int expectedVersion, @Param("now") Instant now,
                     @Param("actorId") long actorId, @Param("actorName") String actorName);

    /**
     * 编辑公告可编辑字段（仅 DRAFT/SCHEDULED），显式 SET 以支持把 publishAt/expireAt 置空。
     *
     * @param tenantId 租户 ID
     * @param id 公告 ID
     * @param category 分类
     * @param priority 优先级
     * @param pinned 是否置顶（0/1）
     * @param audienceType 受众类型 ALL/USER
     * @param publishAt 计划发布时间（可空）
     * @param expireAt 过期时间（可空）
     * @param actorId 操作者 ID
     * @param actorName 操作者姓名
     * @param now 当前时刻
     * @param expectedVersion 期望乐观锁版本
     * @return 更新行数
     */
    @Update("UPDATE common_notify_announcement SET category = #{category}, priority = #{priority}, "
            + "pinned = #{pinned}, audience_type = #{audienceType}, publish_at = #{publishAt}, "
            + "expire_at = #{expireAt}, updater_id = #{actorId}, updater_name = #{actorName}, "
            + "update_time = #{now}, version = version + 1 WHERE tenant_id = #{tenantId} AND id = #{id} "
            + "AND version = #{expectedVersion} AND status IN ('DRAFT', 'SCHEDULED')")
    int updateEditableHeader(@Param("tenantId") long tenantId, @Param("id") long id,
                             @Param("category") String category, @Param("priority") String priority,
                             @Param("pinned") int pinned, @Param("audienceType") String audienceType,
                             @Param("publishAt") Instant publishAt, @Param("expireAt") Instant expireAt,
                             @Param("actorId") long actorId, @Param("actorName") String actorName,
                             @Param("now") Instant now, @Param("expectedVersion") int expectedVersion);

    /**
     * 发布公告：按立即/定时写入状态、publish_at、published_at 与发布人（仅 DRAFT/SCHEDULED）。
     *
     * @param tenantId 租户 ID
     * @param id 公告 ID
     * @param status PUBLISHED 或 SCHEDULED
     * @param publishAt 生效发布时间
     * @param publishedAt 实际发布时间（定时为空）
     * @param publisherId 发布人 ID
     * @param publisherName 发布人姓名
     * @param actorId 操作者 ID
     * @param actorName 操作者姓名
     * @param now 当前时刻
     * @param expectedVersion 期望乐观锁版本
     * @return 更新行数
     */
    @Update("UPDATE common_notify_announcement SET status = #{status}, publish_at = #{publishAt}, "
            + "published_at = #{publishedAt}, publisher_id = #{publisherId}, publisher_name = #{publisherName}, "
            + "updater_id = #{actorId}, updater_name = #{actorName}, update_time = #{now}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND version = #{expectedVersion} "
            + "AND status IN ('DRAFT', 'SCHEDULED')")
    int updatePublish(@Param("tenantId") long tenantId, @Param("id") long id, @Param("status") String status,
                      @Param("publishAt") Instant publishAt, @Param("publishedAt") Instant publishedAt,
                      @Param("publisherId") long publisherId, @Param("publisherName") String publisherName,
                      @Param("actorId") long actorId, @Param("actorName") String actorName,
                      @Param("now") Instant now, @Param("expectedVersion") int expectedVersion);

    /**
     * 撤回公告：SCHEDULED/PUBLISHED → WITHDRAWN，记录撤回人与撤回时间。
     *
     * @param tenantId 租户 ID
     * @param id 公告 ID
     * @param actorId 操作者（撤回人）ID
     * @param actorName 操作者（撤回人）姓名
     * @param now 当前时刻
     * @param expectedVersion 期望乐观锁版本
     * @return 更新行数
     */
    @Update("UPDATE common_notify_announcement SET status = 'WITHDRAWN', withdrawn_at = #{now}, "
            + "withdrawer_id = #{actorId}, withdrawer_name = #{actorName}, updater_id = #{actorId}, "
            + "updater_name = #{actorName}, update_time = #{now}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND version = #{expectedVersion} "
            + "AND status IN ('SCHEDULED', 'PUBLISHED')")
    int casToWithdrawn(@Param("tenantId") long tenantId, @Param("id") long id,
                       @Param("actorId") long actorId, @Param("actorName") String actorName,
                       @Param("now") Instant now, @Param("expectedVersion") int expectedVersion);
}
