package com.snail.erp.common.infrastructure.persistence.mapper.notify;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyInboxPo;
import com.snail.erp.common.infrastructure.persistence.po.notify.row.InboxMessageRow;
import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 用户站内信收件箱 Mapper；所有「我的」查询同时按 recipient_user_id 与 tenant_id 过滤。
 */
@Mapper
public interface NotifyInboxMapper extends BaseMapper<NotifyInboxPo> {

    /**
     * 按消息与收件人查询收件箱行（入箱幂等预检）。
     *
     * @param tenantId 租户 ID
     * @param messageId 消息 ID
     * @param userId 收件用户 ID
     * @return 收件箱行或 null
     */
    @Select("SELECT * FROM common_notify_inbox WHERE tenant_id = #{tenantId} "
            + "AND message_id = #{messageId} AND recipient_user_id = #{userId}")
    NotifyInboxPo selectByMessageAndUser(@Param("tenantId") long tenantId, @Param("messageId") long messageId,
                                         @Param("userId") long userId);

    /**
     * 游标查询本人收件箱消息（未删除、未归档、未过期、消息未取消）。
     * 排序：inbox.create_time DESC, inbox.id DESC；分页游标为上一页末条的 (create_time, id)。
     *
     * @param tenantId 租户 ID
     * @param userId 当前用户 ID
     * @param now 当前时刻
     * @param unreadOnly 是否仅未读
     * @param category 分类过滤，可为 null
     * @param hasCursor 是否携带游标
     * @param cursorTime 游标 create_time
     * @param cursorId 游标 id
     * @param limit 查询条数（通常为 size + 1）
     * @return 联表投影行
     */
    @Select("<script>"
            + "SELECT i.id AS id, i.message_id AS messageId, i.recipient_user_id AS recipientUserId, "
            + "m.subject AS title, m.content AS content, m.link_url AS linkUrl, m.category AS category, "
            + "m.priority AS priority, i.read_at AS readAt, i.archived_at AS archivedAt, "
            + "i.deleted_at AS deletedAt, i.create_time AS createTime, i.update_time AS updateTime, "
            + "m.expire_at AS expireAt "
            + "FROM common_notify_inbox i JOIN common_notify_message m "
            + "ON m.id = i.message_id AND m.tenant_id = i.tenant_id "
            + "WHERE i.tenant_id = #{tenantId} AND i.recipient_user_id = #{userId} "
            + "AND i.deleted_at IS NULL AND i.archived_at IS NULL "
            + "AND (m.expire_at IS NULL OR m.expire_at &gt; #{now}) AND m.status &lt;&gt; 'CANCELLED' "
            + "<if test='unreadOnly'> AND i.read_at IS NULL </if>"
            + "<if test='category != null'> AND m.category = #{category} </if>"
            + "<if test='hasCursor'> AND (i.create_time &lt; #{cursorTime} "
            + "OR (i.create_time = #{cursorTime} AND i.id &lt; #{cursorId})) </if>"
            + "ORDER BY i.create_time DESC, i.id DESC LIMIT #{limit}"
            + "</script>")
    List<InboxMessageRow> selectInboxMessages(@Param("tenantId") long tenantId, @Param("userId") long userId,
                                              @Param("now") Instant now, @Param("unreadOnly") boolean unreadOnly,
                                              @Param("category") String category,
                                              @Param("hasCursor") boolean hasCursor,
                                              @Param("cursorTime") Instant cursorTime,
                                              @Param("cursorId") long cursorId,
                                              @Param("limit") int limit);

    /**
     * 查询本人单条收件箱消息（未删除、未过期、消息未取消；归档条目仍可查看详情）。
     *
     * @param tenantId 租户 ID
     * @param userId 当前用户 ID
     * @param id 收件箱条目 ID
     * @param now 当前时刻
     * @return 联表投影行或 null
     */
    @Select("SELECT i.id AS id, i.message_id AS messageId, i.recipient_user_id AS recipientUserId, "
            + "m.subject AS title, m.content AS content, m.link_url AS linkUrl, m.category AS category, "
            + "m.priority AS priority, i.read_at AS readAt, i.archived_at AS archivedAt, "
            + "i.deleted_at AS deletedAt, i.create_time AS createTime, i.update_time AS updateTime, "
            + "m.expire_at AS expireAt "
            + "FROM common_notify_inbox i JOIN common_notify_message m "
            + "ON m.id = i.message_id AND m.tenant_id = i.tenant_id "
            + "WHERE i.tenant_id = #{tenantId} AND i.recipient_user_id = #{userId} AND i.id = #{id} "
            + "AND i.deleted_at IS NULL AND (m.expire_at IS NULL OR m.expire_at > #{now}) "
            + "AND m.status <> 'CANCELLED'")
    InboxMessageRow selectOwnMessage(@Param("tenantId") long tenantId, @Param("userId") long userId,
                                     @Param("id") long id, @Param("now") Instant now);

