package com.snail.platform.framework.observability.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

import java.util.regex.Pattern;

/**
 * 可观测性薄层配置，只控制本模块辅助能力的开关与服务标识，不接管官方组件的配置。
 */
@ConfigurationProperties(prefix = SnailObservabilityProperties.PREFIX)
public class SnailObservabilityProperties {

    /** 属性前缀。 */
    public static final String PREFIX = "snail.observability";

    /** 外部未提供任何服务名时的稳定回退值。 */
    public static final String FALLBACK_SERVICE_NAME = "application";

    /** 允许的服务名形状，限制长度与字符集，避免空白或主机名式拼接成为高基数标识。 */
    private static final Pattern SERVICE_NAME_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");

    /** 本模块总开关；为 false 时自动装配不注册任何本模块 Bean。 */
    private boolean enabled = true;

    /** 逻辑服务名；非空时优先于 spring.application.name。 */
    private String serviceName;

    /** 日志辅助配置。 */
    private final Logging logging = new Logging();

    /** 指标辅助配置。 */
    private final Metrics metrics = new Metrics();

    /** 健康辅助配置。 */
    private final Health health = new Health();

    /** 是否启用本模块薄层辅助。 */
    public boolean isEnabled() {
        return enabled;
    }

    /** 设置总开关；关闭后所有条件装配都应退出。 */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** 显式配置的逻辑服务名；未配置时为 null。 */
    public String getServiceName() {
        return serviceName;
    }

    /**
     * 绑定逻辑服务名：空白等价于未配置，非空值立即校验，避免坏值延迟到指标或健康项。
     *
     * @param serviceName 逻辑服务名
     */
    public void setServiceName(String serviceName) {
        this.serviceName = StringUtils.hasText(serviceName) ? requireValidServiceName(serviceName.trim()) : null;
    }

    /** 日志辅助配置。 */
    public Logging getLogging() {
        return logging;
    }

    /** 指标辅助配置。 */
    public Metrics getMetrics() {
        return metrics;
    }

    /** 健康辅助配置。 */
    public Health getHealth() {
        return health;
    }

    /**
     * 按显式配置、spring.application.name、默认值的顺序解析逻辑服务名，并对最终值做同一套校验。
     *
     * @param applicationName spring.application.name 的原始值，可为空
     * @return 已校验的逻辑服务名
     */
    public String resolveServiceName(String applicationName) {
        if (serviceName != null) {
            return serviceName;
        }
        String candidate = StringUtils.hasText(applicationName) ? applicationName.trim() : FALLBACK_SERVICE_NAME;
        return requireValidServiceName(candidate);
    }

    /** 校验服务名，拒绝空白、控制字符与超长值，防止写入低基数指标标签时被污染。 */
    private static String requireValidServiceName(String candidate) {
        if (!SERVICE_NAME_PATTERN.matcher(candidate).matches()) {
            throw new IllegalArgumentException(
                    "Invalid observability service name: must be 1-64 chars of [A-Za-z0-9._-] starting with a letter or digit");
        }
        return candidate;
    }

    /** 日志辅助开关。 */
    public static final class Logging {

        /** 是否启用脱敏入口；false 时入口原样返回，不改变第三方日志行为。 */
        private boolean maskEnabled = true;

        /** 是否启用脱敏入口。 */
        public boolean isMaskEnabled() {
            return maskEnabled;
        }

        /** 设置脱敏入口开关。 */
        public void setMaskEnabled(boolean maskEnabled) {
            this.maskEnabled = maskEnabled;
        }
    }

    /** 指标辅助开关。 */
    public static final class Metrics {

        /** Micrometer 与注册表都可用时是否注册指标辅助。 */
        private boolean enabled = true;

        /** 是否注册指标辅助。 */
        public boolean isEnabled() {
            return enabled;
        }

        /** 设置指标辅助开关。 */
        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    /** 健康辅助开关。 */
    public static final class Health {

        /** Actuator 健康契约可用时是否注册薄健康项。 */
        private boolean enabled = true;

        /** 是否注册薄健康项。 */
        public boolean isEnabled() {
            return enabled;
        }

        /** 设置健康辅助开关。 */
        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
