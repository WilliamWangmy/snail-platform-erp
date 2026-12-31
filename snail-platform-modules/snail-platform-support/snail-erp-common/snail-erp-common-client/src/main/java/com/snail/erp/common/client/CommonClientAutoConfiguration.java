package com.snail.erp.common.client;

import com.snail.erp.common.api.client.FileClient;
import com.snail.erp.common.api.client.IdClient;
import com.snail.erp.common.api.client.NotificationClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.ClassUtils;

/**
 * common 业务客户端自动装配。
 *
 * <p>LOCAL 模式由 common 服务端 starter 注册本地适配器，本配置不创建远程 Bean；URL 与
 * SERVICE_NAME 模式分别只注册对应 OpenFeign 客户端并包装为统一业务客户端接口。</p>
 */
@AutoConfiguration
@EnableConfigurationProperties(CommonIntegrationProperties.class)
public class CommonClientAutoConfiguration {

    /** URL 直连模式。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "snail.common.integration", name = "mode", havingValue = "URL")
    @EnableFeignClients(clients = CommonUrlFeignClient.class)
    static class UrlClientConfiguration {

        @Bean
        @ConditionalOnMissingBean(FileClient.class)
        public FileClient commonFileClient(CommonUrlFeignClient client) {
            return new FeignFileClientAdapter(client);
        }

        @Bean
        @ConditionalOnMissingBean(IdClient.class)
        public IdClient commonIdClient(CommonUrlFeignClient client) {
            return new FeignIdClientAdapter(client);
        }

        @Bean
        @ConditionalOnMissingBean(NotificationClient.class)
        public NotificationClient commonNotificationClient(CommonUrlFeignClient client) {
            return new FeignNotificationClientAdapter(client);
        }
    }

    /** 服务名 + LoadBalancer 模式。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "snail.common.integration", name = "mode", havingValue = "SERVICE_NAME")
    @EnableFeignClients(clients = CommonServiceNameFeignClient.class)
    static class ServiceNameClientConfiguration {

        /** 服务名模式必须由运行时提供 LoadBalancer，否则启动即给出明确错误。 */
        @Bean
        public ServiceNameLoadBalancerGuard commonServiceNameLoadBalancerGuard() {
            return new ServiceNameLoadBalancerGuard();
        }

        @Bean
        @ConditionalOnMissingBean(FileClient.class)
        public FileClient commonFileClient(CommonServiceNameFeignClient client) {
            return new FeignFileClientAdapter(client);
        }

        @Bean
        @ConditionalOnMissingBean(IdClient.class)
        public IdClient commonIdClient(CommonServiceNameFeignClient client) {
            return new FeignIdClientAdapter(client);
        }

        @Bean
        @ConditionalOnMissingBean(NotificationClient.class)
        public NotificationClient commonNotificationClient(CommonServiceNameFeignClient client) {
            return new FeignNotificationClientAdapter(client);
        }
    }

    /** 校验服务名模式所需的 Spring Cloud LoadBalancer 依赖。 */
    static final class ServiceNameLoadBalancerGuard {

        ServiceNameLoadBalancerGuard() {
            if (!ClassUtils.isPresent(
                    "org.springframework.cloud.loadbalancer.support.LoadBalancerClientFactory",
                    ClassUtils.getDefaultClassLoader())) {
                throw new IllegalStateException(
                        "snail.common.integration.mode=SERVICE_NAME requires Spring Cloud LoadBalancer; "
                                + "add spring-cloud-starter-loadbalancer to the application classpath");
            }
        }
    }
}
