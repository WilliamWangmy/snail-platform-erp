package com.snail.platform.framework.remote.transport.http;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 直连响应信封；业务失败只携带错误码和参数，不携带展示语言。
 *
 * @param success 是否业务成功；空值表示响应缺少该必填字段
 * @param data 成功结果
 * @param errorCode 稳定业务错误码
 * @param errorArgs 错误消息占位参数
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RemoteResponse(Boolean success, Object data, String errorCode, List<Object> errorArgs) {

    /**
     * 冻结错误参数，允许参数为空值。
     */
    public RemoteResponse {
        if (errorArgs != null) {
            errorArgs = Collections.unmodifiableList(new ArrayList<>(errorArgs));
        }
    }

    /**
     * 创建成功响应。
     *
     * @param data 返回数据
     * @return 响应信封
     */
    public static RemoteResponse success(Object data) {
        return new RemoteResponse(Boolean.TRUE, data, null, null);
    }

    /**
     * 创建业务失败响应。
     *
     * @param errorCode 稳定业务错误码
     * @param errorArgs 消息占位参数
     * @return 响应信封
     */
    public static RemoteResponse failure(String errorCode, List<Object> errorArgs) {
        return new RemoteResponse(Boolean.FALSE, null, errorCode, errorArgs);
    }
}
