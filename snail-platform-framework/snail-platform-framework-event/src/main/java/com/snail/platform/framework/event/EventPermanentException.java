package com.snail.platform.framework.event;

/**
 * 订阅者显式声明的永久业务拒绝；框架直接进入死信，不再自动重试。
 */
public class EventPermanentException extends RuntimeException {

    /**
     * 创建永久失败。
     *
     * @param message 可记录的业务拒绝原因，不得包含载荷、令牌或密钥
     */
    public EventPermanentException(String message) {
        super(message);
    }
}
