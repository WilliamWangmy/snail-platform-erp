package com.snail.platform.framework.bootstrap.deployment;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.util.StringUtils;

/**
 * 部署配置属性校验器。
 *
 * <p>在启动早期校验调用模式、事件模式、网关形态与按服务直连配置，非法配置快速失败。</p>
 */
public final class DeploymentPropertiesValidator {

    /**
     * 校验部署配置。
     *
     * @param properties 部署配置
     */
    public void validate(SnailDeploymentProperties properties) {
        if (properties == null) {
            throw new IllegalStateException("SnailDeploymentProperties must not be null");
        }
        validateDeployment(properties.getDeployment());
        validateTransport(properties.getTransport());
        validateEvent(properties.getEvent());
        validateGateway(properties.getGateway());
    }

    /**
     * 校验部署单元配置。
     *
     * @param deployment 部署单元配置
     */
    private void validateDeployment(SnailDeploymentProperties.Deployment deployment) {
        // 启用模块列表内不允许重复声明，顺序与内容由 DeploymentAssembler 进一步校验
        Set<String> seen = new HashSet<>();
        for (String moduleId : deployment.getModules()) {
            if (!StringUtils.hasText(moduleId)) {
                throw new IllegalStateException("snail.deployment.modules contains blank module id");
            }
            if (!seen.add(moduleId)) {
                throw new IllegalStateException("duplicate module in snail.deployment.modules: " + moduleId);
            }
        }
    }

    /**
     * 校验服务调用与发现配置。
     *
     * @param transport 调用配置
     */
    private void validateTransport(SnailDeploymentProperties.Transport transport) {
        // 默认调用模式必须是合法枚举
        if (TransportMode.fromValue(transport.getDefault()) == null) {
            throw new IllegalStateException("invalid snail.transport.default: " + transport.getDefault());
        }
        // 逐项校验按服务覆盖配置
        for (Map.Entry<String, SnailDeploymentProperties.ServiceTransport> entry : transport.getServices().entrySet()) {
            String service = entry.getKey();
            SnailDeploymentProperties.ServiceTransport serviceConfig = entry.getValue();
            if (serviceConfig == null) {
                continue;
            }
            // 服务级模式允许为空，表示继承默认模式
            if (StringUtils.hasText(serviceConfig.getMode())) {
                TransportMode mode = TransportMode.fromValue(serviceConfig.getMode());
                if (mode == null) {
                    throw new IllegalStateException(
                            "invalid snail.transport.services." + service + ".mode: " + serviceConfig.getMode());
                }
                // direct 模式必须具备服务地址
                if (mode == TransportMode.DIRECT && !StringUtils.hasText(serviceConfig.getUrl())) {
                    throw new IllegalStateException(
                            "snail.transport.services." + service + ".url is required for direct mode");
                }
            }
        }
        validateDiscovery(transport.getDiscovery());
    }

    /**
     * 校验服务发现配置。
     *
     * @param discovery 服务发现配置
     */
    private void validateDiscovery(SnailDeploymentProperties.Discovery discovery) {
        if (discovery == null) {
            return;
        }
        // 发现提供者一旦配置必须是当前支持的 nacos
        if (StringUtils.hasText(discovery.getProvider()) && !"nacos".equals(discovery.getProvider().trim())) {
            throw new IllegalStateException("unsupported snail.transport.discovery.provider: " + discovery.getProvider());
        }
        // 启用服务发现时必须提供提供者与注册中心地址
        if (discovery.isEnabled()) {
            if (!StringUtils.hasText(discovery.getProvider())) {
                throw new IllegalStateException("snail.transport.discovery.provider is required when discovery enabled");
            }
            if (!StringUtils.hasText(discovery.getServerAddr())) {
                throw new IllegalStateException("snail.transport.discovery.server-addr is required when discovery enabled");
            }
        }
    }

    /**
     * 校验事件模式。
     *
     * @param event 事件配置
     */
    private void validateEvent(SnailDeploymentProperties.Event event) {
        if (event == null || EventMode.fromValue(event.getMode()) == null) {
            throw new IllegalStateException("invalid snail.event.mode: " + (event == null ? null : event.getMode()));
        }
    }

    /**
     * 校验网关形态。
     *
     * @param gateway 网关配置
     */
    private void validateGateway(SnailDeploymentProperties.Gateway gateway) {
        if (gateway == null || GatewayProvider.fromValue(gateway.getProvider()) == null) {
            throw new IllegalStateException("invalid snail.gateway.provider: "
                    + (gateway == null ? null : gateway.getProvider()));
        }
    }
}
