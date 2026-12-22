package com.snail.platform.framework.core.error;

/**
 * 业务拒绝异常。
 *
 * <p>业务预期内的拒绝使用本异常；系统级故障使用 {@link SystemException}。</p>
 */
public class BizException extends SnailException {

    /**
     * 使用自定义错误码构造业务异常。
     *
     * @param errorCode 错误码
     * @param args 消息占位参数
     */
    public BizException(ErrorCode errorCode, Object... args) {
        super(errorCode, args);
    }

    /**
     * 构造参数错误业务异常。
     *
     * @param args 消息占位参数
     * @return 错误码为 BAD_REQUEST 的业务异常
     */
    public static BizException badRequest(Object... args) {
        return new BizException(CommonErrorCode.BAD_REQUEST, args);
    }

    /**
     * 构造未认证业务异常。
     *
     * @param args 消息占位参数
     * @return 错误码为 UNAUTHORIZED 的业务异常
     */
    public static BizException unauthorized(Object... args) {
        return new BizException(CommonErrorCode.UNAUTHORIZED, args);
    }

    /**
     * 构造无权限业务异常。
     *
     * @param args 消息占位参数
     * @return 错误码为 FORBIDDEN 的业务异常
     */
    public static BizException forbidden(Object... args) {
        return new BizException(CommonErrorCode.FORBIDDEN, args);
    }

    /**
     * 构造资源不存在业务异常。
     *
     * @param args 消息占位参数
     * @return 错误码为 NOT_FOUND 的业务异常
     */
    public static BizException notFound(Object... args) {
        return new BizException(CommonErrorCode.NOT_FOUND, args);
    }

    /**
     * 构造资源冲突业务异常。
     *
     * @param args 消息占位参数
     * @return 错误码为 CONFLICT 的业务异常
     */
    public static BizException conflict(Object... args) {
        return new BizException(CommonErrorCode.CONFLICT, args);
    }
}
