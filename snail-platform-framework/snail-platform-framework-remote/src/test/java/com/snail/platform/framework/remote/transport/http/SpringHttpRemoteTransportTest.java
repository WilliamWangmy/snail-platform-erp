package com.snail.platform.framework.remote.transport.http;

import com.snail.platform.framework.bootstrap.deployment.EffectiveServicePlan;
import com.snail.platform.framework.bootstrap.deployment.EffectiveTransportPlan;
import com.snail.platform.framework.bootstrap.deployment.TransportMode;
import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.core.error.SnailException;
import com.snail.platform.framework.remote.FacadeProxyFactory;
import com.snail.platform.framework.remote.RemoteInvoker;
import com.snail.platform.framework.remote.binding.RemoteBinding;
import com.snail.platform.framework.remote.binding.RemoteContractRegistry;
import com.snail.platform.framework.remote.binding.RemoteOperationKind;
import com.snail.platform.framework.remote.binding.RemoteWireBinding;
import com.snail.platform.framework.remote.error.RemoteBusinessException;
import com.snail.platform.framework.remote.error.RemoteErrorCode;
import com.snail.platform.framework.remote.error.RemoteErrorMapper;
import com.snail.platform.framework.remote.RemoteTransport;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpHeaders;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SpringHttpRemoteTransportTest {

    /** 本机真实 HTTP 服务，用于覆盖序列化、状态码、超时与连接失败。 */
    private HttpServer server;

    /** 当前用例的 HTTP 响应处理器。 */
    private final AtomicReference<ExchangeHandler> handler = new AtomicReference<>();

    /** 服务端异步处理器线程池。 */
    private ExecutorService serverExecutor;

    /** 最近一次收到的请求快照，由测试线程在调用返回后读取。 */
    private final AtomicReference<ReceivedRequest> received = new AtomicReference<>();

    /** 每个用例使用独立随机端口启动服务。 */
    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        serverExecutor = Executors.newCachedThreadPool(task -> {
            Thread thread = new Thread(task, "remote-http-test");
            thread.setDaemon(true);
            return thread;
        });
        server.setExecutor(serverExecutor);
        server.createContext("/", this::handle);
        server.start();
        handler.set(exchange -> respond(exchange, 500, "application/json", "{\"success\":false}"));
    }

    /** 停止真实服务、释放连接并清理线程上下文。 */
    @AfterEach
    void stopServer() {
        server.stop(0);
        serverExecutor.shutdownNow();
        TraceContext.clear();
        LocaleContextHolder.resetLocaleContext();
    }

    /** 成功响应经真实 HTTP 往返还原 DTO，并只发送语言、追踪及显式 JSON 请求体。 */
    @Test
    void shouldRoundTripSuccessDtoAndPropagateOnlyAllowedContext() {
        TraceContext.set("trace-http-1");
        LocaleContextHolder.setLocale(Locale.CHINA);
        handler.set(exchange -> {
            received.set(ReceivedRequest.capture(exchange));
            respond(exchange, 200, "application/json; charset=UTF-8",
                    "{\"success\":true,\"data\":{\"id\":\"A-1\",\"quantity\":3},\"message\":\"ignored\"}");
        });

        OrderView result = facade(Duration.ofSeconds(1), Duration.ofSeconds(1)).getOrder("A-1");

        assertThat(result).isEqualTo(new OrderView("A-1", 3));
        ReceivedRequest request = received.get();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/api/orders/get");
        assertThat(request.contentType()).startsWith("application/json");
        assertThat(request.body()).isEqualTo("{\"operationId\":\"getOrder\",\"arguments\":[\"A-1\"]}");
        assertThat(request.header("Accept-Language")).isEqualTo("zh-CN");
        assertThat(request.header("X-Trace-Id")).isEqualTo("trace-http-1");
        assertThat(request.header("Authorization")).isNull();
        assertThat(request.header("Cookie")).isNull();
        assertThat(TraceContext.get()).isEqualTo("trace-http-1");
        assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.CHINA);
    }

    /** 业务失败保留稳定错误码与参数，不转发远端展示文本，也不按成功结果解码。 */
    @Test
    void shouldPreserveBusinessFailureAsStableCodeAndArguments() {
        TraceContext.set("trace-business-failure");
        LocaleContextHolder.setLocale(Locale.FRANCE);
        handler.set(exchange -> {
            received.set(ReceivedRequest.capture(exchange));
            respond(exchange, 200, "application/json",
                    "{\"success\":false,\"errorCode\":\"ORDER_LOCKED\",\"errorArgs\":[\"A-1\",2],"
                            + "\"message\":\"remote localized text must not become protocol\"}");
        });

        assertThatThrownBy(() -> facade(Duration.ofSeconds(1), Duration.ofSeconds(1)).getOrder("A-1"))
                .isInstanceOfSatisfying(RemoteBusinessException.class, failure -> {
                    assertThat(failure.getErrorCode()).isEqualTo("ORDER_LOCKED");
                    assertThat(failure.getArgs()).containsExactly("A-1", 2);
                });
        assertThat(received.get().body()).contains("\"operationId\":\"getOrder\"");
        assertThat(received.get().header("X-Trace-Id")).isEqualTo("trace-business-failure");
        assertThat(received.get().header("Accept-Language")).isEqualTo("fr-FR");
        assertThat(TraceContext.get()).isEqualTo("trace-business-failure");
        assertThat(LocaleContextHolder.getLocale()).isEqualTo(Locale.FRANCE);
    }

    /** 明确 JSON 的 4xx 响应同样保留契约业务失败，且客户端不重试。 */
    @Test
    void shouldKeepContractBusinessFailureOnClientErrorStatusWithoutRetry() {
        handler.set(exchange -> {
            received.set(ReceivedRequest.capture(exchange));
            respond(exchange, 409, "application/json",
                    "{\"success\":false,\"errorCode\":\"ORDER_CONFLICT\",\"errorArgs\":[\"A-1\"]}");
        });

        assertThatThrownBy(() -> facade(Duration.ofSeconds(1), Duration.ofSeconds(1)).getOrder("A-1"))
                .isInstanceOfSatisfying(RemoteBusinessException.class,
                        failure -> assertThat(failure.getErrorCode()).isEqualTo("ORDER_CONFLICT"));
        assertThat(received.get()).isNotNull();
    }

    /** 成功信封配非 2xx 状态属于协议矛盾，不能当成功，也不能泄露服务端正文。 */
    @Test
    void shouldTreatSuccessEnvelopeOnErrorStatusAsProtocolError() {
        handler.set(exchange -> {
            received.set(ReceivedRequest.capture(exchange));
            respond(exchange, 500, "application/json",
                    "{\"success\":true,\"data\":{\"id\":\"A-1\",\"quantity\":3}}");
        });

        assertFrameworkError("getOrder", RemoteErrorCode.PROTOCOL_ERROR);
        assertThat(received.get()).isNotNull();
    }

    /** 5xx 和重定向不能借用业务失败信封进入业务层，避免把服务故障或路由错误本地化为业务提示。 */
    @Test
    void shouldTreatServerAndRedirectStatusesAsProtocolErrorEvenForFailureEnvelope() {
        for (int status : new int[] {500, 503, 302}) {
            handler.set(exchange -> respond(exchange, status, "application/json",
                    "{\"success\":false,\"errorCode\":\"SHOULD_NOT_ESCAPE\"}"));
            assertFrameworkError("getOrder", RemoteErrorCode.PROTOCOL_ERROR);
        }
    }

    /** 成功信封携带 errorCode、缺少 success 或缺少业务错误码都按协议错误处理。 */
    @Test
    void shouldTreatContradictoryOrIncompleteEnvelopesAsProtocolError() {
        for (String body : new String[] {
                "{\"success\":true,\"data\":{\"id\":\"A-1\",\"quantity\":3},\"errorCode\":\"UNEXPECTED\"}",
                "{\"data\":{\"id\":\"A-1\",\"quantity\":3}}",
                "{\"success\":false,\"errorArgs\":[\"A-1\"]}",
                "{\"success\":false,\"errorCode\":\"  \"}"}) {
            handler.set(exchange -> respond(exchange, 200, "application/json", body));
            // 每次拒绝均在外层映射，不依赖上一次请求状态
            assertThatThrownBy(() -> facade(Duration.ofSeconds(1), Duration.ofSeconds(1)).getOrder("A-1"))
                    .as("envelope %s", body)
                    .isInstanceOfSatisfying(SnailException.class, failure ->
                            assertThat(failure.getErrorCode().code()).isEqualTo("snail.framework.remote.protocol-error"));
        }
    }

    /** 非 JSON 内容类型、空正文、损坏 JSON、HTML 网关页和字段类型不符均为协议错误。 */
    @Test
    void shouldRejectNonJsonMalformedAndIncompatibleResponsesAsProtocolError() {
        String[] contentTypes = {"text/html", "text/plain", null};
        for (String contentType : contentTypes) {
            handler.set(exchange -> respond(exchange, 200, contentType, "<html>gateway</html>"));
            assertFrameworkError("getOrder", RemoteErrorCode.PROTOCOL_ERROR);
        }
        String[] bodies = {"", "{not-json", "{\"success\":true,\"data\":{\"id\":\"A-1\",\"quantity\":\"bad\"}}"};
        for (String body : bodies) {
            handler.set(exchange -> respond(exchange, 200, "application/json", body));
            assertFrameworkError("getOrder", RemoteErrorCode.PROTOCOL_ERROR);
        }
        handler.set(exchange -> respond(exchange, 200, "application/json", "{\"success\":true,\"data\":[]}"));
        assertFrameworkError("getOrder", RemoteErrorCode.PROTOCOL_ERROR);
    }

    /** application/*+json 是合法 JSON 变体，未知可选字段不使成功结果失效。 */
    @Test
    void shouldAcceptJsonVariantAndIgnoreUnknownEnvelopeFields() {
        handler.set(exchange -> respond(exchange, 200, "application/problem+json;charset=UTF-8",
                "{\"success\":true,\"data\":{\"id\":\"B-2\",\"quantity\":9},\"trace\":\"extra\"}"));

        assertThat(facade(Duration.ofSeconds(1), Duration.ofSeconds(1)).getOrder("B-2"))
                .isEqualTo(new OrderView("B-2", 9));
    }

    /** 返回类型含泛型参数时仍还原为业务 DTO，而不是把元素降级为通用映射。 */
    @Test
    void shouldDecodeParameterizedReturnTypeThroughFacadeProxy() {
        handler.set(exchange -> respond(exchange, 200, "application/json",
                "{\"success\":true,\"data\":[{\"id\":\"L-1\",\"quantity\":4},"
                        + "{\"id\":\"L-2\",\"quantity\":8}]}"));

        List<OrderView> orders = listFacade().listOrders();

        assertThat(orders).containsExactly(new OrderView("L-1", 4), new OrderView("L-2", 8));
    }

    /** 响应超过读取时限映射为 timeout，且超时命令不会被客户端再次提交。 */
    @Test
    void shouldMapResponseTimeoutWithoutRetrying() {
        handler.set(exchange -> {
            received.set(ReceivedRequest.capture(exchange));
            sleepQuietly(350);
            try {
                respond(exchange, 200, "application/json",
                        "{\"success\":true,\"data\":{\"id\":\"A-1\",\"quantity\":3}}");
            } catch (IOException ignored) {
                // 客户端已超时断开，服务端晚到的写回失败不影响本用例
            }
        });

        assertFrameworkError("getOrder", RemoteErrorCode.TIMEOUT, Duration.ofMillis(80));
        assertThat(received.get()).isNotNull();
    }

    /** 已返回响应头但正文迟迟未结束时，同一响应截止仍涵盖整个交换过程。 */
    @Test
    void shouldApplyResponseDeadlineToSlowBodyAfterHeaders() {
        handler.set(exchange -> {
            received.set(ReceivedRequest.capture(exchange));
            byte[] body = "{\"success\":true,\"data\":{\"id\":\"A-1\",\"quantity\":3}}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            OutputStream output = exchange.getResponseBody();
            try {
                output.write(body, 0, 12);
                output.flush();
                sleepQuietly(350);
                output.write(body, 12, body.length - 12);
                output.flush();
            } catch (IOException ignored) {
                // 客户端到时断开后，服务端补写失败属于预期
            } finally {
                exchange.close();
            }
        });

        assertFrameworkError("getOrder", RemoteErrorCode.TIMEOUT, Duration.ofMillis(140));
        assertThat(received.get()).isNotNull();
    }

    /** 连接被拒绝映射为 unavailable，不回落本地实现或其他目标。 */
    @Test
    void shouldMapConnectionFailureToUnavailable() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closedPort = socket.getLocalPort();
        }
        OrderFacade facade = facadeAt("http://127.0.0.1:" + closedPort, null,
                Duration.ofSeconds(1), Duration.ofSeconds(1));

        assertThatThrownBy(() -> facade.getOrder("A-1"))
                .isInstanceOfSatisfying(SnailException.class, failure -> {
                    assertThat(failure.getErrorCode().code()).isEqualTo("snail.framework.remote.unavailable");
                    assertThat(failure.getArgs()).containsExactly("catalog", "getOrder");
                    assertThat(failure.getMessage()).isEqualTo("snail.framework.remote.unavailable");
                });
    }

    /** 未设置语言或追踪时不发送空上下文请求头，业务结果仍正常返回。 */
    @Test
    void shouldOmitEmptyContextHeaders() {
        handler.set(exchange -> {
            received.set(ReceivedRequest.capture(exchange));
            respond(exchange, 200, "application/json",
                    "{\"success\":true,\"data\":{\"id\":\"C-3\",\"quantity\":1}}");
        });

        assertThat(facade(Duration.ofSeconds(1), Duration.ofSeconds(1)).getOrder("C-3"))
                .isEqualTo(new OrderView("C-3", 1));
        assertThat(received.get().header("Accept-Language")).isNull();
        assertThat(received.get().header("X-Trace-Id")).isNull();
    }

    /** 使用当前真实服务地址及规定超时创建同进程代理。 */
    private OrderFacade facade(Duration connectTimeout, Duration responseTimeout) {
        return facadeAt("http://127.0.0.1:" + server.getAddress().getPort() + "/api/", null,
                connectTimeout, responseTimeout);
    }

    /**
     * 使用指定基础地址创建直连代理，可选择注入仅用于验证不回落的本地实现。
     *
     * @param baseUrl 服务基础地址
     * @param local 本地实现；通常为空
     * @param connectDuration 连接超时
     * @param responseDuration 响应超时
     * @return Facade 代理
     */
    private OrderFacade facadeAt(String baseUrl, OrderFacade local,
                                 Duration connectDuration, Duration responseDuration) {
        RemoteContractRegistry registry = new RemoteContractRegistry();
        RemoteBinding binding = RemoteBinding.resolve(OrderFacade.class, "getOrder", new Class<?>[]{String.class},
                "catalog", "getOrder", RemoteOperationKind.QUERY, RemoteWireBinding.post("/orders/get"));
        registry.register(binding);
        if (local != null) {
            registry.registerLocal(OrderFacade.class, local);
        }
        EffectiveServicePlan servicePlan = new EffectiveServicePlan("catalog", TransportMode.DIRECT,
                java.net.URI.create(baseUrl), connectDuration, responseDuration);
        EffectiveTransportPlan plan = new EffectiveTransportPlan(TransportMode.DIRECT, Map.of("catalog", servicePlan));
        RemoteTransport transport = new SpringHttpRemoteTransport(JsonMapper.builder().build(), new RemoteErrorMapper());
        return new FacadeProxyFactory(registry, new RemoteInvoker(registry, plan, transport)).create(OrderFacade.class);
    }

    /** 创建返回泛型集合的直连代理，以验证返回类型元数据没有被擦除。 */
    private OrderListFacade listFacade() {
        RemoteContractRegistry registry = new RemoteContractRegistry();
        RemoteBinding binding = RemoteBinding.resolve(OrderListFacade.class, "listOrders", new Class<?>[0],
                "catalog", "listOrders", RemoteOperationKind.QUERY, RemoteWireBinding.post("/orders/list"));
        registry.register(binding);
        EffectiveServicePlan servicePlan = new EffectiveServicePlan("catalog", TransportMode.DIRECT,
                java.net.URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api"),
                Duration.ofSeconds(1), Duration.ofSeconds(1));
        EffectiveTransportPlan plan = new EffectiveTransportPlan(TransportMode.DIRECT, Map.of("catalog", servicePlan));
        RemoteTransport transport = new SpringHttpRemoteTransport(JsonMapper.builder().build(), new RemoteErrorMapper());
        return new FacadeProxyFactory(registry, new RemoteInvoker(registry, plan, transport))
                .create(OrderListFacade.class);
    }

    /** 断言调用映射为指定框架错误码且保留服务与操作参数。 */
    private void assertFrameworkError(String operationId, RemoteErrorCode expected) {
        assertFrameworkError(operationId, expected, Duration.ofSeconds(1));
    }

    /**
     * 使用指定响应超时断言调用映射为框架错误码且保留服务与操作参数。
     *
     * @param operationId 操作标识
     * @param expected 期望错误码
     * @param responseDuration 响应超时
     */
    private void assertFrameworkError(String operationId, RemoteErrorCode expected, Duration responseDuration) {
        assertThatThrownBy(() -> facade(Duration.ofSeconds(1), responseDuration).getOrder("A-1"))
                .isInstanceOfSatisfying(SnailException.class, failure -> {
                    assertThat(failure.getErrorCode()).isEqualTo(expected);
                    assertThat(failure.getArgs()).containsExactly("catalog", operationId);
                    assertThat(failure.getMessage()).isEqualTo(expected.code());
                });
    }

    /** 将指定状态、内容类型和 UTF-8 正文写回客户端并结束交换。 */
    private static void respond(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        if (contentType != null) {
            exchange.getResponseHeaders().set("Content-Type", contentType);
        }
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }

    /** 将当前测试处理器应用于真实 HTTP 交换。 */
    private void handle(HttpExchange exchange) throws IOException {
        ExchangeHandler current = handler.get();
        try {
            current.handle(exchange);
        } catch (RuntimeException exception) {
            respond(exchange, 500, "text/plain", "test handler failed");
        }
    }

    /** 在中断或关闭时安静结束等待。 */
    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    /** 可抛受检 I/O 异常的 HTTP 交换处理器。 */
    @FunctionalInterface
    private interface ExchangeHandler {

        /**
         * 处理一次真实 HTTP 交换。
         *
         * @param exchange 服务端交换
         * @throws IOException 写响应失败
         */
        void handle(HttpExchange exchange) throws IOException;
    }

    /** 读取并保存一次请求的方法、路径、头和正文，避免响应结束后无法访问交换。 */
    private record ReceivedRequest(String method, String path, HttpHeaders headers, String contentType,
                                   String body) {

        /**
         * 从实际 HTTP 交换创建快照。
         *
         * @param exchange 服务端交换
         * @return 请求快照
         * @throws IOException 读取请求体失败
         */
        private static ReceivedRequest capture(HttpExchange exchange) throws IOException {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
            HttpHeaders headers = new HttpHeaders();
            exchange.getRequestHeaders().forEach(headers::addAll);
            return new ReceivedRequest(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
                    headers, contentType, body);
        }

        /**
         * 忽略大小写读取请求头。
         *
         * @param name 请求头名
         * @return 请求头值，不存在时为空
         */
        private String header(String name) {
            return headers.getFirst(name);
        }
    }

    /** 返回业务 DTO 的调用契约。 */
    public interface OrderFacade {

        /**
         * 查询订单摘要。
         *
         * @param id 订单标识
         * @return 订单摘要
         */
        OrderView getOrder(String id);
    }

    /** 返回泛型集合的调用契约。 */
    public interface OrderListFacade {

        /**
         * 查询订单摘要列表。
         *
         * @return 订单摘要列表
         */
        List<OrderView> listOrders();
    }

    /** 用于验证跨 HTTP 边界还原的不可变业务 DTO。 */
    public record OrderView(String id, int quantity) {
    }
}
