package com.snail.erp.common.api.dto;

import java.util.List;

/**
 * 游标分页结果，nextCursor 为不透明游标；hasMore 为 true 时客户端应带上 nextCursor 继续查询。
 *
 * @param items 当前页数据
 * @param nextCursor 下一页游标；无更多数据时为 null
 * @param hasMore 是否还有下一页
 * @param <T> 列表元素类型
 */
public record CursorPageResult<T>(List<T> items, String nextCursor, boolean hasMore) {
}
