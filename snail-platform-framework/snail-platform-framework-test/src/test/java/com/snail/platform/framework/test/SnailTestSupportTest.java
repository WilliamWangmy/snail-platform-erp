package com.snail.platform.framework.test;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 验证自动化测试 Profile 的读取、规范化和无副作用约定。
 */
class SnailTestSupportTest {

    /** Spring Profile 系统属性名。 */
    private static final String PROFILE_PROPERTY = "spring.profiles.active";

    /** 用例执行前的系统属性值，用于测试后原样恢复。 */
    private String originalProfile;

    @BeforeEach
    void rememberOriginalProfile() {
        originalProfile = System.getProperty(PROFILE_PROPERTY);
    }

    @AfterEach
    void restoreOriginalProfile() {
        if (originalProfile == null) {
            System.clearProperty(PROFILE_PROPERTY);
        } else {
            System.setProperty(PROFILE_PROPERTY, originalProfile);
        }
    }

    @Test
    void usesTestProfileWhenPropertyIsMissing() {
        System.clearProperty(PROFILE_PROPERTY);

        assertThat(SnailTestSupport.activeProfile()).isEqualTo("test");
        assertThat(System.getProperty(PROFILE_PROPERTY)).isNull();
    }

    @Test
    void trimsConfiguredProfileWithoutModifyingSystemProperty() {
        System.setProperty(PROFILE_PROPERTY, "  staging  ");

        assertThat(SnailTestSupport.activeProfile()).isEqualTo("staging");
        assertThat(System.getProperty(PROFILE_PROPERTY)).isEqualTo("  staging  ");
    }

    @Test
    void returnsFirstNonBlankProfileFromCommaSeparatedValues() {
        System.setProperty(PROFILE_PROPERTY, " , staging , prod ");

        assertThat(SnailTestSupport.activeProfile()).isEqualTo("staging");
        assertThat(System.getProperty(PROFILE_PROPERTY)).isEqualTo(" , staging , prod ");
    }

    @Test
    void returnsTestProfileWhenPropertyIsEmptyOrContainsOnlySeparators() {
        for (String configured : new String[] {"", "   ", ",", " , , ", ", ,\t"}) {
            System.setProperty(PROFILE_PROPERTY, configured);

            assertThat(SnailTestSupport.activeProfile()).as("configured profile [%s]", configured)
                    .isEqualTo("test");
            assertThat(System.getProperty(PROFILE_PROPERTY)).isEqualTo(configured);
        }
    }

    @Test
    void returnsFirstProfileWithoutModifyingPropertyOnRepeatedReads() {
        System.setProperty(PROFILE_PROPERTY, "integration, test");

        assertThat(SnailTestSupport.activeProfile()).isEqualTo("integration");
        assertThat(SnailTestSupport.activeProfile()).isEqualTo("integration");
        assertThat(System.getProperty(PROFILE_PROPERTY)).isEqualTo("integration, test");
    }
}
