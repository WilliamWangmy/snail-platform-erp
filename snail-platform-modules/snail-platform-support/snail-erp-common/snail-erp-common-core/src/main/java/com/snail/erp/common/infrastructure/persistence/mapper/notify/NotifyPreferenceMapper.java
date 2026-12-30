package com.snail.erp.common.infrastructure.persistence.mapper.notify;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyPreferencePo;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 用户通知偏好 Mapper。
 */
@Mapper
public interface NotifyPreferenceMapper extends BaseMapper<NotifyPreferencePo> {

    /**
     * 查询本人某分类偏好。
     *
     * @param tenantId 租户 ID
     * @param userId 用户 ID
     * @param category 分类
     * @return 偏好行或 null
     */
    @Select("SELECT * FROM common_notify_preference WHERE tenant_id = #{tenantId} "
            + "AND user_id = #{userId} AND category = #{category}")
    NotifyPreferencePo selectByUserAndCategory(@Param("tenantId") long tenantId, @Param("userId") long userId,
                                               @Param("category") String category);

    /**
     * 查询本人全部偏好。
     *
     * @param tenantId 租户 ID
     * @param userId 用户 ID
     * @return 偏好行列表
     */
    @Select("SELECT * FROM common_notify_preference WHERE tenant_id = #{tenantId} AND user_id = #{userId}")
    List<NotifyPreferencePo> selectByUser(@Param("tenantId") long tenantId, @Param("userId") long userId);

    /**
     * 查询某分类下关闭站内信的用户 ID 集合（用于发送时过滤收件人）。
     *
     * @param tenantId 租户 ID
     * @param category 分类
     * @return 关闭站内信的用户 ID 列表
     */
    @Select("SELECT user_id FROM common_notify_preference WHERE tenant_id = #{tenantId} "
            + "AND category = #{category} AND in_app_enabled = 0")
    List<Long> selectDisabledUserIds(@Param("tenantId") long tenantId, @Param("category") String category);
}
