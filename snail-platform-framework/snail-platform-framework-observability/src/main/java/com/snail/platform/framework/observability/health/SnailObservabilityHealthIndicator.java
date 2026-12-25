package com.snail.platform.framework.observability.health;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

import java.util.Objects;

/**
 * 可观测性薄层的健康项：只报告本模块开关与逻辑服务名，不探测日志、追踪、指标后端。
 */
public final class SnailObservabilityHealthIndicator implements HealthIndicator {

    /** 已校验的逻辑服务名，仅作为非敏感归属信息展示。 */
    private final String serviceName;

    /** 脱敏入口开关，用于提示是否启用日志脱敏辅助。 */
    private final boolean maskEnabled;

    /** 指标辅助开关；只反映配置意图，不表示远端指标后端可用。 */
    private final boolean metricsEnabled;

    /**
     * 创建薄健康项。
     *
     * @param serviceName 已校验的逻辑服务名
     * @param maskEnabled 脱敏入口是否启用
     * @param metricsEnabled 指标辅助配置是否启用
     */
    public SnailObservabilityHealthIndicator(String serviceName, boolean maskEnabled, boolean metricsEnabled) {
        this.serviceName = Objects.requireNonNull(serviceName, "serviceName");
        this.maskEnabled = maskEnabled;
        this.metricsEnabled = metricsEnabled;
    }

    /**
     * 薄层自身不做远程探测，因此始终为 UP；详情仅含服务名与开关，不读取环境变量或凭据。
     */
    @Override
    public Health health() {
        return Health.up()
                .withDetail("service", serviceName)
                .withDetail("loggingMaskEnabled", maskEnabled)
                .withDetail("metricsEnabled", metricsEnabled)
                .build();
    }
}
