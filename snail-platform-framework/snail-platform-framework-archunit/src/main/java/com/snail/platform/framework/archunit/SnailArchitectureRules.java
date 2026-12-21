package com.snail.platform.framework.archunit;

import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;

/**
 * 可插拔架构基线规则，供各模块单元测试或 CI 质量门禁复用。
 */
public final class SnailArchitectureRules {

    private SnailArchitectureRules() {
    }

    /**
     * api 契约不得依赖实现层（application/domain/infrastructure）。
     */
    public static final ArchRule API_MUST_NOT_DEPEND_ON_IMPLEMENTATION =
            ArchRuleDefinition.noClasses()
                    .that().resideInAPackage("..api..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("..application..", "..domain..", "..infrastructure..");

    /**
     * ERP 业务模块不得直接依赖 Nacos 或 RocketMQ 专属 API。
     */
    public static final ArchRule ERP_SERVICES_MUST_NOT_REFERENCE_OPTIONAL_INFRA_API =
            ArchRuleDefinition.noClasses()
                    .that().resideInAPackage("com.snail.erp..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("com.alibaba.nacos..", "org.apache.rocketmq..");
}
