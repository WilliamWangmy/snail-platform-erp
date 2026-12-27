package com.snail.platform.iam.api.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 账号密码登录请求；permit-path 端点，tenantCode 缺省时由服务端按用户名消歧。
 *
 * @param username 登录名，租户内唯一、跨租户可重名
 * @param password 登录密码明文，仅存在于本次请求与凭据比对内存中
 * @param tenantCode 目标租户编码，可选；跨租户重名消歧后由前端携此字段重试
 */
public record LoginRequest(
        @NotBlank @Size(max = 128) String username,
        @NotBlank @Size(max = 128) String password,
        @Size(max = 64) String tenantCode) {
}
