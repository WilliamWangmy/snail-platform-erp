package com.snail.erp.common.client;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.ApiResponse;

/**
 * OpenFeign 业务客户端适配器基类：持有远程网关并统一解包业务响应。
 */
abstract class FeignCommonClientAdapter {

    private final CommonRemoteGateway gateway;

    /**
     * 构造远程业务客户端适配器。
     *
     * @param gateway 远程网关（URL 或服务名模式的 OpenFeign 客户端）
     */
    protected FeignCommonClientAdapter(CommonRemoteGateway gateway) {
        this.gateway = gateway;
    }

    /** 返回底层远程网关。 */
    protected final CommonRemoteGateway gateway() {
        return gateway;
    }

    /** 校验响应码并取出业务数据，失败时按冲突语义抛出业务异常。 */
    protected static <T> T unwrap(ApiResponse<T> response) {
        if (response == null || !ApiResponse.SUCCESS_CODE.equals(response.code())) {
            throw BizException.conflict("common.error.remote_response_invalid");
        }
        return response.data();
    }
}
