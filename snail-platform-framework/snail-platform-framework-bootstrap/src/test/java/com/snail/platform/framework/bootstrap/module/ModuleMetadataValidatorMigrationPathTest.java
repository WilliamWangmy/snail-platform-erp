package com.snail.platform.framework.bootstrap.module;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 模块元数据迁移路径与 Schema 对应关系测试。
 */
class ModuleMetadataValidatorMigrationPathTest {

    private final ModuleMetadataValidator validator = new ModuleMetadataValidator();

    @Test
    void shouldAcceptMigrationPathContainingCompleteSchemaName() {
        assertThatCode(() -> validator.validate(metadata("snail_a", "classpath:db/migration/snail_a")))
                .doesNotThrowAnyException();
        assertThatCode(() -> validator.validate(metadata("snail_erp_purchase",
                "classpath:db/migration/snail_erp_purchase/v1")))
                .doesNotThrowAnyException();
    }

    @Test
    void shouldRejectMigrationPathContainingOnlyPartialSchemaName() {
        assertInvalid("snail_a", "classpath:db/migration/snail_abc");
        assertInvalid("snail_a", "classpath:db/migration/snail_a_backup");
        assertInvalid("snail_a", "classpath:db/migration/not_snail_a_backup");
        assertInvalid("snail_a", "classpath:db/migration/xsnail_a");
    }

    @Test
    void shouldMatchOneOfMultipleDeclaredSchemas() {
        ModuleMetadata metadata = new ModuleMetadata(
                "snail-erp-purchase",
                "采购",
                List.of("purchase.order"),
                List.of(),
                List.of(),
                List.of("snail_a", "snail_erp_purchase"),
                "classpath:db/migration/snail_erp_purchase");

        assertThatCode(() -> validator.validate(metadata)).doesNotThrowAnyException();
    }

    private void assertInvalid(String schema, String migrations) {
        assertThatThrownBy(() -> validator.validate(metadata(schema, migrations)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not match any schema");
    }

    private ModuleMetadata metadata(String schema, String migrations) {
        return new ModuleMetadata(
                "snail-erp-purchase",
                "采购",
                List.of("purchase.order"),
                List.of(),
                List.of(),
                List.of(schema),
                migrations);
    }
}
