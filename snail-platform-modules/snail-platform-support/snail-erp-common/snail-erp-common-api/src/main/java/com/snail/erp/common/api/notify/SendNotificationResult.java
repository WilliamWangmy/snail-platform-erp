package com.snail.erp.common.api.notify;

import java.util.List;

/**
 * 发送结果；P0 每次发送按通道/语言生成至多一条消息，列表保留扩展能力。
 *
 * @param messages 消息引用列表
 */
public record SendNotificationResult(List<MessageRef> messages) {

    /** 规范化列表，避免返回 null。 */
    public SendNotificationResult {
        messages = messages == null ? List.of() : List.copyOf(messages);
    }
}
