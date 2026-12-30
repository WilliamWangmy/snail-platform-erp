package com.snail.erp.approval.client;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.error.CommonErrorCode;
import feign.Response;
import feign.codec.ErrorDecoder;

/**
 * 将审批服务的 HTTP 错误映射为统一业务异常，避免远程调用异常裸露到业务层。
 */
public class ApprovalFeignErrorDecoder implements ErrorDecoder {

    @Override
    public Exception decode(String methodKey, Response response) {
        return switch (response.status()) {
            case 400 -> BizException.badRequest("approval.error.remote_bad_request");
            case 401 -> BizException.unauthorized("approval.error.remote_unauthorized");
            case 403 -> BizException.forbidden("approval.error.remote_forbidden");
            case 404 -> BizException.notFound("approval.error.remote_not_found");
            case 409 -> BizException.conflict("approval.error.remote_conflict");
            case 429 -> new BizException(CommonErrorCode.TOO_MANY_REQUESTS, "approval.error.remote_rate_limited");
            default -> new BizException(CommonErrorCode.SERVICE_UNAVAILABLE, "approval.error.remote_call_failed");
        };
    }
}
