package com.snail.platform.framework.remote.binding;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 远程契约与本地 Facade 实现的显式登记表。
 *
 * <p>只登记调用方主动声明的类型，不扫描接口；冻结后不再接受变更，
 * 保证代理创建与后续请求使用同一份契约快照。</p>
 */
public final class RemoteContractRegistry {

    /** 按接口和重载签名索引的远程绑定。 */
    private final Map<RemoteOperation.Key, RemoteBinding> bindings = new LinkedHashMap<>();

    /** 本地模式可直接解析的 Facade 实现。 */
    private final Map<Class<?>, Object> localImplementations = new LinkedHashMap<>();

    /** 是否已冻结契约，冻结后可安全地并发调用代理。 */
    private boolean frozen;

    /**
     * 登记一个远程方法绑定。
     *
     * @param binding 远程绑定
     */
    public synchronized void register(RemoteBinding binding) {
        ensureMutable();
        Objects.requireNonNull(binding, "binding");
        RemoteOperation.Key key = keyOf(binding.operation());
        if (bindings.containsKey(key)) {
            throw new IllegalStateException("duplicate remote binding for " + binding.operation().signature());
        }
        bindings.put(key, binding);
    }

    /**
     * 登记本地 Facade 实现；同一接口只允许唯一实现。
     *
     * @param facadeType Facade 接口
     * @param implementation 本地实现实例
     * @param <T> Facade 类型
     */
    public synchronized <T> void registerLocal(Class<T> facadeType, T implementation) {
        ensureMutable();
        Objects.requireNonNull(facadeType, "facadeType");
        Objects.requireNonNull(implementation, "implementation");
        if (!facadeType.isInterface()) {
            throw new IllegalStateException("local facade must be an interface: " + facadeType.getName());
        }
        if (!facadeType.isInstance(implementation)) {
            throw new IllegalArgumentException("local implementation does not implement " + facadeType.getName());
        }
        if (localImplementations.containsKey(facadeType)) {
            throw new IllegalStateException("duplicate local implementation for " + facadeType.getName());
        }
        localImplementations.put(facadeType, implementation);
    }

    /**
     * 冻结登记表；重复调用保持幂等，之后任何写入均被拒绝。
     */
    public synchronized void freeze() {
        frozen = true;
    }

    /**
     * 判断登记表是否已经冻结。
     *
     * @return 已冻结返回 {@code true}
     */
    public synchronized boolean frozen() {
        return frozen;
    }

    /**
     * 查询指定接口的全部远程绑定快照。
     *
     * @param facadeType Facade 接口
     * @return 方法键到绑定的不可变映射
     */
    public synchronized Map<RemoteOperation.Key, RemoteBinding> bindings(Class<?> facadeType) {
        Map<RemoteOperation.Key, RemoteBinding> result = new LinkedHashMap<>();
        bindings.forEach((key, binding) -> {
            if (key.facadeType().equals(facadeType)) {
                result.put(key, binding);
            }
        });
        return Collections.unmodifiableMap(result);
    }

    /**
     * 查询方法对应的远程绑定。
     *
     * @param facadeType Facade 接口
     * @param method 反射方法
     * @return 绑定；未登记时为空
     */
    public synchronized java.util.Optional<RemoteBinding> binding(Class<?> facadeType, Method method) {
        return java.util.Optional.ofNullable(bindings.get(RemoteOperation.Key.of(facadeType, method)));
    }

    /**
     * 查询已登记的本地 Facade 实现。
     *
     * @param facadeType Facade 接口
     * @return 本地实现；未登记时为空
     */
    public synchronized java.util.Optional<Object> localImplementation(Class<?> facadeType) {
        return java.util.Optional.ofNullable(localImplementations.get(facadeType));
    }

    /**
     * 判断接口是否已通过远程绑定或本地实现显式登记。
     *
     * @param facadeType 候选接口
     * @return 已登记返回 {@code true}
     */
    public synchronized boolean registered(Class<?> facadeType) {
        return localImplementations.containsKey(facadeType)
                || bindings.keySet().stream().anyMatch(key -> key.facadeType().equals(facadeType));
    }

    /**
     * 返回已登记的接口集合快照。
     *
     * @return 已登记接口
     */
    public synchronized Set<Class<?>> registeredFacades() {
        Set<Class<?>> facades = localImplementations.keySet().stream().collect(Collectors.toSet());
        bindings.keySet().forEach(key -> facades.add(key.facadeType()));
        return Collections.unmodifiableSet(facades);
    }

    /**
     * 拒绝冻结后的契约漂移。
     */
    private void ensureMutable() {
        if (frozen) {
            throw new IllegalStateException("remote contract registry is frozen");
        }
    }

    /**
     * 从方法元数据提取登记键。
     */
    private RemoteOperation.Key keyOf(RemoteOperation operation) {
        return new RemoteOperation.Key(operation.facadeType(), operation.methodName(), operation.parameterTypes());
    }
}
