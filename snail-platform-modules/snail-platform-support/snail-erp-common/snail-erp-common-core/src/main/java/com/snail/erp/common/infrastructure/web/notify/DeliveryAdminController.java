package com.snail.erp.common.infrastructure.web.notify;

import com.snail.erp.common.api.notify.DeliveryDto;
import com.snail.erp.common.application.notify.NotificationRetryService;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.operationlog.OperationLog;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 通知投递运维接口（前缀 /api/v1/common/notify/deliveries）。
 *
 * <p>仅返回脱敏投递摘要，不包含消息正文与变量。</p>
 */
@RestController
@RequestMapping("/api/v1/common/notify/deliveries")
public class DeliveryAdminController {

    /** 投递运维服务。 */
    private final NotificationRetryService retryService;

    /**
     * 创建投递运维控制器。
     *
     * @param retryService 投递运维服务
     */
    public DeliveryAdminController(NotificationRetryService retryService) {
        this.retryService = retryService;
    }

    /**
     * 分页查询投递记录。
     *
     * @param messageId 消息主键
     * @param status 投递状态
     * @param channel 通道
     * @param page 页码
     * @param size 每页数量
     * @return 分页投递摘要
     */
    @GetMapping
    @RequiresPermission("common:notify-delivery:read")
    public ApiResponse<PageResult<DeliveryDto>> list(@RequestParam(required = false) Long messageId,
                                                     @RequestParam(required = false) String status,
                                                     @RequestParam(required = false) String channel,
                                                     @RequestParam(defaultValue = "1") Integer page,
                                                     @RequestParam(defaultValue = "20") Integer size) {
        return ApiResponse.success(retryService.listDeliveries(messageId, status, channel, page, size));
    }

    /**
     * 对 FAILED/DEAD 投递重置为 PENDING 并重新发布分发事件。
     *
     * @param id 投递主键
     * @return 重置后的投递记录
     */
    @PostMapping("/{id}/retry")
    @RequiresPermission("common:notify-delivery:retry")
    @OperationLog(module = "common", action = "notify-delivery:retry", targetType = "NotifyDelivery",
            targetSpEL = "#a0")
    public ApiResponse<DeliveryDto> retry(@PathVariable long id) {
        return ApiResponse.success(retryService.retryFailed(id));
    }
}
