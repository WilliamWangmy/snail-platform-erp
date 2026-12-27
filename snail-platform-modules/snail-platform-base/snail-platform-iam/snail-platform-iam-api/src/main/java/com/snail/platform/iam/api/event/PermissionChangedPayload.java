package com.snail.platform.iam.api.event;

import java.time.Instant;
import java.util.List;

/**
 * 权限变更事件载荷；订阅方（网关/BFF/前端）按 claim-refresh-window-seconds 提示刷新令牌。
 *
 * @param tenantId 租户 ID
 * @param affectedAccountIds 受影响的账号 ID 列表，去重升序
 * @param version 变更后权限目录版本，单调递增
 * @param changedAt 变更时刻，UTC
 */
public record PermissionChangedPayload(
        Long tenantId,
        List<Long> affectedAccountIds,
        long version,
        Instant changedAt) {
}
