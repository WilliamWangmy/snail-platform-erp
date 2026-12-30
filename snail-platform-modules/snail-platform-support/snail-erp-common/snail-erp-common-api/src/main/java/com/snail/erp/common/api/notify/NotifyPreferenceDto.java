package com.snail.erp.common.api.notify;

/**
 * 用户通知偏好视图；无记录时默认开启。
 *
 * @param category 通知分类
 * @param inAppEnabled 是否接收站内信
 * @param mandatory 是否强制开启（SYSTEM/SECURITY）
 */
public record NotifyPreferenceDto(String category, boolean inAppEnabled, boolean mandatory) {
}
