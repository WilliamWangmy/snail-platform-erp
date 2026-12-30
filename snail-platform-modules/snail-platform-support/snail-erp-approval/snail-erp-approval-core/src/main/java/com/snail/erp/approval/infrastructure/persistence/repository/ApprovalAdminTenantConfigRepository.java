package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalAdminTenantConfigMapper;
import com.snail.erp.approval.infrastructure.persistence.po.TenantConfigPo;
import org.springframework.stereotype.Component;

/**
 * 审批租户配置仓储；按租户主键读取、插入或更新配置。
 */
@Component
public class ApprovalAdminTenantConfigRepository {

    /** 租户配置 Mapper 代理。 */
    private final ApprovalAdminTenantConfigMapper mapper;

    public ApprovalAdminTenantConfigRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalAdminTenantConfigMapper.class);
    }

    /**
     * 按租户查询审批配置。
     *
     * @param tenantId 可信租户 ID
     * @return 配置或 null
     */
    public TenantConfigPo findByTenant(long tenantId) {
        return mapper.selectByTenant(tenantId);
    }

    /**
     * 新增租户审批配置。
     *
     * @param config 配置持久化对象
     * @return 插入行数
     */
    public int insert(TenantConfigPo config) {
        return mapper.insertConfig(config);
    }

    /**
     * 按租户更新审批配置全量字段。
     *
     * @param config 配置持久化对象
     * @return 更新行数
     */
    public int update(TenantConfigPo config) {
        return mapper.updateConfig(config);
    }
}
