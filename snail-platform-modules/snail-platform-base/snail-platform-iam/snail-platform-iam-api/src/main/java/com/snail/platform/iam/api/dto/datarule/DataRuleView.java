package com.snail.platform.iam.api.dto.datarule;

import com.snail.platform.iam.api.enums.DataScopeType;
import java.time.Instant;
import java.util.List;

/**
 * 数据权限规则视图；scopeIds 仅集合类范围携带。
 *
 * @param id 规则 ID
 * @param tenantId 租户 ID
 * @param principalType 主体类型（ACCOUNT/ROLE）
 * @param principalId 主体 ID
 * @param domain 业务域编码
 * @param resourceType 资源类型编码
 * @param scopeType 范围类型
 * @param scopeIds 集合类范围 ID 集合，其余类型为空
 * @param priority 优先级，数值越小越优先
 * @param status 状态（ENABLED/DISABLED）
 * @param version 乐观锁版本
 * @param updateTime 最后更新时间，UTC
 */
public record DataRuleView(
        Long id,
        Long tenantId,
        String principalType,
        Long principalId,
        String domain,
        String resourceType,
        DataScopeType scopeType,
        List<Long> scopeIds,
        Integer priority,
        String status,
        Integer version,
        Instant updateTime) {
}
