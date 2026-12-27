package com.snail.platform.iam.api.event;

import java.time.Instant;

/**
 * 数据权限规则变更事件载荷；订阅方据此失效本地缓存的规则装配结果。
 *
 * @param tenantId 租户 ID
 * @param domain 业务域编码
 * @param resourceType 资源类型编码
 * @param ruleId 规则 ID
 * @param version 变更后版本，单调递增
 * @param changedAt 变更时刻，UTC
 */
public record DataRuleChangedPayload(
        Long tenantId,
        String domain,
        String resourceType,
        Long ruleId,
        long version,
        Instant changedAt) {
}
