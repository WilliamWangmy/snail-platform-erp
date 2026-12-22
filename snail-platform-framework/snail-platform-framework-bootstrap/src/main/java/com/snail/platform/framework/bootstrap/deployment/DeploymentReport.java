package com.snail.platform.framework.bootstrap.deployment;

import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import java.util.List;
import java.util.StringJoiner;

/**
 * 部署装配报告：一次装配校验产生的完整快照，用于启动日志输出与快速失败判定。
 *
 * <p>报告包含当前部署单元名称、基础运行模式、启用模块清单、依赖闭包校验结果
 * 与启用模块占用的数据库 Schema 列表。强依赖缺失时 {@link #requireValid()} 抛出异常，
 * 使应用在上下文刷新阶段即启动失败，不允许带不完整依赖闭包运行。</p>
 *
 * @param deploymentName 部署单元名称（snail.deployment.name）
 * @param transportMode 服务调用模式（snail.transport.default）
 * @param eventMode 事件模式（snail.event.mode）
 * @param gatewayProvider 网关形态（snail.gateway.provider）
 * @param enabledModuleIds 配置声明的启用模块 id 列表（保持配置顺序）
 * @param modules 启用模块的元数据列表（与 enabledModuleIds 顺序一致）
 * @param missingStrongDependencies 强依赖缺失条目列表，格式为「模块 id -> 依赖 id」
 * @param missingOptionalDependencies 弱依赖缺失条目列表，格式为「模块 id -> 依赖 id」
 * @param schemas 启用模块占用的数据库 Schema 列表（按模块顺序去重）
 */
public record DeploymentReport(
        String deploymentName,
        String transportMode,
        String eventMode,
        String gatewayProvider,
        List<String> enabledModuleIds,
        List<ModuleMetadata> modules,
        List<String> missingStrongDependencies,
        List<String> missingOptionalDependencies,
        List<String> schemas) {

    public DeploymentReport {
        enabledModuleIds = enabledModuleIds == null ? List.of() : List.copyOf(enabledModuleIds);
        modules = modules == null ? List.of() : List.copyOf(modules);
        missingStrongDependencies = missingStrongDependencies == null
                ? List.of() : List.copyOf(missingStrongDependencies);
        missingOptionalDependencies = missingOptionalDependencies == null
                ? List.of() : List.copyOf(missingOptionalDependencies);
        schemas = schemas == null ? List.of() : List.copyOf(schemas);
    }

    /**
     * 判断装配是否通过依赖闭包校验。
     *
     * @return 强依赖缺失列表为空时返回 true
     */
    public boolean valid() {
        return missingStrongDependencies.isEmpty();
    }

    /**
     * 校验失败时抛出异常，供装配阶段实现快速失败。
     *
     * @throws IllegalStateException 强依赖缺失列表非空时抛出，异常消息列出全部缺失条目
     */
    public void requireValid() {
        if (!valid()) {
            throw new IllegalStateException("Missing strong dependencies in deployment '"
                    + deploymentName + "': " + missingStrongDependencies);
        }
    }

    /**
     * 生成面向启动日志的多行摘要文本。
     *
     * <p>包含部署名称、四种运行模式、启用模块数量与清单、Schema 列表、
     * 强/弱依赖校验结果，满足装配组合的运维定位需求。</p>
     *
     * @return 多行摘要字符串
     */
    public String summary() {
        // 模块清单以逗号拼接；空清单时明确输出空标记
        StringJoiner moduleJoiner = new StringJoiner(", ");
        enabledModuleIds.forEach(moduleJoiner::add);
        // Schema 清单同样以逗号拼接，供核对一服务一 Schema 边界
        StringJoiner schemaJoiner = new StringJoiner(", ");
        schemas.forEach(schemaJoiner::add);
        // 逐行组织摘要内容
        return "\n=== Snail Deployment Report ==="
                + "\ndeployment      : " + deploymentName
                + "\ntransport mode  : " + transportMode
                + "\nevent mode      : " + eventMode
                + "\ngateway provider: " + gatewayProvider
                + "\nmodules(" + enabledModuleIds.size() + ")      : " + moduleJoiner
                + "\nschemas         : " + schemaJoiner
                + "\nmissing strong  : " + missingStrongDependencies
                + "\nmissing optional: " + missingOptionalDependencies
                + "\nresult          : " + (valid() ? "VALID" : "INVALID");
    }
}
