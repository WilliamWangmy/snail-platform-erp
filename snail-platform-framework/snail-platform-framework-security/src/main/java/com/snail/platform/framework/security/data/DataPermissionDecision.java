package com.snail.platform.framework.security.data;

import java.util.List;
import java.util.Set;

/**
 * 数据权限判定结果。
 *
 * <p>只有显式允许且至少包含一个合法范围时才可放行；拒绝结果不携带任何范围。
 * 范围只能表达当前租户内的数据缩小，不能覆盖、放宽或替代租户隔离。</p>
 *
 * @param allowed 是否显式允许
 * @param scopes 允许时的结构化范围集合，拒绝时为空
 */
public record DataPermissionDecision(boolean allowed, List<DataPermissionScope> scopes) {

    /**
     * 紧凑构造器：允许时必须至少携带一个范围，拒绝时不携带范围。
     */
    public DataPermissionDecision {
        if (allowed && (scopes == null || scopes.isEmpty())) {
            throw new IllegalArgumentException("an allowed decision must carry at least one scope");
        }
        scopes = allowed && scopes != null ? List.copyOf(scopes) : List.of();
    }

    /**
     * 构造显式允许决策。
     *
     * @param scopes 非空的结构化范围集合
     * @return 允许决策
     */
    public static DataPermissionDecision allow(Set<DataPermissionScope> scopes) {
        return new DataPermissionDecision(true, scopes == null ? List.of() : List.copyOf(scopes));
    }

    /**
     * 构造显式允许决策。
     *
     * @param scopes 非空的结构化范围数组
     * @return 允许决策
     */
    public static DataPermissionDecision allow(DataPermissionScope... scopes) {
        return new DataPermissionDecision(true, List.of(scopes));
    }

    /**
     * 构造默认拒绝决策。
     *
     * @return 拒绝决策
     */
    public static DataPermissionDecision deny() {
        return new DataPermissionDecision(false, List.of());
    }
}
