package com.snail.platform.framework.core.query;

/**
 * 分页查询入参契约。
 *
 * <p>各业务 Query record 实现本接口并自行定义默认值与校验，framework-data 的分页装配器按本接口统一生成分页对象。</p>
 */
public interface PageQuery {

    /**
     * 获取页码。
     *
     * @return 页码，从 1 开始，可为空（由业务 Query 提供默认值）
     */
    Integer pageNum();

    /**
     * 获取每页条数。
     *
     * @return 每页条数，可为空（由业务 Query 提供默认值）
     */
    Integer pageSize();
}
