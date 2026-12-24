package com.snail.platform.framework.remote.error;

import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 远端按契约返回的业务失败，保留错误码与参数供调用方本地化。
 *
 * <p>不转发远端已经本地化的提示文本，避免把展示语言混入业务协议。</p>
 */
public class RemoteBusinessException extends RuntimeException {

    /** 远端业务错误码。 */
    private final String errorCode;

    /** 错误消息占位参数。 */
    private final List<Object> args;

    /**
     * 创建业务失败异常。
     *
     * @param errorCode 远端稳定业务错误码
     * @param args 消息参数
     */
    public RemoteBusinessException(String errorCode, List<Object> args) {
        super(Objects.requireNonNull(errorCode, "errorCode"));
        if (errorCode.isBlank()) {
            throw new IllegalArgumentException("remote business errorCode must not be blank");
        }
        this.errorCode = errorCode;
        this.args = args == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(args));
    }

    /**
     * 获取远端业务错误码。
     *
     * @return 稳定错误码
     */
    public String getErrorCode() {
        return errorCode;
    }

    /**
     * 获取错误消息占位参数。
     *
     * @return 不可变参数列表
     */
    public List<Object> getArgs() {
        return args;
    }
}
