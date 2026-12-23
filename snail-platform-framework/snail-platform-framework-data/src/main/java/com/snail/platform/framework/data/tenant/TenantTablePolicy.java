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
     * @param tableName SQL 中的表名，可带反引号或 Schema 前缀
     * @return 仅精确命中白名单时为 true；未知、空值或动态名称均为 false（fail closed）
     */
    public boolean isPlatformTable(String tableName) {
        if (tableName == null) {
            // 空表名不命中白名单，按受保护表处理（fail closed）。
            return false;
        }
        // 去除引用符与 Schema 前缀后统一小写，再进行精确匹配，不做通配或模糊匹配。
        String normalized = tableName.trim().replace("`", "").replace("\"", "").replace("[", "").replace("]", "");
        int dot = normalized.lastIndexOf('.');
        if (dot >= 0) {
            normalized = normalized.substring(dot + 1);
        }
        return platformTables.contains(normalized.toLowerCase(Locale.ROOT));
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
