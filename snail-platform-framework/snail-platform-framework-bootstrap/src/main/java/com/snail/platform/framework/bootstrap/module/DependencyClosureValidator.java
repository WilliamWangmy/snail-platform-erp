package com.snail.platform.framework.bootstrap.module;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 启动前依赖闭包校验：强依赖缺失时启动失败，弱依赖缺失时降级告警。
 */
public final class DependencyClosureValidator {

    public record Result(List<String> missingStrongDependencies,
                         List<String> missingOptionalDependencies) {
        public boolean valid() {
            return missingStrongDependencies.isEmpty();
        }
    }

    public Result validate(Collection<ModuleMetadata> enabledModules) {
        Set<String> enabledIds = new HashSet<>();
        for (ModuleMetadata module : enabledModules) {
            if (module.id() != null) {
                enabledIds.add(module.id());
            }
        }
        List<String> missingStrong = new ArrayList<>();
        List<String> missingOptional = new ArrayList<>();
        for (ModuleMetadata module : enabledModules) {
            module.requires().stream()
                    .filter(Objects::nonNull)
                    .filter(dep -> !enabledIds.contains(dep))
                    .forEach(dep -> missingStrong.add(module.id() + " -> " + dep));
            module.optionalRequires().stream()
                    .filter(Objects::nonNull)
                    .filter(dep -> !enabledIds.contains(dep))
                    .forEach(dep -> missingOptional.add(module.id() + " -> " + dep));
        }
        return new Result(List.copyOf(missingStrong), List.copyOf(missingOptional));
    }
}
