package com.snail.platform.iam.api.dto.auth;

/**
 * 登录回调响应；授权码交换与 ID Token 校验在服务端完成后签发平台令牌。
 *
 * @param accountId 命中的账号 ID，未匹配账号时为空
 * @param displayName 命中的账号显示名，可空
 * @param forcePasswordChange true 表示 must_change_password=1，前端须跳转改密页
 * @param expiresIn access token 有效期（秒）
 * @param accessToken 平台签发的访问令牌
 * @param tokenType 固定 Bearer
 */
public record CallbackResponse(
        Long accountId,
        String displayName,
        boolean forcePasswordChange,
        Long expiresIn,
        String accessToken,
        String tokenType) {
}
