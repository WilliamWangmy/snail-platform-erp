package com.snail.erp.approval.client;

import feign.Request;
import feign.RequestInterceptor;
import feign.codec.ErrorDecoder;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * OpenFeign 客户端专属配置：超时、错误映射与可信请求头透传。
 */
@Configuration(proxyBeanMethods = false)
public class ApprovalFeignConfiguration {

    private static final List<String> FORWARDED_HEADERS = List.of(
            "Authorization",
            "Accept-Language",
            "X-Request-Id",
            "X-Trace-Id",
            "traceparent");

    /** 透传当前调用方认证与链路头，租户与操作人由审批服务端重新解析。 */
    @Bean
    public RequestInterceptor approvalAuthForwardingInterceptor() {
        return template -> {
            ServletRequestAttributes attributes =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes == null) {
                return;
            }
            HttpServletRequest request = attributes.getRequest();
            for (String header : FORWARDED_HEADERS) {
                String value = request.getHeader(header);
                if (value != null && !value.isBlank() && !template.headers().containsKey(header)) {
                    template.header(header, value);
                }
            }
        };
    }

    /** 按集成配置设置 OpenFeign 连接和读取超时。 */
    @Bean
    public Request.Options approvalFeignOptions(ApprovalIntegrationProperties properties) {
        return new Request.Options(
                properties.getConnectTimeoutMs(), TimeUnit.MILLISECONDS,
                properties.getReadTimeoutMs(), TimeUnit.MILLISECONDS,
                true);
    }

    /** 统一远程错误语义。 */
    @Bean
    public ErrorDecoder approvalFeignErrorDecoder() {
        return new ApprovalFeignErrorDecoder();
    }
}
