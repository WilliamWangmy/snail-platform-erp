package com.snail.platform.iam.api.enums;

/**
 * 凭据类型；PASSWORD 必须携带密文信封，TOTP/EXTERNAL 可为空（详细设计 §4.2）。
 */
public enum CredentialType {

    /** 密码凭据：secret_cipher 与 secret_hash 必须成对出现。 */
    PASSWORD,
    /** 时间型一次性口令。 */
    TOTP,
    /** 外部身份凭据：认证委托给外部 IdP。 */
    EXTERNAL
}
