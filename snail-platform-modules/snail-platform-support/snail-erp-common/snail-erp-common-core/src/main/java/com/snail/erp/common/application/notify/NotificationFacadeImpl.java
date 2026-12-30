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

    @Override
    public SendNotificationResult send(SendNotificationCommand command) {
        return applicationService.send(command);
    }
}
