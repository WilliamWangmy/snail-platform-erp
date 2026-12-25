package com.snail.platform.framework.bootstrap.module;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 模块能力与降级能力汇总。
 *
 * <p>汇总启用模块声明的 provides 能力；当模块存在弱依赖缺失时，其提供的能力标记为降级。</p>
 */
public final class ModuleCapabilityRegistry {

    /** 全部已启用能力，保持模块顺序。 */
    private final Set<String> capabilities;

    /** 因弱依赖缺失而可能降级的能力。 */
    private final Set<String> degradedCapabilities;

    /**
     * 构造能力注册表。
     *
     * @param capabilities 全部能力
     * @param degradedCapabilities 降级能力
     */
    private ModuleCapabilityRegistry(Set<String> capabilities, Set<String> degradedCapabilities) {
        this.capabilities = Collections.unmodifiableSet(new LinkedHashSet<>(capabilities));
        this.degradedCapabilities = Collections.unmodifiableSet(new LinkedHashSet<>(degradedCapabilities));
    }

    /**
     * 根据启用模块与弱依赖缺失条目构建能力注册表。
     *
     * @param enabledModules 启用模块列表
     * @param missingOptionalDependencies 弱依赖缺失条目，格式“模块 id -> 依赖 id”
     * @return 能力注册表
     */
    public static ModuleCapabilityRegistry from(
            List<ModuleMetadata> enabledModules,
            List<String> missingOptionalDependencies) {
        Set<String> capabilities = new LinkedHashSet<>();
        // 逐个模块收集提供的能力
        for (ModuleMetadata module : enabledModules) {
            capabilities.addAll(module.provides());
        }
        // 从弱依赖缺失条目解析受影响模块 id
        Set<String> affectedModules = new LinkedHashSet<>();
        for (String entry : missingOptionalDependencies) {
            int arrow = entry.indexOf("->");
            if (arrow > 0) {
                affectedModules.add(entry.substring(0, arrow).trim());
            }
        }
        // 受影响模块提供的能力标记为降级
        Set<String> degraded = new LinkedHashSet<>();
        for (ModuleMetadata module : enabledModules) {
            if (affectedModules.contains(module.id())) {
                degraded.addAll(module.provides());
            }
        }
        return new ModuleCapabilityRegistry(capabilities, degraded);
    }

    /**
     * 根据已有能力集合构建注册表。
     *
     * @param capabilities 全部能力
     * @param degradedCapabilities 降级能力
     * @return 能力注册表
     */
    public static ModuleCapabilityRegistry of(
            Collection<String> capabilities,
            Collection<String> degradedCapabilities) {
        return new ModuleCapabilityRegistry(
                new LinkedHashSet<>(capabilities),
                new LinkedHashSet<>(degradedCapabilities));
    }

    /**
     * 获取全部能力。
     *
     * @return 不可修改能力集合
     */
    public Set<String> capabilities() {
        return capabilities;
    }

    /**
     * 获取降级能力。
     *
     * @return 不可修改降级能力集合
     */
    public Set<String> degradedCapabilities() {
        return degradedCapabilities;
    }

    /**
     * 判断指定能力是否处于降级状态。
     *
     * @param capability 能力标识
     * @return 降级时返回 true
     */
    public boolean isDegraded(String capability) {
        return degradedCapabilities.contains(capability);
    }
}
