package com.snail.platform.framework.bootstrap.module;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 单个模块元数据合法性校验器。
 */
public final class ModuleMetadataValidator {

    /** 模块 id 规范：snail- 前缀加小写字母、数字与连字符。 */
    private static final Pattern MODULE_ID = Pattern.compile("^snail-[a-z0-9-]+$");

    /** Schema 命名规范：snail_ 前缀加小写字母、数字与下划线。 */
    private static final Pattern SCHEMA_NAME = Pattern.compile("^snail_[a-z0-9_]+$");

    /**
     * 校验模块元数据。
     *
     * @param metadata 模块元数据
     */
    public void validate(ModuleMetadata metadata) {
        validate(metadata, null);
    }

    /**
     * 校验模块元数据并附带来源描述。
     *
     * @param metadata 模块元数据
     * @param source 来源资源描述，可为空
     */
    public void validate(ModuleMetadata metadata, String source) {
        if (metadata == null) {
            throw new IllegalArgumentException("module metadata must not be null" + suffix(source));
        }
        String id = metadata.id();
        // 模块 id 必须符合命名规范
        if (id == null || !MODULE_ID.matcher(id).matches()) {
            throw new IllegalArgumentException("invalid module id: " + id + suffix(source));
        }
        // 校验能力列表非空、去重
        validateValues(metadata.provides(), "provides", id, source);
        // 校验强依赖列表非空、去重
        Set<String> requires = validateValues(metadata.requires(), "requires", id, source);
        // 校验弱依赖列表非空、去重
        Set<String> optionalRequires = validateValues(metadata.optionalRequires(), "optional-requires", id, source);
        // 模块不能依赖自身
        if (requires.contains(id) || optionalRequires.contains(id)) {
            throw new IllegalArgumentException("module must not depend on itself: " + id + suffix(source));
        }
        // 同一依赖不能同时出现在强依赖与弱依赖中
        Set<String> overlap = new HashSet<>(requires);
        overlap.retainAll(optionalRequires);
        if (!overlap.isEmpty()) {
            throw new IllegalArgumentException(
                    "requires and optional-requires overlap in module " + id + ": " + overlap + suffix(source));
        }
        // 校验 Schema 列表格式与去重
        Set<String> schemas = validateSchemas(metadata.schemas(), id, source);
        // 校验迁移路径与 Schema 对应关系
        validateMigrations(metadata.migrations(), schemas, id, source);
    }

    /**
     * 校验字符串列表：非空白且不重复。
     *
     * @param values 字符串列表
     * @param field 字段名
     * @param moduleId 模块 id
     * @param source 来源描述
     * @return 去重后的集合
     */
    private Set<String> validateValues(List<String> values, String field, String moduleId, String source) {
        Set<String> seen = new HashSet<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException(
                        "blank value in " + field + " of module " + moduleId + suffix(source));
            }
            if (!seen.add(value)) {
                throw new IllegalArgumentException(
                        "duplicate value in " + field + " of module " + moduleId + ": " + value + suffix(source));
            }
        }
        return seen;
    }

    /**
     * 校验 Schema 列表命名与唯一性。
     *
     * @param schemas Schema 列表
     * @param moduleId 模块 id
     * @param source 来源描述
     * @return 去重后的集合
     */
    private Set<String> validateSchemas(List<String> schemas, String moduleId, String source) {
        Set<String> seen = new HashSet<>();
        for (String schema : schemas) {
            // Schema 必须非空且符合 snail_* 命名规范
            if (schema == null || !SCHEMA_NAME.matcher(schema).matches()) {
                throw new IllegalArgumentException(
                        "invalid schema in module " + moduleId + ": " + schema + suffix(source));
            }
            if (!seen.add(schema)) {
                throw new IllegalArgumentException(
                        "duplicate schema in module " + moduleId + ": " + schema + suffix(source));
            }
        }
        return seen;
    }

    /**
     * 校验迁移路径与 Schema 对应关系。
     *
     * @param migrations 迁移路径
     * @param schemas 模块 Schema 集合
     * @param moduleId 模块 id
     * @param source 来源描述
     */
    private void validateMigrations(String migrations, Set<String> schemas, String moduleId, String source) {
        if (migrations == null || migrations.isBlank()) {
            return;
        }
        // 声明迁移脚本时必须声明对应 Schema
        if (schemas.isEmpty()) {
            throw new IllegalArgumentException(
                    "module " + moduleId + " declares migrations without schema" + suffix(source));
        }
        // 迁移路径应包含至少一个已声明 Schema 名称，按标识符边界匹配避免短名称误放行
        boolean matched = schemas.stream().anyMatch(schema -> containsSchema(migrations, schema));
        if (!matched) {
            throw new IllegalArgumentException(
                    "migrations path of module " + moduleId + " does not match any schema: "
                            + migrations + suffix(source));
        }
    }

    /**
     * 判断迁移路径是否包含完整 Schema 名称。
     *
     * <p>Schema 名称前后不能紧邻字母、数字或下划线，避免 snail_a 误匹配 snail_abc 或 snail_a_backup。</p>
     *
     * @param migrations 迁移路径
     * @param schema Schema 名称
     * @return 包含完整 Schema 名称时返回 true
     */
    private boolean containsSchema(String migrations, String schema) {
        return Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(schema) + "(?![A-Za-z0-9_])")
                .matcher(migrations)
                .find();
    }

    /**
     * 拼接来源描述。
     *
     * @param source 来源描述
     * @return 带来源的提示后缀
     */
    private String suffix(String source) {
        return source == null || source.isBlank() ? "" : " from " + source;
    }
}
