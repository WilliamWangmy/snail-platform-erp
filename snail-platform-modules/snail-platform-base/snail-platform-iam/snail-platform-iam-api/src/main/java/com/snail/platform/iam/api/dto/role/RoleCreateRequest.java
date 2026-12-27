package com.snail.platform.iam.api.dto.role;

import com.snail.platform.iam.api.enums.DataScopeType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 角色创建请求；角色名不是权限码，不产生任何隐式放行。
 *
 * @param code 角色编码，2-64 位大写字母数字下划线，租户内唯一
 * @param name 显示名，1-64 字符
 * @param dataScopeDefault 默认数据范围类型
 */
public record RoleCreateRequest(
        @NotBlank @Size(min = 2, max = 64)
        @Pattern(regexp = "[A-Z0-9_]+", message = "role code allows uppercase letters, digits, underscore")
        String code,
        @NotBlank @Size(min = 1, max = 64) String name,
        @NotNull DataScopeType dataScopeDefault) {
}
