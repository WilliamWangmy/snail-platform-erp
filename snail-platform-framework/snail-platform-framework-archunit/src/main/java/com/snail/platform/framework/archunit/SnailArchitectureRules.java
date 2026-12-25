package com.snail.platform.framework.archunit;

import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Snail Platform 可复用的架构约束规则库。
 *
 * <p>面向业务服务的完整基线通过 {@link #baseline(ArchitectureScope)} 按显式作用域生成，
 * 以纯 ArchUnit 规则运行，不启动 Spring、不读取数据库或网络。两个已有常量保留为兼容入口，
 * 不再代表完整基线。</p>
 */
public final class SnailArchitectureRules {

    private SnailArchitectureRules() {
    }

    /**
     * api 契约不得依赖实现层（application/domain/infrastructure）。
     *
     */
    public static final ArchRule API_MUST_NOT_DEPEND_ON_IMPLEMENTATION =
            ArchRuleDefinition.noClasses()
                    .that().resideInAPackage("..api..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("..application..", "..domain..", "..infrastructure..");

    /**
     * ERP 业务模块不得直接依赖 Nacos 或 RocketMQ 专属 API。
     *
     */
    public static final ArchRule ERP_SERVICES_MUST_NOT_REFERENCE_OPTIONAL_INFRA_API =
            ArchRuleDefinition.noClasses()
                    .that().resideInAPackage("com.snail.erp..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("com.alibaba.nacos..", "org.apache.rocketmq..");

    /**
     * 生成作用域内应执行的全部架构规则，按 A-01 至 A-09 的顺序返回。
     *
     * <p>规则只检查传入的 {@link com.tngtech.archunit.core.domain.JavaClasses}，不会自行扫描磁盘。
     * 非空作用域下每条规则都要求至少命中一类目标生产类；A-05 仅在显式声明子域时返回。
     * 调用方应导入覆盖该作用域的完整生产类集合后，用同一份类集合逐一执行返回的规则。</p>
     *
     * @param scope 显式声明的服务、子域与适配命名空间
     * @return 不可变的规则列表
     */
    public static List<ArchRule> baseline(ArchitectureScope scope) {
        Objects.requireNonNull(scope, "scope");
        List<ArchRule> rules = new ArrayList<>();
        rules.add(apiLayerIsolation(scope));
        rules.add(apiLightDependency(scope));
        rules.add(serviceDependencyDirection(scope));
        rules.add(controllerLayering(scope));
        if (!RuleScopes.allSubdomains(scope).isEmpty()) {
            rules.add(subdomainIsolation(scope));
        }
        rules.add(noCrossServiceDataOrTransaction(scope));
        rules.add(optionalInfrastructureIsolation(scope));
        rules.add(noLocaleSetDefault(scope));
        rules.add(businessI18nContract(scope));
        return List.copyOf(rules);
    }

    /**
     * {@link #baseline(ArchitectureScope)} 的同义入口，便于调用方以“该作用域的规则”命名。
     *
     * @param scope 显式声明的服务、子域与适配命名空间
     * @return 不可变的规则列表
     */
    public static List<ArchRule> rulesFor(ArchitectureScope scope) {
        return baseline(scope);
    }

    private static ArchRule apiLayerIsolation(ArchitectureScope scope) {
        ArchRule rule = ArchRuleDefinition.classes()
                .that(RuleScopes.apiClasses(scope))
                .should(RuleConditions.forbiddenDependencies(
                        RuleConditions.A01,
                        (origin, target) -> ForbiddenDependencies.isApiImplementationLeak(scope, target),
                        "api 契约不得依赖实现层或其他服务的内部类型"));
        return describe(rule, RuleConditions.A01, scope,
                "api 只允许依赖本服务或其他服务公开的 api 契约；application/domain/infrastructure/config/starter 及未公开内部包均禁止");
    }

    private static ArchRule apiLightDependency(ArchitectureScope scope) {
        ArchRule rule = ArchRuleDefinition.classes()
                .that(RuleScopes.apiClasses(scope))
                .should(RuleConditions.forbiddenDependencies(
                        RuleConditions.A02,
                        (origin, target) -> ForbiddenDependencies.isApiPersistenceOrWeb(target),
                        "api 契约不得依赖持久化、Web/Servlet 实现或数据访问类型"));
        return describe(rule, RuleConditions.A02, scope,
                "禁用依赖清单集中维护；API DTO 可使用与实现无关的校验或文档契约注解，不得引用 Mapper、Repository、数据库实体或 MVC 实现");
    }

    private static ArchRule serviceDependencyDirection(ArchitectureScope scope) {
        ArchRule rule = ArchRuleDefinition.classes()
                .that(RuleScopes.coreClasses(scope))
                .should(RuleConditions.forbiddenDependencies(
                        RuleConditions.A03,
                        (origin, target) -> {
                            String originService = RuleScopes.serviceRootOf(scope, origin);
                            return originService != null
                                    && ForbiddenDependencies.isForeignServiceInternal(scope, originService, target);
                        },
                        "服务 core 不得依赖其他服务的实现、starter 或未公开内部包"));
        return describe(rule, RuleConditions.A03, scope,
                "允许自身全部实现层、自身与其他服务公开的 api 契约以及共享框架非可选基础；starter 负责装配，不纳入本条 source");
    }

    private static ArchRule controllerLayering(ArchitectureScope scope) {
        ArchRule rule = ArchRuleDefinition.classes()
                .that(RuleScopes.controllers(scope))
                .should(RuleConditions.forbiddenDependencies(
                        RuleConditions.A04,
                        (origin, target) -> {
                            String originService = RuleScopes.serviceRootOf(scope, origin);
                            return originService != null
                                    && ForbiddenDependencies.isControllerForbiddenTarget(scope, originService, target);
                        },
                        "控制器不得直接依赖本服务 domain、infrastructure、Mapper 或 Repository"));
        return describe(rule, RuleConditions.A04, scope,
                "控制器只做契约适配与用例编排，把业务调用委托给 application 层；DTO、参数校验与 framework-web/core 契约可用");
    }

    private static ArchRule subdomainIsolation(ArchitectureScope scope) {
        ArchRule rule = ArchRuleDefinition.classes()
                .that(RuleScopes.subdomainClasses(scope))
                .should(RuleConditions.forbiddenDependencies(
                        RuleConditions.A05,
                        (origin, target) -> {
                            String originSubdomain = RuleScopes.subdomainOf(scope, origin);
                            if (originSubdomain == null) {
                                return false;
                            }
                            return ForbiddenDependencies.isForeignSubdomainInternal(
                                    originSubdomain, RuleScopes.siblingSubdomains(scope, originSubdomain), target);
                        },
                        "同一服务的不同子域不得访问对方内部包"));
        return describe(rule, RuleConditions.A05, scope,
                "跨子域只能依赖对方公开 api/事件契约或经事件交互；未纳入子域声明列表的服务级共享包与单子域服务不参与本规则");
    }

    private static ArchRule noCrossServiceDataOrTransaction(ArchitectureScope scope) {
        ArchRule rule = ArchRuleDefinition.classes()
                .that(RuleScopes.serviceClasses(scope))
                .should(RuleConditions.noCrossServiceDataAccess(scope));
        return describe(rule, RuleConditions.A06, scope,
                "服务不得直接使用其他服务的模块数据访问入口、数据源、JdbcTemplate、事务管理器、Flyway 或 Mapper，"
                        + "@Transactional 不得显式绑定可识别为其他服务的 transactionManager bean 名称");
    }

    private static ArchRule optionalInfrastructureIsolation(ArchitectureScope scope) {
        ArchRule rule = ArchRuleDefinition.classes()
                .that(RuleScopes.businessCoreAndApiOutsideInfraAdapters(scope))
                .should(RuleConditions.forbiddenDependencies(
                        RuleConditions.A07,
                        (origin, target) -> ForbiddenDependencies.isOptionalInfrastructure(target),
                        "业务服务 api/core 不得直接依赖可选基础设施专属客户端或 Spring 集成包"));
        return describe(rule, RuleConditions.A07, scope,
                "仅 ArchitectureScope 显式声明的适配器命名空间可以直接对接 Nacos、RocketMQ、RabbitMQ、APISIX 等客户端；starter 与适配器自身除外");
    }

    private static ArchRule noLocaleSetDefault(ArchitectureScope scope) {
        ArchRule rule = ArchRuleDefinition.classes()
                .that(RuleScopes.platformClasses())
                .should(RuleConditions.noLocaleSetDefault());
        return describe(rule, RuleConditions.A08, scope,
                "com.snail 下全部生产类（含框架）不得直接调用两种 Locale.setDefault；Locale 必须经 framework-i18n 上下文读写，"
                        + "规则不覆盖反射、第三方内部调用或 JVM 启动参数");
    }

    private static ArchRule businessI18nContract(ArchitectureScope scope) {
        ArchRule rule = ArchRuleDefinition.classes()
                .that(RuleScopes.businessClassesOutsideI18nAdapters(scope))
                .should(RuleConditions.forbiddenDependencies(
                        RuleConditions.A09,
                        (origin, target) -> ForbiddenDependencies.isDirectMessageEntryPoint(target),
                        "业务服务不得直接依赖 JDK ResourceBundle 或 Spring MessageSource 自行解析消息"));
        return describe(rule, RuleConditions.A09, scope,
                "业务代码应通过 framework-i18n I18nMessageResolver 获取本地化消息；framework-i18n 自身不在业务服务根包内，"
                        + "显式声明的国际化适配器命名空间可按需封装底层 MessageSource");
    }

    private static ArchRule describe(ArchRule rule, String ruleId, ArchitectureScope scope, String reason) {
        String description = ruleId + " | scope: " + scope.describe();
        return rule.as(description)
                .because(reason)
                .allowEmptyShould(scope.isEmptyForRuleSelfTest());
    }
}
