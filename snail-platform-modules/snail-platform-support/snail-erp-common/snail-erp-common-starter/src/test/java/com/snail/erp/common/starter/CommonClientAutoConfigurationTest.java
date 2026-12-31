package com.snail.erp.common.starter;

import static org.assertj.core.api.Assertions.assertThat;

import com.snail.erp.common.api.client.FileClient;
import com.snail.erp.common.api.client.IdClient;
import com.snail.erp.common.api.client.NotificationClient;
import com.snail.erp.common.client.CommonClientAutoConfiguration;
import com.snail.erp.common.client.CommonUrlFeignClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.util.ClassUtils;

/**
 * common 客户端自动装配测试：验证 LOCAL 不注册远程客户端、URL 模式注册 OpenFeign 客户端。
 */
class CommonClientAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    CommonClientAutoConfiguration.class, FeignAutoConfiguration.class));

    /**
     * 默认 LOCAL 模式下客户端模块不创建任何远程业务客户端，由 common starter 注册本地适配器。
     */
    @Test
    void localModeShouldNotRegisterRemoteClients() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(FileClient.class);
            assertThat(context).doesNotHaveBean(IdClient.class);
            assertThat(context).doesNotHaveBean(NotificationClient.class);
        });
    }

    /**
     * URL 模式按固定地址注册 OpenFeign 客户端并包装为三个统一业务客户端接口。
     */
    @Test
    void urlModeShouldRegisterFeignClients() {
        runner.withPropertyValues(
                        "snail.common.integration.mode=URL",
                        "snail.common.integration.url=http://127.0.0.1:18080")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(CommonUrlFeignClient.class);
                    assertThat(context).hasSingleBean(FileClient.class);
                    assertThat(context).hasSingleBean(IdClient.class);
                    assertThat(context).hasSingleBean(NotificationClient.class);
                });
    }

    /**
     * SERVICE_NAME 模式在缺少 LoadBalancer 时启动快速失败给出明确提示，存在时注册三个远程业务客户端。
     */
    @Test
    void serviceNameModeShouldUseLoadBalancerOrFailFast() {
        boolean loadBalancerPresent = ClassUtils.isPresent(
                "org.springframework.cloud.loadbalancer.support.LoadBalancerClientFactory",
                ClassUtils.getDefaultClassLoader());
        runner.withPropertyValues("snail.common.integration.mode=SERVICE_NAME")
                .run(context -> {
                    if (loadBalancerPresent) {
                        assertThat(context).hasNotFailed();
                        assertThat(context).hasSingleBean(FileClient.class);
                        assertThat(context).hasSingleBean(IdClient.class);
                        assertThat(context).hasSingleBean(NotificationClient.class);
                    } else {
                        assertThat(context).getFailure()
                                .hasStackTraceContaining("requires Spring Cloud LoadBalancer");
                    }
                });
    }
}
