package com.snail.erp.common.api.notify;

/**
 * 全部已读响应。
 *
 * @param updatedCount 本次被标记为已读的条目数
 */
public record ReadAllResponse(int updatedCount) {
}
