package com.snail.platform.framework.bootstrap.module;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 模块能力注册表测试。
 */
class ModuleCapabilityRegistryTest {

    @Test
    void shouldKeepEnabledModuleAndProvidesOrder() {
        ModuleMetadata zeta = module("snail-erp-zeta", List.of("zeta.a", "zeta.b"));
        ModuleMetadata alpha = module("snail-erp-alpha", List.of("alpha.a"));

        ModuleCapabilityRegistry registry = ModuleCapabilityRegistry.from(
                List.of(zeta, alpha),
                List.of("snail-erp-zeta -> snail-erp-missing"));

        assertThat(new ArrayList<>(registry.capabilities()))
                .containsExactly("zeta.a", "zeta.b", "alpha.a");
        assertThat(new ArrayList<>(registry.degradedCapabilities()))
                .containsExactly("zeta.a", "zeta.b");
        assertThat(registry.isDegraded("zeta.a")).isTrue();
        assertThat(registry.isDegraded("alpha.a")).isFalse();
    }

    @Test
    void shouldKeepInputIterationOrderAndBeUnmodifiable() {
        Set<String> capabilities = new LinkedHashSet<>(List.of("capability.b", "capability.a", "capability.c"));

        ModuleCapabilityRegistry registry = ModuleCapabilityRegistry.of(capabilities, List.of("capability.c"));

        assertThat(new ArrayList<>(registry.capabilities()))
                .containsExactly("capability.b", "capability.a", "capability.c");
        assertThat(new ArrayList<>(registry.degradedCapabilities())).containsExactly("capability.c");
        assertThatThrownBy(() -> registry.capabilities().add("capability.d"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> registry.degradedCapabilities().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    private ModuleMetadata module(String id, List<String> provides) {
        return new ModuleMetadata(id, id, provides, List.of(), List.of(), List.of(), null);
    }
}
