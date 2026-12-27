package com.snail.platform.iam.api.dto.auth;

/**
 * 登录回调响应；令牌摘要仅用于前端初始化，完整令牌由前端经标准 OIDC 流程持有。
 *
 * @param accountId 命中的账号 ID，未匹配账号时为空
 * @param displayName 命中的账号显示名，可空
 * @param forcePasswordChange true 表示 must_change_password=1，前端须跳转改密页
 * @param expiresIn access token 有效期（秒），未获取令牌时为空
 */
public record CallbackResponse(
        Long accountId,
        String displayName,
        boolean forcePasswordChange,
        Long expiresIn) {
}
