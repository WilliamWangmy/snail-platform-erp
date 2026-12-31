package com.snail.platform.hrm.application.common;

import com.snail.platform.framework.core.response.PageResult;
import java.util.List;
import java.util.function.Function;

/**
 * 应用层分页结果转换工具：保持总数与分页上下文，仅转换当前页数据类型。
 */
public final class HrmPages {

    /** 工具类禁止实例化。 */
    private HrmPages() {
    }

    /**
     * 逐行转换分页结果。
     *
     * @param source 源分页结果
     * @param mapper 行转换函数
     * @param <S> 源行类型
     * @param <T> 目标行类型
     * @return 转换后的分页结果
     */
    public static <S, T> PageResult<T> map(PageResult<S> source, Function<S, T> mapper) {
        List<T> items = source.items().stream().map(mapper).toList();
        return new PageResult<>(items, source.total(), source.page(), source.size());
    }
}
