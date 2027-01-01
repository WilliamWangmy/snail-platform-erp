package com.snail.platform.framework.test;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import com.snail.platform.framework.bootstrap.deployment.EventMode;
import com.snail.platform.framework.bootstrap.deployment.GatewayProvider;
import com.snail.platform.framework.bootstrap.module.ModuleMetadata;

/**
 * 流式构造真实的 DeploymentReport 测试数据，不重算依赖闭包、Schema 归属或能力集合。
 */
public final class DeploymentReportTestBuilder {

    /** 部署名称，默认 test-deployment。 */
    private String deploymentName = "test-deployment";

    /** 事件模式，默认 outbox-local。 */
    private String eventMode = EventMode.OUTBOX_LOCAL.value();

    /** 网关形态，默认 none。 */
    private String gatewayProvider = GatewayProvider.NONE.value();

    /** 启用模块标识列表，默认空列表。 */
    private List<String> enabledModuleIds = List.of();

    /** 启用模块元数据列表，默认空列表。 */
    private List<ModuleMetadata> modules = List.of();

    /** 强依赖缺失条目，默认空列表。 */
    private List<String> missingStrongDependencies = List.of();

    /** 弱依赖缺失条目，默认空列表。 */
    private List<String> missingOptionalDependencies = List.of();

    /** 循环依赖路径，默认空列表。 */
    private List<String> dependencyCycles = List.of();

    /** 弱依赖环路径，默认空列表。 */
    private List<String> weakDependencyCycles = List.of();

    /** 启用模块占用的 Schema 列表，默认空列表。 */
    private List<String> schemas = List.of();

    /** 模块标识到 Schema 列表的映射，默认空映射。 */
    private Map<String, List<String>> moduleSchemas = Map.of();

    /** 已扫描但未启用的模块标识列表，默认空列表。 */
    private List<String> unconfiguredModuleIds = List.of();

    /** 能力集合，默认空集合。 */
    private Set<String> capabilities = Set.of();

    /** 降级能力集合，默认空集合。 */
    private Set<String> degradedCapabilities = Set.of();

    private DeploymentReportTestBuilder() {
    }

    /**
     * 创建具有最小可通过默认值的装配报告构造器。
     *
     * @return 新的装配报告测试构造器
     */
    public static DeploymentReportTestBuilder report() {
        return new DeploymentReportTestBuilder();
    }

