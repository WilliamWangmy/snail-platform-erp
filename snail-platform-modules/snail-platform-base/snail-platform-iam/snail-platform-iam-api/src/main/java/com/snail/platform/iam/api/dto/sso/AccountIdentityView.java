package com.snail.platform.iam.api.dto.sso;

import java.time.Instant;

/**
 * 本人外部身份绑定视图。
 *
 * @param providerCode 身份提供方编码
 * @param externalSub 外部身份唯一标识
 * @param externalUsername 外部登录名快照，可空
 * @param externalEmail 外部邮箱快照，可空
 * @param externalDisplayName 外部显示名快照，可空
 * @param linkSource 绑定来源（MANUAL/ADMIN_LINK/AUTO_FIRST_LOGIN/SCIM）
 * @param status 绑定状态（ACTIVE/REVOKED）
 * @param linkedAt 绑定时间，UTC
 * @param lastLoginAt 最近一次经该身份登录时间，UTC，可空
 */
public record AccountIdentityView(
        String providerCode,
        String externalSub,
        String externalUsername,
        String externalEmail,
        String externalDisplayName,
        String linkSource,
        String status,
        Instant linkedAt,
        Instant lastLoginAt) {
}
