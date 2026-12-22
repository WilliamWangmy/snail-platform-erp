package com.snail.platform.framework.bootstrap.deployment;

import com.snail.platform.framework.bootstrap.module.DependencyClosureValidator;
import com.snail.platform.framework.bootstrap.module.ModuleCapabilityRegistry;
import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import com.snail.platform.framework.bootstrap.module.ModuleMetadataValidator;
import com.snail.platform.framework.bootstrap.module.SchemaOwnershipValidator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 部署装配器：将「配置声明的模块清单」与「扫描到的模块元数据」组装为装配报告。
 *
 * <p>装配流程：校验配置属性 → 加载并校验全部模块元数据 → 校验启用模块存在且按配置顺序组装
 * → 执行依赖闭包与循环依赖校验 → 执行 Schema 独占校验 → 汇总未启用模块、能力与降级能力
 * → 生成 DeploymentReport。强依赖缺失或循环依赖由 {@link DeploymentReport#requireValid()} 统一判定，
 * 以便调用方在抛出异常前仍有机会输出完整报告。</p>
 */
public final class DeploymentAssembler {

    /** 依赖闭包校验器。 */
    private final DependencyClosureValidator closureValidator;

    /** 模块元数据合法性校验器。 */
    private final ModuleMetadataValidator metadataValidator;

    /** Schema 独占校验器。 */
    private final SchemaOwnershipValidator schemaValidator;

    /** 部署配置属性校验器。 */
    private final DeploymentPropertiesValidator propertiesValidator;

    /**
     * 构建装配器实例（使用默认校验器）。
     *
     * @param closureValidator 依赖闭包校验器
     */
    public DeploymentAssembler(DependencyClosureValidator closureValidator) {
        this(closureValidator, new ModuleMetadataValidator(), new SchemaOwnershipValidator(),
                new DeploymentPropertiesValidator());
    }

    /**
     * 构建装配器实例。
     *
     * @param closureValidator 依赖闭包校验器
     * @param metadataValidator 元数据校验器
     * @param schemaValidator Schema 独占校验器
     * @param propertiesValidator 配置属性校验器
     */
    public DeploymentAssembler(
            DependencyClosureValidator closureValidator,
            ModuleMetadataValidator metadataValidator,
            SchemaOwnershipValidator schemaValidator,
            DeploymentPropertiesValidator propertiesValidator) {
        this.closureValidator = closureValidator;
        this.metadataValidator = metadataValidator;
        this.schemaValidator = schemaValidator;
        this.propertiesValidator = propertiesValidator;
    }

    /**
     * 执行装配并生成报告。
     *
     * @param registry 模块元数据注册表
     * @param properties 部署配置
     * @return 装配报告
     */
    public DeploymentReport assemble(ModuleMetadataRegistry registry, SnailDeploymentProperties properties) {
        // 启动早期先校验部署配置属性
        propertiesValidator.validate(properties);
        // 扫描全部模块元数据，建立 id 索引
        Map<String, ModuleMetadata> registryModules = registry.loadAll();
        // 校验所有扫描到的模块元数据合法性，避免带病元数据进入装配
        for (ModuleMetadata metadata : registryModules.values()) {
            metadataValidator.validate(metadata);
        }
        // 配置声明的启用模块清单；空清单视为非法配置
        List<String> enabledIds = properties.getDeployment().getModules();
        if (enabledIds.isEmpty()) {
            throw new IllegalStateException(
                    "No modules enabled in deployment '" + properties.getDeployment().getName() + "'");
        }
        // 收集配置声明了但注册表中不存在的模块 id
        List<String> unknownIds = new ArrayList<>();
        for (String id : enabledIds) {
            if (!registryModules.containsKey(id)) {
                unknownIds.add(id);
            }
        }
        // 启用模块缺少元数据说明 Starter 缺失或元数据文件缺失，属于装配期硬错误
        if (!unknownIds.isEmpty()) {
            throw new IllegalStateException("Enabled modules without metadata in deployment '"
                    + properties.getDeployment().getName() + "': " + unknownIds);
        }
        // 按配置顺序收集启用模块元数据，保证报告顺序与配置一致
        List<ModuleMetadata> enabledModules = new ArrayList<>(enabledIds.size());
        for (String id : enabledIds) {
            enabledModules.add(registryModules.get(id));
        }
        // 对启用模块集合执行依赖闭包与循环依赖校验
        DependencyClosureValidator.Result closureResult = closureValidator.validate(enabledModules);
        // 执行 Schema 独占校验，同时得到模块到 Schema 映射
        Map<String, List<String>> moduleSchemas = schemaValidator.validate(enabledModules);
        // 按模块顺序收集启用模块占用的 Schema，去重并保持顺序
        Set<String> schemas = new LinkedHashSet<>();
        for (ModuleMetadata module : enabledModules) {
            schemas.addAll(module.schemas());
        }
        // 找出已扫描但未在本次部署中的模块，用于发现 POM 与配置漂移
        List<String> unconfiguredModuleIds = new ArrayList<>();
        Set<String> enabledSet = new LinkedHashSet<>(enabledIds);
        for (String scannedId : registryModules.keySet()) {
            if (!enabledSet.contains(scannedId)) {
                unconfiguredModuleIds.add(scannedId);
            }
        }
        // 汇总能力与降级能力信息
        ModuleCapabilityRegistry capabilityRegistry =
                ModuleCapabilityRegistry.from(enabledModules, closureResult.missingOptionalDependencies());
        // 组装完整装配报告；强依赖缺失与否由调用方通过 requireValid() 判定
        return new DeploymentReport(
                properties.getDeployment().getName(),
                properties.getTransport().getDefault(),
                properties.getEvent().getMode(),
                properties.getGateway().getProvider(),
                List.copyOf(enabledIds),
                enabledModules,
                closureResult.missingStrongDependencies(),
                closureResult.missingOptionalDependencies(),
                closureResult.dependencyCycles(),
                List.copyOf(schemas),
                moduleSchemas,
                unconfiguredModuleIds,
                capabilityRegistry.capabilities(),
                capabilityRegistry.degradedCapabilities());
    }
}
