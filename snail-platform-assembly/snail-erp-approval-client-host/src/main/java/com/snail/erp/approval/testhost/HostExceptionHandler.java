package com.snail.erp.approval.testhost;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.core.error.ErrorCode;
import com.snail.platform.framework.core.response.ApiResponse;
import feign.FeignException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 宿主统一错误信封：远程调用业务异常按语义 HTTP 状态返回，不泄露堆栈。 */
@RestControllerAdvice
public class HostExceptionHandler {

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Void>> handleBiz(BizException ex) {
        ErrorCode code = ex.getErrorCode();
        return ResponseEntity.status(ex.getHttpStatus())
                .body(ApiResponse.failure(code.code(), code.messageKey()));
    }

    @ExceptionHandler(FeignException.class)
    public ResponseEntity<ApiResponse<Void>> handleFeign(FeignException ex) {
        return ResponseEntity.status(CommonErrorCode.SERVICE_UNAVAILABLE.defaultHttpStatus())
                .body(ApiResponse.failure(CommonErrorCode.SERVICE_UNAVAILABLE.code(),
                        CommonErrorCode.SERVICE_UNAVAILABLE.messageKey()));
    }
}
