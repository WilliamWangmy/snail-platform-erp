package com.snail.platform.iam.api.dto.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 账号基础信息更新请求；不含密码与状态字段（状态变化走独立启停/解锁动作）。
 *
 * @param version 乐观锁版本
 * @param displayName 显示名，1-64 字符
 * @param locale 展示语言偏好（BCP 47），可空
 * @param timeZone 展示时区偏好，可空
 */
public record AccountUpdateRequest(
        @NotNull Integer version,
        @NotBlank @Size(min = 1, max = 64) String displayName,
        @Size(max = 35) String locale,
        @Size(max = 64) String timeZone) {
}
