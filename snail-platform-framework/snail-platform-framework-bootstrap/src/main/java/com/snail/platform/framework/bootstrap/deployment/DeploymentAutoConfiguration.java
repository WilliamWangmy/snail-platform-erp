package com.snail.platform.framework.bootstrap.deployment;

import com.snail.platform.framework.bootstrap.module.DependencyClosureValidator;
import com.snail.platform.framework.bootstrap.module.ModuleMetadataLoader;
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
 * 强依赖缺失时 Bean 创建失败，Spring 上下文启动直接终止，实现快速失败；
 * 弱依赖缺失仅记录 WARN 日志后降级继续。报告同时以 INFO 级别输出部署组合摘要，
 * 覆盖部署名称、调用/事件/网关模式、启用模块清单与 Schema 列表。</p>
 */
@AutoConfiguration
@EnableConfigurationProperties(SnailDeploymentProperties.class)
public class DeploymentAutoConfiguration {

    /** 装配日志输出器，启动摘要与降级告警统一走该 Logger。 */
    private static final Logger log = LoggerFactory.getLogger(DeploymentAutoConfiguration.class);

    /**
     * 注册模块元数据加载器。
     *
     * @return 全新 {@link ModuleMetadataLoader} 实例，无状态可安全复用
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
     * @return 已配置好扫描位置的注册表实例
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
     * 注册部署装配器，内部复用依赖闭包校验器执行强/弱依赖判定。
     *
     * @return 全新 {@link DeploymentAssembler} 实例
     */
    @Bean
    @ConditionalOnMissingBean
    public DeploymentAssembler snailDeploymentAssembler() {
        return new DeploymentAssembler(new DependencyClosureValidator());
    }

    /**
     * 注册部署装配报告。
     *
     * <p>Bean 创建过程即完成装配校验：先输出完整摘要（INFO），
     * 弱依赖缺失逐条告警（WARN），强依赖缺失则由 requireValid() 抛出异常终止启动。</p>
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
        // 执行装配，产出包含模块清单、校验结果与 Schema 汇总的报告
        DeploymentReport report = assembler.assemble(registry, properties);
        // 输出部署组合摘要，满足启动阶段运维定位需求
        log.info("Snail deployment assembly completed.{}", report.summary());
        // 弱依赖缺失不阻断启动，但必须显式告警提示降级影响
        report.missingOptionalDependencies().forEach(missing ->
                log.warn("Optional dependency missing, degraded: {}", missing));
        // 强依赖缺失时抛出异常，Bean 创建失败即上下文启动失败
        report.requireValid();
        return report;
    }
}
