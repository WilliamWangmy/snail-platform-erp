package com.snail.platform.framework.bootstrap.deployment;

import java.net.URI;
import java.time.Duration;

/**
 * 单个依赖服务解析后的调用计划。
 *
 * @param serviceId 依赖服务标识
 * @param mode 有效调用模式
 * @param baseUri 直连基础地址；非直连模式为空
 * @param connectTimeout 连接超时；本地模式为空
 * @param responseTimeout 响应超时；本地模式为空
 */
public record EffectiveServicePlan(
        String serviceId,
        TransportMode mode,
        URI baseUri,
        Duration connectTimeout,
        Duration responseTimeout) {

    /**
     * 创建本地进程内调用计划。
     *
     * @param serviceId 依赖服务标识
     * @return 本地调用计划
     */
    public static EffectiveServicePlan local(String serviceId) {
        return new EffectiveServicePlan(serviceId, TransportMode.LOCAL, null, null, null);
    }

    /**
     * 判断是否使用远端地址调用。
     *
     * @return 直连模式返回 {@code true}
     */
    public boolean direct() {
        return mode == TransportMode.DIRECT;
    }
}
