package com.snail.platform.framework.bootstrap.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Schema 独占校验器：确保启用模块满足一服务一 Schema 边界。
 */
public final class SchemaOwnershipValidator {

    /**
     * 校验启用模块的 Schema 归属并返回模块到 Schema 列表的映射。
     *
     * @param modules 启用模块列表
     * @return 不可变的模块 id 到 Schema 列表映射
     */
    public Map<String, List<String>> validate(List<ModuleMetadata> modules) {
        Map<String, List<String>> moduleSchemas = new LinkedHashMap<>();
        Map<String, String> schemaOwners = new LinkedHashMap<>();
        for (ModuleMetadata module : modules) {
            List<String> schemas = new ArrayList<>(module.schemas());
            moduleSchemas.put(module.id(), List.copyOf(schemas));
            for (String schema : schemas) {
                // 记录已声明该 Schema 的模块，发现冲突立即失败
                String owner = schemaOwners.putIfAbsent(schema, module.id());
                if (owner != null) {
                    throw new IllegalStateException(
                            "schema conflict: " + schema + " declared by both " + owner + " and " + module.id());
                }
            }
        }
        return Collections.unmodifiableMap(moduleSchemas);
    }
}
