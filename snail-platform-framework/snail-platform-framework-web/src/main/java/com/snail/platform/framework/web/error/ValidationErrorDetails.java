package com.snail.platform.framework.web.error;

import java.util.List;

/**
 * 参数校验失败的响应明细，作为 {@code ApiResponse.data} 中的 {@code errors[]} 数组。
 *
 * @param errors 字段级错误明细
 */
public record ValidationErrorDetails(List<FieldErrorItem> errors) {

    /**
     * 紧凑构造器：归一化为不可变列表并剔除 null 项。
     */
    public ValidationErrorDetails {
        errors = errors == null ? List.of() : errors.stream().filter(java.util.Objects::nonNull).toList();
    }
}
