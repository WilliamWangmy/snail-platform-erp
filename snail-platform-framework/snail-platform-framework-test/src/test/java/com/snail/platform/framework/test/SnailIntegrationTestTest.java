package com.snail.platform.framework.test;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.test.context.ActiveProfiles;

/**
 * 验证集成测试组合注解的元注解、属性透传和继承约定。
 */
class SnailIntegrationTestTest {

    @Test
    void declaresSpringBootTestActiveProfilesAndIntegrationTag() {
        SpringBootTest bootTest = AnnotatedElementUtils.getMergedAnnotation(
                SnailIntegrationTest.class, SpringBootTest.class);
        ActiveProfiles activeProfiles = AnnotatedElementUtils.getMergedAnnotation(
                SnailIntegrationTest.class, ActiveProfiles.class);
        Tag tag = AnnotatedElementUtils.findMergedAnnotation(SnailIntegrationTest.class, Tag.class);

        assertThat(bootTest).isNotNull();
        assertThat(bootTest.webEnvironment()).isEqualTo(SpringBootTest.WebEnvironment.MOCK);
        assertThat(bootTest.classes()).isEmpty();
        assertThat(bootTest.properties()).isEmpty();
        assertThat(activeProfiles).isNotNull();
        assertThat(activeProfiles.profiles()).containsExactly("test");
        assertThat(tag).isNotNull();
        assertThat(tag.value()).isEqualTo("integration");
    }

    @Test
    void exposesExplicitlyConfiguredAttributesThroughSpringBootTest() {
        SpringBootTest bootTest = AnnotatedElementUtils.getMergedAnnotation(
                OverriddenIntegrationContract.class, SpringBootTest.class);

        assertThat(bootTest).isNotNull();
        assertThat(bootTest.classes()).containsExactly(MinimalConfiguration.class);
        assertThat(bootTest.webEnvironment()).isEqualTo(SpringBootTest.WebEnvironment.RANDOM_PORT);
        assertThat(bootTest.properties()).containsExactly(
                "snail.test.annotation.value=one", "snail.test.annotation.second=two");
    }

    @Test
    void inheritsIntegrationContractFromSuperclass() {
        SpringBootTest bootTest = AnnotatedElementUtils.getMergedAnnotation(
                InheritedIntegrationContract.class, SpringBootTest.class);

        assertThat(bootTest).isNotNull();
        assertThat(bootTest.classes()).containsExactly(MinimalConfiguration.class);
        assertThat(bootTest.properties()).containsExactly("snail.test.annotation.value=from-superclass");
        assertThat(AnnotatedElementUtils.findMergedAnnotation(InheritedIntegrationContract.class, Tag.class))
                .extracting(Tag::value).isEqualTo("integration");
    }

    /** 仅用于注解元数据断言的最小配置占位类。 */
    @Configuration(proxyBeanMethods = false)
    static class MinimalConfiguration {
    }

    /** 显式覆盖透传属性的基类契约。 */
    @SnailIntegrationTest(
            classes = MinimalConfiguration.class,
            webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
            properties = {"snail.test.annotation.value=one", "snail.test.annotation.second=two"})
    private static class OverriddenIntegrationContract {
    }

    /** 仅声明默认透传属性的基类契约。 */
    @SnailIntegrationTest(
            classes = MinimalConfiguration.class,
            properties = "snail.test.annotation.value=from-superclass")
    private static class BaseIntegrationContract {
    }

    /** 验证组合注解可被测试子类继承。 */
    private static class InheritedIntegrationContract extends BaseIntegrationContract {
    }
}
