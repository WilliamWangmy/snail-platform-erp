package com.snail.erp.common.api.notify;

/**
 * 站内信分发事件载荷（snail.common.message.dispatch.v1），仅含标识，不含正文、变量或凭据。
 *
 * @param messageId 待分发消息 ID
 * @param channel 投递通道
 */
public record MessageDispatchPayload(Long messageId, String channel) {
}
