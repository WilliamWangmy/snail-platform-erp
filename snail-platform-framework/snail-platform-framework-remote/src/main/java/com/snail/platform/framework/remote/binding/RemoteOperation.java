package com.snail.platform.framework.remote.binding;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Objects;

/**
 * 已显式解析的 Facade 方法元数据。
 *
 * @param facadeType Facade 接口
 * @param methodName 方法名
 * @param parameterTypes 参数类型
 * @param returnType 返回类型
 * @param genericReturnType 保留泛型参数的返回类型
 */
public record RemoteOperation(
        Class<?> facadeType,
        String methodName,
        List<Class<?>> parameterTypes,
        Class<?> returnType,
        Type genericReturnType) {

    /**
     * 冻结参数类型，避免调用方修改反射元数据。
     */
    public RemoteOperation {
        facadeType = Objects.requireNonNull(facadeType, "facadeType");
        methodName = Objects.requireNonNull(methodName, "methodName");
        parameterTypes = List.copyOf(Objects.requireNonNull(parameterTypes, "parameterTypes"));
        returnType = Objects.requireNonNull(returnType, "returnType");
        genericReturnType = Objects.requireNonNull(genericReturnType, "genericReturnType");
    }

    /**
     * 按明确的接口、方法名和参数类型解析方法，不扫描实现类。
     *
     * @param facadeType 接口类型
     * @param methodName 方法名
     * @param parameterTypes 参数类型
     * @return 方法元数据
     */
    public static RemoteOperation resolve(Class<?> facadeType, String methodName, Class<?>[] parameterTypes) {
        Objects.requireNonNull(facadeType, "facadeType");
        Objects.requireNonNull(methodName, "methodName");
        Objects.requireNonNull(parameterTypes, "parameterTypes");
        if (!facadeType.isInterface()) {
            throw new IllegalStateException("remote facade must be an interface: " + facadeType.getName());
        }
        Method method;
        try {
            method = facadeType.getMethod(methodName, parameterTypes);
        } catch (NoSuchMethodException | SecurityException exception) {
            throw new IllegalStateException(
                    "remote facade method not found: " + facadeType.getName() + "#" + methodName, exception);
        }
        if (Modifier.isStatic(method.getModifiers()) || method.isDefault() || method.isBridge() || method.isSynthetic()) {
            throw new IllegalStateException(
                    "remote facade method must be an explicit abstract instance method: " + method);
        }
        return new RemoteOperation(
                facadeType, method.getName(), List.of(method.getParameterTypes()), method.getReturnType(),
                method.getGenericReturnType());
    }

    /**
     * 返回当前元数据对应的反射方法。
     *
     * @return 接口方法
     */
    public Method method() {
        try {
            return facadeType.getMethod(methodName, parameterTypes.toArray(Class<?>[]::new));
        } catch (NoSuchMethodException exception) {
            throw new IllegalStateException("remote facade method disappeared: " + signature(), exception);
        }
    }

    /**
     * 用于快速失败提示的方法标识。
     *
     * @return 接口名与方法名
     */
    public String signature() {
        return facadeType.getName() + "#" + methodName;
    }

    /**
     * 在同一接口内唯一标识一个重载方法的键。
     *
     * @param facadeType 接口类型
     * @param methodName 方法名
     * @param parameterTypes 参数类型
     */
    public record Key(Class<?> facadeType, String methodName, List<Class<?>> parameterTypes) {

        /**
         * 冻结参数列表，保证可作为不可变字典键使用。
         */
        public Key {
            parameterTypes = List.copyOf(parameterTypes);
        }

        /**
         * 从运行时方法创建键，供代理分派使用。
         *
         * @param facadeType 接口类型
         * @param method 反射方法
         * @return 方法键
         */
        public static Key of(Class<?> facadeType, Method method) {
            return new Key(facadeType, method.getName(), List.of(method.getParameterTypes()));
        }
    }
}
