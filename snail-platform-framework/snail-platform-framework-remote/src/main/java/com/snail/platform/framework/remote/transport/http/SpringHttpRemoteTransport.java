package com.snail.platform.framework.remote.transport.http;

import com.snail.platform.framework.core.error.SystemException;
import com.snail.platform.framework.remote.RemoteInvocation;
import com.snail.platform.framework.remote.RemoteTransport;
import com.snail.platform.framework.remote.binding.RemoteBinding;
import com.snail.platform.framework.remote.context.LocalePropagationInterceptor;
import com.snail.platform.framework.remote.error.RemoteBusinessException;
import com.snail.platform.framework.remote.error.RemoteErrorMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * 基于 Spring HTTP Client 能力的同步传输，不选择服务实例、不重试、不回落。
 */
public final class SpringHttpRemoteTransport implements RemoteTransport {

    /** 响应信封的 JSON 编解码器。 */
    private final JacksonRemoteCodec codec;

    /** 将网络与协议异常归一为框架错误码。 */
    private final RemoteErrorMapper errorMapper;

    /** 按连接超时复用无状态客户端，避免每次调用都新建连接池和选择器资源。 */
    private final ConcurrentMap<Duration, HttpClient> clients = new ConcurrentHashMap<>();

    /**
     * 创建直连传输。
     *
     * @param mapper Jackson 3 映射器
     * @param errorMapper 错误映射器
     */
    public SpringHttpRemoteTransport(tools.jackson.databind.ObjectMapper mapper, RemoteErrorMapper errorMapper) {
        this.codec = new JacksonRemoteCodec(mapper);
        this.errorMapper = Objects.requireNonNull(errorMapper, "errorMapper");
    }

    @Override
    public Object invoke(RemoteInvocation invocation) {
        RemoteBinding binding = invocation.binding();
        long startedNanos = System.nanoTime();
        try {
            // 客户端只缓存连接参数，单次调用的响应截止仍由独立的请求工厂控制
            HttpClient httpClient = clients.computeIfAbsent(invocation.connectTimeout(), timeout ->
                    HttpClient.newBuilder()
                            .connectTimeout(timeout)
                            .followRedirects(HttpClient.Redirect.NEVER)
                            .build());
            Duration remaining = invocation.responseTimeout()
                    .minusNanos(System.nanoTime() - startedNanos);
            if (remaining.isZero() || remaining.isNegative()) {
                throw errorMapper.timeout(binding.serviceId(), binding.operationId());
            }
            JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
            // 响应截止是包括连接在内的总预算，Spring 的截止覆盖响应头和完整正文读取
            requestFactory.setReadTimeout(remaining);
            RestClient client = RestClient.builder()
                    .requestFactory(requestFactory)
                    .requestInterceptor(new LocalePropagationInterceptor(
                            invocation.acceptLanguage(), invocation.traceId()))
                    .build();
            ResponseEnvelope envelope = client.method(binding.wire().method())
                    .uri(endpoint(invocation))
                    .contentType(binding.wire().contentType())
                    .accept(MediaType.APPLICATION_JSON)
                    .body(codec.encodeRequest(invocation))
                    .exchange((request, rawResponse) -> {
                        requireJsonMediaType(rawResponse.getHeaders().getContentType());
                        RemoteResponse decoded = codec.decodeResponse(rawResponse.getBody().readAllBytes());
                        return new ResponseEnvelope(rawResponse.getStatusCode(), decoded);
                    });
            return requireResult(binding, envelope.status(), envelope.body());
        } catch (RuntimeException failure) {
            Duration elapsed = Duration.ofNanos(System.nanoTime() - startedNanos);
            throw errorMapper.map(failure, binding, elapsed, invocation.responseTimeout());
        }
    }

    /**
     * 校验信封一致性与状态码，并把业务失败和成功结果分别交还调用方。
     */
    private Object requireResult(RemoteBinding binding, HttpStatusCode status, RemoteResponse response) {
        if (response == null || response.success() == null) {
            throw protocol(binding);
        }
        if (!response.success()) {
            // 业务失败可携带 2xx/4xx 状态，3xx 路由或 5xx 服务异常即使伪装成信封也属于协议错误
            if (!(status.is2xxSuccessful() || status.is4xxClientError())
                    || !StringUtils.hasText(response.errorCode())) {
                throw protocol(binding);
            }
            // 业务失败保留远端稳定错误码与参数，由调用方选择本地消息资源，不信任展示文本
            throw new RemoteBusinessException(response.errorCode(), response.errorArgs());
        }
        if (!status.is2xxSuccessful() || StringUtils.hasText(response.errorCode())) {
            throw protocol(binding);
        }
        return codec.decodeResult(response.data(), binding.operation().genericReturnType());
    }

    /**
     * 只接受明确的 JSON 媒体类型，拒绝把网关 HTML 或错误路由页面当业务响应。
     */
    private void requireJsonMediaType(MediaType contentType) {
        if (contentType == null || !"application".equalsIgnoreCase(contentType.getType())) {
            throw new IllegalArgumentException("remote response is not JSON");
        }
        String subtype = contentType.getSubtype();
        if (!"json".equalsIgnoreCase(subtype) && !subtype.toLowerCase(Locale.ROOT).endsWith("+json")) {
            throw new IllegalArgumentException("remote response is not JSON");
        }
    }

    /**
     * 以计划中的不可变基础地址拼接绑定路径，不读取任何参数提供的目标地址。
     */
    private URI endpoint(RemoteInvocation invocation) {
        String base = invocation.baseUri().toString();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return URI.create(base + invocation.binding().wire().path());
    }

    /**
     * 将请求协议错误与处理过程中的其他运行时异常区分开。
     */
    private SystemException protocol(RemoteBinding binding) {
        return errorMapper.protocol(binding.serviceId(), binding.operationId());
    }

    /**
     * 单次 HTTP 交换返回的状态与信封，不暴露原始响应正文。
     */
    private record ResponseEnvelope(HttpStatusCode status, RemoteResponse body) {
    }

}