    /**
     * 条件标记本人单条消息已读（仅 read_at 为空时写入）。
     *
     * @param tenantId 租户 ID
     * @param userId 当前用户 ID
     * @param id 收件箱条目 ID
     * @param now 当前时刻
     * @return 更新行数
     */
    @Update("UPDATE common_notify_inbox SET read_at = #{now}, update_time = #{now} "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND recipient_user_id = #{userId} AND read_at IS NULL")
    int markRead(@Param("tenantId") long tenantId, @Param("userId") long userId, @Param("id") long id,
                 @Param("now") Instant now);

    /**
     * 归档本人单条消息（已归档保持原时间）。
     *
     * @param tenantId 租户 ID
     * @param userId 当前用户 ID
     * @param id 收件箱条目 ID
     * @param now 当前时刻
     * @return 更新行数
     */
    @Update("UPDATE common_notify_inbox SET archived_at = COALESCE(archived_at, #{now}), update_time = #{now} "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND recipient_user_id = #{userId} AND deleted_at IS NULL")
    int archive(@Param("tenantId") long tenantId, @Param("userId") long userId, @Param("id") long id,
                @Param("now") Instant now);

    /**
     * 软删除本人单条消息（重复删除幂等，仅更新 deleted_at 为空的行）。
     *
     * @param tenantId 租户 ID
     * @param userId 当前用户 ID
     * @param id 收件箱条目 ID
     * @param now 当前时刻
     * @return 更新行数
     */
    @Update("UPDATE common_notify_inbox SET deleted_at = #{now}, update_time = #{now} "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND recipient_user_id = #{userId} AND deleted_at IS NULL")
    int softDelete(@Param("tenantId") long tenantId, @Param("userId") long userId, @Param("id") long id,
                   @Param("now") Instant now);

    /**
     * 查询本人该条目是否存在（含已删除），用于重复删除幂等判断。
     *
     * @param tenantId 租户 ID
     * @param userId 当前用户 ID
     * @param id 收件箱条目 ID
     * @return 存在返回 1，否则 0
     */
    @Select("SELECT COUNT(*) FROM common_notify_inbox WHERE tenant_id = #{tenantId} "
            + "AND id = #{id} AND recipient_user_id = #{userId}")
    int countOwnRow(@Param("tenantId") long tenantId, @Param("userId") long userId, @Param("id") long id);

    /**
     * 本人的全部已读：仅更新未删除、未归档、未过期、消息未取消的未读条目。
     *
     * @param tenantId 租户 ID
     * @param userId 当前用户 ID
     * @param category 分类过滤，可为 null
     * @param now 当前时刻
     * @return 更新行数
     */
    @Update("<script>"
            + "UPDATE common_notify_inbox SET read_at = #{now}, update_time = #{now} "
            + "WHERE tenant_id = #{tenantId} AND recipient_user_id = #{userId} AND read_at IS NULL "
            + "AND deleted_at IS NULL AND archived_at IS NULL "
            + "AND EXISTS (SELECT 1 FROM common_notify_message m WHERE m.tenant_id = #{tenantId} "
            + "AND m.id = common_notify_inbox.message_id "
            + "AND (m.expire_at IS NULL OR m.expire_at &gt; #{now}) AND m.status &lt;&gt; 'CANCELLED' "
            + "<if test='category != null'> AND m.category = #{category} </if>)"
            + "</script>")
    int markAllRead(@Param("tenantId") long tenantId, @Param("userId") long userId,
                    @Param("category") String category, @Param("now") Instant now);

    /**
     * 统计本人站内信未读数（未读、未删除、未归档、未过期、消息未取消）。
     *
     * @param tenantId 租户 ID
     * @param userId 当前用户 ID
     * @param now 当前时刻
     * @return 未读数
     */
    @Select("SELECT COUNT(*) FROM common_notify_inbox i JOIN common_notify_message m "
            + "ON m.id = i.message_id AND m.tenant_id = i.tenant_id "
            + "WHERE i.tenant_id = #{tenantId} AND i.recipient_user_id = #{userId} "
            + "AND i.read_at IS NULL AND i.deleted_at IS NULL AND i.archived_at IS NULL "
            + "AND (m.expire_at IS NULL OR m.expire_at > #{now}) AND m.status <> 'CANCELLED'")
    long countUnread(@Param("tenantId") long tenantId, @Param("userId") long userId, @Param("now") Instant now);
}
