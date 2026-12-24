package com.snail.platform.framework.remote.config;

import com.snail.platform.framework.bootstrap.deployment.DeploymentAutoConfiguration;
import com.snail.platform.framework.bootstrap.deployment.EffectiveTransportPlan;
import com.snail.platform.framework.remote.DirectRemoteEndpointResolver;
import com.snail.platform.framework.remote.FacadeProxyFactory;
import com.snail.platform.framework.remote.RemoteEndpointResolver;
import com.snail.platform.framework.remote.RemoteInvoker;
import com.snail.platform.framework.remote.RemoteTransport;
import com.snail.platform.framework.remote.binding.RemoteContractRegistry;
import com.snail.platform.framework.remote.error.RemoteErrorMapper;
import com.snail.platform.framework.remote.transport.http.SpringHttpRemoteTransport;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * 远程调用基础装配，复用 bootstrap 已验证的唯一调用计划；默认只启用直连，发现适配器按需替换端点解析。
 */
@AutoConfiguration(after = DeploymentAutoConfiguration.class)
@ConditionalOnClass(RestClient.class)
public class RemoteAutoConfiguration {

    /**
     * 注册空的契约登记表，由业务装配显式登记接口与实现。
     *
     * @return 契约登记表
     */
    @Bean
    @ConditionalOnMissingBean
    public RemoteContractRegistry snailRemoteContractRegistry() {
        return new RemoteContractRegistry();
    }

    /**
     * 注册框架远程错误映射器。
     *
     * @return 错误映射器
     */
    @Bean
    @ConditionalOnMissingBean
    public RemoteErrorMapper snailRemoteErrorMapper() {
        return new RemoteErrorMapper();
    }

    /**
     * 以 Spring HTTP 客户端实现默认传输；应用可提供自定义实现替换。
     *
     * @param mapperProvider 应用 JSON 映射器，不存在时使用框架默认 Jackson 配置
     * @param errorMapper 错误映射器
     * @return 直连远程传输
     */
    @Bean
    @ConditionalOnMissingBean
    public RemoteTransport snailRemoteTransport(ObjectProvider<ObjectMapper> mapperProvider,
                                                RemoteErrorMapper errorMapper) {
        ObjectMapper mapper = mapperProvider.getIfAvailable(() -> JsonMapper.builder().build());
        return new SpringHttpRemoteTransport(mapper, errorMapper);
    }

    /**
     * 注册按有效计划选择 LOCAL 或经端点解析器解析的远端调用的执行器。
     *
     * @param registry 契约登记表
     * @param plan 唯一有效调用计划
     * @param transport 远程传输
     * @param endpointResolverProvider 可选的端点解析适配器，不存在时只解析 DIRECT
     * @return 调用执行器
     */
    @Bean
    @ConditionalOnMissingBean
    public RemoteInvoker snailRemoteInvoker(RemoteContractRegistry registry,
                                            EffectiveTransportPlan plan,
                                            RemoteTransport transport,
                                            ObjectProvider<RemoteEndpointResolver> endpointResolverProvider) {
        RemoteEndpointResolver resolver = endpointResolverProvider.getIfAvailable(DirectRemoteEndpointResolver::new);
        return new RemoteInvoker(registry, plan, transport, resolver);
    }

    /**
     * 注册已登记 Facade 的代理工厂。
     *
     * @param registry 契约登记表
     * @param invoker 调用执行器
     * @return Facade 代理工厂
     */
    @Bean
    @ConditionalOnMissingBean
    public FacadeProxyFactory snailFacadeProxyFactory(RemoteContractRegistry registry, RemoteInvoker invoker) {
        return new FacadeProxyFactory(registry, invoker);
    }
}
