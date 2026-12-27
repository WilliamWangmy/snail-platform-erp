package com.snail.platform.iam.api.event;

/**
 * IAM 领域事件类型目录；命名遵循 snail.iam.&lt;aggregate&gt;.&lt;event&gt;.v&lt;major&gt;。
 *
 * <p>载荷为 iam-api 稳定契约，仅含 ID、状态码、时间戳与必要摘要；
 * 禁止密码、密文、令牌、密钥与敏感资料（详细设计 §8.1）。</p>
 */
public final class IamEventTypes {

    /** 账号创建成功。 */
    public static final String ACCOUNT_CREATED = "snail.iam.account.created.v1";
    /** 账号启停用 / 锁定 / 解锁状态变化。 */
    public static final String ACCOUNT_STATUS_CHANGED = "snail.iam.account.status-changed.v1";
    /** 用户改密或管理员重置成功。 */
    public static final String PASSWORD_CHANGED = "snail.iam.password.changed.v1";
    /** 角色权限、账号角色或权限码注册变化。 */
    public static final String PERMISSION_CHANGED = "snail.iam.permission.changed.v1";
    /** 数据权限规则变更。 */
    public static final String DATA_RULE_CHANGED = "snail.iam.data-rule.changed.v1";
    /** 管理员强制下线或 SSO 登出。 */
    public static final String SESSION_REVOKED = "snail.iam.session.revoked.v1";
    /** 外部身份绑定或解绑。 */
    public static final String IDENTITY_LINKED = "snail.iam.identity.linked.v1";

    /** 事件事件版本；载荷破坏性变更时升级主版本并新增 .v2 类型。 */
    public static final int VERSION = 1;

    /** 常量类禁止实例化。 */
    private IamEventTypes() {
    }
}
