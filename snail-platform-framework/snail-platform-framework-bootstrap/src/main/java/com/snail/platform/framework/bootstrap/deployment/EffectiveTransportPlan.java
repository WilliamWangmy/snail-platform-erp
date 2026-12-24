package com.snail.platform.framework.bootstrap.deployment;

import java.util.Map;

/**
 * 启动时唯一解析并冻结的调用计划，供启动校验与运行时代理共同使用。
 *
 * @param defaultMode 默认调用模式
 * @param services 已显式配置依赖服务的有效计划
 */
public record EffectiveTransportPlan(TransportMode defaultMode, Map<String, EffectiveServicePlan> services) {

    public EffectiveTransportPlan {
        services = Map.copyOf(services);
    }

    /**
     * 查询服务调用计划，不会为缺失的直连或发现配置补造地址。
     *
     * @param serviceId 依赖服务标识
     * @return 有效服务调用计划
     * @throws IllegalStateException 服务未配置且默认模式不是本地时
     */
    public EffectiveServicePlan require(String serviceId) {
        EffectiveServicePlan plan = services.get(serviceId);
        if (plan != null) {
            return plan;
        }
        if (defaultMode == TransportMode.LOCAL) {
            return EffectiveServicePlan.local(serviceId);
        }
        throw new IllegalStateException("no effective transport plan for service " + serviceId);
    }
}
