package com.snail.platform.iam.api.error;

import com.snail.platform.framework.core.error.ErrorCode;

/**
 * IAM 稳定错误码契约；消息键与错误码一致，文案由 i18n/iam/messages 资源按 Locale 解析。
 *
 * <p>HTTP 映射遵循详细设计 §7.5；签发侧系统错误（权限超限）不对客户端承诺可恢复性。</p>
 */
public enum IamErrorCode implements ErrorCode {

    /** 请求参数格式、长度、必填或枚举值非法。 */
    REQUEST_INVALID("iam.request.invalid", 400),
    /** 账号不存在或跨租户不可见。 */
    ACCOUNT_NOT_FOUND("iam.account.not-found", 404),
    /** 角色不存在或跨租户不可见。 */
    ROLE_NOT_FOUND("iam.role.not-found", 404),
    /** 登录名 / keycloak_sub / 员工映射租户内重复。 */
    ACCOUNT_DUPLICATE("iam.account.duplicate", 409),
    /** 账号已停用或未激活，拒绝签发业务令牌。 */
    ACCOUNT_DISABLED("iam.account.disabled", 403),
    /** 账号处于锁定窗口内，拒绝认证。 */
    ACCOUNT_LOCKED("iam.account.locked", 403),
    /** 账号待激活（首次改密未完成），不能凭密码直接登录。 */
    ACCOUNT_PENDING_ACTIVATION("iam.account.pending-activation", 403),
    /** 登录功能总开关关闭，端点不对外暴露。 */
    LOGIN_DISABLED("iam.login.disabled", 404),
    /** 目标租户未启用账号密码本地登录。 */
    LOGIN_METHOD_DISABLED("iam.login.method-disabled", 403),
    /** 登录名跨租户重名，须携 tenantCode 消歧后重试。 */
    TENANT_SELECTION_REQUIRED("iam.login.tenant-selection-required", 409),
    /** 菜单不存在或已删除。 */
    MENU_NOT_FOUND("iam.menu.not-found", 404),
    /** 菜单编码平台内重复。 */
    MENU_CODE_DUPLICATE("iam.menu.code-duplicate", 409),
    /** 菜单存在未删除子节点或仍被角色授权引用，禁止删除。 */
    MENU_HAS_CHILDREN("iam.menu.has-children", 409),
    /** 菜单父节点变更形成环。 */
    MENU_CYCLIC_PARENT("iam.menu.cyclic-parent", 409),
    /** 平台令牌签发组件不可用；签发侧系统错误，须告警。 */
    TOKEN_ISSUE_FAILED("iam.token.issue-failed", 500),
    /** 密码不满足长度 / 复杂度 / 租户字典策略。 */
    PASSWORD_WEAK("iam.password.weak", 400),
    /** 新密码命中最近历史摘要，禁止复用。 */
    PASSWORD_REUSED("iam.password.reused", 400),
    /** 强制改密未完成，拒绝业务访问。 */
    PASSWORD_CHANGE_REQUIRED("iam.password.change-required", 403),
    /** 旧密码错误或凭据已失效。 */
    CREDENTIAL_INVALID("iam.credential.invalid", 401),
    /** 凭据或历史摘要计算组件不可用。 */
    CRYPTO_UNAVAILABLE("iam.crypto.unavailable", 503),
    /** 权限码重复注册。 */
    PERMISSION_CODE_DUPLICATE("iam.permission.code-duplicate", 409),
    /** 权限码格式非法或不在全域目录内。 */
    PERMISSION_CODE_INVALID("iam.permission.code-invalid", 400),
    /** 权限码超出令牌上限；签发侧系统错误，拒绝签发并告警。 */
    PERMISSION_BUDGET_EXCEEDED("iam.permission.budget-exceeded", 500),
    /** 数据权限规则同优先级冲突。 */
    DATA_RULE_CONFLICT("iam.data-rule.conflict", 409),
    /** 数据权限范围类型不匹配或 scope_ids 非法。 */
    DATA_RULE_INVALID("iam.data-rule.invalid", 400),
    /** 数据权限规则不存在。 */
    DATA_RULE_NOT_FOUND("iam.data-rule.not-found", 404),
    /** 租户未启用该 SSO 登录方式或绑定已停用。 */
    SSO_PROVIDER_DISABLED("iam.sso.provider-disabled", 403),
    /** SSO 提供方不存在。 */
    SSO_PROVIDER_NOT_FOUND("iam.sso.provider-not-found", 404),
    /** PKCE 会话引用、state/nonce 校验失败或已过期复用。 */
    SSO_INVALID_STATE("iam.sso.invalid-state", 401),
    /** 外部身份已绑定其他账号。 */
    IDENTITY_ALREADY_LINKED("iam.identity.already-linked", 409),
    /** 尝试解绑账号最后一个有效登录凭据。 */
    IDENTITY_LAST_CREDENTIAL("iam.identity.last-credential", 409),
    /** 会话不存在或已结束。 */
    SESSION_NOT_FOUND("iam.session.not-found", 404),
    /** 客户端未注册或回调地址不在精确白名单内。 */
    CLIENT_NOT_REGISTERED("iam.client.not-registered", 400),
    /** SSO 授权码交换失败或上游令牌端点不可用。 */
    SSO_TOKEN_EXCHANGE_FAILED("iam.sso.token-exchange-failed", 502),
    /** OIDC ID Token 签名、声明或 nonce 校验失败。 */
    SSO_ID_TOKEN_INVALID("iam.sso.id-token-invalid", 401),
    /** 同一外部身份匹配到多个租户账号，拒绝自动登录。 */
    SSO_ACCOUNT_AMBIGUOUS("iam.sso.account-ambiguous", 409),
    /** 乐观锁版本冲突。 */
    VERSION_CONFLICT("iam.version.conflict", 409),
    /** 相同幂等键被用于不同业务目标。 */
    IDEMPOTENCY_REPLAY_MISMATCH("iam.idempotency.replay-mismatch", 409);

    /** 稳定错误码字符串。 */
    private final String code;
    /** 默认 HTTP 状态码。 */
    private final int httpStatus;

    /**
     * 构造错误码枚举项。
     *
     * @param code 稳定错误码，同时作为 i18n 消息 key
     * @param httpStatus 默认 HTTP 状态码
     */
    IamErrorCode(String code, int httpStatus) {
        this.code = code;
        this.httpStatus = httpStatus;
    }

    /**
     * 返回稳定错误码，同时作为消息资源 key。
     *
     * @return 错误码
     */
    @Override
    public String code() {
        return code;
    }

    /**
     * 返回国际化消息 key，与错误码保持一致。
     *
     * @return 消息 key
     */
    @Override
    public String messageKey() {
        return code;
    }

    /**
     * 返回默认 HTTP 状态码。
     *
     * @return HTTP 状态码
     */
    @Override
    public int defaultHttpStatus() {
        return httpStatus;
    }
}
