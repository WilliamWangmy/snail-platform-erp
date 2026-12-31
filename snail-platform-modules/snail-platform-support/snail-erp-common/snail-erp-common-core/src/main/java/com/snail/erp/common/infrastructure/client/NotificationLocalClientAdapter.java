package com.snail.erp.common.infrastructure.client;

import com.snail.erp.common.api.client.NotificationClient;
import com.snail.erp.common.api.notify.SendNotificationCommand;
import com.snail.erp.common.api.notify.SendNotificationResult;
import com.snail.erp.common.application.notify.NotificationApplicationService;

/**
 * 本地调用模式的通知业务客户端适配器：直接委托同进程发送应用服务，不经过 HTTP。
 */
public class NotificationLocalClientAdapter implements NotificationClient {

    /** 发送应用服务。 */
    private final NotificationApplicationService applicationService;

    /**
     * 构造本地通知客户端。
     *
     * @param applicationService 发送应用服务
     */
    public NotificationLocalClientAdapter(NotificationApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    /**
     * 发送站内通知：校验模板生效版本、渲染快照、偏好过滤并幂等创建消息与投递计划。
     *
     * @param command 发送命令（模板编码、收件人、变量、幂等键）
     * @return 每个收件人一条的消息结果
     */
    @Override
    public SendNotificationResult send(SendNotificationCommand command) {
        return applicationService.send(command);
    }
}
