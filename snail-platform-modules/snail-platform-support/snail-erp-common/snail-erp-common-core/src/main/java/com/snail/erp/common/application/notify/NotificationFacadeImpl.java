package com.snail.erp.common.application.notify;

import com.snail.erp.common.api.notify.NotificationFacade;
import com.snail.erp.common.api.notify.SendNotificationCommand;
import com.snail.erp.common.api.notify.SendNotificationResult;
import org.springframework.stereotype.Service;

/**
 * 通知对外门面实现：委托应用服务完成模板校验、渲染、偏好过滤与幂等创建。
 */
@Service
public class NotificationFacadeImpl implements NotificationFacade {

    /** 发送应用服务。 */
    private final NotificationApplicationService applicationService;

    /**
     * 创建通知门面实现。
     *
     * @param applicationService 发送应用服务
     */
    public NotificationFacadeImpl(NotificationApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    /**
     * 发送站内通知：校验模板生效版本 → 渲染快照 → 偏好过滤 → 幂等创建消息与投递计划。
     *
     * <p>同租户同通道同 dedupeKey 重复发送返回首次创建的消息，不重复入箱。</p>
     *
     * @param command 发送命令（模板编码、收件人、变量、幂等键）
     * @return 每个收件人一条的消息结果；模板未生效或收件人超限时抛业务异常
     */
    @Override
    public SendNotificationResult send(SendNotificationCommand command) {
        return applicationService.send(command);
    }
}
