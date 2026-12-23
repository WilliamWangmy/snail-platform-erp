package com.snail.platform.framework.data.mybatis;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.snail.platform.framework.core.query.PageLimits;
import com.snail.platform.framework.core.query.PageQuery;
import com.snail.platform.framework.core.response.PageResult;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * PageQuery/PageResult 与 MyBatis-Plus Page 的唯一转换入口，隔离分页内部模型。
 */
public final class PageAssembler {

    /** 工具类，禁止实例化。 */
    private PageAssembler() {
    }

    /**
     * 按 core 规则归一化后创建 MyBatis-Plus 分页对象。
     *
     * @param query 原始分页查询，可为空
     * @param <T> 行对象类型
     * @return 页码与页大小已归一化的分页对象
     */
    public static <T> Page<T> toPage(PageQuery query) {
        // 页码、页大小与上限统一复用 PageLimits，不另设默认值
        PageLimits.Normalized normalized = PageLimits.normalize(query);
        return new Page<>(normalized.pageNum(), normalized.pageSize());
    }

    /**
     * 归一化创建分页对象并附加经白名单解析的稳定排序。
     *
     * @param query 分页查询，可为空
     * @param sorts 排序白名单
     * @param requests 请求排序，可为空
     * @param <T> 行对象类型
     * @return 带白名单排序的分页对象
     */
    public static <T> Page<T> toPage(
            PageQuery query, SortWhitelist sorts, List<SortWhitelist.SortRequest> requests) {
        Page<T> page = toPage(query);
        // 排序统一经白名单解析为受信任的列与方向，不直接把请求值写入 ORDER BY
        page.setOrders(sorts.resolve(requests));
        return page;
    }

    /**
     * 回填分页结果，保留归一化的页码与页大小以及数据库返回的真实总数。
     *
     * @param page MyBatis-Plus 分页结果，不能为空
     * @param query 原始分页查询，可为空
     * @param mapper 行对象转换，可为空（不转换）
     * @param <S> 源行类型
     * @param <R> 目标行类型
     * @return 使用真实总数与归一化分页参数的结果
     * @throws IllegalArgumentException page 为空
     */
    public static <S, R> PageResult<R> toResult(IPage<S> page, PageQuery query, Function<S, R> mapper) {
        if (page == null) {
            throw new IllegalArgumentException("page must not be null");
        }
        // 页码与页大小按同一规则重新归一化，与查询时保持一致
        PageLimits.Normalized normalized = PageLimits.normalize(query);
        List<R> rows = new ArrayList<>();
        List<S> records = page.getRecords();
        if (records != null) {
            for (S record : records) {
                rows.add(mapper == null ? cast(record) : mapper.apply(record));
            }
        }
        // 总数取数据库返回的 total，不由当前页条数推算
        return new PageResult<>(rows, page.getTotal(), normalized.pageNum(), normalized.pageSize());
    }

    /**
     * 不改变行对象的回填重载。
     *
     * @param page MyBatis-Plus 分页结果
     * @param query 原始分页查询
     * @param <T> 行对象类型
     * @return 分页结果
     */
    public static <T> PageResult<T> toResult(IPage<T> page, PageQuery query) {
        return toResult(page, query, null);
    }

    /**
     * 受控的泛型透传，仅在 mapper 为空且调用方声明源/目标行类型一致时类型安全。
     *
     * @param value 原行对象
     * @param <S> 源行类型
     * @param <R> 目标行类型
     * @return 原行对象
     */
    @SuppressWarnings("unchecked")
    private static <S, R> R cast(S value) {
        return (R) value;
    }
}
