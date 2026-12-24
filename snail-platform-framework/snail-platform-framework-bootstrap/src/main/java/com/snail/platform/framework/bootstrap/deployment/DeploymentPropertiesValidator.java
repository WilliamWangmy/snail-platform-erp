package com.snail.platform.framework.bootstrap.deployment;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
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
        validateAndPlan(properties);
    }

    /**
     * 校验部署配置并生成唯一有效调用计划。
     *
     * @param properties 部署配置
     * @return 已冻结的调用计划
     */
    public EffectiveTransportPlan validateAndPlan(SnailDeploymentProperties properties) {
        if (properties == null) {
            throw new IllegalStateException("SnailDeploymentProperties must not be null");
        }
        validateDeployment(properties.getDeployment());
        validateDiscovery(properties.getTransport().getDiscovery());
        EffectiveTransportPlan plan = buildTransportPlan(properties.getTransport());
        validateEvent(properties.getEvent());
        validateGateway(properties.getGateway());
        return plan;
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
    private EffectiveTransportPlan buildTransportPlan(SnailDeploymentProperties.Transport transport) {
        // 默认调用模式必须是合法枚举
        TransportMode defaultMode = TransportMode.fromValue(transport.getDefault());
        if (defaultMode == null) {
            throw new IllegalStateException("invalid snail.transport.default: " + transport.getDefault());
        }
        Map<String, EffectiveServicePlan> plans = new LinkedHashMap<>();
        // 逐项校验按服务覆盖配置
        for (Map.Entry<String, SnailDeploymentProperties.ServiceTransport> entry : transport.getServices().entrySet()) {
            String service = entry.getKey();
            SnailDeploymentProperties.ServiceTransport serviceConfig = entry.getValue();
            if (!StringUtils.hasText(service)) {
                throw new IllegalStateException("snail.transport.services contains blank service id");
            }
            if (serviceConfig == null) {
                continue;
            }
            // 服务级模式允许为空，表示继承默认模式
            TransportMode mode = defaultMode;
            if (StringUtils.hasText(serviceConfig.getMode())) {
                mode = TransportMode.fromValue(serviceConfig.getMode());
                if (mode == null) {
                    throw new IllegalStateException(
                            "invalid snail.transport.services." + service + ".mode: " + serviceConfig.getMode());
                }
            }
            String prefix = "snail.transport.services." + service;
            if (mode == TransportMode.LOCAL) {
                // 本地模式不读取也不会创建远程客户端，未生效的直连字段不参与校验
                plans.put(service, EffectiveServicePlan.local(service));
                continue;
            }
            Duration connectTimeout = requirePositiveTimeout(serviceConfig.getConnectTimeout(), prefix + ".connect-timeout");
            Duration responseTimeout = requirePositiveTimeout(serviceConfig.getResponseTimeout(), prefix + ".response-timeout");
            if (mode == TransportMode.DIRECT) {
                URI baseUri = parseBaseUri(serviceConfig.getUrl(), prefix + ".url");
                plans.put(service, new EffectiveServicePlan(service, mode, baseUri, connectTimeout, responseTimeout));
                continue;
            }
            validateNacosEffectiveConfig(transport.getDiscovery(), prefix);
            plans.put(service, new EffectiveServicePlan(service, mode, null, connectTimeout, responseTimeout));
        }
        return new EffectiveTransportPlan(defaultMode, plans);
    }

    /**
     * 校验直连地址只能是带主机名的 HTTP(S) 基础地址。
     */
    private URI parseBaseUri(String value, String key) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException(key + " is required for direct mode");
        }
        URI uri;
        try {
            uri = new URI(value.trim());
        } catch (URISyntaxException exception) {
            throw new IllegalStateException(key + " is not a valid URI", exception);
        }
        String scheme = uri.getScheme() == null ? null : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!uri.isAbsolute() || !("http".equals(scheme) || "https".equals(scheme))
                || !StringUtils.hasText(uri.getHost()) || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null || uri.getRawFragment() != null
                || (uri.getPort() != -1 && uri.getPort() <= 0)) {
            throw new IllegalStateException(key + " must be an absolute http/https base URI without credentials, query or fragment");
        }
        return uri;
    }

    /**
     * 校验实际生效的远程服务超时，避免把缺失配置拖到调用阶段才暴露。
     */
    private Duration requirePositiveTimeout(Duration timeout, String key) {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalStateException(key + " must be a positive duration");
        }
        return timeout;
    }

    /**
     * 发现模式只校验发现配置；适配器是否可用由远程装配按实际绑定判断。
     */
    private void validateNacosEffectiveConfig(SnailDeploymentProperties.Discovery discovery, String servicePrefix) {
        if (discovery == null || !discovery.isEnabled()) {
            throw new IllegalStateException(servicePrefix + " uses nacos but snail.transport.discovery.enabled is false");
        }
        String provider = discovery.getProvider();
        if (provider == null || !"nacos".equals(provider.trim())) {
            throw new IllegalStateException(servicePrefix + " uses nacos but discovery.provider is not nacos");
        }
        if (!StringUtils.hasText(discovery.getServerAddr())) {
            throw new IllegalStateException(servicePrefix + " uses nacos but discovery.server-addr is empty");
        }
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
