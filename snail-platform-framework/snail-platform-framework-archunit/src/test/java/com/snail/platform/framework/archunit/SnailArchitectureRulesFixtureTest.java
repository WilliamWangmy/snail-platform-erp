package com.snail.platform.framework.archunit;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 以独立测试夹具验证九条规则的正例、反例与违规定位信息。
 */
class SnailArchitectureRulesFixtureTest {

    private static final String PREFIX = "com.snail.archfixture.";

    @Test
    void cleanFixturesSatisfyTheWholeScopedBaseline() {
        ArchitectureScope scope = ArchitectureScope.builder()
                .services(PREFIX + "clean.purchase", PREFIX + "clean.sales")
                .subdomains(PREFIX + "clean.wms", PREFIX + "clean.wms.wms", PREFIX + "clean.wms.tms")
                .infrastructureAdapters(PREFIX + "clean.purchase.infrastructure.adapter.nacos")
                .i18nAdapters(PREFIX + "clean.purchase.infrastructure.adapter.i18n")
                .build();
        JavaClasses classes = new ClassFileImporter().importPackages(PREFIX + "clean");

        assertTrue(classes.size() > 0);
        assertEquals(9, SnailArchitectureRules.baseline(scope).size());
        for (ArchRule rule : SnailArchitectureRules.baseline(scope)) {
            EvaluationResult result = rule.evaluate(classes);
            assertFalse(result.hasViolation(), () -> "正例夹具被误报:\n" + rule.getDescription()
                    + "\n" + result.getFailureReport().getDetails());
            assertTrue(result.getFailureReport().getDetails().isEmpty());
        }
    }

    @Test
    void a01FlagsApiDependingOnOwnApplicationAndForeignDomain() {
        ArchitectureScope scope = ArchitectureScope.builder()
                .services(PREFIX + "bad.a01.purchase", PREFIX + "bad.a01.sales")
                .build();

        List<String> details = violations(scope, "A-01 API_LAYER_ISOLATION", PREFIX + "bad.a01");

        assertEquals(2, details.size(), () -> String.join("\n", details));
        assertTarget(details, "PurchaseApp");
        assertTarget(details, "SalesInternal");
    }

    @Test
    void a02FlagsPersistenceWebAndDataAccessDependenciesInApi() {
        ArchitectureScope scope = ArchitectureScope.builder().services(PREFIX + "bad.a02.order").build();

        List<String> details = violations(scope, "A-02 API_LIGHT_DEPENDENCY", PREFIX + "bad.a02");

        assertEquals(4, details.size(), () -> String.join("\n", details));
        assertTarget(details, "MybatisPlusInterceptor");
        assertTarget(details, "HttpServlet");
        assertTarget(details, "OrderRecordMapper");
        assertTarget(details, "OrderEntity");
    }

    @Test
    void a03FlagsServiceCoreAccessingForeignImplementationAndStarter() {
        ArchitectureScope scope = ArchitectureScope.builder()
                .services(PREFIX + "bad.a03.purchase", PREFIX + "bad.a03.sales")
                .build();

        List<String> details = violations(scope, "A-03 SERVICE_DEPENDENCY_DIRECTION", PREFIX + "bad.a03");

        assertEquals(3, details.size(), () -> String.join("\n", details));
        assertTarget(details, "SalesOrder");
        assertTarget(details, "SalesInternal");
        assertTarget(details, "SalesStarter");
    }

    @Test
    void a04FlagsControllerDependenciesOnDomainInfrastructureAndRepository() {
        ArchitectureScope scope = ArchitectureScope.builder().services(PREFIX + "bad.a04.order").build();

        List<String> details = violations(scope, "A-04 CONTROLLER_LAYERING", PREFIX + "bad.a04");

        assertEquals(5, details.size(), () -> String.join("\n", details));
        assertEquals(2, details.stream().filter(line -> line.contains("OrderAggregate")).count(), () -> String.join("\n", details));
        assertTarget(details, "OrderInfrastructure");
        assertTarget(details, "OrderMapper");
        assertTarget(details, "OrderRepository");
        assertTrue(details.stream().anyMatch(line -> line.contains("RestOrderController")));
        assertTrue(details.stream().anyMatch(line -> line.contains("LegacyOrderController")));
    }

    @Test
    void a04FlagsControllersInheritingControllerAnnotationsFromSuperclassAndInterface() {
        ArchitectureScope scope = ArchitectureScope.builder().services(PREFIX + "bad.a04inherit.order").build();

        List<String> details = violations(scope, "A-04 CONTROLLER_LAYERING", PREFIX + "bad.a04inherit");

        assertEquals(2, details.size(), () -> String.join("\n", details));
        assertTrue(details.stream().anyMatch(line ->
                line.contains("InheritedController") && line.contains("OrderAggregate")));
        assertTrue(details.stream().anyMatch(line ->
                line.contains("InterfaceInheritedController") && line.contains("OrderInfrastructure")));
    }

