package com.snail.erp.common.api.notify;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * 单项偏好修改请求。
 *
 * @param category 通知分类
 * @param inAppEnabled 是否接收站内信
 */
public record PreferenceItemRequest(
        @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{0,31}$") String category,
        @NotNull Boolean inAppEnabled) {
}
