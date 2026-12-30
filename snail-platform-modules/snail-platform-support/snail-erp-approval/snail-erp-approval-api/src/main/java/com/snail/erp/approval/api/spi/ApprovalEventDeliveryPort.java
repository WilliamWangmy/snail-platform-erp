package com.snail.erp.approval.api.spi;

import com.snail.erp.approval.api.event.ApprovalEvent;

/** 审批结果事件投递 SPI（本地、Webhook 或未来 MQ）。 */
public interface ApprovalEventDeliveryPort {

    /** 投递事件，失败抛出异常由 Outbox 退避重试。 */
    void deliver(ApprovalEvent event);
}
