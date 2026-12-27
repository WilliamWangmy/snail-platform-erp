package com.snail.platform.iam.api.dto.password;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 本人改密请求；authenticated-self 接口（不声明权限码，校验令牌 uid 与目标账号一致）。
 *
 * @param oldPassword 旧密码明文，仅存在于请求体内，禁止落库落日志
 * @param newPassword 新密码明文，须满足强度与历史防复用策略
 */
public record PasswordChangeRequest(
        @NotBlank @Size(max = 128) String oldPassword,
        @NotBlank @Size(max = 128) String newPassword) {
}
