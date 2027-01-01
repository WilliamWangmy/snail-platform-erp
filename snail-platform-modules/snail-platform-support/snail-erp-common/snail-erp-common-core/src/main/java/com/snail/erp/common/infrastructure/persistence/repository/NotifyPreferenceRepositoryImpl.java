package com.snail.erp.common.infrastructure.persistence.repository;

import com.snail.erp.common.application.notify.model.NotifyPreferenceData;
import com.snail.erp.common.application.repository.NotifyPreferenceRepository;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyPreferenceMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyPreferencePo;
import com.snail.erp.common.config.CommonPersistence;
import java.util.List;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Repository;

/**
 * 用户通知偏好持久化仓库实现：基于 MyBatis-Plus Mapper 完成偏好读写与 PO 转换。
 */
@Repository
public class NotifyPreferenceRepositoryImpl implements NotifyPreferenceRepository {

    /** 用户通知偏好 Mapper。 */
    private final NotifyPreferenceMapper preferenceMapper;

    /**
     * 创建偏好仓库实现。
     *
     * @param persistence common 模块持久化门面
     */
    public NotifyPreferenceRepositoryImpl(CommonPersistence persistence) {
        this.preferenceMapper = persistence.mapper(NotifyPreferenceMapper.class);
    }

    @Override
    public NotifyPreferenceData selectByUserAndCategory(long tenantId, long userId, String category) {
        return toData(preferenceMapper.selectByUserAndCategory(tenantId, userId, category));
    }

    @Override
    public List<NotifyPreferenceData> selectByUser(long tenantId, long userId) {
        return preferenceMapper.selectByUser(tenantId, userId).stream()
                .map(NotifyPreferenceRepositoryImpl::toData).toList();
    }

    @Override
    public List<Long> selectDisabledUserIds(long tenantId, String category) {
        return preferenceMapper.selectDisabledUserIds(tenantId, category);
    }

    @Override
    public void insertPreference(NotifyPreferenceData data) {
        NotifyPreferencePo po = new NotifyPreferencePo();
        BeanUtils.copyProperties(data, po);
        preferenceMapper.insert(po);
        data.id = po.id;
    }

    @Override
    public void updatePreference(NotifyPreferenceData data) {
        NotifyPreferencePo po = new NotifyPreferencePo();
        BeanUtils.copyProperties(data, po);
        preferenceMapper.updateById(po);
    }

    /**
     * 偏好 PO 转应用数据。
     */
    private static NotifyPreferenceData toData(NotifyPreferencePo po) {
        if (po == null) {
            return null;
        }
        NotifyPreferenceData data = new NotifyPreferenceData();
        BeanUtils.copyProperties(po, data);
        return data;
    }
}
