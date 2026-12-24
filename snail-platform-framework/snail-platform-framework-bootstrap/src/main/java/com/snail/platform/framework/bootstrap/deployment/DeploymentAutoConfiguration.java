package com.snail.platform.framework.bootstrap.deployment;

import com.snail.platform.framework.bootstrap.module.DependencyClosureValidator;
import com.snail.platform.framework.bootstrap.module.ModuleCapabilityRegistry;
import com.snail.platform.framework.bootstrap.module.ModuleMetadataLoader;
import com.snail.platform.framework.bootstrap.module.ModuleMetadataValidator;
import com.snail.platform.framework.bootstrap.module.SchemaOwnershipValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * 部署装配自动配置：在应用启动阶段完成模块元数据扫描、依赖闭包校验与装配报告输出。
 *
 * <p>装配报告作为容器 Bean 在创建阶段执行 {@link DeploymentReport#requireValid()}：
 * 强依赖缺失或循环依赖时 Bean 创建失败，Spring 上下文启动直接终止，实现快速失败；
 * 弱依赖缺失仅记录 WARN 日志后降级继续。报告同时以 INFO 级别输出部署组合摘要。</p>
 */
@AutoConfiguration
@EnableConfigurationProperties(SnailDeploymentProperties.class)
public class DeploymentAutoConfiguration {

    /** 装配日志输出器，启动摘要与降级告警统一走该 Logger。 */
    private static final Logger log = LoggerFactory.getLogger(DeploymentAutoConfiguration.class);

    /**
     * 注册部署配置属性校验器。
     *
     * @return 配置属性校验器
     */
    @Bean
    @ConditionalOnMissingBean
    public DeploymentPropertiesValidator snailDeploymentPropertiesValidator() {
        return new DeploymentPropertiesValidator();
    }

    /**
     * 注册由启动校验生成的唯一调用计划，供远程模块与运行时共用。
     *
     * @param properties 部署配置
     * @param validator 配置属性校验器
     * @return 已冻结的有效调用计划
     */
    @Bean
    @ConditionalOnMissingBean
    public EffectiveTransportPlan snailEffectiveTransportPlan(
            SnailDeploymentProperties properties, DeploymentPropertiesValidator validator) {
        return validator.validateAndPlan(properties);
    }

    /**
     * 注册模块元数据校验器。
     *
     * @return 元数据校验器
     */
    @Bean
    @ConditionalOnMissingBean
    public ModuleMetadataValidator snailModuleMetadataValidator() {
        return new ModuleMetadataValidator();
    }

    /**
     * 注册 Schema 独占校验器。
     *
     * @return Schema 校验器
     */
    @Bean
    @ConditionalOnMissingBean
    public SchemaOwnershipValidator snailSchemaOwnershipValidator() {
        return new SchemaOwnershipValidator();
    }

    /**
     * 注册模块元数据加载器。
     *
     * @return 全新 {@link ModuleMetadataLoader} 实例
     */
    @Bean
    @ConditionalOnMissingBean
    public ModuleMetadataLoader snailModuleMetadataLoader() {
        return new ModuleMetadataLoader();
    }

    /**
     * 注册模块元数据注册表，按配置的资源位置模式扫描全部元数据文件。
     *
     * @param loader 元数据加载器
     * @param properties 部署配置（读取 metadata-locations 列表）
     * @return 已配置扫描位置的注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public ModuleMetadataRegistry snailModuleMetadataRegistry(ModuleMetadataLoader loader,
                                                              SnailDeploymentProperties properties) {
        // PathMatchingResourcePatternResolver 支持 classpath*: 与通配符模式，可跨 jar 收集同名资源
        return new ModuleMetadataRegistry(loader,
                new PathMatchingResourcePatternResolver(),
                properties.getDeployment().getMetadataLocations());
    }

    /**
     * 注册部署装配器，组合配置、元数据、Schema 与依赖闭包校验器。
     *
     * @param metadataValidator 元数据校验器
     * @param schemaValidator Schema 独占校验器
     * @param propertiesValidator 配置属性校验器
     * @return 装配器实例
     */
    @Bean
    @ConditionalOnMissingBean
    public DeploymentAssembler snailDeploymentAssembler(
            ModuleMetadataValidator metadataValidator,
            SchemaOwnershipValidator schemaValidator,
            DeploymentPropertiesValidator propertiesValidator) {
        return new DeploymentAssembler(
                new DependencyClosureValidator(),
                metadataValidator,
                schemaValidator,
                propertiesValidator);
    }

    /**
     * 注册部署装配报告。
     *
     * <p>Bean 创建过程即完成装配校验：先输出完整摘要（INFO），
     * 弱依赖与未启用模块逐条告警（WARN），强依赖缺失或循环依赖由 requireValid() 抛出异常终止启动。</p>
     *
     * @param registry 模块元数据注册表
     * @param assembler 部署装配器
     * @param properties 部署配置
     * @return 通过快速失败校验的装配报告
     */
    @Bean
    @ConditionalOnMissingBean
    public DeploymentReport snailDeploymentReport(ModuleMetadataRegistry registry,
                                                  DeploymentAssembler assembler,
                                                  SnailDeploymentProperties properties) {
        // 执行装配，产出包含模块清单、校验结果、Schema 与能力信息的报告
        DeploymentReport report = assembler.assemble(registry, properties);
        // 输出部署组合摘要，满足启动阶段运维定位需求
        log.info("Snail deployment assembly completed.{}", report.summary());
        // 弱依赖缺失不阻断启动，但必须显式告警提示降级影响
        report.missingOptionalDependencies().forEach(missing ->
                log.warn("Optional dependency missing, degraded: {}", missing));
        // 扫描到但未启用的模块提示配置漂移，便于排查 POM 与配置不一致
        report.unconfiguredModuleIds().forEach(moduleId ->
                log.warn("Module metadata scanned but not enabled in deployment: {}", moduleId));
        // 强依赖缺失或循环依赖时抛出异常，Bean 创建失败即上下文启动失败
        report.requireValid();
        return report;
    }

    /**
     * 注册模块能力注册表，暴露启用能力与降级能力信息。
     *
     * @param report 部署装配报告
     * @return 能力注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public ModuleCapabilityRegistry snailModuleCapabilityRegistry(DeploymentReport report) {
        return ModuleCapabilityRegistry.of(report.capabilities(), report.degradedCapabilities());
    }
}
