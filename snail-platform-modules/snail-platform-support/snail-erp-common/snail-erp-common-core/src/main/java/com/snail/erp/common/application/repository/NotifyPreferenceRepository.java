package com.snail.erp.common.application.repository;

import com.snail.erp.common.application.notify.model.NotifyPreferenceData;
import java.util.List;

/**
 * 用户通知偏好持久化仓库接口。
 */
public interface NotifyPreferenceRepository {

    /**
     * 按用户与分类查询偏好。
     *
     * @return 偏好数据，不存在时返回 null
     */
    NotifyPreferenceData selectByUserAndCategory(long tenantId, long userId, String category);

    /**
     * 查询用户全部偏好。
     *
     * @return 偏好列表
     */
    List<NotifyPreferenceData> selectByUser(long tenantId, long userId);

    /**
     * 查询关闭某分类站内通知的用户主键列表。
     *
     * @return 用户主键列表
     */
    List<Long> selectDisabledUserIds(long tenantId, String category);

    /**
     * 新增偏好并回填主键。
     *
     * @param data 偏好数据
     */
    void insertPreference(NotifyPreferenceData data);

    /**
     * 按主键更新偏好。
     *
     * @param data 偏好数据
     */
    void updatePreference(NotifyPreferenceData data);
}
