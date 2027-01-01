package com.snail.platform.framework.bootstrap.deployment;

import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;

/**
 * 部署装配报告：一次装配校验产生的完整快照，用于启动日志输出与快速失败判定。
 *
 * <p>报告包含部署名称、事件模式、网关形态、启用模块清单、依赖闭包结果、Schema 归属、
 * 未启用模块、能力与降级能力信息。强依赖缺失或存在循环依赖时 {@link #requireValid()}
 * 抛出异常，使应用在上下文刷新阶段即启动失败。</p>
 *
 * @param deploymentName 部署单元名称（snail.deployment.name）
 * @param eventMode 事件模式（snail.event.mode）
 * @param gatewayProvider 网关形态（snail.gateway.provider）
 * @param enabledModuleIds 启用模块 id 列表（保持配置顺序）
 * @param modules 启用模块元数据列表（与 enabledModuleIds 顺序一致）
 * @param missingStrongDependencies 强依赖缺失条目，格式为“模块 id -> 依赖 id”
 * @param missingOptionalDependencies 弱依赖缺失条目，格式为“模块 id -> 依赖 id”
 * @param dependencyCycles 循环依赖路径列表（含强依赖边的环，阻塞启动）
 * @param weakDependencyCycles 弱依赖环路径列表（纯弱依赖边构成的环，仅告警不阻塞）
 * @param schemas 启用模块占用的 Schema 列表（按模块顺序去重）
 * @param moduleSchemas 模块 id 到 Schema 列表的映射
 * @param unconfiguredModuleIds 已扫描但未在配置中启用的模块 id
 * @param capabilities 启用模块提供的全部能力
 * @param degradedCapabilities 因弱依赖缺失而可能降级的能力
 */
public record DeploymentReport(
        String deploymentName,
        String eventMode,
        String gatewayProvider,
        List<String> enabledModuleIds,
        List<ModuleMetadata> modules,
        List<String> missingStrongDependencies,
        List<String> missingOptionalDependencies,
        List<String> dependencyCycles,
        List<String> weakDependencyCycles,
        List<String> schemas,
        Map<String, List<String>> moduleSchemas,
        List<String> unconfiguredModuleIds,
        Set<String> capabilities,
        Set<String> degradedCapabilities) {

    /** 规范化集合字段为不可变集合。 */
    public DeploymentReport {
        enabledModuleIds = enabledModuleIds == null ? List.of() : List.copyOf(enabledModuleIds);
        modules = modules == null ? List.of() : List.copyOf(modules);
        missingStrongDependencies = missingStrongDependencies == null
                ? List.of() : List.copyOf(missingStrongDependencies);
        missingOptionalDependencies = missingOptionalDependencies == null
                ? List.of() : List.copyOf(missingOptionalDependencies);
        dependencyCycles = dependencyCycles == null ? List.of() : List.copyOf(dependencyCycles);
        weakDependencyCycles = weakDependencyCycles == null ? List.of() : List.copyOf(weakDependencyCycles);
        schemas = schemas == null ? List.of() : List.copyOf(schemas);
        moduleSchemas = moduleSchemas == null
                ? Map.of() : Collections.unmodifiableMap(new java.util.LinkedHashMap<>(moduleSchemas));
        unconfiguredModuleIds = unconfiguredModuleIds == null
                ? List.of() : List.copyOf(unconfiguredModuleIds);
        capabilities = capabilities == null
                ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(capabilities));
        degradedCapabilities = degradedCapabilities == null
                ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(degradedCapabilities));
    }

    /**
     * 判断装配是否通过依赖闭包与循环依赖校验。
     *
     * @return 无强依赖缺失且无循环依赖时返回 true
     */
    public boolean valid() {
        return missingStrongDependencies.isEmpty() && dependencyCycles.isEmpty();
    }

    /**
     * 校验失败时抛出异常，供装配阶段实现快速失败。
     *
     * @throws IllegalStateException 强依赖缺失或存在循环依赖时抛出
     */
    public void requireValid() {
        if (valid()) {
            return;
        }
        // 汇总所有阻断启动的问题
        List<String> problems = new ArrayList<>();
        if (!missingStrongDependencies.isEmpty()) {
            problems.add("missing strong dependencies: " + missingStrongDependencies);
        }
        if (!dependencyCycles.isEmpty()) {
            problems.add("dependency cycles: " + dependencyCycles);
        }
        throw new IllegalStateException("Invalid deployment '" + deploymentName + "': " + problems);
    }

    /**
     * 生成面向启动日志的多行摘要文本。
     *
     * @return 多行摘要字符串
     */
    public String summary() {
        // 模块清单以逗号拼接；空清单显式输出空标记
        StringJoiner moduleJoiner = new StringJoiner(", ");
        enabledModuleIds.forEach(moduleJoiner::add);
        // Schema 清单同样以逗号拼接，供核对一服务一 Schema 边界
        StringJoiner schemaJoiner = new StringJoiner(", ");
        schemas.forEach(schemaJoiner::add);
        // 未启用模块与能力清单以逗号拼接
        StringJoiner unconfiguredJoiner = new StringJoiner(", ");
        unconfiguredModuleIds.forEach(unconfiguredJoiner::add);
        StringJoiner capabilityJoiner = new StringJoiner(", ");
        capabilities.forEach(capabilityJoiner::add);
        StringJoiner degradedJoiner = new StringJoiner(", ");
        degradedCapabilities.forEach(degradedJoiner::add);
        // 逐行组织摘要内容
        return "\n=== Snail Deployment Report ==="
                + "\ndeployment        : " + deploymentName
                + "\nevent mode        : " + eventMode
                + "\ngateway provider  : " + gatewayProvider
                + "\nmodules(" + enabledModuleIds.size() + ")        : " + moduleJoiner
                + "\nschemas           : " + schemaJoiner
                + "\nmissing strong    : " + missingStrongDependencies
                + "\nmissing optional  : " + missingOptionalDependencies
                + "\ndependency cycles : " + dependencyCycles
                + "\nweak cycles (warn): " + weakDependencyCycles
                + "\nunconfigured      : " + unconfiguredJoiner
                + "\ncapabilities      : " + capabilityJoiner
                + "\ndegraded          : " + degradedJoiner
                + "\nresult            : " + (valid() ? "VALID" : "INVALID");
    }
}
