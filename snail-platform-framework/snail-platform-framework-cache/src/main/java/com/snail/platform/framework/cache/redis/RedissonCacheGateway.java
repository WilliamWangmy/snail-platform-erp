package com.snail.platform.framework.cache.redis;

import com.snail.platform.framework.cache.CacheConfigurationException;
import com.snail.platform.framework.cache.CacheException;
import com.snail.platform.framework.cache.CacheTimeoutException;
import com.snail.platform.framework.cache.CacheUnavailableException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Redisson 的窄反射适配器，用二进制 Codec 执行精确 key 的异步操作。
 *
 * <p>模块编译期不引用 Redisson 类型，便于本地 provider 在其制品缺失时继续工作。
 * 所有远端等待均受管理器操作超时限制；适配器不拥有也不关闭容器注入的客户端，
 * 不调用 keys、scan、flush 等全库操作。</p>
 */
public final class RedissonCacheGateway {

    /** 容器注入的 Redisson 客户端。 */
    private final Object client;
    /** 单次操作硬超时。 */
    private final Duration timeout;
    /** RedissonClient#getBucket(String, Codec)。 */
    private final Method getBucket;
    /** RBucket#getAsync()。 */
    private final Method getAsync;
    /** 带 TTL 的 setAsync；优先使用 Duration 重载。 */
    private final Method setAsync;
    /** RBucket#deleteAsync()。 */
    private final Method deleteAsync;
    /** RBucket#isExistsAsync()，用于有界健康探测。 */
    private final Method existsAsync;
    /** 二进制 ByteArrayCodec.INSTANCE。 */
    private final Object byteArrayCodec;
    /** 健康探测是否采用毫秒 TTL 兼容重载。 */
    private final boolean durationOverload;

