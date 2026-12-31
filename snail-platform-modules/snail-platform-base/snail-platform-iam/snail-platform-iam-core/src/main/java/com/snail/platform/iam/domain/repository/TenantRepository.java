package com.snail.platform.iam.domain.repository;

import com.snail.platform.iam.domain.model.TenantData;
import java.time.Instant;
import java.util.List;

/**
 * TenantRepository 领域仓库端口（实现位于基础设施持久层）。
 * 租户持久化仓库：封装租户表读写与 PO → 领域数据转换，向业务层屏蔽 Mapper 与 Wrapper。
 */
public interface TenantRepository {

    public TenantData findById(long id);

    public TenantData findByCode(String code);

    public TenantData findUndeletedByCode(String code);

    public List<TenantData> listAll();

    public List<TenantData> listEnabled();

    public TenantData createDefault(String code, String name, Long defaultLegalEntityId);

    public TenantData bindDefaultLegalEntityIfAbsent(long tenantId, Long defaultLegalEntityId);

    public int updateLoginPolicy(long id, int version, int localLoginEnabled, Long updaterId, Instant updateTime);

}
