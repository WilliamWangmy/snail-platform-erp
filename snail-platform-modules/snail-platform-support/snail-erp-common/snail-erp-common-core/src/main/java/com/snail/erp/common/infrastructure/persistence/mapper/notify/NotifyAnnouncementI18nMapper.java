package com.snail.erp.common.infrastructure.persistence.mapper.notify;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyAnnouncementI18nPo;
import java.util.Collection;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 公告多语言内容 Mapper。
 */
@Mapper
public interface NotifyAnnouncementI18nMapper extends BaseMapper<NotifyAnnouncementI18nPo> {

    /**
     * 查询公告全部语言内容。
     *
     * @param tenantId 租户 ID
     * @param announcementId 公告 ID
     * @return 语言内容列表
     */
    @Select("SELECT * FROM common_notify_announcement_i18n WHERE tenant_id = #{tenantId} "
            + "AND announcement_id = #{announcementId} ORDER BY locale ASC")
    List<NotifyAnnouncementI18nPo> selectByAnnouncementId(@Param("tenantId") long tenantId,
                                                          @Param("announcementId") long announcementId);

    /**
     * 批量查询多个公告的语言内容（列表页避免 N+1）。
     *
     * @param tenantId 租户 ID
     * @param announcementIds 公告 ID 集合，不能为空
     * @return 语言内容列表
     */
    @Select("<script>"
            + "SELECT * FROM common_notify_announcement_i18n WHERE tenant_id = #{tenantId} "
            + "AND announcement_id IN <foreach collection='announcementIds' item='id' open='(' separator=',' close=')'>"
            + "#{id}</foreach> ORDER BY announcement_id ASC, locale ASC"
            + "</script>")
    List<NotifyAnnouncementI18nPo> selectByAnnouncementIds(@Param("tenantId") long tenantId,
                                                           @Param("announcementIds") Collection<Long> announcementIds);

    /**
     * 删除某公告全部语言内容（草稿/定时公告整体替换时调用）。
     *
     * @param tenantId 租户 ID
     * @param announcementId 公告 ID
     * @return 删除行数
     */
    @Delete("DELETE FROM common_notify_announcement_i18n WHERE tenant_id = #{tenantId} "
            + "AND announcement_id = #{announcementId}")
    int deleteByAnnouncementId(@Param("tenantId") long tenantId, @Param("announcementId") long announcementId);
}
