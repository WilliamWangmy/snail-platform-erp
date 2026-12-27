package com.snail.platform.iam.api.dto.auth;

/**
 * 账号密码登录响应；令牌为平台自签 RS256 JWT，契约与 OIDC 令牌一致。
 *
 * @param accessToken 平台签发的 JWT
 * @param tokenType 固定 Bearer
 * @param expiresIn 令牌有效期（秒）；强改密受限令牌为 300
 * @param mustChangePassword true 表示 must_change_password=1，前端须跳转改密页
 * @param account 账号摘要，不含凭据与权限码清单
 */
public record LoginResponse(
        String accessToken,
        String tokenType,
        int expiresIn,
        boolean mustChangePassword,
        AccountSummary account) {

    /**
     * 登录账号摘要；权限码清单经 /auth/me 获取，避免登录响应膨胀。
     *
     * @param id 账号 ID
     * @param username 登录名
     * @param displayName 显示名
     */
    public record AccountSummary(long id, String username, String displayName) {
    }

    /**
     * 便捷构造：tokenType 固定 Bearer。
     *
     * @param accessToken JWT
     * @param expiresIn 有效期（秒）
     * @param mustChangePassword 是否须强制改密
     * @param account 账号摘要
     * @return 登录响应
     */
    public static LoginResponse bearer(String accessToken, int expiresIn, boolean mustChangePassword,
                                       AccountSummary account) {
        return new LoginResponse(accessToken, "Bearer", expiresIn, mustChangePassword, account);
    }

    /**
     * 组装账号摘要。
     *
     * @param id 账号 ID
     * @param username 登录名
     * @param displayName 显示名
     * @return 账号摘要
     */
    public static AccountSummary summary(long id, String username, String displayName) {
        return new AccountSummary(id, username, displayName);
    }
}
