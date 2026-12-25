package com.snail.platform.framework.archunit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ArchitectureScope 的声明、校验与不可变语义测试。
 */
class ArchitectureScopeTest {

    @Test
    void requiresAtLeastOneServiceRoot() {
        assertInvalid(() -> ArchitectureScope.builder().build(), "至少需要声明一个业务服务根包");
    }

    @Test
    void keepsDeclarationOrderAndRemovesDuplicates() {
        ArchitectureScope scope = ArchitectureScope.builder()
                .services("com.acme.purchase", "com.acme.sales", "com.acme.purchase")
                .subdomains("com.acme.wms", "com.acme.wms.tms", "com.acme.wms.wms", "com.acme.wms.tms")
                .infrastructureAdapters("com.acme.purchase.infrastructure.adapter.nacos",
                        "com.acme.purchase.infrastructure.adapter.nacos")
                .i18nAdapters("com.acme.purchase.infrastructure.i18n")
                .build();

        assertEquals(List.of("com.acme.purchase", "com.acme.sales", "com.acme.wms"), scope.serviceRootPackages());
        assertEquals(List.of("com.acme.wms.tms", "com.acme.wms.wms"),
                scope.subdomainPackages().get("com.acme.wms"));
        assertEquals(Map.of("com.acme.wms", List.of("com.acme.wms.tms", "com.acme.wms.wms")),
                scope.subdomainPackages());
        assertEquals(List.of("com.acme.purchase.infrastructure.adapter.nacos"),
                scope.infrastructureAdapterPackages());
        assertEquals(List.of("com.acme.purchase.infrastructure.i18n"), scope.i18nAdapterPackages());
        assertFalse(scope.isEmptyForRuleSelfTest());
    }

    @Test
    void returnsUnmodifiableCollectionsAndIsolatesBuiltScopeFromFurtherBuilderCalls() {
        ArchitectureScope.Builder builder = ArchitectureScope.builder()
                .services("com.acme.purchase")
                .subdomains("com.acme.wms", "com.acme.wms.wms", "com.acme.wms.tms");
        ArchitectureScope scope = builder.build();
        builder.services("com.acme.sales").subdomains("com.acme.wms", "com.acme.wms.other");

        assertEquals(List.of("com.acme.purchase", "com.acme.wms"), scope.serviceRootPackages());
        assertEquals(List.of("com.acme.wms.wms", "com.acme.wms.tms"),
                scope.subdomainPackages().get("com.acme.wms"));
        assertThrows(UnsupportedOperationException.class, () -> scope.serviceRootPackages().add("com.acme.sales"));
        assertThrows(UnsupportedOperationException.class,
                () -> scope.subdomainPackages().get("com.acme.wms").add("com.acme.wms.other"));
        assertThrows(UnsupportedOperationException.class,
                () -> scope.infrastructureAdapterPackages().add("com.acme.purchase.infrastructure.adapter.nacos"));
        assertThrows(UnsupportedOperationException.class,
                () -> scope.i18nAdapterPackages().add("com.acme.purchase.infrastructure.i18n"));
    }

