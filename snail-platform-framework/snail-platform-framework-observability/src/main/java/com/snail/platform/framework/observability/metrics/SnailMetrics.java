package com.snail.platform.framework.observability.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;

import java.time.Duration;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 低基数指标辅助：只使用调用方提供的 Micrometer 注册表，按 {@code snail.<domain>.<metric>} 命名，
 * 标签只能来自枚举或白名单。
 *
 * <p>本类不自动注册任何指标，也不接管注册表；业务模块已注册的指标名（如数据连接池、事件投递）
 * 不应再通过本类重复注册。</p>
 */
public final class SnailMetrics {

    /** 框架指标统一前缀。 */
    public static final String PREFIX = "snail.";

    /** 自动附加的逻辑服务名常量标签键，值只来自已校验配置。 */
    public static final String SERVICE_TAG = "service";

    /** 领域段：小写字母开头的小写字母数字，保持指标名稳定可枚举。 */
    private static final Pattern DOMAIN_PATTERN = Pattern.compile("[a-z][a-z0-9]*");

    /** 指标段：点分的小写字母数字段，不接受大写、空白或任意路径字符。 */
    private static final Pattern METRIC_PATTERN = Pattern.compile("[a-z][a-z0-9]*(?:\\.[a-z][a-z0-9]*)*");

    /** 由应用提供的官方注册表，本模块不创建、不替换。 */
    private final MeterRegistry registry;

    /** 自动附加的已校验逻辑服务名；null 表示调用方自行控制标签。 */
    private final String serviceName;

    /** 使用指定注册表创建辅助，不自动附加 service 标签。 */
    public SnailMetrics(MeterRegistry registry) {
        this(registry, null);
    }

    /**
     * 使用指定注册表创建辅助。
     *
     * @param registry 应用已有的 Micrometer 注册表
     * @param serviceName 已校验的逻辑服务名；非空白时作为常量 service 标签附加
     */
    public SnailMetrics(MeterRegistry registry, String serviceName) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.serviceName = serviceName == null || serviceName.isBlank() ? null : serviceName;
    }

    /**
     * 计数一次。
     *
     * @param domain 领域段
     * @param metric 指标段
     * @param tags 受控标签
     */
    public void increment(String domain, String metric, SnailMetricTag... tags) {
        increment(domain, metric, 1d, tags);
    }

    /**
     * 按非负增量计数；指标名或标签不合法、标签键重复时抛出异常，不向注册表写入脏数据。
     *
     * @param domain 领域段
     * @param metric 指标段
     * @param amount 非负且有限的增量
     * @param tags 受控标签
     */
    public void increment(String domain, String metric, double amount, SnailMetricTag... tags) {
        if (!Double.isFinite(amount) || amount < 0) {
            throw new IllegalArgumentException("Metric increment amount must be finite and non-negative");
        }
        Counter counter = registry.counter(resolveName(domain, metric), resolveTags(tags));
        counter.increment(amount);
    }

    /**
     * 记录一次非负耗时；时长为 null 或负数时拒绝。
     *
     * @param domain 领域段
     * @param metric 指标段
     * @param duration 耗时，不能为负
     * @param tags 受控标签
     */
    public void record(String domain, String metric, Duration duration, SnailMetricTag... tags) {
        Objects.requireNonNull(duration, "duration");
        if (duration.isNegative()) {
            throw new IllegalArgumentException("Metric duration must be non-negative");
        }
        Timer timer = registry.timer(resolveName(domain, metric), resolveTags(tags));
        timer.record(duration);
    }

    /**
     * 解析并校验完整指标名，格式必须是 {@code snail.<domain>.<metric>}。
     *
     * @param domain 领域段
     * @param metric 指标段
     * @return 完整指标名
     */
    public static String resolveName(String domain, String metric) {
        if (domain == null || !DOMAIN_PATTERN.matcher(domain).matches()) {
            throw new IllegalArgumentException("Metric domain must match [a-z][a-z0-9]*");
        }
        if (metric == null || !METRIC_PATTERN.matcher(metric).matches()) {
            throw new IllegalArgumentException("Metric name must be dot-separated lowercase segments");
        }
        return PREFIX + domain + "." + metric;
    }

    /** 把强类型标签转成 Micrometer 标签，自动附加常量 service 标签并拒绝重复键。 */
    private Tags resolveTags(SnailMetricTag[] tags) {
        SnailMetricTag[] safeTags = tags == null ? new SnailMetricTag[0] : tags;
        Tag[] resolved = new Tag[safeTags.length + (serviceName == null ? 0 : 1)];
        Set<String> seenKeys = new HashSet<>();
        int index = 0;
        if (serviceName != null) {
            resolved[index++] = Tag.of(SERVICE_TAG, serviceName);
            seenKeys.add(SERVICE_TAG);
        }
        for (SnailMetricTag tag : safeTags) {
            if (tag == null) {
                throw new IllegalArgumentException("Metric tag must not be null");
            }
            if (!seenKeys.add(tag.key().tagName())) {
                throw new IllegalArgumentException("Duplicate metric tag: " + tag.key().tagName());
            }
            resolved[index++] = Tag.of(tag.key().tagName(), tag.value());
        }
        return Tags.of(resolved);
    }
}
