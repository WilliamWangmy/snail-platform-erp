package com.snail.platform.framework.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.snail.platform.framework.bootstrap.deployment.DeploymentReport;
import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import org.junit.jupiter.api.Test;

/**
 * 验证装配报告测试构造器的默认值、全字段覆盖、判定语义与独立不可变快照。
 */
class DeploymentReportTestBuilderTest {

    @Test
    void buildsValidReportWithMinimalDefaults() {
        DeploymentReportTestBuilder builder = DeploymentReportTestBuilder.report();
        DeploymentReport report = builder.build();

        assertThat(report).isInstanceOf(DeploymentReport.class);
        assertThat(report.deploymentName()).isEqualTo("test-deployment");
        assertThat(report.eventMode()).isEqualTo("outbox-local");
        assertThat(report.gatewayProvider()).isEqualTo("none");
        assertThat(report.enabledModuleIds()).isEmpty();
        assertThat(report.modules()).isEmpty();
        assertThat(report.missingStrongDependencies()).isEmpty();
        assertThat(report.missingOptionalDependencies()).isEmpty();
        assertThat(report.dependencyCycles()).isEmpty();
        assertThat(report.schemas()).isEmpty();
        assertThat(report.moduleSchemas()).isEmpty();
        assertThat(report.unconfiguredModuleIds()).isEmpty();
        assertThat(report.capabilities()).isEmpty();
        assertThat(report.degradedCapabilities()).isEmpty();
        assertThat(report.valid()).isTrue();
        assertThatCode(report::requireValid).doesNotThrowAnyException();
    }

    @Test
    void overridesAllReportFieldsThroughFluentMethods() {
        ModuleMetadata purchase = ModuleMetadataTestBuilder.module("snail-erp-purchase")
                .name("采购管理").provides("purchase.order").build();
        ModuleMetadata inventory = ModuleMetadataTestBuilder.module("snail-erp-inventory")
                .name("库存管理").provides("inventory.stock").build();
        Map<String, List<String>> moduleSchemas = new LinkedHashMap<>();
        moduleSchemas.put("snail-erp-purchase", List.of("snail_erp_purchase"));
        moduleSchemas.put("snail-erp-inventory", List.of("snail_erp_inventory", "snail_erp_inventory_ext"));

        DeploymentReport report = DeploymentReportTestBuilder.report()
                .deploymentName("erp-test-deployment")
                .eventMode("mq")
                .gatewayProvider("apisix")
                .enabledModuleIds("snail-erp-purchase", "snail-erp-inventory")
                .modules(purchase, inventory)
                .missingStrongDependencies("snail-erp-purchase -> missing.strong")
                .missingOptionalDependencies("snail-erp-inventory -> missing.optional")
                .dependencyCycles("snail-erp-purchase -> snail-erp-inventory -> snail-erp-purchase")
                .schemas("snail_erp_purchase", "snail_erp_inventory", "snail_erp_inventory_ext")
                .moduleSchemas(moduleSchemas)
                .unconfiguredModuleIds("snail-erp-sales", "snail-erp-finance")
                .capabilities("purchase.order", "inventory.stock")
                .degradedCapabilities("inventory.stock")
                .build();

        assertThat(report.deploymentName()).isEqualTo("erp-test-deployment");
        assertThat(report.eventMode()).isEqualTo("mq");
        assertThat(report.gatewayProvider()).isEqualTo("apisix");
        assertThat(report.enabledModuleIds()).containsExactly("snail-erp-purchase", "snail-erp-inventory");
        assertThat(report.modules()).containsExactly(purchase, inventory);
        assertThat(report.missingStrongDependencies()).containsExactly("snail-erp-purchase -> missing.strong");
        assertThat(report.missingOptionalDependencies())
                .containsExactly("snail-erp-inventory -> missing.optional");
        assertThat(report.dependencyCycles())
                .containsExactly("snail-erp-purchase -> snail-erp-inventory -> snail-erp-purchase");
        assertThat(report.schemas()).containsExactly(
                "snail_erp_purchase", "snail_erp_inventory", "snail_erp_inventory_ext");
        assertThat(report.moduleSchemas()).containsEntry("snail-erp-purchase", List.of("snail_erp_purchase"))
                .containsEntry("snail-erp-inventory",
                        List.of("snail_erp_inventory", "snail_erp_inventory_ext"));
        assertThat(report.unconfiguredModuleIds()).containsExactly("snail-erp-sales", "snail-erp-finance");
        assertThat(report.capabilities()).containsExactly("purchase.order", "inventory.stock");
        assertThat(report.degradedCapabilities()).containsExactly("inventory.stock");
        assertThat(report.valid()).isFalse();
    }

