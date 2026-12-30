package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalAdminRemoteServiceMapper;
import com.snail.erp.approval.infrastructure.persistence.po.RemoteServicePo;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 审批远程服务注册仓储；封装租户内远程服务查询与增删改。
 */
@Component
public class ApprovalAdminRemoteServiceRepository {

    /** 远程服务 Mapper 代理。 */
    private final ApprovalAdminRemoteServiceMapper mapper;

    public ApprovalAdminRemoteServiceRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalAdminRemoteServiceMapper.class);
    }

    /**
     * 查询租户已注册的远程服务。
     *
     * @param tenantId 可信租户 ID
     * @return 远程服务行列表，键保持旧接口 snake_case
     */
    public List<Map<String, Object>> list(long tenantId) {
        List<RemoteServicePo> rows = mapper.selectByTenant(tenantId);
        List<Map<String, Object>> items = new ArrayList<>(rows.size());
        for (RemoteServicePo row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("service_key", row.serviceKey);
            item.put("name", row.name);
            item.put("base_url", row.baseUrl);
            item.put("auth_type", row.authType);
            item.put("secret_ref", row.secretRef);
            item.put("timeout_ms", row.timeoutMs);
            item.put("enabled", row.enabled);
            item.put("created_at", row.createdAt);
            item.put("updated_at", row.updatedAt);
            items.add(item);
        }
        return items;
    }

    /**
     * 按主键与租户更新远程服务注册信息。
     *
     * @param service 含主键与可信租户的远程服务
     * @return 更新行数
     */
    public int update(RemoteServicePo service) {
        return mapper.updateByTenant(service);
    }

    /**
     * 新增远程服务注册信息。
     *
     * @param service 远程服务持久化对象
     * @return 插入行数
     */
    public int insert(RemoteServicePo service) {
        return mapper.insertService(service);
    }

    /**
     * 按主键与租户删除远程服务注册信息。
     *
     * @param tenantId 可信租户 ID
     * @param id 远程服务主键
     * @return 删除行数
     */
    public int delete(long tenantId, long id) {
        return mapper.deleteByTenant(tenantId, id);
    }
}
