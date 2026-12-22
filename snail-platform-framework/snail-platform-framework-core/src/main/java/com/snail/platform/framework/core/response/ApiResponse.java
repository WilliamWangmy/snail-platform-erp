package com.snail.platform.framework.core.response;

import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.core.error.ErrorCode;
import java.time.Instant;
import java.util.Objects;

/**
 * 统一 HTTP 响应信封。
 *
 * <p>所有 Controller 的返回体统一包装为本结构；成功码固定为 "0"，失败码使用稳定错误码。
 * 错误提示文案由 framework-web 按错误码与 Locale 解析填充，core 不写具体文案。</p>
 *
 * @param <T> 业务数据类型
 * @param code 业务码/错误码，成功时为 "0"
 * @param message 本地化提示信息，可为空
 * @param data 业务数据，失败时为空
 * @param traceId 链路追踪标识，可为空
 * @param timestamp 响应生成时间，UTC Instant
 */
public record ApiResponse<T>(
        String code,
        String message,
        T data,
        String traceId,
        Instant timestamp) {

    /** 成功响应码，全框架唯一成功码约定。 */
    public static final String SUCCESS_CODE = "0";

    /**
     * 紧凑构造器：校验必要字段并规范默认值。
     */
    public ApiResponse {
        // code 是响应契约的核心字段，不允许为空
        Objects.requireNonNull(code, "code must not be null");
        // 未指定时间时使用当前 UTC 时间
        timestamp = timestamp == null ? Instant.now() : timestamp;
    }

    /**
     * 构造无业务数据的成功响应。
     *
     * @param <T> 业务数据类型
     * @return 成功响应
     */
    public static <T> ApiResponse<T> success() {
        return success(null);
    }

    /**
     * 构造携带业务数据的成功响应。
     *
     * @param data 业务数据，可为空
     * @param <T> 业务数据类型
     * @return 成功响应
     */
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(SUCCESS_CODE, null, data, TraceContext.get(), Instant.now());
    }

    /**
     * 构造失败响应。
     *
     * @param code 错误码，非空
     * @param message 错误提示，可为空由 Web 层后续填充
     * @param <T> 业务数据类型
     * @return 失败响应，data 固定为空
     */
    public static <T> ApiResponse<T> failure(String code, String message) {
        return new ApiResponse<>(code, message, null, TraceContext.get(), Instant.now());
    }

    /**
     * 使用错误码构造失败响应。
     *
     * @param errorCode 错误码定义
     * @param message 错误提示，可为空
     * @param <T> 业务数据类型
     * @return 失败响应
     */
    public static <T> ApiResponse<T> failure(ErrorCode errorCode, String message) {
        return failure(Objects.requireNonNull(errorCode, "errorCode must not be null").code(), message);
    }
}
