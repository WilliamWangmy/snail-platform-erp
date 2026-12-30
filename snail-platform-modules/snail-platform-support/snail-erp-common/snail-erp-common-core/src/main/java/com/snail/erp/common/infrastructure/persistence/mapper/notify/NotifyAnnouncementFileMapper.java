package com.snail.erp.common.infrastructure.persistence.mapper.notify;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyAnnouncementFilePo;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 公告附件关联 Mapper。
 */
@Mapper
public interface NotifyAnnouncementFileMapper extends BaseMapper<NotifyAnnouncementFilePo> {

    /**
     * 按排序号查询公告附件关联。
     *
     * @param tenantId 租户 ID
     * @param announcementId 公告 ID
     * @return 附件关联列表
     */
    @Select("SELECT * FROM common_notify_announcement_file WHERE tenant_id = #{tenantId} "
            + "AND announcement_id = #{announcementId} ORDER BY sort_order ASC, id ASC")
    List<NotifyAnnouncementFilePo> selectByAnnouncementId(@Param("tenantId") long tenantId,
                                                          @Param("announcementId") long announcementId);

    /**
     * 删除公告全部附件关联（整体替换时调用）。
     *
     * @param tenantId 租户 ID
     * @param announcementId 公告 ID
     * @return 删除行数
     */
    @Delete("DELETE FROM common_notify_announcement_file WHERE tenant_id = #{tenantId} "
            + "AND announcement_id = #{announcementId}")
    int deleteByAnnouncementId(@Param("tenantId") long tenantId, @Param("announcementId") long announcementId);
}
