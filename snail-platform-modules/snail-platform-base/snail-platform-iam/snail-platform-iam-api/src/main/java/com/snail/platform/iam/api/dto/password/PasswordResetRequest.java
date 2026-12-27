package com.snail.platform.iam.api.dto.password;

import jakarta.validation.constraints.NotNull;

/**
 * 管理员重置密码请求；不设定最终密码，生成一次性临时密码并置强制改密标记（详细设计 §6.2）。
 *
 * @param version 凭据乐观锁版本，可空（凭据不存在时允许为空，将创建 PASSWORD 凭据）
 */
public record PasswordResetRequest(@NotNull Integer version) {
}
