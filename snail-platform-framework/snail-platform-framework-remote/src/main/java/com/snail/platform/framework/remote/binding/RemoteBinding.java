package com.snail.platform.framework.remote.binding;

import java.util.Objects;
import org.springframework.util.StringUtils;

/**
 * 一个 Facade 方法与远端服务操作的不可变显式绑定。
 *
 * @param operation 被绑定的接口方法
 * @param serviceId 依赖服务标识
 * @param operationId 服务契约内的操作标识
 * @param kind 查询或命令语义
 * @param strategyKey 预留的调用策略键
 * @param wire HTTP 传输映射
 */
public record RemoteBinding(
        RemoteOperation operation,
        String serviceId,
        String operationId,
        RemoteOperationKind kind,
        String strategyKey,
        RemoteWireBinding wire) {

    /** 未单独声明策略时使用的默认键。 */
    public static final String DEFAULT_STRATEGY = "default";

    /**
     * 校验绑定必需项；绑定内容创建后不可更改。
     */
    public RemoteBinding {
        Objects.requireNonNull(operation, "operation");
        if (!StringUtils.hasText(serviceId) || !StringUtils.hasText(operationId) || !StringUtils.hasText(strategyKey)) {
            throw new IllegalArgumentException("remote binding requires serviceId, operationId and strategyKey");
        }
        serviceId = serviceId.trim();
        operationId = operationId.trim();
        strategyKey = strategyKey.trim();
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(wire, "wire");
    }

    /**
     * 以默认策略键创建绑定。
     *
     * @param operation 方法元数据
     * @param serviceId 服务标识
     * @param operationId 操作标识
     * @param kind 调用语义
     * @param wire HTTP 映射
     * @return 远程绑定
     */
    public static RemoteBinding of(RemoteOperation operation, String serviceId, String operationId,
                                   RemoteOperationKind kind, RemoteWireBinding wire) {
        return new RemoteBinding(operation, serviceId, operationId, kind, DEFAULT_STRATEGY, wire);
    }

    /**
     * 解析接口方法并创建默认策略绑定。
     *
     * @param facadeType Facade 接口
     * @param methodName 方法名
     * @param parameterTypes 参数类型
     * @param serviceId 服务标识
     * @param operationId 操作标识
     * @param kind 调用语义
     * @param wire HTTP 映射
     * @return 远程绑定
     */
    public static RemoteBinding resolve(Class<?> facadeType, String methodName, Class<?>[] parameterTypes,
                                        String serviceId, String operationId,
                                        RemoteOperationKind kind, RemoteWireBinding wire) {
        return of(RemoteOperation.resolve(facadeType, methodName, parameterTypes), serviceId, operationId, kind, wire);
    }
}
