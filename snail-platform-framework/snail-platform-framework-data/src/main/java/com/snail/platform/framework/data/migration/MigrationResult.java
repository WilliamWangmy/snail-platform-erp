package com.snail.platform.framework.data.migration;

import java.util.List;

/**
 * 单个模块的 Flyway 迁移结果摘要，不包含数据库凭据或 JDBC URL。
 *
 * @param moduleId 模块 id
 * @param schemas 生效 Schema
 * @param locations 迁移位置
 * @param migrationsExecuted 本次执行脚本数
 * @param durationMillis 耗时毫秒
 */
public record MigrationResult(
        String moduleId,
        List<String> schemas,
        List<String> locations,
        int migrationsExecuted,
        long durationMillis) {

    /**
     * 规范化迁移摘要的列表参数，并保留其余组件原值。
     *
     * @param moduleId 模块 id
     * @param schemas 生效 Schema，可为 {@code null}
     * @param locations 迁移位置，可为 {@code null}
     * @param migrationsExecuted 本次执行脚本数
     * @param durationMillis 耗时毫秒
     * @throws NullPointerException {@code schemas} 或 {@code locations} 含 {@code null} 元素时
     */
    public MigrationResult {
        // null 视作空列表，非空时做防御性拷贝，避免外部修改影响摘要。
        schemas = schemas == null ? List.of() : List.copyOf(schemas);
        locations = locations == null ? List.of() : List.copyOf(locations);
    }
}
