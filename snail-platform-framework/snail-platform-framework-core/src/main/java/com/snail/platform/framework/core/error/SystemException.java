package com.snail.platform.framework.core.error;

/**
 * 系统级异常。
 *
 * <p>用于不可预期的基础设施或内部故障，统一按 500 语义处理并由 Web 层记录 error 日志。</p>
 */
public class SystemException extends SnailException {

    /**
     * 使用自定义错误码构造系统异常。
     *
     * @param errorCode 错误码
     * @param args 消息占位参数
     */
    public SystemException(ErrorCode errorCode, Object... args) {
        super(errorCode, args);
    }

    /**
     * 使用默认内部错误码构造系统异常。
     *
     * @param args 消息占位参数
     */
    public SystemException(Object... args) {
        super(CommonErrorCode.INTERNAL_ERROR, args);
    }
}
