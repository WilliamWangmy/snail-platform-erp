package com.snail.platform.hrm.api.dto.organization;

import com.snail.platform.hrm.api.enums.organization.OrganizationType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Map;

/**
 * 新建组织请求；code 在服务端规范化并校验格式，names 按受支持 Locale 校验。
 *
 * @param code 组织编码，创建后不可变
 * @param names 官方名称映射（locale → name），创建时至少一项
 * @param orgType 组织类型
 * @param parentId 上级组织 ID，可为空表示根节点
 * @param sortOrder 同级排序号，默认 0
 */
public record OrganizationCreateRequest(
        @NotBlank(message = "{hrm.request.invalid}") @Size(max = 64, message = "{hrm.request.invalid}") String code,
        @NotEmpty(message = "{hrm.request.invalid}") Map<String, String> names,
        @NotNull(message = "{hrm.request.invalid}") OrganizationType orgType,
        @Positive(message = "{hrm.request.invalid}") Long parentId,
        @Min(value = 0, message = "{hrm.request.invalid}") Integer sortOrder) {
}
