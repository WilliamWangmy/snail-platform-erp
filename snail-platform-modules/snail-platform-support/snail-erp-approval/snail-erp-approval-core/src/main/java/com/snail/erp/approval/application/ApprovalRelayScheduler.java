package com.snail.erp.approval.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定时驱动 Outbox 与通知投递；延迟启动确保模块 Flyway 迁移已完成。 */
@Component
@ConditionalOnProperty(prefix = "snail.approval.relay", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ApprovalRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(ApprovalRelayScheduler.class);

    private final ApprovalOutboxService outboxService;
    private final ApprovalTimeoutService timeoutService;

    public ApprovalRelayScheduler(ApprovalOutboxService outboxService, ApprovalTimeoutService timeoutService) {
        this.outboxService = outboxService;
        this.timeoutService = timeoutService;
    }

    /** 处理到期领域事件与待发送通知，异常只记录不中断后续调度。 */
    @Scheduled(initialDelayString = "${snail.approval.relay.initial-delay-ms:30000}",
            fixedDelayString = "${snail.approval.relay.interval-ms:10000}")
    public void relay() {
        try {
            outboxService.relayOutbox();
            outboxService.relayNotifications();
            timeoutService.scan();
        } catch (RuntimeException ex) {
            log.warn("Approval outbox relay skipped: {}", ex.getMessage());
        }
    }
}
