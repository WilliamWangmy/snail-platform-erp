package com.snail.platform.framework.bootstrap.deployment;

import com.snail.platform.framework.bootstrap.module.DependencyClosureValidator;
import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 部署装配器：将「配置声明的模块清单」与「扫描到的模块元数据」组装为装配报告。
 *
 * <p>装配流程：先按配置顺序取回每个启用模块的元数据（配置启用但元数据缺失即失败），
 * 再对启用模块集合执行依赖闭包校验，最后按模块顺序收集去重后的 Schema 列表。
 * 强依赖缺失不在此处抛出异常，由 {@link DeploymentReport#requireValid()} 统一判定，
 * 以便调用方在抛出异常前仍有机会输出完整报告。</p>
 */
public final class DeploymentAssembler {

    /** 依赖闭包校验器，复用框架既有实现判定强/弱依赖缺失。 */
    private final DependencyClosureValidator closureValidator;

    /**
     * 构建装配器实例。
     *
     * @param closureValidator 依赖闭包校验器
     */
    public DeploymentAssembler(DependencyClosureValidator closureValidator) {
        this.closureValidator = closureValidator;
    }

    /**
     * 执行装配并生成报告。
     *
     * <p>任一启用模块在注册表中查不到元数据时抛出 {@link IllegalStateException}；
     * 否则产出包含依赖校验结果与 Schema 汇总的 {@link DeploymentReport}。</p>
     *
     * @param registry 模块元数据注册表（已扫描全部元数据）
     * @param properties 部署配置（模块清单与运行模式）
     * @return 装配报告
     */
    public DeploymentReport assemble(ModuleMetadataRegistry registry, SnailDeploymentProperties properties) {
        // 扫描全部模块元数据，建立 id 索引
        Map<String, ModuleMetadata> registryModules = registry.loadAll();
        // 配置声明的启用模块清单；空清单视为非法配置，因为任何部署至少启用一个模块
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
        // 对启用模块集合执行依赖闭包校验，得到强/弱依赖缺失条目
        DependencyClosureValidator.Result closureResult = closureValidator.validate(enabledModules);
        // 按模块顺序收集启用模块占用的 Schema，使用 Set 去重且保持首次出现顺序
        Set<String> schemas = new LinkedHashSet<>();
        for (ModuleMetadata module : enabledModules) {
            schemas.addAll(module.schemas());
        }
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
                List.copyOf(schemas));
    }
}
