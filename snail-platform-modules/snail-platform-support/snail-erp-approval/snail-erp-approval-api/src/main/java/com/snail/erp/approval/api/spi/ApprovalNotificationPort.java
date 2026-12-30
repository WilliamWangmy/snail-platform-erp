package com.snail.erp.approval.api.spi;

/** 邮件、短信等外部通知通道 SPI；站内消息由审批模块自建。 */
public interface ApprovalNotificationPort {

    /** 发送通知，返回是否成功。 */
    boolean send(String channel, String userId, String title, String content);
}
