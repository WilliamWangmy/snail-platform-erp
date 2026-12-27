package com.snail.platform.iam.api.dto.auth;

import java.util.List;

/**
 * 当前主体视图；/auth/me 返回，不包含凭据信息。
 *
 * @param accountId 账号 ID
 * @param username 登录名
 * @param displayName 显示名
 * @param tenantId 当前租户 ID
 * @param legalEntityId 当前法人 ID
 * @param locale 展示语言偏好
 * @param timeZone 展示时区偏好
 * @param permissions 当前令牌携带的权限码（精确匹配集合）
 * @param forcePasswordChange true 表示须先完成强制改密
 * @param capabilityFlags 能力开关清单（P0 固定为空集，供 BFF/前端对齐）
 */
public record MeView(
        Long accountId,
        String username,
        String displayName,
        Long tenantId,
        Long legalEntityId,
        String locale,
        String timeZone,
        List<String> permissions,
        boolean forcePasswordChange,
        List<String> capabilityFlags) {
}