    @Test
    void a05FlagsOnlySiblingSubdomainInternalAccess() {
        ArchitectureScope scope = ArchitectureScope.builder()
                .subdomains(PREFIX + "bad.a05.wms", PREFIX + "bad.a05.wms.wms", PREFIX + "bad.a05.wms.tms")
                .build();

        List<String> details = violations(scope, "A-05 SUBDOMAIN_ISOLATION", PREFIX + "bad.a05");

        assertEquals(2, details.size(), () -> String.join("\n", details));
        assertTarget(details, "TmsOrder");
        assertTarget(details, "TmsInternal");
        assertFalse(details.stream().anyMatch(line -> line.contains("TmsView")));
        assertFalse(details.stream().anyMatch(line -> line.contains("WmsOrder")));
    }

    @Test
    void a06FlagsForeignDataAccessEntryPointsAndForeignTransactionManager() {
        ArchitectureScope scope = ArchitectureScope.builder()
                .services(PREFIX + "bad.a06.order", PREFIX + "bad.a06.wms")
                .build();

        List<String> details = violations(scope, "A-06 NO_CROSS_SERVICE_DATA_OR_TX", PREFIX + "bad.a06");

        assertEquals(4, details.size(), () -> String.join("\n", details));
        assertTarget(details, "WmsRepository");
        assertTarget(details, "WmsJdbcTemplate");
        assertTarget(details, "WmsModuleDataAccess");
        assertTrue(details.stream().anyMatch(line -> line.contains("wmsTransactionManager")));
        assertFalse(details.stream().anyMatch(line -> line.contains("purchaseTransactionManager")));
        assertFalse(details.stream().anyMatch(line -> line.contains("OrderPersistenceGateway")));
        assertFalse(details.stream().anyMatch(line -> line.contains("InnerRepository")));
        assertFalse(details.stream().anyMatch(line -> line.contains("javax.sql.DataSource")));
    }

    @Test
    void a07AllowsDeclaredAdapterNamespacesOnly() {
        ArchitectureScope scope = ArchitectureScope.builder()
                .services(PREFIX + "bad.a07.purchase")
                .infrastructureAdapters(
                        PREFIX + "bad.a07.purchase.infrastructure.adapter.nacos",
                        PREFIX + "bad.a07.purchase.infrastructure.adapter.rocketmq",
                        PREFIX + "bad.a07.purchase.infrastructure.adapter.rabbitmq",
                        PREFIX + "bad.a07.purchase.infrastructure.adapter.apisix")
                .build();

        List<String> details = violations(scope, "A-07 OPTIONAL_INFRA_ISOLATION", PREFIX + "bad.a07");

        assertEquals(5, details.size(), () -> String.join("\n", details));
        assertTrue(details.stream().anyMatch(line -> line.contains("BadPurchaseApp") && line.contains("NacosClient")));
        assertTrue(details.stream().anyMatch(line -> line.contains("BadPurchaseApp") && line.contains("RocketMQTemplate")));
        assertTrue(details.stream().anyMatch(line -> line.contains("BadPurchaseApp") && line.contains("RabbitTemplate")));
        assertTrue(details.stream().anyMatch(line -> line.contains("BadPurchaseApp") && line.contains("ApisixClient")));
        assertTrue(details.stream().anyMatch(line -> line.contains("HiddenNacosAdapter")));
        assertFalse(details.stream().anyMatch(line ->
                line.contains("bad.a07.purchase.infrastructure.adapter.nacos.NacosAdapter")));
        assertFalse(details.stream().anyMatch(line ->
                line.contains("bad.a07.purchase.infrastructure.adapter.rocketmq.RocketMqAdapter")));
        assertFalse(details.stream().anyMatch(line ->
                line.contains("bad.a07.purchase.infrastructure.adapter.rabbitmq.RabbitMqAdapter")));
        assertFalse(details.stream().anyMatch(line ->
                line.contains("bad.a07.purchase.infrastructure.adapter.apisix.ApisixAdapter")));
    }

    @Test
    void a08FlagsBothLocaleSetDefaultOverloads() {
        ArchitectureScope scope = ArchitectureScope.builder().services(PREFIX + "bad.a08").build();

        List<String> details = violations(scope, "A-08 NO_LOCALE_SET_DEFAULT", PREFIX + "bad.a08");

        assertEquals(2, details.size(), () -> String.join("\n", details));
        assertTrue(details.stream().anyMatch(line -> line.contains("setDefaultLocale()")));
        assertTrue(details.stream().anyMatch(line -> line.contains("setDefaultLocaleForCategory()")));
        assertFalse(details.stream().anyMatch(line -> line.contains("readDefaultLocale()")));
    }

