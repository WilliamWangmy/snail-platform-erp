package com.snail.platform.framework.cache;

import com.snail.platform.framework.core.error.ErrorCode;

/**
 * 缓存模块稳定错误码。
 *
 * <p>异常文案仍由上层按消息 key 国际化，底层只携带错误码与原因类别。</p>
 */
public enum CacheErrorCode implements ErrorCode {

    /** Redis 等可选提供者不可用或返回了无法识别的结果。 */
    CACHE_UNAVAILABLE("snail.cache.error.unavailable", "snail.cache.error.unavailable", 503),

    /** 缓存操作或回源等待超过了显式配置的超时边界。 */
    CACHE_TIMEOUT("snail.cache.error.timeout", "snail.cache.error.timeout", 503),

    /** 值无法按受控编码写入，或持久载荷无法通过白名单校验。 */
    CACHE_CODEC_ERROR("snail.cache.error.codec", "snail.cache.error.codec", 500),

    /** 声明需要租户隔离但当前无法解析出非空租户标识。 */
    CACHE_TENANT_REQUIRED("snail.cache.error.tenant-required", "snail.cache.error.tenant-required", 400),

    /** 缓存标识配置冲突或模块、属性值非法。 */
    CACHE_CONFIGURATION_ERROR("snail.cache.error.configuration", "snail.cache.error.configuration", 500),

    /** 管理器或缓存实例已关闭，不能继续访问。 */
    CACHE_CLOSED("snail.cache.error.closed", "snail.cache.error.closed", 503),

    /** 同一 key 读出的值类型与调用方请求的类型不一致。 */
    CACHE_TYPE_MISMATCH("snail.cache.error.type-mismatch", "snail.cache.error.type-mismatch", 500);

    /** 全局稳定的错误码。 */
    private final String code;
    /** 国际化消息 key。 */
    private final String messageKey;
    /** 未由上层映射时采用的 HTTP 状态。 */
    private final int defaultHttpStatus;

    CacheErrorCode(String code, String messageKey, int defaultHttpStatus) {
        this.code = code;
        this.messageKey = messageKey;
        this.defaultHttpStatus = defaultHttpStatus;
    }

    /** {@inheritDoc} */
    @Override
    public String code() {
        return code;
    }

    /** {@inheritDoc} */
    @Override
    public String messageKey() {
        return messageKey;
    }

    /** {@inheritDoc} */
    @Override
    public int defaultHttpStatus() {
        return defaultHttpStatus;
    }
}
