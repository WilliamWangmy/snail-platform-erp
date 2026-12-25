package com.snail.platform.framework.archunit;

import com.snail.archfixture.bad.a01.purchase.api.LeakyApi;
import com.snail.erp.archfixture.LegacyOptionalInfraUse;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 规则入口、作用域组合与空匹配约定的测试。
 */
class SnailArchitectureRulesTest {

    private static final List<String> RULE_IDS_WITHOUT_SUBDOMAINS = List.of(
            "A-01 API_LAYER_ISOLATION",
            "A-02 API_LIGHT_DEPENDENCY",
            "A-03 SERVICE_DEPENDENCY_DIRECTION",
            "A-04 CONTROLLER_LAYERING",
            "A-06 NO_CROSS_SERVICE_DATA_OR_TX",
            "A-07 OPTIONAL_INFRA_ISOLATION",
            "A-08 NO_LOCALE_SET_DEFAULT",
            "A-09 BUSINESS_I18N_CONTRACT");

    private static final List<String> RULE_IDS_WITH_SUBDOMAINS = List.of(
            "A-01 API_LAYER_ISOLATION",
            "A-02 API_LIGHT_DEPENDENCY",
            "A-03 SERVICE_DEPENDENCY_DIRECTION",
            "A-04 CONTROLLER_LAYERING",
            "A-05 SUBDOMAIN_ISOLATION",
            "A-06 NO_CROSS_SERVICE_DATA_OR_TX",
            "A-07 OPTIONAL_INFRA_ISOLATION",
            "A-08 NO_LOCALE_SET_DEFAULT",
            "A-09 BUSINESS_I18N_CONTRACT");

    @Test
    void baselineWithoutSubdomainsReturnsPlatformRulesInStableOrder() {
        ArchitectureScope scope = ArchitectureScope.builder().services("com.acme.purchase").build();

        List<ArchRule> rules = SnailArchitectureRules.baseline(scope);

        assertEquals(8, rules.size());
        assertRuleIds(rules, RULE_IDS_WITHOUT_SUBDOMAINS);
        assertTrue(rules.stream().allMatch(rule -> rule.getDescription().contains("services=[com.acme.purchase]")));
        assertThrows(UnsupportedOperationException.class,
                () -> rules.add(SnailArchitectureRules.API_MUST_NOT_DEPEND_ON_IMPLEMENTATION));
    }

    @Test
    void baselineIncludesSubdomainIsolationOnlyWhenSubdomainsAreDeclared() {
        ArchitectureScope scope = ArchitectureScope.builder()
                .subdomains("com.acme.wms", "com.acme.wms.wms", "com.acme.wms.tms")
                .build();

        List<ArchRule> rules = SnailArchitectureRules.baseline(scope);

        assertEquals(9, rules.size());
        assertRuleIds(rules, RULE_IDS_WITH_SUBDOMAINS);
        assertTrue(rules.get(4).getDescription().contains("com.acme.wms.wms"));
        assertTrue(rules.get(4).getDescription().contains("com.acme.wms.tms"));
    }

    @Test
    void rulesForIsAnEquivalentReadOnlyEntry() {
        ArchitectureScope scope = ArchitectureScope.builder().services("com.acme.purchase").build();

        List<ArchRule> baseline = SnailArchitectureRules.baseline(scope);
        List<ArchRule> alias = SnailArchitectureRules.rulesFor(scope);

        assertNotSame(baseline, alias);
        assertRuleIds(alias, RULE_IDS_WITHOUT_SUBDOMAINS);
        assertEquals(descriptions(baseline), descriptions(alias));
        assertThrows(UnsupportedOperationException.class,
                () -> alias.add(SnailArchitectureRules.API_MUST_NOT_DEPEND_ON_IMPLEMENTATION));
    }

    @Test
    void rejectsNullScope() {
        assertThrows(NullPointerException.class, () -> SnailArchitectureRules.baseline(null));
        assertThrows(NullPointerException.class, () -> SnailArchitectureRules.rulesFor(null));
    }

    @Test
    void everyRuleFailsOnEmptyImportedClassesInProductionScope() {
        JavaClasses empty = new ClassFileImporter().importPackages("com.acme.absent.fixture");
        ArchitectureScope scope = ArchitectureScope.builder().services("com.acme.purchase").build();

        assertEquals(0, empty.size());
        for (ArchRule rule : SnailArchitectureRules.baseline(scope)) {
            AssertionError error = assertThrows(AssertionError.class, () -> rule.evaluate(empty),
                    () -> "规则未对空匹配失败关闭: " + rule.getDescription());
            assertTrue(error.getMessage().contains("failed to check any classes"),
                    () -> "空匹配失败信息不明确: " + error.getMessage());
        }
    }

    @Test
    void explicitEmptySelfTestScopeAllowsEmptyImportedClasses() {
        JavaClasses empty = new ClassFileImporter().importPackages("com.acme.absent.fixture");
        ArchitectureScope scope = ArchitectureScope.emptyForRuleSelfTest();

        List<ArchRule> rules = SnailArchitectureRules.baseline(scope);

        assertEquals(8, rules.size());
        assertRuleIds(rules, RULE_IDS_WITHOUT_SUBDOMAINS);
        assertTrue(rules.stream().allMatch(rule -> rule.getDescription().contains("selfTestEmpty=true")));
        for (ArchRule rule : rules) {
            EvaluationResult result = rule.evaluate(empty);
            assertFalse(result.hasViolation(), () -> "自测空作用域不应失败: " + result.getFailureReport());
            assertTrue(result.getFailureReport().getDetails().isEmpty());
        }
    }

    @Test
    void keepsLegacyApiConstantExecutable() {
        JavaClasses classes = new ClassFileImporter().importClasses(LeakyApi.class);

        EvaluationResult result = SnailArchitectureRules.API_MUST_NOT_DEPEND_ON_IMPLEMENTATION.evaluate(classes);

        assertTrue(result.hasViolation());
        assertEquals(2, result.getFailureReport().getDetails().size());
        assertTrue(result.getFailureReport().getDetails().stream().anyMatch(line -> line.contains("PurchaseApp")));
        assertTrue(result.getFailureReport().getDetails().stream().anyMatch(line -> line.contains("SalesInternal")));
    }

    @Test
    void keepsLegacyOptionalInfrastructureConstantExecutable() {
        JavaClasses classes = new ClassFileImporter().importClasses(LegacyOptionalInfraUse.class);

        EvaluationResult result =
                SnailArchitectureRules.ERP_SERVICES_MUST_NOT_REFERENCE_OPTIONAL_INFRA_API.evaluate(classes);

        assertTrue(result.hasViolation());
        assertEquals(2, result.getFailureReport().getDetails().size());
        assertTrue(result.getFailureReport().getDetails().stream().anyMatch(line -> line.contains("NacosClient")));
        assertTrue(result.getFailureReport().getDetails().stream().anyMatch(line -> line.contains("RocketMQTemplate")));
    }

    private static void assertRuleIds(List<ArchRule> rules, List<String> expectedIds) {
        for (int index = 0; index < expectedIds.size(); index++) {
            String expectedId = expectedIds.get(index);
            String description = rules.get(index).getDescription();
            assertTrue(description.startsWith(expectedId),
                    () -> "规则顺序或编号不符合预期: 期望 " + expectedId + "，实际 " + description);
        }
    }

    private static List<String> descriptions(List<ArchRule> rules) {
        return rules.stream().map(ArchRule::getDescription).toList();
    }
}
