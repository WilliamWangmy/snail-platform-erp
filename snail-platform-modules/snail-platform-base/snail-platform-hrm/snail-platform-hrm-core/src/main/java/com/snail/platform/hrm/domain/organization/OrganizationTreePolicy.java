package com.snail.platform.hrm.domain.organization;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 组织树与名称回退规则：移动环检测、子树收集与显示名称回退。
 */
public final class OrganizationTreePolicy {

    /** 工具类禁止实例化。 */
    private OrganizationTreePolicy() {
    }

    /**
     * 解析显示名称：请求语言精确匹配 → 默认语言 → 同语言其他变体 → 业务编码兜底。
     *
     * @param names 已维护的 locale→name 映射
     * @param requested 请求 Locale
     * @param defaultLocale 应用默认回退 Locale
     * @param fallbackCode 无可用名称时的业务编码
     * @return 显示名称
     */
    public static String resolveDisplayName(Map<String, String> names, Locale requested, Locale defaultLocale,
                                            String fallbackCode) {
        if (names == null || names.isEmpty()) {
            return fallbackCode;
        }
        Locale effectiveRequested = requested == null ? defaultLocale : requested;
        if (effectiveRequested != null) {
            String exact = names.get(effectiveRequested.toLanguageTag());
            if (exact != null) {
                return exact;
            }
        }
        if (defaultLocale != null) {
            String fallback = names.get(defaultLocale.toLanguageTag());
            if (fallback != null) {
                return fallback;
            }
        }
        // 同一语言但地区不同（如 en-GB 无名称而存在 en-US）时按维护顺序取首个同语言名称。
        if (effectiveRequested != null) {
            String language = effectiveRequested.getLanguage();
            for (Map.Entry<String, String> entry : names.entrySet()) {
                if (Locale.forLanguageTag(entry.getKey()).getLanguage().equals(language)) {
                    return entry.getValue();
                }
            }
        }
        return fallbackCode;
    }

    /**
     * 校验组织移动不会形成任意长度环：目标父不能是自身，也不能沿父路径回到自身或出现既有环。
     *
     * @param nodeId 被移动节点 ID
     * @param targetParentId 目标父 ID，null 表示移动为根
     * @param parentById 已锁定租户内组织的 id→parentId 映射
     */
    public static void ensureMoveAllowed(Long nodeId, Long targetParentId, Map<Long, Long> parentById) {
        if (targetParentId == null) {
            return;
        }
        Set<Long> visited = new HashSet<>();
        Long current = targetParentId;
        while (current != null) {
            if (current.equals(nodeId) || !visited.add(current)) {
                throw new BizException(HrmErrorCode.ORGANIZATION_CYCLE);
            }
            current = parentById.get(current);
        }
    }

    /**
     * 收集组织当前子树（含根自身），用于当前组织树口径的报表过滤。
     *
     * @param rootId 子树根 ID
     * @param parentById 当前租户组织 id→parentId 映射
     * @return 根及全部后代 ID，按层级遍历顺序
     */
    public static List<Long> collectSubtree(Long rootId, Map<Long, Long> parentById) {
        Set<Long> selected = new LinkedHashSet<>();
        if (rootId == null || !parentById.containsKey(rootId)) {
            return List.of();
        }
        selected.add(rootId);
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Map.Entry<Long, Long> entry : parentById.entrySet()) {
                Long parent = entry.getValue();
                if (parent != null && selected.contains(parent) && selected.add(entry.getKey())) {
                    changed = true;
                }
            }
        }
        return List.copyOf(selected);
    }
}
