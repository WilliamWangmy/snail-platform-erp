package com.snail.platform.framework.remote;

import com.snail.platform.framework.bootstrap.deployment.EffectiveServicePlan;
import java.net.URI;

/**
 * 端点解析扩展点，把有效调用计划转换为本次传输使用的基础地址。
 *
 * <p>直连由默认实现直接取配置地址；服务发现适配器可在提供方实现中完成实例选择。</p>
 */
@FunctionalInterface
public interface RemoteEndpointResolver {

    /**
     * 解析指定服务的远端基础地址。
     *
     * @param servicePlan 已校验并冻结的服务调用计划
     * @return 本次传输使用的基础地址
     * @throws IllegalStateException 当前没有适配器能解析该调用模式时抛出
     */
    URI resolve(EffectiveServicePlan servicePlan);
}
