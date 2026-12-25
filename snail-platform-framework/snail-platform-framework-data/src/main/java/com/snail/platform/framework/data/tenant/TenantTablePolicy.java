package com.snail.platform.framework.data.tenant;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 多租户表白名单策略：只有显式列明且无租户归属的全局平台表绕过行级过滤，其余表默认受保护。
 */
public final class TenantTablePolicy {

    /** 平台表精确名称格式：小写字母开头，仅含小写字母、数字和下划线。 */
    private static final Pattern EXACT_NAME = Pattern.compile("^[a-z][a-z0-9_]*$");
    /** 启动后固定的平台表白名单，仅包含通过精确名称校验的表名。 */
    private final Set<String> platformTables;

    /**
     * 创建固定且只读的白名单策略。
     *
     * @param platformTables 平台表精确名称集合
     * @throws IllegalArgumentException 表名为 null、不符合精确名称格式或重复时抛出
     */
    public TenantTablePolicy(Collection<String> platformTables) {
        LinkedHashSet<String> copy = new LinkedHashSet<>();
        if (platformTables != null) {
            // 逐项校验并去重，非法或重复配置在启动期直接失败。
            for (String table : platformTables) {
                if (table == null || !EXACT_NAME.matcher(table).matches() || !copy.add(table)) {
                    throw new IllegalArgumentException(
                            "snail.data.tenant.platform-tables: invalid or duplicate exact table name '" + table + "'");
                }
            }
        }
        // 复制为不可变集合，避免调用方后续修改入参影响白名单。
        this.platformTables = Set.copyOf(copy);
    }

    /**
     * 判断表是否为白名单平台表。
     *
     * @param tableName SQL 中的表名，仅允许单个未限定标识符可带成对引用符
     * @return 仅精确命中白名单时为 true；带 Schema 前缀、未知、空值或动态名称均为 false（fail closed）
     */
    public boolean isPlatformTable(String tableName) {
        if (tableName == null) {
            // 空表名不命中白名单，按受保护表处理（fail closed）。
            return false;
        }
        // 只剥离成对的标识符引用符；限定名、别名或混杂引用符都不参与白名单匹配。
        String normalized = tableName.trim();
        if (normalized.length() >= 2) {
            char first = normalized.charAt(0);
            char last = normalized.charAt(normalized.length() - 1);
            if ((first == '`' && last == '`') || (first == '"' && last == '"')
                    || (first == '[' && last == ']')) {
                normalized = normalized.substring(1, normalized.length() - 1);
            }
        }
        normalized = normalized.toLowerCase(Locale.ROOT);
        return EXACT_NAME.matcher(normalized).matches() && platformTables.contains(normalized);
    }

    /**
     * 获取启动后固定的平台表白名单。
     *
     * @return 不可变精确表名集合
     */
    public Set<String> platformTables() {
        return platformTables;
    }
}
