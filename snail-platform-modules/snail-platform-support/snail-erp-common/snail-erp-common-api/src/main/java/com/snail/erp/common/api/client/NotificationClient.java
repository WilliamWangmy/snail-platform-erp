package com.snail.erp.common.api.client;

import com.snail.erp.common.api.notify.SendNotificationCommand;
import com.snail.erp.common.api.notify.SendNotificationResult;

/**
 * 跨模块通知业务客户端契约：支持本地调用、URL 直连与服务名发现三种模式。
 *
 * <p>业务模块只通过本接口发送站内信，不访问 common 通知表、不传租户。</p>
 */
public interface NotificationClient {

    /**
     * 按模板同步创建站内信消息与投递记录；实际入箱由 Outbox 事件异步分发。
     *
     * @param command 发送命令，模板编码与收件人必填
     * @return 每条消息的引用（立即发送为 PENDING，定时为 SCHEDULED，幂等命中返回已有消息）
     */
    SendNotificationResult send(SendNotificationCommand command);
}
