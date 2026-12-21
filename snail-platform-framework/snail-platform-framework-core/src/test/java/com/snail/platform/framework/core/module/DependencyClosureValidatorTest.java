package com.snail.platform.framework.core.module;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class DependencyClosureValidatorTest {

    private final ModuleMetadataLoader loader = new ModuleMetadataLoader();

    @Test
    void loadsModuleMetadataFromYaml() {
        ModuleMetadata metadata = loader.loadFromText("""
                snail.module:
                  id: snail-erp-purchase
                  name: 采购管理系统
                  provides:
                    - purchase-order
                    - purchase-invoice
                  requires:
                    - snail-platform-iam
                    - snail-erp-common
                  optional-requires:
                    - snail-erp-approval
                  schemas:
                    - snail_erp_purchase
                  migrations: classpath:db/migration/snail_erp_purchase
                """);
        assertEquals("snail-erp-purchase", metadata.id());
        assertEquals("采购管理系统", metadata.name());
        assertEquals(List.of("purchase-order", "purchase-invoice"), metadata.provides());
        assertEquals(List.of("snail-platform-iam", "snail-erp-common"), metadata.requires());
        assertEquals(List.of("snail-erp-approval"), metadata.optionalRequires());
        assertEquals(List.of("snail_erp_purchase"), metadata.schemas());
    }

    @Test
    void reportsMissingStrongAndOptionalDependencies() {
        ModuleMetadata purchase = new ModuleMetadata("snail-erp-purchase", "采购",
                List.of(), List.of("snail-platform-iam"), List.of("snail-erp-approval"),
                List.of("snail_erp_purchase"), null);
        ModuleMetadata iam = new ModuleMetadata("snail-platform-iam", "身份",
                List.of(), List.of(), List.of(), List.of(), null);
        DependencyClosureValidator validator = new DependencyClosureValidator();

        DependencyClosureValidator.Result result = validator.validate(List.of(purchase, iam));
        assertTrue(result.valid());
        assertEquals(List.of("snail-erp-purchase -> snail-erp-approval"),
                result.missingOptionalDependencies());

        DependencyClosureValidator.Result failed = validator.validate(List.of(purchase));
        assertFalse(failed.valid());
        assertEquals(List.of("snail-erp-purchase -> snail-platform-iam"),
                failed.missingStrongDependencies());
    }
}