    @Test
    void rejectsMissingMalformedAndReservedServiceRoots() {
        assertInvalid(() -> ArchitectureScope.builder().services((String[]) null), "不得为空");
        assertInvalid(() -> ArchitectureScope.builder().services(), "不得为空");
        assertInvalid(() -> ArchitectureScope.builder().services(" "), "合法 Java 包名");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme-purchase"), "合法 Java 包名");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase."), "合法 Java 包名");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase.api"), "api 或 starter");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase.starter"), "api 或 starter");
    }

    @Test
    void rejectsOverlappingServiceRoots() {
        assertInvalid(() -> ArchitectureScope.builder()
                .services("com.acme", "com.acme.purchase").build(), "服务根包不得重叠");
        assertInvalid(() -> ArchitectureScope.builder()
                .services("com.acme.purchase", "com.acme").build(), "服务根包不得重叠");
    }

    @Test
    void declaresSubdomainsAndImplicitlyAddsOwningService() {
        ArchitectureScope scope = ArchitectureScope.builder()
                .subdomains("com.acme.wms", "com.acme.wms.wms", "com.acme.wms.tms")
                .build();

        assertEquals(List.of("com.acme.wms"), scope.serviceRootPackages());
        assertEquals(List.of("com.acme.wms.wms", "com.acme.wms.tms"),
                scope.subdomainPackages().get("com.acme.wms"));
        assertFalse(scope.isEmptyForRuleSelfTest());
    }

    @Test
    void rejectsInvalidSubdomains() {
        assertInvalid(() -> ArchitectureScope.builder().subdomains("com.acme.wms", (String[]) null), "不得为空");
        assertInvalid(() -> ArchitectureScope.builder().subdomains("com.acme.wms"), "不得为空");
        assertInvalid(() -> ArchitectureScope.builder().subdomains(null, "com.acme.wms.wms"), "合法 Java 包名");
        assertInvalid(() -> ArchitectureScope.builder().subdomains("com.acme.wms", " "), "合法 Java 包名");
        assertInvalid(() -> ArchitectureScope.builder()
                .subdomains("com.acme.wms", "com.acme.erp.wms"), "必须位于服务根包");
        assertInvalid(() -> ArchitectureScope.builder()
                .subdomains("com.acme.wms", "com.acme.wms"), "必须位于服务根包");
        assertInvalid(() -> ArchitectureScope.builder()
                .subdomains("com.acme.wms", "com.acme.wms.api").build(), "api 或 starter");
        assertInvalid(() -> ArchitectureScope.builder()
                .subdomains("com.acme.wms", "com.acme.wms.starter").build(), "api 或 starter");
        assertInvalid(() -> ArchitectureScope.builder()
                .subdomains("com.acme.wms", "com.acme.wms.wms", "com.acme.wms.wms.tms").build(),
                "子域根包不得重叠");
    }

    @Test
    void acceptsExplicitAdapterNamespacesOutsideBusinessLayers() {
        ArchitectureScope scope = ArchitectureScope.builder()
                .services("com.acme.purchase")
                .infrastructureAdapters("com.acme.purchase.infrastructure.adapter.nacos",
                        "com.acme.purchase.infrastructure.adapter.rabbitmq")
                .i18nAdapters("com.acme.purchase.infrastructure.i18n")
                .build();

        assertEquals(List.of("com.acme.purchase.infrastructure.adapter.nacos",
                "com.acme.purchase.infrastructure.adapter.rabbitmq"), scope.infrastructureAdapterPackages());
        assertEquals(List.of("com.acme.purchase.infrastructure.i18n"), scope.i18nAdapterPackages());
        assertTrue(scope.describe().contains("infrastructureAdapters=[com.acme.purchase.infrastructure.adapter.nacos"));
    }

    @Test
    void rejectsMissingMalformedAndOverbroadAdapterNamespaces() {
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters((String[]) null), "不得为空");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters(), "不得为空");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters("not a package"), "合法 Java 包名");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters("com.acme").build(), "不得等于或覆盖服务根包");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters("com.acme.purchase").build(), "不得等于或覆盖服务根包");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters("com.acme.purchase.api.support").build(), "基础设施适配器只能声明在已声明服务或子域的 infrastructure 下");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters("com.acme.purchase.application.adapter").build(), "基础设施适配器只能声明在已声明服务或子域的 infrastructure 下");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters("com.acme.purchase.domain.adapter").build(), "基础设施适配器只能声明在已声明服务或子域的 infrastructure 下");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .i18nAdapters((String[]) null), "不得为空");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .i18nAdapters(), "不得为空");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .i18nAdapters("not a package"), "合法 Java 包名");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .i18nAdapters("com.acme").build(), "不得等于或覆盖服务根包");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .i18nAdapters("com.acme.purchase.api.i18n").build(), "国际化适配器只能声明在已声明服务或子域的 infrastructure 下");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .i18nAdapters("com.acme.purchase.application.i18n").build(), "国际化适配器只能声明在已声明服务或子域的 infrastructure 下");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .i18nAdapters("com.acme.purchase.domain.i18n").build(), "国际化适配器只能声明在已声明服务或子域的 infrastructure 下");
    }

    @Test
    void acceptsAdaptersUnderDeclaredSubdomainInfrastructure() {
        ArchitectureScope scope = ArchitectureScope.builder()
                .subdomains("com.acme.wms", "com.acme.wms.wms", "com.acme.wms.tms")
                .infrastructureAdapters("com.acme.wms.wms.infrastructure.adapter.nacos")
                .i18nAdapters("com.acme.wms.infrastructure.i18n")
                .build();

        assertEquals(List.of("com.acme.wms"), scope.serviceRootPackages());
        assertEquals(List.of("com.acme.wms.wms.infrastructure.adapter.nacos"),
                scope.infrastructureAdapterPackages());
        assertEquals(List.of("com.acme.wms.infrastructure.i18n"), scope.i18nAdapterPackages());
    }

    @Test
    void rejectsAdaptersOutsideDeclaredInfrastructureAndOverlappingKinds() {
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters("com.acme.purchase.infrastructure").build(),
                "不能声明整个 infrastructure 基础层");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters("com.acme.purchase.config").build(),
                "只能声明在已声明服务或子域的 infrastructure 下");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters("com.acme.sales.infrastructure.adapter.nacos").build(),
                "只能声明在已声明服务或子域的 infrastructure 下");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .i18nAdapters("com.acme.purchase.infrastructure").build(),
                "国际化适配器不能声明整个 infrastructure 基础层");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters("com.acme.purchase.infrastructure.adapter.shared")
                .i18nAdapters("com.acme.purchase.infrastructure.adapter.shared").build(),
                "基础设施适配器与国际化适配器命名空间不得重叠");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters("com.acme.purchase.infrastructure.adapter.shared")
                .i18nAdapters("com.acme.purchase.infrastructure.adapter.shared.i18n").build(),
                "基础设施适配器与国际化适配器命名空间不得重叠");
        assertInvalid(() -> ArchitectureScope.builder().services("com.acme.purchase")
                .infrastructureAdapters("com.acme.purchase.infrastructure.adapter.shared.i18n")
                .i18nAdapters("com.acme.purchase.infrastructure.adapter.shared").build(),
                "基础设施适配器与国际化适配器命名空间不得重叠");
        assertInvalid(() -> ArchitectureScope.builder()
                .subdomains("com.acme.purchase", "com.acme.purchase.infrastructure.sub")
                .infrastructureAdapters("com.acme.purchase.infrastructure.sub.infrastructure.adapter.nacos")
                .build(), "只能归属于一个服务或子域");
    }

    @Test
    void exposesExplicitEmptyScopeOnlyForSelfTests() {
        ArchitectureScope scope = ArchitectureScope.emptyForRuleSelfTest();

        assertTrue(scope.isEmptyForRuleSelfTest());
        assertTrue(scope.serviceRootPackages().isEmpty());
        assertTrue(scope.subdomainPackages().isEmpty());
        assertTrue(scope.infrastructureAdapterPackages().isEmpty());
        assertTrue(scope.i18nAdapterPackages().isEmpty());
        assertTrue(scope.describe().contains("selfTestEmpty=true"));
    }

    private static void assertInvalid(Executable action, String expectedMessage) {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, action);
        assertTrue(exception.getMessage().contains(expectedMessage),
                () -> "实际异常信息不包含期望内容: " + exception.getMessage());
    }
}
