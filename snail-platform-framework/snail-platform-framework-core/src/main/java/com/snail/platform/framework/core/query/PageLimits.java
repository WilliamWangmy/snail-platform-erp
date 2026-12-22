package com.snail.platform.framework.core.query;

/**
 * 分页参数统一边界与归一化工具。
 */
public final class PageLimits {

    /** 默认页码。 */
    public static final int DEFAULT_PAGE_NUM = 1;

    /** 默认每页条数。 */
    public static final int DEFAULT_PAGE_SIZE = 20;

    /** 单页最大条数，防止恶意大页查询。 */
    public static final int MAX_PAGE_SIZE = 200;

    private PageLimits() {
    }

    /**
     * 归一化页码：空值或小于 1 时回退默认页码。
     *
     * @param pageNum 原始页码
     * @return 合法页码
     */
    public static int normalizePageNum(Integer pageNum) {
        return pageNum == null || pageNum < 1 ? DEFAULT_PAGE_NUM : pageNum;
    }

    /**
     * 归一化每页条数：空值或小于 1 时回退默认值，超过上限时截断为上限。
     *
     * @param pageSize 原始每页条数
     * @return 合法每页条数
     */
    public static int normalizePageSize(Integer pageSize) {
        if (pageSize == null || pageSize < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        // 超过最大限制时按上限处理，避免单次查询拉取过多数据
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    /**
     * 归一化分页查询对象，便于 data 层统一装配。
     *
     * @param query 分页查询对象，可为空
     * @return 归一化后的分页参数
     */
    public static Normalized normalize(PageQuery query) {
        if (query == null) {
            return new Normalized(DEFAULT_PAGE_NUM, DEFAULT_PAGE_SIZE);
        }
        return new Normalized(normalizePageNum(query.pageNum()), normalizePageSize(query.pageSize()));
    }

    /**
     * 归一化后的页码与每页条数。
     *
     * @param pageNum 页码
     * @param pageSize 每页条数
     */
    public record Normalized(int pageNum, int pageSize) {
    }
}