    @Test
    void overridesAllCollectionFieldsAndSnapshotsInputs() {
        ModuleMetadata module = ModuleMetadataTestBuilder.module("collection-module").build();
        ModuleMetadata other = ModuleMetadataTestBuilder.module("other-module").build();
        List<String> enabledModuleIds = new ArrayList<>(List.of("collection-module"));
        List<ModuleMetadata> modules = new ArrayList<>(List.of(module));
        List<String> missingStrong = new ArrayList<>(List.of("collection-module -> absent"));
        List<String> missingOptional = new ArrayList<>(List.of("collection-module -> optional-absent"));
        List<String> cycles = new ArrayList<>(List.of("collection-module -> collection-module"));
        List<String> schemas = new ArrayList<>(List.of("schema_collection"));
        List<String> mappedSchemas = new ArrayList<>(List.of("schema_collection"));
        Map<String, List<String>> moduleSchemas = new LinkedHashMap<>();
        moduleSchemas.put("collection-module", mappedSchemas);
        List<String> unconfiguredModuleIds = new ArrayList<>(List.of("unused-module"));
        Set<String> capabilities = new LinkedHashSet<>(List.of("cap.a", "cap.b"));
        Set<String> degradedCapabilities = new LinkedHashSet<>(List.of("cap.b"));

        DeploymentReportTestBuilder builder = DeploymentReportTestBuilder.report()
                .enabledModuleIds(enabledModuleIds)
                .modules(modules)
                .missingStrongDependencies(missingStrong)
                .missingOptionalDependencies(missingOptional)
                .dependencyCycles(cycles)
                .schemas(schemas)
                .moduleSchemas(moduleSchemas)
                .unconfiguredModuleIds(unconfiguredModuleIds)
                .capabilities(capabilities)
                .degradedCapabilities(degradedCapabilities);

        enabledModuleIds.add("mutated");
        modules.add(other);
        missingStrong.add("mutated");
        missingOptional.add("mutated");
        cycles.add("mutated");
        schemas.add("mutated");
        mappedSchemas.add("mutated");
        moduleSchemas.put("mutated", List.of("mutated"));
        unconfiguredModuleIds.add("mutated");
        capabilities.add("cap.c");
        degradedCapabilities.add("cap.c");
        DeploymentReport report = builder.build();

        assertThat(report.enabledModuleIds()).containsExactly("collection-module");
        assertThat(report.modules()).containsExactly(module);
        assertThat(report.missingStrongDependencies()).containsExactly("collection-module -> absent");
        assertThat(report.missingOptionalDependencies()).containsExactly("collection-module -> optional-absent");
        assertThat(report.dependencyCycles()).containsExactly("collection-module -> collection-module");
        assertThat(report.schemas()).containsExactly("schema_collection");
        assertThat(report.moduleSchemas()).containsOnlyKeys("collection-module");
        assertThat(report.moduleSchemas().get("collection-module")).containsExactly("schema_collection");
        assertThat(report.unconfiguredModuleIds()).containsExactly("unused-module");
        assertThat(report.capabilities()).containsExactly("cap.a", "cap.b");
        assertThat(report.degradedCapabilities()).containsExactly("cap.b");
        assertThatThrownBy(() -> report.enabledModuleIds().add("x"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> report.modules().add(module)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> report.missingStrongDependencies().add("x"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> report.moduleSchemas().put("x", List.of()))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> report.moduleSchemas().get("collection-module").add("x"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> report.capabilities().add("x")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> report.degradedCapabilities().add("x"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void derivesValidityOnlyFromMissingStrongDependenciesAndCycles() {
        DeploymentReport missingStrong = DeploymentReportTestBuilder.report()
                .missingStrongDependencies("module.a -> module.missing")
                .dependencyCycles("module.a -> module.b -> module.a")
                .build();
        DeploymentReport missingOptional = DeploymentReportTestBuilder.report()
                .missingOptionalDependencies("module.a -> module.optional")
                .degradedCapabilities("capability.optional")
                .build();
        DeploymentReport cyclic = DeploymentReportTestBuilder.report()
                .dependencyCycles("module.a -> module.a")
                .build();

        assertThat(missingStrong.valid()).isFalse();
        assertThatThrownBy(missingStrong::requireValid)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Invalid deployment 'test-deployment'")
                .hasMessageContaining("missing strong dependencies")
                .hasMessageContaining("module.a -> module.missing")
                .hasMessageContaining("dependency cycles")
                .hasMessageContaining("module.a -> module.b -> module.a");
        assertThat(cyclic.valid()).isFalse();
        assertThatThrownBy(cyclic::requireValid)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("dependency cycles");
        assertThat(missingOptional.valid()).isTrue();
        assertThatCode(missingOptional::requireValid).doesNotThrowAnyException();
    }

    @Test
    void preservesRawFieldValuesWithoutRecomputingDeploymentSemantics() {
        DeploymentReport report = DeploymentReportTestBuilder.report()
                .deploymentName("")
                .eventMode("custom-mode")
                .gatewayProvider("custom-gateway")
                .enabledModuleIds("module.not-in-modules")
                .modules(ModuleMetadataTestBuilder.module("different-module").requires("missing").build())
                .missingOptionalDependencies("raw optional entry")
                .schemas("schema.not-in-module-schemas")
                .moduleSchemas(Map.of("mapped.module", List.of("other-schema")))
                .unconfiguredModuleIds("also.enabled")
                .capabilities("cap.raw")
                .degradedCapabilities("cap.not-in-capabilities")
                .build();

        assertThat(report.deploymentName()).isEmpty();
        assertThat(report.eventMode()).isEqualTo("custom-mode");
        assertThat(report.gatewayProvider()).isEqualTo("custom-gateway");
        assertThat(report.enabledModuleIds()).containsExactly("module.not-in-modules");
        assertThat(report.modules()).extracting(ModuleMetadata::id).containsExactly("different-module");
        assertThat(report.missingOptionalDependencies()).containsExactly("raw optional entry");
        assertThat(report.schemas()).containsExactly("schema.not-in-module-schemas");
        assertThat(report.moduleSchemas()).containsEntry("mapped.module", List.of("other-schema"));
        assertThat(report.unconfiguredModuleIds()).containsExactly("also.enabled");
        assertThat(report.capabilities()).containsExactly("cap.raw");
        assertThat(report.degradedCapabilities()).containsExactly("cap.not-in-capabilities");
        assertThat(report.valid()).isTrue();
    }

    @Test
    void returnsIndependentImmutableSnapshotForEachBuild() {
        DeploymentReportTestBuilder builder = DeploymentReportTestBuilder.report()
                .deploymentName("first").capabilities("cap.a");
        DeploymentReport first = builder.build();
        DeploymentReport second = builder.build();
        builder.deploymentName("second").capabilities("cap.b");
        DeploymentReport third = builder.build();

        assertThat(second).isNotSameAs(first).isEqualTo(first);
        assertThat(first.deploymentName()).isEqualTo("first");
        assertThat(first.capabilities()).containsExactly("cap.a");
        assertThat(third.deploymentName()).isEqualTo("second");
        assertThat(third.capabilities()).containsExactly("cap.b");
    }
}
