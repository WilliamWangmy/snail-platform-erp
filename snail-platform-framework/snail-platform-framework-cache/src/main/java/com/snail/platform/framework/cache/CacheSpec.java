package com.snail.platform.framework.cache;

import java.time.Duration;
import java.util.Objects;

/**
 * 单个缓存的不可变规格。未显式设置 TTL 或容量时继承管理器默认值。
 *
 * <p>规格同时是缓存身份的一部分；同身份不同规格会被拒绝，避免运行中悄悄改变 TTL 或策略。</p>
 */
public final class CacheSpec {

    /** 稳定缓存名，必须为小写安全标识。 */
    private final String name;
    /** 独立失效的版本段。 */
    private final String version;
    /** 未配置时为 {@code null}，在管理器内解析默认 TTL。 */
    private final Duration ttl;
    /** 未配置时为 {@code null}，在管理器内解析默认容量。 */
    private final Integer maximumSize;
    /** 是否缓存显式写入或回源返回的 {@code null}。 */
    private final boolean allowNullValues;
    /** 写入 TTL 的最大随机提前比例，0 表示不抖动。 */
    private final double ttlJitter;
    /** 提供者故障时选择降级或快速失败。 */
    private final CacheFailurePolicy failurePolicy;
    /** single-flight 非主回源等待上限。 */
    private final Duration loadTimeout;
    /** 可选自定义受控编解码器；{@code null} 表示使用内置白名单格式。 */
    private final CacheValueCodec valueCodec;

    /** 通过 builder 校验后构造。 */
    private CacheSpec(Builder builder) {
        this.name = builder.name;
        this.version = builder.version;
        this.ttl = builder.ttl;
        this.maximumSize = builder.maximumSize;
        this.allowNullValues = builder.allowNullValues;
        this.ttlJitter = builder.ttlJitter;
        this.failurePolicy = builder.failurePolicy;
        this.loadTimeout = builder.loadTimeout;
        this.valueCodec = builder.valueCodec;
    }

    /**
     * 创建 builder。
     *
     * @param name 小写安全缓存名
     * @return 新 builder
     */
    public static Builder builder(String name) {
        return new Builder(name);
    }

    /** @return 缓存名 */
    public String name() { return name; }
    /** @return 缓存版本 */
    public String version() { return version; }
    /** @return 显式 TTL；未设置时为空 */
    public java.util.Optional<Duration> ttl() { return java.util.Optional.ofNullable(ttl); }
    /** @return 显式容量；未设置时为空 */
    public java.util.Optional<Integer> maximumSize() { return java.util.Optional.ofNullable(maximumSize); }
    /** @return 是否允许空值缓存 */
    public boolean allowNullValues() { return allowNullValues; }
    /** @return TTL 最大随机提前比例 */
    public double ttlJitter() { return ttlJitter; }
    /** @return 故障策略 */
    public CacheFailurePolicy failurePolicy() { return failurePolicy; }
    /** @return 等待上限 */
    public Duration loadTimeout() { return loadTimeout; }
    /** @return 自定义 codec，未设置时为空 */
    public java.util.Optional<CacheValueCodec> valueCodec() { return java.util.Optional.ofNullable(valueCodec); }

