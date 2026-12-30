package com.snail.erp.common.infrastructure.persistence.mapper.notify;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyAnnouncementTargetPo;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 公告显式受众 Mapper。
 */
@Mapper
public interface NotifyAnnouncementTargetMapper extends BaseMapper<NotifyAnnouncementTargetPo> {

    /**
     * 查询公告的目标用户 ID 列表。
     *
     * @param tenantId 租户 ID
     * @param announcementId 公告 ID
     * @return 用户 ID 列表
     */
    @Select("SELECT user_id FROM common_notify_announcement_target WHERE tenant_id = #{tenantId} "
            + "AND announcement_id = #{announcementId} ORDER BY id ASC")
    List<Long> selectUserIds(@Param("tenantId") long tenantId, @Param("announcementId") long announcementId);

    /**
     * 统计公告目标用户数。
     *
     * @param tenantId 租户 ID
     * @param announcementId 公告 ID
     * @return 目标用户数
     */
    @Select("SELECT COUNT(*) FROM common_notify_announcement_target WHERE tenant_id = #{tenantId} "
            + "AND announcement_id = #{announcementId}")
    long countByAnnouncementId(@Param("tenantId") long tenantId, @Param("announcementId") long announcementId);

    /**
     * 删除公告全部受众目标（整体替换时调用）。
     *
     * @param tenantId 租户 ID
     * @param announcementId 公告 ID
     * @return 删除行数
     */
    @Delete("DELETE FROM common_notify_announcement_target WHERE tenant_id = #{tenantId} "
            + "AND announcement_id = #{announcementId}")
    int deleteByAnnouncementId(@Param("tenantId") long tenantId, @Param("announcementId") long announcementId);
}
