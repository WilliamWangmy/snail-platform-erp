package com.snail.platform.framework.bootstrap.deployment;

import java.util.HashSet;
import java.util.Set;
import org.springframework.util.StringUtils;

/**
 * 部署配置属性校验器。
 *
 * <p>在启动早期校验事件模式与网关形态，非法配置快速失败。</p>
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
