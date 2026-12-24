package com.snail.platform.framework.remote;

import com.snail.platform.framework.bootstrap.deployment.EffectiveServicePlan;
import java.net.URI;
import java.util.Locale;
import java.util.Objects;

/**
 * 默认端点解析器，只使用 bootstrap 有效计划中已校验的直连地址。
 */
public final class DirectRemoteEndpointResolver implements RemoteEndpointResolver {

    /**
     * 返回直连计划中的基础地址，其他模式视为缺少对应适配器。
     */
    @Override
    public URI resolve(EffectiveServicePlan servicePlan) {
        Objects.requireNonNull(servicePlan, "servicePlan");
        if (!servicePlan.direct() || servicePlan.baseUri() == null) {
            throw new IllegalStateException(
                    "no endpoint adapter for " + servicePlan.mode().name().toLowerCase(Locale.ROOT)
                            + " service " + servicePlan.serviceId() + "; configure local/direct explicitly");
        }
        return servicePlan.baseUri();
    }
}