    /**
     * 覆盖部署名称。
     *
     * @param deploymentName 部署名称
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder deploymentName(String deploymentName) {
        this.deploymentName = deploymentName;
        return this;
    }

    /**
     * 覆盖事件模式原文。
     *
     * @param eventMode 事件模式
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder eventMode(String eventMode) {
        this.eventMode = eventMode;
        return this;
    }

    /**
     * 覆盖网关形态原文。
     *
     * @param gatewayProvider 网关形态
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder gatewayProvider(String gatewayProvider) {
        this.gatewayProvider = gatewayProvider;
        return this;
    }

    /**
     * 以可变参数覆盖启用模块标识。
     *
     * @param enabledModuleIds 启用模块标识
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder enabledModuleIds(String... enabledModuleIds) {
        return enabledModuleIds(Arrays.asList(enabledModuleIds));
    }

    /**
     * 覆盖启用模块标识列表。
     *
     * @param enabledModuleIds 启用模块标识列表
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder enabledModuleIds(Collection<String> enabledModuleIds) {
        this.enabledModuleIds = enabledModuleIds == null ? null : List.copyOf(enabledModuleIds);
        return this;
    }

    /**
     * 以可变参数覆盖启用模块元数据。
     *
     * @param modules 启用模块元数据
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder modules(ModuleMetadata... modules) {
        return modules(Arrays.asList(modules));
    }

    /**
     * 覆盖启用模块元数据列表。
     *
     * @param modules 启用模块元数据列表
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder modules(Collection<ModuleMetadata> modules) {
        this.modules = modules == null ? null : List.copyOf(modules);
        return this;
    }

    /**
     * 以可变参数覆盖强依赖缺失条目。
     *
     * @param missingStrongDependencies 强依赖缺失条目
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder missingStrongDependencies(String... missingStrongDependencies) {
        return missingStrongDependencies(Arrays.asList(missingStrongDependencies));
    }

    /**
     * 覆盖强依赖缺失条目列表。
     *
     * @param missingStrongDependencies 强依赖缺失条目列表
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder missingStrongDependencies(Collection<String> missingStrongDependencies) {
        this.missingStrongDependencies = missingStrongDependencies == null
                ? null : List.copyOf(missingStrongDependencies);
        return this;
    }

    /**
     * 以可变参数覆盖弱依赖缺失条目。
     *
     * @param missingOptionalDependencies 弱依赖缺失条目
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder missingOptionalDependencies(String... missingOptionalDependencies) {
        return missingOptionalDependencies(Arrays.asList(missingOptionalDependencies));
    }

    /**
     * 覆盖弱依赖缺失条目列表。
     *
     * @param missingOptionalDependencies 弱依赖缺失条目列表
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder missingOptionalDependencies(
            Collection<String> missingOptionalDependencies) {
        this.missingOptionalDependencies = missingOptionalDependencies == null
                ? null : List.copyOf(missingOptionalDependencies);
        return this;
    }

    /**
     * 以可变参数覆盖循环依赖路径。
     *
     * @param dependencyCycles 循环依赖路径
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder dependencyCycles(String... dependencyCycles) {
        return dependencyCycles(Arrays.asList(dependencyCycles));
    }

    /**
     * 覆盖循环依赖路径列表。
     *
     * @param dependencyCycles 循环依赖路径列表
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder dependencyCycles(Collection<String> dependencyCycles) {
        this.dependencyCycles = dependencyCycles == null ? null : List.copyOf(dependencyCycles);
        return this;
    }

    /**
     * 以可变参数覆盖弱依赖环路径。
     *
     * @param weakDependencyCycles 弱依赖环路径
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder weakDependencyCycles(String... weakDependencyCycles) {
        return weakDependencyCycles(Arrays.asList(weakDependencyCycles));
    }

    /**
     * 覆盖弱依赖环路径列表。
     *
     * @param weakDependencyCycles 弱依赖环路径
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder weakDependencyCycles(Collection<String> weakDependencyCycles) {
        this.weakDependencyCycles = weakDependencyCycles == null ? null : List.copyOf(weakDependencyCycles);
        return this;
    }

    /**
     * 以可变参数覆盖占用 Schema。
     *
     * @param schemas Schema 列表
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder schemas(String... schemas) {
        return schemas(Arrays.asList(schemas));
    }

    /**
     * 覆盖占用 Schema 列表。
     *
     * @param schemas Schema 列表
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder schemas(Collection<String> schemas) {
        this.schemas = schemas == null ? null : List.copyOf(schemas);
        return this;
    }

    /**
     * 覆盖模块到 Schema 列表的映射。
     *
     * @param moduleSchemas 模块 Schema 映射
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder moduleSchemas(Map<String, List<String>> moduleSchemas) {
        if (moduleSchemas == null) {
            this.moduleSchemas = null;
            return this;
        }
        Map<String, List<String>> snapshot = new LinkedHashMap<>();
        moduleSchemas.forEach((moduleId, schemas) -> snapshot.put(moduleId,
                schemas == null ? null : List.copyOf(schemas)));
        this.moduleSchemas = snapshot;
        return this;
    }

    /**
     * 以可变参数覆盖未启用模块标识。
     *
     * @param unconfiguredModuleIds 未启用模块标识
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder unconfiguredModuleIds(String... unconfiguredModuleIds) {
        return unconfiguredModuleIds(Arrays.asList(unconfiguredModuleIds));
    }

    /**
     * 覆盖未启用模块标识列表。
     *
     * @param unconfiguredModuleIds 未启用模块标识列表
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder unconfiguredModuleIds(Collection<String> unconfiguredModuleIds) {
        this.unconfiguredModuleIds = unconfiguredModuleIds == null ? null : List.copyOf(unconfiguredModuleIds);
        return this;
    }

    /**
     * 以可变参数覆盖能力集合，保持传入顺序。
     *
     * @param capabilities 能力标识
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder capabilities(String... capabilities) {
        return capabilities(new LinkedHashSet<>(Arrays.asList(capabilities)));
    }

    /**
     * 覆盖能力集合。
     *
     * @param capabilities 能力标识集合
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder capabilities(Collection<String> capabilities) {
        this.capabilities = capabilities == null ? null : new LinkedHashSet<>(capabilities);
        return this;
    }

    /**
     * 以可变参数覆盖降级能力集合，保持传入顺序。
     *
     * @param degradedCapabilities 降级能力标识
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder degradedCapabilities(String... degradedCapabilities) {
        return degradedCapabilities(new LinkedHashSet<>(Arrays.asList(degradedCapabilities)));
    }

    /**
     * 覆盖降级能力集合。
     *
     * @param degradedCapabilities 降级能力标识集合
     * @return 当前构造器
     */
    public DeploymentReportTestBuilder degradedCapabilities(Collection<String> degradedCapabilities) {
        this.degradedCapabilities = degradedCapabilities == null
                ? null : new LinkedHashSet<>(degradedCapabilities);
        return this;
    }

    /**
     * 构造独立的真实装配报告值。
     *
     * @return 使用当前字段值创建的 DeploymentReport
     */
    public DeploymentReport build() {
        return new DeploymentReport(deploymentName, eventMode, gatewayProvider, enabledModuleIds, modules,
                missingStrongDependencies, missingOptionalDependencies, dependencyCycles, weakDependencyCycles,
                schemas, moduleSchemas, unconfiguredModuleIds, capabilities, degradedCapabilities);
    }
}
