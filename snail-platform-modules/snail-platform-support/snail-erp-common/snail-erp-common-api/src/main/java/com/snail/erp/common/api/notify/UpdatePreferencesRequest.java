package com.snail.erp.common.api.notify;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/**
 * 更新当前用户通知偏好请求，逐项 upsert。
 *
 * @param items 偏好项列表
 */
public record UpdatePreferencesRequest(
        @NotEmpty @Valid List<PreferenceItemRequest> items) {
}
