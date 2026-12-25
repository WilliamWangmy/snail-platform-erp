package com.snail.platform.framework.excel;

import java.util.List;

/**
 * 分页数据源契约：导出器逐页拉取、逐页写出，不把全量行保留在堆内。
 *
 * <p>实现方按 {@code pageIndex}（0 开始）返回一页数据，直到返回空列表表示结束。单页行数不得超过
 * 当前导出上限 {@code maxPageRows}；实现方不应缓存全量行。每页返回后框架不再引用该页列表。</p>
 *
 * @param <T> 行数据类型
 */
@FunctionalInterface
public interface PagedDataSource<T> {

    /**
     * 拉取指定页的数据。
     *
     * @param pageIndex 页索引（0 开始）
     * @param pageSize 期望页大小（由导出可选页大小提供）
     * @return 该页行数据；空列表或缺省表示没有更多数据
     */
    List<T> nextPage(int pageIndex, int pageSize);
}
