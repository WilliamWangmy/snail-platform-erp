package com.snail.platform.iam.api.dto.datarule;

import com.snail.platform.iam.api.enums.DataScopeType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 数据权限规则创建/更新请求；principal_type 决定规则挂载在账号还是角色上（详细设计 §4.6）。
 *
 * @param version 乐观锁版本，创建时可空；更新（PATCH）必填，缺失返回 400，与当前版本不一致返回 409
 * @param principalType 主体类型（ACCOUNT/ROLE）
 * @param principalId 主体 ID（账号 ID 或角色 ID）
 * @param domain 业务域编码（如 sales、inventory）
 * @param resourceType 资源类型编码（如 order、invoice）
 * @param scopeType 范围类型，6 种之一
 * @param scopeIds 集合类范围（ORGANIZATIONS/CUSTOMERS）的 ID 集合，其余类型必须为空
 * @param priority 优先级，数值越小越优先
 */
public record DataRuleSaveRequest(
        Integer version,
        @NotBlank String principalType,
        @NotNull Long principalId,
        @NotBlank String domain,
        @NotBlank String resourceType,
        @NotNull DataScopeType scopeType,
        List<Long> scopeIds,
        @Min(0) Integer priority) {
}
