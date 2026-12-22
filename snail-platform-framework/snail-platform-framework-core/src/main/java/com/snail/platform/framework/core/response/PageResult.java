package com.snail.platform.framework.core.response;

import java.util.List;

/**
 * 统一分页结果模型。
 *
 * @param <T> 行数据类型
 * @param items 当前页数据行，不可变列表，始终非 null
 * @param total 满足条件的总行数
 * @param page 当前页码，从 1 开始
 * @param size 每页条数
 */
public record PageResult<T>(
        List<T> items,
        long total,
        int page,
        int size) {

    /**
     * 紧凑构造器：规范化列表并校验分页参数合法性。
     */
    public PageResult {
        // 空列表归一化为不可变空集，调用方无需判空
        items = items == null ? List.of() : List.copyOf(items);
        // 总行数不能为负数
        if (total < 0) {
            throw new IllegalArgumentException("total must not be negative");
        }
        // 页码从 1 开始
        if (page < 1) {
            throw new IllegalArgumentException("page must be greater than 0");
        }
        // 每页条数必须为正数
        if (size < 1) {
            throw new IllegalArgumentException("size must be greater than 0");
        }
    }

    /**
     * 组装分页结果。
     *
     * @param items 当前页数据
     * @param total 总行数
     * @param page 当前页码
     * @param size 每页条数
     * @param <T> 行数据类型
     * @return 分页结果
     */
    public static <T> PageResult<T> of(List<T> items, long total, int page, int size) {
        return new PageResult<>(items, total, page, size);
    }

    /**
     * 构造空分页结果（保留分页上下文）。
     *
     * @param page 当前页码
     * @param size 每页条数
     * @param <T> 行数据类型
     * @return 空分页结果
     */
    public static <T> PageResult<T> empty(int page, int size) {
        return new PageResult<>(List.of(), 0L, page, size);
    }
}
