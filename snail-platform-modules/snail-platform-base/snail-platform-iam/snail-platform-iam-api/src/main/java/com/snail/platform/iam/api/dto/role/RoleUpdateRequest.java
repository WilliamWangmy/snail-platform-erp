package com.snail.platform.iam.api.dto.role;

import com.snail.platform.iam.api.enums.DataScopeType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 角色更新请求；角色编码创建后不可变。
 *
 * @param version 乐观锁版本
 * @param name 显示名，1-64 字符
 * @param dataScopeDefault 默认数据范围类型
 */
public record RoleUpdateRequest(
        @NotNull Integer version,
        @NotBlank @Size(min = 1, max = 64) String name,
        @NotNull DataScopeType dataScopeDefault) {
}