    @Test
    void a08FlagsDirectCallsLambdaCallsAndMethodReferences() {
        ArchitectureScope scope = ArchitectureScope.builder().services(PREFIX + "bad.a08ref").build();

        List<String> details = violations(scope, "A-08 NO_LOCALE_SET_DEFAULT", PREFIX + "bad.a08ref");

        assertEquals(4, details.size(), () -> String.join("\n", details));
        assertEquals(2, details.stream().filter(line -> line.contains("MethodReferenceLocaleUse")).count(),
                () -> String.join("\n", details));
        assertEquals(2, details.stream().filter(line -> line.contains("DirectAndLambdaLocaleUse")).count(),
                () -> String.join("\n", details));
        assertTrue(details.stream().allMatch(line -> line.contains("Locale.setDefault")),
                () -> String.join("\n", details));
        assertTrue(details.stream().anyMatch(line -> line.contains("oneArg()")),
                () -> String.join("\n", details));
        assertTrue(details.stream().anyMatch(line -> line.contains("twoArg()")),
                () -> String.join("\n", details));
    }

    @Test
    void a06CoversInheritedAndComposedTransactionalBindingsWithoutFlaggingDeclarations() {
        ArchitectureScope scope = ArchitectureScope.builder()
                .services(PREFIX + "bad.a06tx.order", PREFIX + "bad.a06tx.wms")
                .build();

        List<String> details = violations(scope, "A-06 NO_CROSS_SERVICE_DATA_OR_TX", PREFIX + "bad.a06tx");

        assertEquals(8, details.size(), () -> String.join("\n", details));
        assertDetail(details, "InheritedTxUseCase", "inheritedForeignManager", "wmsTransactionManager");
        assertDetail(details, "InheritedTxUseCase", "inheritedForeignValueAlias", "wmsTransactionManager");
        assertDetail(details, "InterfaceTxUseCase", "contractForeignManager", "wmsTransactionManager");
        assertDetail(details, "InterfaceTxUseCase", "contractForeignValueAlias", "wmsTransactionManager");
        assertDetail(details, "SharedMetaTxUseCase", "sharedMeta", "wmsTransactionManager");
        assertDetail(details, "OverriddenTxUseCase", "inheritedForeignValueAlias", "wmsTransactionManager");
        assertDetail(details, "ClassLevelSharedMetaUseCase", "wmsTransactionManager");
        assertDetail(details, "InheritedClassTxUseCase", "wmsTransactionManager");
        assertFalse(details.stream().anyMatch(line -> line.contains("OverriddenTxUseCase")
                && line.contains("inheritedForeignManager")), () -> String.join("\n", details));
        assertFalse(details.stream().anyMatch(line -> line.contains("inheritedOwnManager")
                || line.contains("inheritedDefaultManager") || line.contains("contractOwnManager")),
                () -> String.join("\n", details));
    }

    @Test
    void a09FlagsDirectMessageParsingAndAllowsDeclaredI18nAdapter() {
        ArchitectureScope scope = ArchitectureScope.builder()
                .services(PREFIX + "bad.a09.order")
                .i18nAdapters(PREFIX + "bad.a09.order.infrastructure.i18n")
                .build();

        List<String> details = violations(scope, "A-09 BUSINESS_I18N_CONTRACT", PREFIX + "bad.a09");

        assertEquals(2, details.size(), () -> String.join("\n", details));
        assertTarget(details, "ResourceBundle");
        assertTarget(details, "org.springframework.context.MessageSource");
        assertFalse(details.stream().anyMatch(line -> line.contains("MessageSourceAdapter")));
    }

    private static List<String> violations(ArchitectureScope scope, String ruleId, String fixturePackage) {
        JavaClasses classes = new ClassFileImporter().importPackages(fixturePackage);
        ArchRule rule = SnailArchitectureRules.baseline(scope).stream()
                .filter(candidate -> candidate.getDescription().startsWith(ruleId))
                .findFirst()
                .orElseThrow();

        EvaluationResult result = rule.evaluate(classes);
        assertTrue(result.hasViolation(), () -> "反例夹具未触发规则: " + ruleId);
        List<String> details = result.getFailureReport().getDetails();
        assertFalse(details.isEmpty());
        assertTrue(details.stream().allMatch(line -> line.startsWith("[" + ruleId + "]")),
                () -> String.join("\n", details));
        return details;
    }

    private static void assertTarget(List<String> details, String target) {
        assertTrue(details.stream().anyMatch(line -> line.contains(target)), () -> String.join("\n", details));
    }

    private static void assertDetail(List<String> details, String... fragments) {
        assertTrue(details.stream().anyMatch(line -> {
            for (String fragment : fragments) {
                if (!line.contains(fragment)) {
                    return false;
                }
            }
            return true;
        }), () -> String.join("\n", details));
    }
}
