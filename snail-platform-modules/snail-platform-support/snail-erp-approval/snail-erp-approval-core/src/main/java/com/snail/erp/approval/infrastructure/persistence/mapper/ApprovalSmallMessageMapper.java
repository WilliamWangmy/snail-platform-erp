package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalMessageCcItemRow;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalMessageNotificationRow;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 抄送与站内消息持久层：所有读写均显式限定租户与用户。 */
@Mapper
public interface ApprovalSmallMessageMapper {

    /** 统计用户抄送数量。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("<script>"
            + "SELECT COUNT(*) FROM erp_approval_cc c WHERE c.tenant_id = #{tenantId} AND c.user_id = #{userId}"
            + "<if test='unreadOnly'> AND c.read_at IS NULL</if>"
            + "</script>")
    Long countCc(@Param("tenantId") long tenantId, @Param("userId") String userId,
                 @Param("unreadOnly") boolean unreadOnly);

    /** 分页查询用户抄送（关联实例展示字段），按抄送时间倒序。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("<script>"
            + "SELECT c.id, c.instance_id, c.user_id, c.user_name, c.node_key, c.read_at, c.created_at, "
            + "i.business_type, i.business_key, i.business_title, i.status AS instance_status "
            + "FROM erp_approval_cc c JOIN erp_approval_instance i ON i.id = c.instance_id AND i.tenant_id = c.tenant_id "
            + "WHERE c.tenant_id = #{tenantId} AND c.user_id = #{userId}"
            + "<if test='unreadOnly'> AND c.read_at IS NULL</if> "
            + "ORDER BY c.created_at DESC LIMIT #{limit} OFFSET #{offset}"
            + "</script>")
    List<ApprovalMessageCcItemRow> selectCcPage(@Param("tenantId") long tenantId, @Param("userId") String userId,
                                                @Param("unreadOnly") boolean unreadOnly,
                                                @Param("limit") int limit, @Param("offset") long offset);

    /** 标记单条抄送已读（已读时间幂等保留首次值）。 */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_cc SET read_at = COALESCE(read_at, #{now}) "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND user_id = #{userId}")
    int markCcRead(@Param("id") long id, @Param("tenantId") long tenantId,
                   @Param("userId") String userId, @Param("now") LocalDateTime now);

    /** 统计用户站内通知数量。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("<script>"
            + "SELECT COUNT(*) FROM erp_approval_notification WHERE tenant_id = #{tenantId} AND user_id = #{userId}"
            + "<if test='unreadOnly'> AND read_at IS NULL</if>"
            + "</script>")
    Long countNotification(@Param("tenantId") long tenantId, @Param("userId") String userId,
                           @Param("unreadOnly") boolean unreadOnly);

    /** 分页查询用户站内通知，按创建时间倒序。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("<script>"
            + "SELECT id, channel, type, title, content, ref_type, ref_id, read_at, status, sent_at, created_at "
            + "FROM erp_approval_notification WHERE tenant_id = #{tenantId} AND user_id = #{userId}"
            + "<if test='unreadOnly'> AND read_at IS NULL</if> "
            + "ORDER BY created_at DESC LIMIT #{limit} OFFSET #{offset}"
            + "</script>")
    List<ApprovalMessageNotificationRow> selectNotificationPage(@Param("tenantId") long tenantId,
                                                                @Param("userId") String userId,
                                                                @Param("unreadOnly") boolean unreadOnly,
                                                                @Param("limit") int limit, @Param("offset") long offset);

    /** 标记单条通知已读（已读时间幂等保留首次值）。 */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_notification SET read_at = COALESCE(read_at, #{now}) "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND user_id = #{userId}")
    int markNotificationRead(@Param("id") long id, @Param("tenantId") long tenantId,
                             @Param("userId") String userId, @Param("now") LocalDateTime now);

    /** 标记用户全部未读通知已读。 */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_notification SET read_at = #{now} "
            + "WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND read_at IS NULL")
    int markAllNotificationsRead(@Param("tenantId") long tenantId, @Param("userId") String userId,
                                 @Param("now") LocalDateTime now);

    /** 标记用户全部未读抄送已读。 */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_cc SET read_at = #{now} "
            + "WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND read_at IS NULL")
    int markAllCcRead(@Param("tenantId") long tenantId, @Param("userId") String userId,
                      @Param("now") LocalDateTime now);

    /** 统计用户未读通知数量。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_notification "
            + "WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND read_at IS NULL")
    Long countUnreadNotifications(@Param("tenantId") long tenantId, @Param("userId") String userId);

    /** 统计用户未读抄送数量。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_cc "
            + "WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND read_at IS NULL")
    Long countUnreadCc(@Param("tenantId") long tenantId, @Param("userId") String userId);
}
