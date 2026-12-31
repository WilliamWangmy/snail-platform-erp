package com.snail.erp.common.client;

import com.snail.erp.common.api.client.NotificationClient;
import com.snail.erp.common.api.notify.SendNotificationCommand;
import com.snail.erp.common.api.notify.SendNotificationResult;

/**
 * 远程通知业务客户端：通过 OpenFeign 网关调用 common 服务并转换响应。
 */
public class FeignNotificationClientAdapter extends FeignCommonClientAdapter implements NotificationClient {

    /**
     * 构造远程通知客户端。
     *
     * @param gateway 远程网关
     */
    public FeignNotificationClientAdapter(CommonRemoteGateway gateway) {
        super(gateway);
    }

    @Override
    public SendNotificationResult send(SendNotificationCommand command) {
        return unwrap(gateway().send(command));
    }
}