    /**
     * 解析 Redisson 接口方法，不修改客户端配置。
     *
     * @param client RedissonClient 实例
     * @param timeout 正数操作超时
     * @throws CacheConfigurationException 缺少 Redisson 或兼容 API
     */
    public RedissonCacheGateway(Object client, Duration timeout) {
        this.client = Objects.requireNonNull(client, "client");
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive");
        }
        this.timeout = timeout;
        try {
            Class<?> clientType = Class.forName("org.redisson.api.RedissonClient");
            if (!clientType.isInstance(client)) {
                throw new CacheConfigurationException(
                        new IllegalArgumentException("bean is not a RedissonClient"));
            }
            Class<?> codecType = Class.forName("org.redisson.client.codec.Codec");
            Class<?> bucketType = Class.forName("org.redisson.api.RBucket");
            this.byteArrayCodec = Class.forName("org.redisson.client.codec.ByteArrayCodec")
                    .getField("INSTANCE").get(null);
            this.getBucket = clientType.getMethod("getBucket", String.class, codecType);
            this.getAsync = bucketType.getMethod("getAsync");
            this.deleteAsync = bucketType.getMethod("deleteAsync");
            this.existsAsync = bucketType.getMethod("isExistsAsync");
            Method preferred;
            boolean duration;
            try {
                preferred = bucketType.getMethod("setAsync", Object.class, Duration.class);
                duration = true;
            } catch (NoSuchMethodException missingDuration) {
                preferred = bucketType.getMethod("setAsync", Object.class, long.class, TimeUnit.class);
                duration = false;
            }
            this.setAsync = preferred;
            this.durationOverload = duration;
        } catch (CacheConfigurationException ex) {
            throw ex;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            throw new CacheConfigurationException(ex);
        }
    }

    /**
     * 读取精确 key 的不可变原始字节；不在此层解析业务对象。
     *
     * @param key 完整物理 key
     * @return 字节副本，不存在时为 {@code null}
     */
    public byte[] get(String key) {
        Object result = execute(bucket(key), getAsync);
        if (result == null) {
            return null;
        }
        if (!(result instanceof byte[] bytes)) {
            throw new CacheUnavailableException(new IllegalArgumentException("unexpected Redis value encoding"));
        }
        return bytes.clone();
    }

    /**
     * 写入精确 key 并设置本次相对 TTL。
     *
     * @param key 完整物理 key
     * @param payload 独立编码字节
     * @param ttl 正数存活时间
     */
    public void put(String key, byte[] payload, Duration ttl) {
        if (payload == null || payload.length == 0) {
            throw new IllegalArgumentException("payload must not be empty");
        }
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("ttl must be positive");
        }
        Object bucket = bucket(key);
        try {
            if (durationOverload) {
                await(setAsync.invoke(bucket, payload.clone(), ttl));
            } else {
                long millis = Math.max(1, ttl.toMillis());
                await(setAsync.invoke(bucket, payload.clone(), millis, TimeUnit.MILLISECONDS));
            }
        } catch (IllegalAccessException | InvocationTargetException ex) {
            throw translate(ex);
        } catch (RuntimeException ex) {
            throw translateRuntime(ex);
        }
    }

    /**
     * 删除精确 key，不扫描或清理相邻 key。
     *
     * @param key 完整物理 key
     * @return Redis 是否删除至少一个 key
     */
    public boolean evict(String key) {
        Object result = execute(bucket(key), deleteAsync);
        return Boolean.TRUE.equals(result);
    }

    /**
     * 使用专用小 key 的有界 EXISTS 探测连接，不使用全库命令也不抛出健康异常。
     *
     * @return 客户端当前能否在超时内完成只读探测
     */
    public boolean ping() {
        try {
            Object result = execute(bucket("snail:cache:health:probe"), existsAsync);
            return result instanceof Boolean;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 用二进制 Codec 取得指定 key 的 RBucket。 */
    private Object bucket(String key) {
        Objects.requireNonNull(key, "key");
        try {
            return getBucket.invoke(client, key, byteArrayCodec);
        } catch (IllegalAccessException | InvocationTargetException ex) {
            throw translate(ex);
        } catch (RuntimeException ex) {
            throw translateRuntime(ex);
        }
    }

    /** 调用返回 RFuture 的 RBucket 方法，并把结果限制在操作超时内。 */
    private Object execute(Object bucket, Method operation) {
        try {
            return await(operation.invoke(bucket));
        } catch (IllegalAccessException | InvocationTargetException ex) {
            throw translate(ex);
        } catch (RuntimeException ex) {
            throw translateRuntime(ex);
        }
    }

    /** 等待 Redisson RFuture（其继承 JDK Future）并解包结果。 */
    private Object await(Object candidate) {
        if (!(candidate instanceof Future<?> future)) {
            throw new CacheUnavailableException(new IllegalStateException("Redisson did not return a Future"));
        }
        try {
            return future.get(timeout.toNanos(), TimeUnit.NANOSECONDS);
        } catch (TimeoutException ex) {
            throw new CacheTimeoutException(ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new CacheUnavailableException(ex);
        } catch (ExecutionException ex) {
            throw translateCause(ex.getCause());
        } catch (RuntimeException ex) {
            throw translateRuntime(ex);
        }
    }

    /** 解包反射调用的目标异常，保留已有缓存超时/不可用分类。 */
    private RuntimeException translate(ReflectiveOperationException ex) {
        Throwable cause = ex instanceof InvocationTargetException invocation
                ? invocation.getTargetException() : ex;
        return translateCause(cause);
    }

    /** 将 Redisson 与网络异常转换为不携带业务载荷的框架异常。 */
    private RuntimeException translateCause(Throwable cause) {
        if (cause instanceof CacheException cacheException) {
            return cacheException;
        }
        if (cause != null && cause.getClass().getSimpleName().contains("Timeout")) {
            return new CacheTimeoutException(cause);
        }
        return new CacheUnavailableException(cause);
    }

    /** 已有框架异常直接保留，其余封装为不可用，避免泄漏内部反射/网络信息。 */
    private RuntimeException translateRuntime(RuntimeException ex) {
        return translateCause(ex);
    }
}
