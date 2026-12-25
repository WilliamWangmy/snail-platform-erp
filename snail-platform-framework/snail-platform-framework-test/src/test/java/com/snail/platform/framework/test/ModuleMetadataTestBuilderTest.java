package com.snail.platform.framework.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import org.junit.jupiter.api.Test;

/**
 * 验证元数据测试构造器的默认值、字段覆盖、真实 record 类型与独立不可变快照。
 */
class ModuleMetadataTestBuilderTest {

    @Test
    void buildsRealModuleMetadataWithMinimalEmptyDefaults() {
        ModuleMetadataTestBuilder builder = ModuleMetadataTestBuilder.module("snail-erp-purchase");
        ModuleMetadata metadata = builder.build();

        assertThat(metadata).isInstanceOf(ModuleMetadata.class);
        assertThat(metadata.id()).isEqualTo("snail-erp-purchase");
        assertThat(metadata.name()).isEmpty();
        assertThat(metadata.provides()).isEmpty();
        assertThat(metadata.requires()).isEmpty();
        assertThat(metadata.optionalRequires()).isEmpty();
        assertThat(metadata.schemas()).isEmpty();
        assertThat(metadata.migrations()).isEmpty();
    }

    @Test
    void overridesAllFieldsThroughFluentVariadicMethods() {
        ModuleMetadata metadata = ModuleMetadataTestBuilder.module("snail-erp-sales")
                .name("销售管理")
                .provides("sales.order", "sales.quote")
                .requires("snail-platform-iam", "snail-erp-inventory")
                .optionalRequires("snail-platform-data")
                .schemas("snail_erp_sales", "snail_erp_sales_archive")
                .migrations("classpath:db/migration/sales")
                .build();

        assertThat(metadata.id()).isEqualTo("snail-erp-sales");
        assertThat(metadata.name()).isEqualTo("销售管理");
        assertThat(metadata.provides()).containsExactly("sales.order", "sales.quote");
        assertThat(metadata.requires()).containsExactly("snail-platform-iam", "snail-erp-inventory");
        assertThat(metadata.optionalRequires()).containsExactly("snail-platform-data");
        assertThat(metadata.schemas()).containsExactly("snail_erp_sales", "snail_erp_sales_archive");
        assertThat(metadata.migrations()).isEqualTo("classpath:db/migration/sales");
    }

    @Test
    void overridesAllCollectionFieldsAndSnapshotsInputs() {
        List<String> provides = new ArrayList<>(List.of("capability.a", "capability.b"));
        List<String> requires = new ArrayList<>(List.of("strong.module"));
        List<String> optionalRequires = new ArrayList<>(List.of("optional.module"));
        List<String> schemas = new ArrayList<>(List.of("schema_a"));

        ModuleMetadataTestBuilder builder = ModuleMetadataTestBuilder.module("collection-module")
                .provides(provides)
                .requires(requires)
                .optionalRequires(optionalRequires)
                .schemas(schemas);
        provides.add("mutated.a");
        requires.add("mutated.strong");
        optionalRequires.add("mutated.optional");
        schemas.add("mutated.schema");

        ModuleMetadata metadata = builder.build();

        assertThat(metadata.provides()).containsExactly("capability.a", "capability.b");
        assertThat(metadata.requires()).containsExactly("strong.module");
        assertThat(metadata.optionalRequires()).containsExactly("optional.module");
        assertThat(metadata.schemas()).containsExactly("schema_a");
        assertThatThrownBy(() -> metadata.provides().add("x")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> metadata.requires().add("x")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> metadata.optionalRequires().add("x"))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> metadata.schemas().add("x")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void delegatesNullCollectionsToRealRecordNormalization() {
        ModuleMetadata metadata = ModuleMetadataTestBuilder.module(null)
                .name(null)
                .provides((List<String>) null)
                .requires((List<String>) null)
                .optionalRequires((List<String>) null)
                .schemas((List<String>) null)
                .migrations(null)
                .build();

        assertThat(metadata.id()).isNull();
        assertThat(metadata.name()).isNull();
        assertThat(metadata.provides()).isEmpty();
        assertThat(metadata.requires()).isEmpty();
        assertThat(metadata.optionalRequires()).isEmpty();
        assertThat(metadata.schemas()).isEmpty();
        assertThat(metadata.migrations()).isNull();
    }

    @Test
    void preservesRawValuesWithoutMetadataValidationOrDependencyExpansion() {
        ModuleMetadata metadata = ModuleMetadataTestBuilder.module("")
                .name("")
                .provides("duplicate", "duplicate")
                .requires("missing.module", "missing.module")
                .optionalRequires("missing.optional")
                .schemas("not-owned-schema")
                .migrations("classpath:not-there")
                .build();

        assertThat(metadata.id()).isEmpty();
        assertThat(metadata.provides()).containsExactly("duplicate", "duplicate");
        assertThat(metadata.requires()).containsExactly("missing.module", "missing.module");
        assertThat(metadata.optionalRequires()).containsExactly("missing.optional");
        assertThat(metadata.schemas()).containsExactly("not-owned-schema");
        assertThat(metadata.migrations()).isEqualTo("classpath:not-there");
    }

    @Test
    void returnsIndependentValueForEachBuildAndKeepsEarlierSnapshotsUnchanged() {
        ModuleMetadataTestBuilder builder = ModuleMetadataTestBuilder.module("same-module").provides("capability.a");
        ModuleMetadata first = builder.build();
        ModuleMetadata second = builder.build();
        builder.name("变更后的名称").provides("capability.b");
        ModuleMetadata third = builder.build();

        assertThat(second).isNotSameAs(first).isEqualTo(first);
        assertThat(first.name()).isEmpty();
        assertThat(first.provides()).containsExactly("capability.a");
        assertThat(third.name()).isEqualTo("变更后的名称");
        assertThat(third.provides()).containsExactly("capability.b");
    }
}
