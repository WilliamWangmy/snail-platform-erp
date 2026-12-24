package com.snail.platform.framework.security.principal;

/**
 * 平台主体类型。
 *
 * <p>访问令牌声明 principal_type 只接受 user 与 client；system 仅用于
 * 应用显式配置并装配的无用户系统任务本地主体，不会出现在任何令牌中。</p>
 */
public enum PrincipalType {

    /** 登录用户主体；令牌必须携带 uid 与 display_name。 */
    USER("user"),

    /** 客户端主体；令牌不携带 uid 与 display_name，也不能生成审计操作者。 */
    CLIENT("client"),

    /** 系统任务本地主体；只能由显式身份作用域绑定，不来自令牌。 */
    SYSTEM("system");

    private final String code;

    PrincipalType(String code) {
        this.code = code;
    }

    /**
     * 获取令牌声明中的类型编码。
     *
     * @return 类型编码
     */
    public String code() {
        return code;
    }

    /**
     * 按令牌声明编码解析主体类型；令牌只接受 user 与 client，未知编码与 system 编码均拒绝。
     *
     * @param code 令牌声明编码
     * @return 主体类型
     * @throws IllegalArgumentException 编码不在 user/client 白名单内时抛出
     */
    public static PrincipalType fromClaim(String code) {
        if (USER.code.equals(code)) {
            return USER;
        }
        if (CLIENT.code.equals(code)) {
            return CLIENT;
        }
        // SYSTEM 只能由本地受信任系统主体管理器构造，不得来自任何令牌声明
        throw new IllegalArgumentException("principal_type claim must be user or client");
    }
}
