package com.snail.platform.framework.remote;

import com.snail.platform.framework.remote.binding.RemoteBinding;
import com.snail.platform.framework.remote.binding.RemoteContractRegistry;
import com.snail.platform.framework.remote.binding.RemoteOperation;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Objects;

/**
 * 为已显式登记的 Facade 接口创建契约一致的本地/远程代理。
 */
public final class FacadeProxyFactory {

    /** 显式契约与本地实现登记表。 */
    private final RemoteContractRegistry registry;

    /** 按唯一有效计划分派调用的执行器。 */
    private final RemoteInvoker invoker;

    /**
     * 创建代理工厂。
     *
     * @param registry 契约登记表
     * @param invoker 调用执行器
     */
    public FacadeProxyFactory(RemoteContractRegistry registry, RemoteInvoker invoker) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.invoker = Objects.requireNonNull(invoker, "invoker");
    }

    /**
     * 冻结登记并生成接口代理；缺少绑定、缺本地实现或无适配器的发现模式在创建时失败。
     *
     * @param facadeType 已登记接口
     * @param <T> Facade 类型
     * @return 线程安全的代理对象
     */
    public <T> T create(Class<T> facadeType) {
        Objects.requireNonNull(facadeType, "facadeType");
        if (!facadeType.isInterface()) {
            throw new IllegalArgumentException("remote facade must be an interface: " + facadeType.getName());
        }
        registry.freeze();
        if (!registry.registered(facadeType)) {
            throw new IllegalArgumentException("facade is not registered: " + facadeType.getName());
        }
        Map<RemoteOperation.Key, RemoteBinding> bindings = registry.bindings(facadeType);
        for (Method method : facadeType.getMethods()) {
            if (method.isDefault() || Modifier.isStatic(method.getModifiers())) {
                continue;
            }
            RemoteBinding binding = bindings.get(RemoteOperation.Key.of(facadeType, method));
            if (binding != null) {
                invoker.validate(binding);
            } else if (registry.localImplementation(facadeType).isEmpty()) {
                throw new IllegalStateException("no remote binding or local implementation for " + method);
            }
        }
        InvocationHandler handler = new FacadeInvocationHandler(facadeType, bindings, invoker);
        Object proxy = Proxy.newProxyInstance(facadeType.getClassLoader(), new Class<?>[]{facadeType}, handler);
        return facadeType.cast(proxy);
    }

    /**
     * 按方法查找到期绑定，并代理默认方法与对象身份方法。
     */
    private static final class FacadeInvocationHandler implements InvocationHandler {

        /** 当前代理的接口类型。 */
        private final Class<?> facadeType;

        /** 当前接口的不可变绑定快照。 */
        private final Map<RemoteOperation.Key, RemoteBinding> bindings;

        /** 调用执行器。 */
        private final RemoteInvoker invoker;

        private FacadeInvocationHandler(
                Class<?> facadeType, Map<RemoteOperation.Key, RemoteBinding> bindings, RemoteInvoker invoker) {
            this.facadeType = facadeType;
            this.bindings = bindings;
            this.invoker = invoker;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] arguments) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                return invokeObjectMethod(proxy, method, arguments);
            }
            RemoteBinding binding = bindings.get(RemoteOperation.Key.of(facadeType, method));
            if (binding == null && method.isDefault()) {
                try {
                    return InvocationHandler.invokeDefault(proxy, method, arguments);
                } catch (InvocationTargetException exception) {
                    throw exception.getTargetException();
                }
            }
            return invoker.invoke(facadeType, binding, method, arguments);
        }

        /**
         * 保持代理身份语义，避免把 equals/hashCode/toString 误走远程。
         */
        private Object invokeObjectMethod(Object proxy, Method method, Object[] arguments) {
            return switch (method.getName()) {
                case "equals" -> proxy == arguments[0];
                case "hashCode" -> System.identityHashCode(proxy);
                case "toString" -> "RemoteFacadeProxy[" + facadeType.getName() + "]";
                default -> throw new UnsupportedOperationException("unsupported Object method: " + method.getName());
            };
        }
    }
}
