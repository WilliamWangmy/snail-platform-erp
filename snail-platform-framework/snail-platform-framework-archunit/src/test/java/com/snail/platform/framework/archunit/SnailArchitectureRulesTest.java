package com.snail.platform.framework.archunit;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

class SnailArchitectureRulesTest {

    @Test
    void apiRulePassesOnSampleFixture() {
        JavaClasses classes = new ClassFileImporter()
                .importPackages("com.snail.platform.framework.archunit.fixture");
        SnailArchitectureRules.API_MUST_NOT_DEPEND_ON_IMPLEMENTATION.check(classes);
    }
}
