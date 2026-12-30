package com.snail.erp.common.infrastructure.persistence.mapper.notify;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyAnnouncementReadPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 公告已读 Mapper。
 */
@Mapper
public interface NotifyAnnouncementReadMapper extends BaseMapper<NotifyAnnouncementReadPo> {

    /**
     * 查询用户对某公告的已读记录。
     *
     * @param tenantId 租户 ID
     * @param announcementId 公告 ID
     * @param userId 用户 ID
     * @return 已读记录或 null
     */
    @Select("SELECT * FROM common_notify_announcement_read WHERE tenant_id = #{tenantId} "
            + "AND announcement_id = #{announcementId} AND user_id = #{userId}")
    NotifyAnnouncementReadPo selectByAnnouncementAndUser(@Param("tenantId") long tenantId,
                                                         @Param("announcementId") long announcementId,
                                                         @Param("userId") long userId);

    /**
     * 统计公告已读记录数。
     *
     * @param tenantId 租户 ID
     * @param announcementId 公告 ID
     * @return 已读记录数
     */
    @Select("SELECT COUNT(*) FROM common_notify_announcement_read WHERE tenant_id = #{tenantId} "
            + "AND announcement_id = #{announcementId}")
    long countByAnnouncementId(@Param("tenantId") long tenantId, @Param("announcementId") long announcementId);
}
