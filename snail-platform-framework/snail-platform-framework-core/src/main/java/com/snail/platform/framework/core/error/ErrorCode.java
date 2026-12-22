package com.snail.platform.framework.core.error;

/**
 * 稳定错误码契约。
 *
 * <p>错误码使用字符串统一标识，业务模块通过枚举实现本接口扩展自己的错误码。</p>
 */
public interface ErrorCode {

    /**
     * 获取错误码。
     *
     * @return 全局唯一的稳定错误码字符串
     */
    String code();

    /**
     * 获取国际化消息 key。
     *
     * @return 与错误码对应的消息 key
     */
    String messageKey();

    /**
     * 获取默认 HTTP 状态码。
     *
     * @return HTTP 状态码，由 framework-web 映射响应状态
     */
    int defaultHttpStatus();
}
