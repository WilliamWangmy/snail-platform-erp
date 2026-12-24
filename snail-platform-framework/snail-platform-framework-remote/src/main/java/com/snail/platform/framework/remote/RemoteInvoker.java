package com.snail.platform.framework.remote;

import com.snail.platform.framework.bootstrap.deployment.EffectiveServicePlan;
import com.snail.platform.framework.bootstrap.deployment.EffectiveTransportPlan;
import com.snail.platform.framework.bootstrap.deployment.TransportMode;
import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.core.error.SnailException;
import com.snail.platform.framework.remote.binding.RemoteBinding;
import com.snail.platform.framework.remote.binding.RemoteContractRegistry;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URI;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;

/**
 * 在已冻结的调用计划下选择本地或经端点解析的远端路径，并隔离调用线程的上下文。
 */
public final class RemoteInvoker {

    /** 记录调用标识、模式、耗时与结果，不记录参数或地址。 */
    private static final Logger log = LoggerFactory.getLogger(RemoteInvoker.class);

    /** 显式登记的业务契约与本地实现。 */
    private final RemoteContractRegistry registry;

    /** 启动阶段解析的唯一有效计划。 */
    private final EffectiveTransportPlan plan;

    /** 可替换的远程传输实现。 */
    private final RemoteTransport transport;

    /** 将有效计划解析为远端地址的可替换端点解析器。 */
    private final RemoteEndpointResolver endpointResolver;

    /**
     * 创建调用器。
     *
     * @param registry 契约登记表
     * @param plan 有效调用计划
     * @param transport 远程传输
     */
    public RemoteInvoker(RemoteContractRegistry registry, EffectiveTransportPlan plan, RemoteTransport transport) {
        this(registry, plan, transport, new DirectRemoteEndpointResolver());
    }

    /**
     * 使用自定义端点解析器创建调用器。
     *
     * @param registry 契约登记表
     * @param plan 有效调用计划
     * @param transport 远程传输
     * @param endpointResolver 端点解析器
     */
    public RemoteInvoker(RemoteContractRegistry registry, EffectiveTransportPlan plan, RemoteTransport transport,
                         RemoteEndpointResolver endpointResolver) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.plan = Objects.requireNonNull(plan, "plan");
        this.transport = Objects.requireNonNull(transport, "transport");
        this.endpointResolver = Objects.requireNonNull(endpointResolver, "endpointResolver");
    }

    /**
     * 在创建代理前验证绑定的目标模式和本地实现是否存在。
     *
     * @param binding 已登记的远程绑定
     */
    public void validate(RemoteBinding binding) {
        EffectiveServicePlan servicePlan = plan.require(binding.serviceId());
        if (servicePlan.mode() == TransportMode.LOCAL) {
            requireLocal(binding.operation().facadeType());
            return;
        }
        // 无适配器的发现模式在创建代理时由解析器快速拒绝，不拖到首次网络调用
        endpointResolver.resolve(servicePlan);
    }

    /**
     * 执行一次代理调用；本地异常保留原类型，远端异常由传输层统一映射。
     *
     * @param facadeType 当前调用的已登记接口
     * @param binding 远程绑定；本地专用 Facade 为空
     * @param method 被调用的接口方法
     * @param arguments 调用参数
     * @return 本地或远端返回结果
     * @throws Throwable 本地方法声明的原始异常
     */
    public Object invoke(Class<?> facadeType, RemoteBinding binding, Method method, Object[] arguments) throws Throwable {
        Object[] argumentSnapshot = arguments == null ? new Object[0] : Arrays.copyOf(arguments, arguments.length);
        if (binding == null) {
            return invokeLocal(facadeType, method, argumentSnapshot);
        }
        EffectiveServicePlan servicePlan = plan.require(binding.serviceId());
        if (servicePlan.mode() == TransportMode.LOCAL) {
            return invokeLocal(binding.operation().facadeType(), method, argumentSnapshot);
        }
        long startedNanos = System.nanoTime();
        log.debug("remote call started serviceId={} operationId={} mode={} traceId={} attempts=1",
                binding.serviceId(), binding.operationId(), servicePlan.mode(), TraceContext.get());
        URI endpoint = endpointResolver.resolve(servicePlan);
        RemoteInvocation invocation = new RemoteInvocation(
                binding,
                Arrays.asList(argumentSnapshot),
                TraceContext.get(),
                currentLanguageTag(),
                servicePlan.connectTimeout(),
                servicePlan.responseTimeout(),
                endpoint);
        // 不修改调用线程的 Locale/TraceContext，transport 仅使用请求快照，成功或异常均不会泄漏上下文
        try {
            Object result = transport.invoke(invocation);
            log.debug("remote call completed serviceId={} operationId={} mode={} traceId={} outcome=SUCCESS "
                            + "errorCode=none elapsedMs={} attempts=1",
                    binding.serviceId(), binding.operationId(), servicePlan.mode(), invocation.traceId(),
                    elapsedMillis(startedNanos));
            return result;
        } catch (RuntimeException failure) {
            log.debug("remote call completed serviceId={} operationId={} mode={} traceId={} outcome=FAILURE "
                            + "errorCode={} elapsedMs={} attempts=1",
                    binding.serviceId(), binding.operationId(), servicePlan.mode(), invocation.traceId(),
                    errorCode(failure), elapsedMillis(startedNanos));
            throw failure;
        }
    }

    /**
     * 调用已登记的本地 Facade 实现并解包反射异常。
     */
    private Object invokeLocal(Class<?> facadeType, Method method, Object[] arguments) throws Throwable {
        Object target = requireLocal(facadeType);
        try {
            return method.invoke(target, arguments);
        } catch (InvocationTargetException exception) {
            throw exception.getTargetException();
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("cannot access local facade method: " + method, exception);
        }
    }

    /**
     * 要求本地 Facade 有且仅有一个已登记实现。
     */
    private Object requireLocal(Class<?> facadeType) {
        return registry.localImplementation(facadeType)
                .orElseThrow(() -> new IllegalStateException("no local facade implementation for " + facadeType.getName()));
    }

    /**
     * 读取当前 LocaleContext 的语言标签，空上下文保持不发送。
     */
    private String currentLanguageTag() {
        LocaleContext localeContext = LocaleContextHolder.getLocaleContext();
        if (localeContext == null) {
            return null;
        }
        Locale locale = localeContext.getLocale();
        return locale == null ? null : locale.toLanguageTag();
    }

    /**
     * 将本次调用耗时转换为毫秒供结构化日志记录。
     */
    private long elapsedMillis(long startedNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos);
    }

    /**
     * 提取稳定错误码；非框架异常只使用类型名，避免输出异常正文。
     */
    private String errorCode(RuntimeException failure) {
        if (failure instanceof SnailException snailException) {
            return snailException.getErrorCode().code();
        }
        return failure.getClass().getSimpleName();
    }
}
