package com.snail.erp.approval.client;

import com.snail.erp.approval.api.client.ApprovalClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.ClassUtils;

/**
 * 审批业务客户端自动装配。
 *
 * <p>LOCAL 模式由审批服务端 starter 注册本地适配器，本配置不创建远程 Bean；URL 与
 * SERVICE_NAME 模式分别只注册对应 OpenFeign 客户端并包装为统一 {@link ApprovalClient}。</p>
 */
@AutoConfiguration
@EnableConfigurationProperties(ApprovalIntegrationProperties.class)
public class ApprovalClientAutoConfiguration {

    /** URL 直连模式。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "snail.approval.integration", name = "mode", havingValue = "URL")
    @EnableFeignClients(clients = ApprovalUrlFeignClient.class)
    static class UrlClientConfiguration {

        @Bean
        @ConditionalOnMissingBean(ApprovalClient.class)
        public ApprovalClient approvalClient(ApprovalUrlFeignClient client) {
            return new FeignApprovalClientAdapter(client);
        }
    }

    /** 服务名 + LoadBalancer 模式。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = "snail.approval.integration", name = "mode", havingValue = "SERVICE_NAME")
    @EnableFeignClients(clients = ApprovalServiceNameFeignClient.class)
    static class ServiceNameClientConfiguration {

        static {
            // 在 Feign 客户端 Bean 创建之前完成检查，避免被更晦涩的 FactoryBean 错误抢先。
            requireLoadBalancer();
        }

        /** 服务名模式必须由运行时提供 LoadBalancer，否则启动即给出明确错误。 */
        @Bean
        public ServiceNameLoadBalancerGuard approvalServiceNameLoadBalancerGuard() {
            return new ServiceNameLoadBalancerGuard();
        }

        @Bean
        @ConditionalOnMissingBean(ApprovalClient.class)
        public ApprovalClient approvalClient(ApprovalServiceNameFeignClient client) {
            return new FeignApprovalClientAdapter(client);
        }
    }

    /** 校验服务名模式所需的 Spring Cloud LoadBalancer 依赖。 */
    static final class ServiceNameLoadBalancerGuard {

        ServiceNameLoadBalancerGuard() {
            requireLoadBalancer();
        }
    }

    private static void requireLoadBalancer() {
        if (!ClassUtils.isPresent(
                "org.springframework.cloud.loadbalancer.support.LoadBalancerClientFactory",
                ApprovalClientAutoConfiguration.class.getClassLoader())) {
            throw new IllegalStateException(
                    "snail.approval.integration.mode=SERVICE_NAME requires Spring Cloud LoadBalancer; "
                            + "add spring-cloud-starter-loadbalancer to the application classpath");
        }
    }
}
