package com.snail.erp.common.api.notify;

/**
 * 已创建/已存在的消息引用，不包含正文与变量。
 *
 * @param messageId 消息主键
 * @param channel 通道
 * @param locale 实际渲染语言
 * @param status 消息状态
 */
public record MessageRef(Long messageId, String channel, String locale, String status) {
}
