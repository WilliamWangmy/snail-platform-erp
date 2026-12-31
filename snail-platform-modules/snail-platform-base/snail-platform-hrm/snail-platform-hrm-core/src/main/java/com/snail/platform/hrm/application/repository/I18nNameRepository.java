package com.snail.platform.hrm.application.repository;

import com.snail.platform.hrm.application.domain.I18nNameData;
import java.time.Instant;
import java.util.List;

/**
 * 多语言名称仓库端口。
 */
public interface I18nNameRepository {

    /** 查询单个资源的全部名称行。 */
    List<I18nNameData> findByResource(long tenantId, String resourceType, long resourceId);

    /** 按资源集合批量查询名称行。 */
    List<I18nNameData> findByResources(long tenantId, String resourceType, List<Long> resourceIds);

    /** 更新名称文本与审计字段。 */
    int updateName(long tenantId, long id, String name, long updaterId, Instant updateTime);

    /** 新增名称行并返回含自增 ID 与审计字段的数据。 */
    I18nNameData insert(I18nNameData name);
}