    /** 比较全部规格字段及 codec 实例，用于检测缓存身份冲突。 */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CacheSpec that)) {
            return false;
        }
        return allowNullValues == that.allowNullValues
                && Double.compare(ttlJitter, that.ttlJitter) == 0
                && Objects.equals(name, that.name) && Objects.equals(version, that.version)
                && Objects.equals(ttl, that.ttl) && Objects.equals(maximumSize, that.maximumSize)
                && failurePolicy == that.failurePolicy && Objects.equals(loadTimeout, that.loadTimeout)
                && valueCodec == that.valueCodec;
    }

    /** 与 equals 一致。 */
    @Override
    public int hashCode() {
        return Objects.hash(name, version, ttl, maximumSize, allowNullValues, ttlJitter,
                failurePolicy, loadTimeout, System.identityHashCode(valueCodec));
    }

    /** 不输出自定义 codec 的具体类型。 */
    @Override
    public String toString() {
        return "CacheSpec[" + name + "@" + version + ",policy=" + failurePolicy + "]";
    }

    /**
     * 缓存规格构建器；默认版本 1、不允许空值、不抖动、BEST_EFFORT、回源等待 10 秒。
     */
    public static final class Builder {
        /** 缓存名。 */
        private final String name;
        /** 默认版本。 */
        private String version = "1";
        /** 继承默认 TTL。 */
        private Duration ttl;
        /** 继承默认容量。 */
        private Integer maximumSize;
        /** 默认不缓存空值，调用方必须显式确认穿透风险。 */
        private boolean allowNullValues;
        /** 默认不扰动 TTL。 */
        private double ttlJitter;
        /** 默认允许普通性能缓存降级。 */
        private CacheFailurePolicy failurePolicy = CacheFailurePolicy.BEST_EFFORT;
        /** 默认等待上限。 */
        private Duration loadTimeout = Duration.ofSeconds(10);
        /** 默认白名单 codec。 */
        private CacheValueCodec valueCodec;

        /** 保存并在 build 时校验名称。 */
        private Builder(String name) {
            this.name = name;
        }

        /** @param version 独立版本标识 @return this */
        public Builder version(String version) { this.version = version; return this; }
        /** @param ttl 正数缓存存活时间；覆盖管理器默认值 @return this */
        public Builder ttl(Duration ttl) { this.ttl = ttl; return this; }
        /** @param maximumSize 正整数容量；覆盖管理器默认值 @return this */
        public Builder maximumSize(int maximumSize) { this.maximumSize = maximumSize; return this; }
        /** @param allowNullValues 是否写入空值哨兵 @return this */
        public Builder allowNullValues(boolean allowNullValues) { this.allowNullValues = allowNullValues; return this; }
        /** @param ttlJitter [0,0.1] 的随机提前比例 @return this */
        public Builder ttlJitter(double ttlJitter) { this.ttlJitter = ttlJitter; return this; }
        /** @param failurePolicy 故障策略，不能为空 @return this */
        public Builder failurePolicy(CacheFailurePolicy failurePolicy) { this.failurePolicy = failurePolicy; return this; }
        /** @param loadTimeout 正数回源等待上限 @return this */
        public Builder loadTimeout(Duration loadTimeout) { this.loadTimeout = loadTimeout; return this; }
        /** @param valueCodec 自定义受控编解码器 @return this */
        public Builder valueCodec(CacheValueCodec valueCodec) { this.valueCodec = valueCodec; return this; }

        /**
         * 校验并冻结不可变规格。
         *
         * @return 本 builder 字段的快照
         */
        public CacheSpec build() {
            if (name == null || !name.matches("[a-z][a-z0-9_-]{0,63}")) {
                throw new IllegalArgumentException("invalid cache name");
            }
            if (version == null || !version.matches("[a-z0-9][a-z0-9._-]{0,31}")) {
                throw new IllegalArgumentException("invalid cache version");
            }
            if (ttl != null && (ttl.isZero() || ttl.isNegative())) {
                throw new IllegalArgumentException("ttl must be positive");
            }
            if (maximumSize != null && maximumSize <= 0) {
                throw new IllegalArgumentException("maximumSize must be positive");
            }
            if (!Double.isFinite(ttlJitter) || ttlJitter < 0 || ttlJitter > 0.1d) {
                throw new IllegalArgumentException("ttlJitter must be within [0, 0.1]");
            }
            Objects.requireNonNull(failurePolicy, "failurePolicy");
            if (loadTimeout == null || loadTimeout.isZero() || loadTimeout.isNegative()) {
                throw new IllegalArgumentException("loadTimeout must be positive");
            }
            return new CacheSpec(this);
        }
    }
}
