package com.snail.platform.iam.api.dto.role;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 账号角色全量覆盖请求；PUT 语义，整体覆盖账号在当前租户的角色集合。
 *
 * @param version 账号乐观锁版本
 * @param roleIds 全量角色 ID 集合；空集表示清空账号角色（允许）
 */
public record AccountRolesRequest(
        @NotNull Integer version,
        @NotNull List<Long> roleIds) {
}
