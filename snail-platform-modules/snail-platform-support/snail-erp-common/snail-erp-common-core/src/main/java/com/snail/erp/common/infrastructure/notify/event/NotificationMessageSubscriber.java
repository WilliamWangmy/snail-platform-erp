package com.snail.erp.common.infrastructure.notify.event;

import com.snail.erp.common.api.notify.MessageDispatchPayload;
import com.snail.erp.common.application.notify.NotificationDispatchService;
import com.snail.erp.common.config.CommonModule;
import com.snail.erp.common.infrastructure.event.CommonEventTypes;
import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventPermanentException;
import com.snail.platform.framework.event.subscribe.EventSubscription;
import org.springframework.stereotype.Component;

/**
 * 消息分发事件订阅者：消费 snail.common.message.dispatch.v1，驱动站内信分发。
 *
 * <p>幂等由分发服务保证；载荷为空视为永久失败，不重试。</p>
 */
@Component
public class NotificationMessageSubscriber implements EventSubscription<MessageDispatchPayload> {

    /** 消息分发服务。 */
    private final NotificationDispatchService dispatchService;

    /**
     * 创建订阅者。
     *
     * @param dispatchService 消息分发服务
     */
    public NotificationMessageSubscriber(NotificationDispatchService dispatchService) {
        this.dispatchService = dispatchService;
    }

    /** 所属模块 ID。 */
    @Override
    public String moduleId() {
        return CommonModule.MODULE_ID;
    }

    /** 消费者名称（同类事件内唯一）。 */
    @Override
    public String consumerName() {
        return "common-notify-message-dispatch";
    }

    /** 订阅的事件类型。 */
    @Override
    public String eventType() {
        return CommonEventTypes.MESSAGE_DISPATCH;
    }

    /** 事件载荷版本。 */
    @Override
    public int version() {
        return 1;
    }

    /** 事件载荷类型。 */
    @Override
    public Class<MessageDispatchPayload> payloadType() {
        return MessageDispatchPayload.class;
    }

    /**
     * 处理分发事件。
     *
     * @param event 事件信封
     */
    @Override
    public void onEvent(EventEnvelope<MessageDispatchPayload> event) {
        MessageDispatchPayload payload = event == null ? null : event.payload();
        if (payload == null || payload.messageId() == null) {
            throw new EventPermanentException("消息分发事件缺少 messageId");
        }
        dispatchService.dispatch(payload.messageId());
    }
}
