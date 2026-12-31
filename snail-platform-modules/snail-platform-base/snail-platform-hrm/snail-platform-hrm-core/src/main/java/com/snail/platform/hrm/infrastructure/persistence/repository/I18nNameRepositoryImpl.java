package com.snail.platform.hrm.infrastructure.persistence.repository;

import com.snail.platform.hrm.application.domain.I18nNameData;
import com.snail.platform.hrm.application.repository.I18nNameRepository;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistence;
import com.snail.platform.hrm.infrastructure.persistence.mapper.common.I18nNameMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.common.I18nNamePo;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 多语言名称仓库实现。
 */
@Component
public class I18nNameRepositoryImpl implements I18nNameRepository {

    /** HRM 持久化入口。 */
    private final HrmPersistence persistence;

    /** 创建名称仓库实现。 */
    public I18nNameRepositoryImpl(HrmPersistence persistence) {
        this.persistence = persistence;
    }

    /** 获取名称 Mapper。 */
    private I18nNameMapper mapper() {
        return persistence.mapper(I18nNameMapper.class);
    }

    @Override
    public List<I18nNameData> findByResource(long tenantId, String resourceType, long resourceId) {
        return mapper().selectByResource(tenantId, resourceType, resourceId).stream()
                .map(HrmRepositoryConverter::toData).toList();
    }

    @Override
    public List<I18nNameData> findByResources(long tenantId, String resourceType, List<Long> resourceIds) {
        return mapper().selectByResources(tenantId, resourceType, resourceIds).stream()
                .map(HrmRepositoryConverter::toData).toList();
    }

    @Override
    public int updateName(long tenantId, long id, String name, long updaterId, Instant updateTime) {
        return mapper().updateName(tenantId, id, name, updaterId, updateTime, null);
    }

    @Override
    public I18nNameData insert(I18nNameData name) {
        I18nNamePo po = HrmRepositoryConverter.toPo(name);
        mapper().insert(po);
        return HrmRepositoryConverter.toData(po);
    }
}
