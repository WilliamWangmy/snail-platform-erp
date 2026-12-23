package com.snail.platform.framework.data.schema;

import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import com.snail.platform.framework.data.config.DataPropertiesValidator;
import com.snail.platform.framework.data.config.SnailDataProperties;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 只读且可并发共享的模块 Schema 映射。覆盖值仅影响 data 模块，不回写部署报告。
 */
public final class ModuleSchemaRegistry {

    /** 按部署顺序保存启用模块的不可变有效 Schema 列表；构造完成后不再修改。 */
    private final LinkedHashMap<String, List<String>> schemas;

    /**
     * 根据部署报告与 data 配置构建注册表并校验覆盖后的全局唯一性。
     *
     * @param report 部署装配报告
     * @param properties snail.data 配置
     * @throws IllegalArgumentException 配置校验不通过或生效 Schema 重复时
     */
    public ModuleSchemaRegistry(DeploymentReport report, SnailDataProperties properties) {
        // 先校验配置与部署报告，校验失败时不构建映射。
        new DataPropertiesValidator().validate(properties, report);
        LinkedHashMap<String, List<String>> result = new LinkedHashMap<>();
        LinkedHashSet<String> used = new LinkedHashSet<>();
        for (String moduleId : report.enabledModuleIds()) {
            List<String> declared = report.moduleSchemas().getOrDefault(moduleId, List.of());
            SnailDataProperties.Module configured = properties.getModules().get(moduleId);
            List<String> effective;
            if (configured != null && configured.getSchema() != null && !configured.getSchema().isBlank()) {
                // 校验器已经保证覆盖只用于单 Schema 模块
                effective = List.of(configured.getSchema());
            } else {
                effective = List.copyOf(declared);
            }
            for (String schema : effective) {
                // 所有生效名称全局唯一；add 失败即重复，同一模块列表内重复也拒绝。
                if (!used.add(schema)) {
                    throw new IllegalArgumentException(
                            "snail.data.modules." + moduleId + ".schema: effective schema duplicates another enabled module");
                }
            }
            if (!effective.isEmpty()) {
                // 没有有效 Schema 的启用模块不登记；保留启用顺序供后续查询和启动迁移。
                result.put(moduleId, List.copyOf(effective));
            }
        }
        this.schemas = new LinkedHashMap<>(result);
    }

    /**
     * 查询启用模块是否拥有有效 Schema。
     *
     * @param moduleId 模块 id，可为 {@code null}
     * @return 模块 id 非 {@code null} 且登记了至少一个有效 Schema 时为 true
     */
    public boolean hasSchema(String moduleId) {
        return moduleId != null && schemas.containsKey(moduleId);
    }

    /**
     * 获取主 Schema。
     *
     * @param moduleId 模块 id
     * @return 首个有效 Schema
     * @throws IllegalArgumentException 模块未登记有效 Schema 时
     */
    public String requirePrimarySchema(String moduleId) {
        List<String> values = schemas.get(moduleId);
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("No effective schema for module: " + moduleId);
        }
        return values.get(0);
    }

    /**
     * 获取全部有效 Schema 的不可变列表。
     *
     * @param moduleId 模块 id
     * @return 按声明顺序排列的有效 Schema
     * @throws IllegalArgumentException 模块未登记有效 Schema 时
     */
    public List<String> requireSchemas(String moduleId) {
        List<String> values = schemas.get(moduleId);
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("No effective schema for module: " + moduleId);
        }
        return values;
    }

    /**
     * 返回按部署顺序排列的不可变模块到 Schema 列表映射。
     *
     * @return 全部拥有 Schema 的启用模块映射
     */
    public Map<String, List<String>> schemas() {
        return Collections.unmodifiableMap(schemas);
    }
}
