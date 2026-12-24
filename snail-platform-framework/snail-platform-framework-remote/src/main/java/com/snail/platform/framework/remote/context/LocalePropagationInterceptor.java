package com.snail.platform.framework.remote.context;

import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.util.StringUtils;

/**
 * 仅向单次出站请求写入调用快照中的语言与追踪标识，不转发身份头或请求头集合。
 */
public final class LocalePropagationInterceptor implements ClientHttpRequestInterceptor {

    /** 与 framework-web、core 共用的链路标识头。 */
    private static final String TRACE_ID = "X-Trace-Id";

    /** 规范化语言标签；为空表示调用线程没有显式语言上下文。 */
    private final String acceptLanguage;

    /** 发起远程调用时的追踪标识。 */
    private final String traceId;

    /**
     * 使用不可变上下文快照创建出站拦截器。
     *
     * @param acceptLanguage BCP 47 语言标签
     * @param traceId 追踪标识
     */
    public LocalePropagationInterceptor(String acceptLanguage, String traceId) {
        this.acceptLanguage = acceptLanguage;
        this.traceId = traceId;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body,
                                        ClientHttpRequestExecution execution) throws IOException {
        HttpHeaders headers = request.getHeaders();
        if (StringUtils.hasText(acceptLanguage)) {
            headers.set(HttpHeaders.ACCEPT_LANGUAGE, acceptLanguage);
        }
        if (StringUtils.hasText(traceId)) {
            headers.set(TRACE_ID, traceId);
        }
        return execution.execute(request, body);
    }
}
