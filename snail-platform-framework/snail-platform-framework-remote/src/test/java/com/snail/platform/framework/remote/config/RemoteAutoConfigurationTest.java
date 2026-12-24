package com.snail.platform.framework.remote.config;

import com.snail.platform.framework.bootstrap.deployment.DeploymentPropertiesValidator;
import com.snail.platform.framework.bootstrap.deployment.EffectiveServicePlan;
import com.snail.platform.framework.bootstrap.deployment.EffectiveTransportPlan;
import com.snail.platform.framework.bootstrap.deployment.TransportMode;
import com.snail.platform.framework.bootstrap.deployment.SnailDeploymentProperties;
import com.snail.platform.framework.remote.FacadeProxyFactory;
import com.snail.platform.framework.remote.RemoteInvoker;
import com.snail.platform.framework.remote.RemoteTransport;
import com.snail.platform.framework.remote.binding.RemoteContractRegistry;
import com.snail.platform.framework.remote.error.RemoteErrorMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

class RemoteAutoConfigurationTest {

    /** 加载远程自动装配及部署配置生成的有效计划。 */
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RemoteAutoConfiguration.class))
            .withUserConfiguration(TransportPlanConfiguration.class);

    /** 默认装配提供完整直连调用链，且无需可选 Nacos、注册中心或重试依赖。 */
    @Test
    void shouldProvideDirectCallInfrastructureWithLocalPlanByDefault() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(RemoteContractRegistry.class);
            assertThat(context).hasSingleBean(RemoteErrorMapper.class);
            assertThat(context).hasSingleBean(RemoteTransport.class);
            assertThat(context).hasSingleBean(RemoteInvoker.class);
            assertThat(context).hasSingleBean(FacadeProxyFactory.class);
            EffectiveTransportPlan plan = context.getBean(EffectiveTransportPlan.class);
            assertThat(plan.defaultMode()).isEqualTo(TransportMode.LOCAL);
            assertThat(plan.services()).isEmpty();
            assertThat(context.getBean(RemoteContractRegistry.class).frozen()).isFalse();
        });
    }

    /** 显式直连属性经 Spring 绑定进入唯一计划，并由远程执行器按该计划启动。 */
    @Test
    void shouldBindExplicitDirectPlanAndShareItWithRemoteInfrastructure() {
        runner.withPropertyValues(
                "snail.transport.default=direct",
                "snail.transport.services.catalog.url=http://127.0.0.1:18080/api/",
                "snail.transport.services.catalog.connect-timeout=350ms",
                "snail.transport.services.catalog.response-timeout=1200ms")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    EffectiveServicePlan service = context.getBean(EffectiveTransportPlan.class).require("catalog");
                    assertThat(service.mode()).isEqualTo(TransportMode.DIRECT);
                    assertThat(service.baseUri()).hasToString("http://127.0.0.1:18080/api/");
                    assertThat(service.connectTimeout()).hasMillis(350);
                    assertThat(service.responseTimeout()).hasMillis(1200);
                    assertThat(context).hasSingleBean(RemoteInvoker.class);
                });
    }

    /** 继承直连模式但缺少超时或地址时，在上下文创建 Bean 阶段即失败。 */
    @Test
    void shouldFailStartupForInvalidEffectiveDirectConfiguration() {
        runner.withPropertyValues(
                "snail.transport.default=direct",
                "snail.transport.services.catalog.url=http://127.0.0.1:18080/api/")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining("connect-timeout");
                });
    }

    /** 应用自定义传输时回退默认 HTTP 传输，其余执行链仍使用该替换实现。 */
    @Test
    void shouldBackOffTransportWhenApplicationProvidesCustomImplementation() {
        RemoteTransport custom = invocation -> "custom-result";

        runner.withBean("customRemoteTransport", RemoteTransport.class, () -> custom).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(RemoteTransport.class);
            assertThat(context.getBean(RemoteTransport.class)).isSameAs(custom);
            assertThat(context).hasSingleBean(FacadeProxyFactory.class);
        });
    }

    /** 自动配置必须通过 Boot 的 imports 资源被应用发现。 */
    @Test
    void shouldBeDeclaredAsBootAutoConfigurationImport() throws IOException {
        ClassPathResource resource = new ClassPathResource(
                "META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports");

        assertThat(resource.getContentAsString(StandardCharsets.UTF_8).lines().map(String::trim).toList())
                .contains(RemoteAutoConfiguration.class.getName());
    }

    /** 与生产部署配置相同，只暴露由 bootstrap 校验器生成的唯一有效调用计划。 */
    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(SnailDeploymentProperties.class)
    static class TransportPlanConfiguration {

        /**
         * 创建属性校验器。
         *
         * @return 属性校验器
         */
        @Bean
        DeploymentPropertiesValidator transportPlanValidator() {
            return new DeploymentPropertiesValidator();
        }

        /**
         * 按当前部署属性校验并冻结调用计划。
         *
         * @param properties 部署属性
         * @param validator 属性校验器
         * @return 唯一有效调用计划
         */
        @Bean
        EffectiveTransportPlan effectiveTransportPlan(SnailDeploymentProperties properties,
                                                       DeploymentPropertiesValidator validator) {
            return validator.validateAndPlan(properties);
        }
    }
}
