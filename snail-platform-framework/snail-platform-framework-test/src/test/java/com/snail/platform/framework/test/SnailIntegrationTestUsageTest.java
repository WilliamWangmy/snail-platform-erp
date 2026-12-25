package com.snail.platform.framework.test;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * 验证组合注解能启动最小 Spring Boot 上下文，并真实激活 test Profile 与透传属性。
 */
@SnailIntegrationTest(
        classes = SnailIntegrationTestUsageTest.MinimalBootConfiguration.class,
        properties = "snail.test.annotation.value=from-annotation")
class SnailIntegrationTestUsageTest {

    @Autowired
    private ConfigurableEnvironment environment;

    @Autowired
    private AnnotationProbe annotationProbe;

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    void startsMinimalContextWithTestProfileAndAnnotationProperty() {
        assertThat(environment.acceptsProfiles(Profiles.of("test"))).isTrue();
        assertThat(environment.getActiveProfiles()).contains("test");
        assertThat(environment.getProperty("snail.test.annotation.value")).isEqualTo("from-annotation");
        assertThat(annotationProbe.value()).isEqualTo("from-annotation");
        assertThat(annotationProbe.activeProfiles()).contains("test");
        assertThat(applicationContext.containsBean("snailIntegrationUsageProbe")).isTrue();
    }

    /** 仅声明注解验证所需 Bean 的最小测试上下文。 */
    @Configuration(proxyBeanMethods = false)
    static class MinimalBootConfiguration {

        @Bean
        AnnotationProbe snailIntegrationUsageProbe(Environment environment) {
            return new AnnotationProbe(
                    environment.getProperty("snail.test.annotation.value"),
                    ((ConfigurableEnvironment) environment).getActiveProfiles());
        }
    }

    /**
     * 测试上下文读取到的属性和 Profile 快照。
     *
     * @param value 注解透传属性值
     * @param activeProfiles 当前激活的 Profile
     */
    record AnnotationProbe(String value, String[] activeProfiles) {
    }
}
