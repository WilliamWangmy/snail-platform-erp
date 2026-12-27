package com.snail.platform.iam.api.event;

import java.time.Instant;

/**
 * 外部身份绑定/解绑事件载荷；用于安全审计与治理复核。
 *
 * @param accountId 账号 ID
 * @param providerCode 身份提供方编码
 * @param linked true=绑定，false=解绑
 * @param occurredAt 发生时刻，UTC
 */
public record IdentityLinkPayload(
        Long accountId,
        String providerCode,
        boolean linked,
        Instant occurredAt) {
}
