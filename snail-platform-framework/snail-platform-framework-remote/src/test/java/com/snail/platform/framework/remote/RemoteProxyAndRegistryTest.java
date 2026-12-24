package com.snail.platform.framework.remote;

import com.snail.platform.framework.bootstrap.deployment.EffectiveServicePlan;
import com.snail.platform.framework.bootstrap.deployment.EffectiveTransportPlan;
import com.snail.platform.framework.bootstrap.deployment.TransportMode;
import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.remote.binding.RemoteBinding;
import com.snail.platform.framework.remote.binding.RemoteContractRegistry;
import com.snail.platform.framework.remote.binding.RemoteOperation;
import com.snail.platform.framework.remote.binding.RemoteOperationKind;
import com.snail.platform.framework.remote.binding.RemoteWireBinding;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RemoteProxyAndRegistryTest {

    /** 每个用例后清理线程语言和追踪上下文，避免影响其他用例。 */
    @AfterEach
    void clearThreadContext() {
        LocaleContextHolder.resetLocaleContext();
        TraceContext.clear();
    }

    /** LOCAL 下同一条显式绑定路由到本地实现，默认方法仍在进程内执行且不调用传输。 */
    @Test
    void shouldRouteLocalBindingAndDefaultMethodWithoutTransport() {
        RemoteContractRegistry registry = new RemoteContractRegistry();
        registry.register(binding("greet", String.class));
        registry.registerLocal(GreetingFacade.class, name -> "local:" + name);
        AtomicInteger remoteCalls = new AtomicInteger();
        FacadeProxyFactory factory = factory(registry, localPlan(), invocation -> {
            remoteCalls.incrementAndGet();
            return "unexpected";
        });

        GreetingFacade facade = factory.create(GreetingFacade.class);

        assertThat(facade.greet("Ada")).isEqualTo("local:Ada");
        assertThat(facade.casual("Ada")).isEqualTo("local:Ada!");
        assertThat(remoteCalls).hasValue(0);
        assertThat(facade.toString()).isEqualTo("RemoteFacadeProxy[" + GreetingFacade.class.getName() + "]");
        assertThat(facade.equals(facade)).isTrue();
        assertThat(facade.equals(factory.create(GreetingFacade.class))).isFalse();
    }

    /** 仅登记本地实现也可创建代理，无需伪造远程绑定或 HTTP 映射。 */
    @Test
    void shouldCreateLocalOnlyFacade() {
        RemoteContractRegistry registry = new RemoteContractRegistry();
        registry.registerLocal(StockFacade.class, sku -> sku.length());
        FacadeProxyFactory factory = factory(registry, localPlan(), invocation -> {
            throw new AssertionError("local-only facade must not reach transport");
        });

        assertThat(factory.create(StockFacade.class).stockLength("SKU-1")).isEqualTo(5);
        assertThat(registry.frozen()).isTrue();
    }

    /** 本地实现抛出的业务异常保留类型和消息，不包装为远程错误。 */
    @Test
    void shouldPreserveLocalExceptionType() {
        RemoteContractRegistry registry = new RemoteContractRegistry();
        registry.registerLocal(FailureFacade.class, () -> {
            throw new IOException("local disk failed");
        });
        FacadeProxyFactory factory = factory(registry, localPlan(), invocation -> "unexpected");

        assertThatThrownBy(() -> factory.create(FailureFacade.class).load())
                .isInstanceOf(IOException.class)
                .hasMessage("local disk failed");
    }

    /** DIRECT 代理把已解析的绑定、参数副本和调用时上下文交给传输，不更改线程上下文。 */
    @Test
    void shouldInvokeDirectTransportWithFrozenContextSnapshot() {
        RemoteContractRegistry registry = new RemoteContractRegistry();
        RemoteBinding binding = RemoteBinding.resolve(PhoneFacade.class, "call", new Class<?>[]{String.class},
                "telephony", "dial", RemoteOperationKind.COMMAND, RemoteWireBinding.post("/dial"));
        registry.register(binding);
        EffectiveTransportPlan plan = directPlan("telephony");
        List<RemoteInvocation> calls = new ArrayList<>();
        FacadeProxyFactory factory = factory(registry, plan, invocation -> {
            calls.add(invocation);
            return "remote:" + invocation.arguments().get(0);
        });
        TraceContext.set("trace-direct");
        LocaleContextHolder.setLocale(Locale.FRANCE);
        LocaleContext locale = LocaleContextHolder.getLocaleContext();

        PhoneFacade facade = factory.create(PhoneFacade.class);
        String result = facade.call("10086");

        assertThat(result).isEqualTo("remote:10086");
        assertThat(calls).hasSize(1);
        RemoteInvocation invocation = calls.get(0);
        assertThat(invocation.binding()).isEqualTo(binding);
        assertThat(invocation.arguments()).containsExactly("10086");
        assertThat(invocation.acceptLanguage()).isEqualTo("fr-FR");
        assertThat(invocation.traceId()).isEqualTo("trace-direct");
        assertThat(invocation.baseUri()).isEqualTo(URI.create("http://127.0.0.1:18080"));
        assertThat(invocation.connectTimeout()).isEqualTo(Duration.ofSeconds(1));
        assertThat(invocation.responseTimeout()).isEqualTo(Duration.ofSeconds(2));
        assertThat(TraceContext.get()).isEqualTo("trace-direct");
        assertThat(LocaleContextHolder.getLocaleContext()).isSameAs(locale);
        assertThat(factory.create(PhoneFacade.class)).isNotSameAs(facade);
    }

    /** 同一方法不能重复绑定，冻结后本地与远程登记都被拒绝，查询快照不可修改。 */
    @Test
    void shouldRejectDuplicateAndFrozenRegistryWrites() {
        RemoteContractRegistry registry = new RemoteContractRegistry();
        RemoteBinding binding = binding("greet", String.class);
        registry.register(binding);
        assertThatThrownBy(() -> registry.register(binding)).hasMessageContaining("duplicate remote binding");
        registry.registerLocal(GreetingFacade.class, name -> name);
        assertThatThrownBy(() -> registry.registerLocal(GreetingFacade.class, name -> name))
                .hasMessageContaining("duplicate local implementation");

        registry.freeze();
        registry.freeze();

        assertThat(registry.frozen()).isTrue();
        assertThatThrownBy(() -> registry.register(binding("greet", String.class)))
                .hasMessageContaining("registry is frozen");
        assertThatThrownBy(() -> registry.registerLocal(GreetingFacade.class, name -> name))
                .hasMessageContaining("registry is frozen");
        assertThatThrownBy(() -> registry.bindings(GreetingFacade.class).clear())
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> registry.registeredFacades().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    /** 同一 Facade 的某个抽象方法既无远程绑定也无本地实现时，禁止创建不完整代理。 */
    @Test
    void shouldRejectIncompleteFacadeContract() {
        RemoteContractRegistry registry = new RemoteContractRegistry();
        registry.register(RemoteBinding.resolve(IncompleteFacade.class, "first", new Class<?>[0],
                "catalog", "first", RemoteOperationKind.QUERY, RemoteWireBinding.post("/first")));
        FacadeProxyFactory factory = factory(registry, directPlan("catalog"), invocation -> "unexpected");

        assertThatThrownBy(() -> factory.create(IncompleteFacade.class))
                .hasMessageContaining("no remote binding or local implementation");
    }

    /** 绑定了远程方法但默认 LOCAL 且没有登记本地实现时在创建代理阶段失败。 */
    @Test
    void shouldRejectRemoteBindingWithoutLocalImplementation() {
        RemoteContractRegistry registry = new RemoteContractRegistry();
        registry.register(binding("greet", String.class));
        FacadeProxyFactory factory = factory(registry, localPlan(), invocation -> "unexpected");

        assertThatThrownBy(() -> factory.create(GreetingFacade.class))
                .hasMessageContaining("no local facade implementation");
    }

    /** NACOS 尚无适配器时在创建代理阶段快速失败，不尝试任何网络传输。 */
    @Test
    void shouldRejectNacosWithoutRegisteredEndpointAdapter() {
        RemoteContractRegistry registry = new RemoteContractRegistry();
        registry.register(binding("greet", String.class));
        EffectiveTransportPlan nacosPlan = new EffectiveTransportPlan(TransportMode.NACOS,
                Map.of("catalog", new EffectiveServicePlan("catalog", TransportMode.NACOS,
                        null, Duration.ofSeconds(1), Duration.ofSeconds(1))));
        AtomicInteger calls = new AtomicInteger();
        FacadeProxyFactory factory = factory(registry, nacosPlan, invocation -> {
            calls.incrementAndGet();
            return null;
        });

        assertThatThrownBy(() -> factory.create(GreetingFacade.class))
                .hasMessageContaining("no endpoint adapter for nacos service catalog");
        assertThat(calls).hasValue(0);
    }

    /** 注入端点解析适配器后，发现模式可由适配器解析地址并沿用同一调用链。 */
    @Test
    void shouldResolveDiscoveredEndpointThroughConfiguredAdapter() {
        RemoteContractRegistry registry = new RemoteContractRegistry();
        registry.register(binding("greet", String.class));
        EffectiveServicePlan nacosService = new EffectiveServicePlan("catalog", TransportMode.NACOS,
                null, Duration.ofSeconds(1), Duration.ofSeconds(2));
        EffectiveTransportPlan nacosPlan = new EffectiveTransportPlan(TransportMode.NACOS,
                Map.of("catalog", nacosService));
        List<EffectiveServicePlan> resolvedPlans = new ArrayList<>();
        RemoteEndpointResolver adapter = servicePlan -> {
            resolvedPlans.add(servicePlan);
            return URI.create("http://10.0.0.8:18080");
        };
        List<RemoteInvocation> calls = new ArrayList<>();
        RemoteInvoker invoker = new RemoteInvoker(registry, nacosPlan, invocation -> {
            calls.add(invocation);
            return "discovered:" + invocation.arguments().get(0);
        }, adapter);

        GreetingFacade facade = new FacadeProxyFactory(registry, invoker).create(GreetingFacade.class);

        assertThat(facade.greet("Ada")).isEqualTo("discovered:Ada");
        assertThat(resolvedPlans).contains(nacosService);
        assertThat(calls).singleElement().satisfies(invocation ->
                assertThat(invocation.baseUri()).isEqualTo(URI.create("http://10.0.0.8:18080")));
    }

    /** 未给出服务级直连配置时默认直连不会猜测地址，而是在绑定时失败。 */
    @Test
    void shouldRejectDirectServiceMissingEffectiveConfiguration() {
        RemoteContractRegistry registry = new RemoteContractRegistry();
        registry.register(binding("greet", String.class));
        FacadeProxyFactory factory = factory(registry, new EffectiveTransportPlan(TransportMode.DIRECT, Map.of()),
                invocation -> "unexpected");

        assertThatThrownBy(() -> factory.create(GreetingFacade.class))
                .hasMessageContaining("no effective transport plan for service catalog");
    }

    /** 非法反射方法不能登记为远程操作，重复解析得到相同的值语义键。 */
    @Test
    void shouldResolveOnlyExplicitAbstractInterfaceMethods() throws NoSuchMethodException {
        RemoteOperation resolved = RemoteOperation.resolve(GreetingFacade.class, "greet", new Class<?>[]{String.class});

        assertThat(resolved.returnType()).isEqualTo(String.class);
        assertThat(resolved.method()).isEqualTo(GreetingFacade.class.getMethod("greet", String.class));
        assertThat(RemoteOperation.Key.of(GreetingFacade.class, resolved.method()))
                .isEqualTo(new RemoteOperation.Key(GreetingFacade.class, "greet", List.of(String.class)));
        assertThatThrownBy(() -> RemoteOperation.resolve(GreetingFacade.class, "casual", new Class<?>[]{String.class}))
                .hasMessageContaining("explicit abstract instance method");
        assertThatThrownBy(() -> RemoteOperation.resolve(String.class, "length", new Class<?>[0]))
                .hasMessageContaining("must be an interface");
        assertThatThrownBy(() -> RemoteOperation.resolve(GreetingFacade.class, "missing", new Class<?>[0]))
                .hasMessageContaining("method not found");
        assertThatThrownBy(() -> RemoteWireBinding.post("relative"))
                .hasMessageContaining("relative absolute path");
        assertThatThrownBy(() -> new RemoteBinding(resolved, " ", "op", RemoteOperationKind.QUERY,
                RemoteBinding.DEFAULT_STRATEGY, RemoteWireBinding.post("/greet")))
                .hasMessageContaining("requires serviceId");
    }

    /**
     * 创建问候 Facade 的远程绑定。
     *
     * @param methodName 方法名
     * @param parameterTypes 参数类型
     * @return 默认策略绑定
     */
    private static RemoteBinding binding(String methodName, Class<?>... parameterTypes) {
        return RemoteBinding.resolve(GreetingFacade.class, methodName, parameterTypes, "catalog", methodName,
                RemoteOperationKind.QUERY, RemoteWireBinding.post("/rpc"));
    }

    /**
     * 创建全部本地模式的计划。
     *
     * @return 本地计划
     */
    private static EffectiveTransportPlan localPlan() {
        return new EffectiveTransportPlan(TransportMode.LOCAL, Map.of());
    }

    /**
     * 创建一个服务的直连计划。
     *
     * @param serviceId 服务标识
     * @return 直连计划
     */
    private static EffectiveTransportPlan directPlan(String serviceId) {
        return new EffectiveTransportPlan(TransportMode.DIRECT, Map.of(serviceId,
                new EffectiveServicePlan(serviceId, TransportMode.DIRECT, URI.create("http://127.0.0.1:18080"),
                        Duration.ofSeconds(1), Duration.ofSeconds(2))));
    }

    /**
     * 使用当前登记表、计划与传输创建代理工厂。
     *
     * @param registry 登记表
     * @param plan 有效计划
     * @param transport 传输实现
     * @return 代理工厂
     */
    private static FacadeProxyFactory factory(
            RemoteContractRegistry registry, EffectiveTransportPlan plan, RemoteTransport transport) {
        return new FacadeProxyFactory(registry, new RemoteInvoker(registry, plan, transport));
    }

    /** 含显式抽象方法和默认方法的远程条件接口。 */
    public interface GreetingFacade {

        /**
         * 向指定名称问候。
         *
         * @param name 名称
         * @return 问候结果
         */
        String greet(String name);

        /**
         * 使用接口默认实现复用抽象方法。
         *
         * @param name 名称
         * @return 随意问候
         */
        default String casual(String name) {
            return greet(name) + "!";
        }
    }

    /** 仅用于进程内实现的库存接口。 */
    public interface StockFacade {

        /**
         * 计算库存编码长度。
         *
         * @param sku 库存编码
         * @return 编码长度
         */
        int stockLength(String sku);
    }

    /** 声明受检异常以验证本地调用不吞业务异常。 */
    public interface FailureFacade {

        /**
         * 读取本地数据。
         *
         * @return 数据
         * @throws IOException 本地读取失败
         */
        String load() throws IOException;
    }

    /** 同时具备本地与远程登记的命令接口。 */
    public interface PhoneFacade {

        /**
         * 发起外呼。
         *
         * @param number 对方号码
         * @return 外呼标识
         */
        String call(String number);
    }

    /** 含两个抽象方法，用于验证只登记部分方法时不会生成不完整代理。 */
    public interface IncompleteFacade {

        /**
         * 已登记的方法。
         *
         * @return 固定结果
         */
        String first();

        /**
         * 未登记且无本地实现的方法。
         *
         * @return 固定结果
         */
        String second();
    }

}
