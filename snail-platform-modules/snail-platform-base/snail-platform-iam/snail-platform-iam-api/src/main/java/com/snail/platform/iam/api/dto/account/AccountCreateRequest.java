package com.snail.platform.iam.api.dto.account;

import com.snail.platform.iam.api.enums.AccountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 手工开户请求；可选携带初始法人归属（详细设计 §6.1 时序 1）。
 *
 * @param username 登录名，4-64 位字母数字点下划线连字符，租户内唯一
 * @param displayName 显示名，1-64 字符
 * @param accountType 账号类型，默认 INTERNAL
 * @param employeeId HRM 员工逻辑引用，可空
 * @param employeeNo HRM 工号快照，可空
 * @param email 邮箱，可空
 * @param legalEntityId 初始法人归属，可空（创建后经账号-租户归属接口补充）
 */
public record AccountCreateRequest(
        @NotBlank @Size(min = 4, max = 64)
        @Pattern(regexp = "[A-Za-z0-9._-]+", message = "username allows letters, digits, dot, underscore, hyphen")
        String username,
        @NotBlank @Size(min = 1, max = 64) String displayName,
        @NotNull AccountType accountType,
        Long employeeId,
        @Size(max = 64) String employeeNo,
        @Size(max = 255) @jakarta.validation.constraints.Email String email,
        Long legalEntityId) {
}
