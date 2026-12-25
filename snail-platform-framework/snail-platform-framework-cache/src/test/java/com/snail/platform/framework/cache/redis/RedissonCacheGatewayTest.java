package com.snail.platform.framework.cache.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.cache.CacheConfigurationException;
import com.snail.platform.framework.cache.CacheTimeoutException;
import com.snail.platform.framework.cache.CacheUnavailableException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RBucket;
import org.redisson.api.RFuture;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.ByteArrayCodec;
import org.redisson.client.codec.Codec;

/**
 * 用真实 Redisson 接口的动态代理验证反射网关，不需要 Redis 进程或网络。
 */
class RedissonCacheGatewayTest {

    /** 测试超时足够执行内存代理，但远短于网络等待。 */
    private static final Duration TIMEOUT = Duration.ofMillis(80);
    /** 精确 key 删除后为空的测试键。 */
    private static final String KEY = "snail:cache/unit/orders/v1/t/t1/item";

    /** 每个用例隔离的内存 Redisson 假实现。 */
    private FakeRedis redis;
    /** 被测网关；构造器会真实解析 Redisson 的接口方法。 */
    private RedissonCacheGateway gateway;

    /** 每个测试重新创建客户端代理与网关，避免状态和超时相互污染。 */
    @BeforeEach
    void setUp() {
        redis = new FakeRedis();
        gateway = new RedissonCacheGateway(redis.client(), TIMEOUT);
    }

    /** 非 Redisson bean 与非法超时在构造阶段就明确拒绝。 */
    @Test
    void rejectsInvalidClientAndTimeout() {
        assertThatThrownBy(() -> new RedissonCacheGateway("not-a-redisson-client", TIMEOUT))
                .isInstanceOf(CacheConfigurationException.class);
        assertThatThrownBy(() -> new RedissonCacheGateway(redis.client(), Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RedissonCacheGateway(redis.client(), Duration.ofMillis(-1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RedissonCacheGateway(redis.client(), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** 读写删仅使用精确 key 与二进制 Codec，并复制出入参、保留调用方传入的 TTL。 */
    @Test
    void usesExactBinaryBucketsWithDefensiveCopiesAndTtl() {
        byte[] payload = {0, 1, 2, (byte) 0xff};
        gateway.put(KEY, payload, Duration.ofSeconds(17));

        assertThat(redis.lastCodec).isSameAs(ByteArrayCodec.INSTANCE);
        assertThat(redis.lastTtl).isEqualTo(Duration.ofSeconds(17));
        assertThat(redis.lastSetPayload).isNotSameAs(payload);

        payload[0] = 99;
        assertThat(gateway.get(KEY)).containsExactly(0, 1, 2, (byte) 0xff);
        byte[] returned = gateway.get(KEY);
        returned[1] = 88;
        assertThat(gateway.get(KEY)).containsExactly(0, 1, 2, (byte) 0xff);
        assertThat(gateway.evict(KEY)).isTrue();
        assertThat(gateway.evict(KEY)).isFalse();
        assertThat(gateway.get(KEY)).isNull();

        assertThat(redis.bucketKeys).hasSize(7).containsOnly(KEY);
        assertThat(redis.existsKeys).isEmpty();
    }

    /** 空载荷、null 载荷和非正 TTL 在触达 Redisson 之前拒绝。 */
    @Test
    void rejectsInvalidWriteArgumentsBeforeCallingClient() {
        assertThatThrownBy(() -> gateway.put(KEY, null, Duration.ofSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> gateway.put(KEY, new byte[0], Duration.ofSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> gateway.put(KEY, new byte[] {1}, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> gateway.put(KEY, new byte[] {1}, Duration.ofSeconds(-1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(redis.bucketKeys).isEmpty();
    }

    /** 同步异常、远端超时与意外值类型都转成脱敏的框架异常，不递归包装或泄漏细节。 */
    @Test
    void mapsFailuresTimeoutsAndUnexpectedValuesWithoutLeakingDetails() {
        redis.failure = new IllegalStateException("internal-host secret-token");
        assertThatThrownBy(() -> gateway.get(KEY))
                .isInstanceOf(CacheUnavailableException.class)
                .hasMessageNotContaining("internal-host")
                .hasMessageNotContaining("secret-token");
        assertThatThrownBy(() -> gateway.put(KEY, new byte[] {1}, Duration.ofSeconds(1)))
                .isInstanceOf(CacheUnavailableException.class);
        assertThatThrownBy(() -> gateway.evict(KEY))
                .isInstanceOf(CacheUnavailableException.class);

        redis.failure = new TimeoutException("remote secret timeout");
        assertThatThrownBy(() -> gateway.get(KEY))
                .isInstanceOf(CacheTimeoutException.class)
                .hasMessageNotContaining("remote secret");

        redis.failure = null;
        redis.wrongGetType = true;
        assertThatThrownBy(() -> gateway.get(KEY)).isInstanceOf(CacheUnavailableException.class);

        redis.wrongGetType = false;
        redis.pending = true;
        assertThatThrownBy(() -> gateway.get(KEY)).isInstanceOf(CacheTimeoutException.class);
        assertThatThrownBy(() -> gateway.put(KEY, new byte[] {1}, Duration.ofSeconds(1)))
                .isInstanceOf(CacheTimeoutException.class);
        assertThatThrownBy(() -> gateway.evict(KEY)).isInstanceOf(CacheTimeoutException.class);
    }

    /** 健康探测是有界的布尔 EXISTS，任何失败与超时都返回 false 而不向上抛。 */
    @Test
    void pingUsesBoundedExistsProbeAndFailsClosed() {
        assertThat(gateway.ping()).isTrue();
        redis.existsResult = true;
        assertThat(gateway.ping()).isTrue();
        redis.existsFailure = new IllegalStateException("probe secret");
        assertThat(gateway.ping()).isFalse();
        redis.existsFailure = null;
        redis.existsPending = true;
        assertThat(gateway.ping()).isFalse();

        assertThat(redis.existsKeys)
                .hasSize(4)
                .containsOnly("snail:cache:health:probe");
    }

    /**
     * 只模拟网关使用的 RedissonClient、RBucket 与 RFuture 契约；其他方法被调用即失败，
     * 因而测试也能发现越权命令或意外 API 依赖。
     */
    private static final class FakeRedis {
        /** 精确 key 到原始字节的内存存储。 */
        private final Map<String, byte[]> values = new ConcurrentHashMap<>();
        /** getBucket 实际请求的 key 顺序，用于核对没有额外扫描。 */
        private final List<String> bucketKeys = new CopyOnWriteArrayList<>();
        /** 健康探测的 EXISTS key 记录。 */
        private final List<String> existsKeys = new CopyOnWriteArrayList<>();
        /** 暴露给网关的 RedissonClient 代理。 */
        private final RedissonClient client;
        /** 最近一次 getBucket 收到的 Codec。 */
        private volatile Codec lastCodec;
        /** 最近一次 setAsync 收到的 TTL。 */
        private volatile Duration lastTtl;
        /** 最近一次 setAsync 收到的原始数组引用，用于验证网关先复制。 */
        private volatile byte[] lastSetPayload;
        /** 非空时让 get/set/delete 异步失败。 */
        private volatile Throwable failure;
        /** 非空时让健康探测异步失败。 */
        private volatile Throwable existsFailure;
        /** 为真时让 get/set/delete 返回永不完成的 RFuture。 */
        private volatile boolean pending;
        /** 为真时让健康探测返回永不完成的 RFuture。 */
        private volatile boolean existsPending;
        /** 健康探测返回的布尔结果。 */
        private volatile boolean existsResult;
        /** 为真时让 getAsync 返回非法字符串而非 byte[]。 */
        private volatile boolean wrongGetType;

        /** 创建只认识 getBucket 的客户端代理。 */
        private FakeRedis() {
            this.client = (RedissonClient) Proxy.newProxyInstance(
                    RedissonClient.class.getClassLoader(), new Class<?>[] {RedissonClient.class},
                    (proxy, method, args) -> clientCall(proxy, method, args));
        }

        /** @return 交给网关的 RedissonClient 代理 */
        private RedissonClient client() {
            return client;
        }

        /** 只接受带二进制 Codec 的精确 getBucket，并为该 key 返回独立桶代理。 */
        private Object clientCall(Object proxy, Method method, Object[] args) {
            if ("getBucket".equals(method.getName())) {
                if (args.length != 2 || !(args[1] instanceof Codec codec)) {
                    throw new AssertionError("getBucket must use String and Codec");
                }
                lastCodec = codec;
                String key = (String) args[0];
                bucketKeys.add(key);
                return Proxy.newProxyInstance(RBucket.class.getClassLoader(), new Class<?>[] {RBucket.class},
                        new BucketHandler(this, key));
            }
            if ("toString".equals(method.getName())) {
                return "FakeRedissonClient";
            }
            throw new AssertionError("unexpected RedissonClient call: " + method.getName());
        }
    }

    /** 单个 RBucket 的调用处理器，模拟网关允许的四种异步操作。 */
    private static final class BucketHandler implements InvocationHandler {
        /** 共享的内存 Redis 状态。 */
        private final FakeRedis redis;
        /** 本桶绑定的精确物理 key。 */
        private final String key;

        /** 绑定桶到客户端状态。 */
        private BucketHandler(FakeRedis redis, String key) {
            this.redis = redis;
            this.key = key;
        }

        /** 只实现网关声明的方法，任何 keys/scan/del 类调用都会直接暴露。 */
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            String name = method.getName();
            if ("toString".equals(name)) {
                return "FakeRBucket[" + key + "]";
            }
            switch (name) {
                case "getAsync":
                    if (redis.failure != null) {
                        return failed(redis.failure);
                    }
                    if (redis.pending) {
                        return never();
                    }
                    if (redis.wrongGetType) {
                        return completed("unexpected");
                    }
                    byte[] value = redis.values.get(key);
                    return completed(value == null ? null : value.clone());
                case "setAsync":
                    if (args == null || args.length != 2 || !(args[1] instanceof Duration ttl)) {
                        throw new AssertionError("expected setAsync(byte[], Duration)");
                    }
                    if (redis.failure != null) {
                        return failed(redis.failure);
                    }
                    if (redis.pending) {
                        return never();
                    }
                    byte[] payload = (byte[]) args[0];
                    redis.lastSetPayload = payload;
                    redis.lastTtl = ttl;
                    redis.values.put(key, payload.clone());
                    return completed(null);
                case "deleteAsync":
                    if (redis.failure != null) {
                        return failed(redis.failure);
                    }
                    if (redis.pending) {
                        return never();
                    }
                    return completed(redis.values.remove(key) != null);
                case "isExistsAsync":
                    redis.existsKeys.add(key);
                    if (redis.existsFailure != null) {
                        return failed(redis.existsFailure);
                    }
                    if (redis.existsPending) {
                        return never();
                    }
                    return completed(redis.existsResult);
                default:
                    throw new AssertionError("unexpected RBucket call: " + name);
            }
        }
    }

    /** 将已完成的普通值包装为网关要求的 RFuture 动态代理。 */
    private static RFuture<Object> completed(Object value) {
        CompletableFuture<Object> delegate = CompletableFuture.completedFuture(value);
        return future(delegate);
    }

    /** 将给定 Throwable 包装为失败完成的 RFuture。 */
    private static RFuture<Object> failed(Throwable failure) {
        CompletableFuture<Object> delegate = new CompletableFuture<>();
        delegate.completeExceptionally(failure);
        return future(delegate);
    }

    /** 创建永不完成的内存 RFuture，供有界等待测试使用，不占用线程。 */
    private static RFuture<Object> never() {
        return future(new CompletableFuture<>());
    }

    /** 用 CompletableFuture 支撑 RFuture 的 Future.get 契约，仅实现网关实际调用的方法。 */
    @SuppressWarnings("unchecked")
    private static RFuture<Object> future(CompletableFuture<Object> delegate) {
        InvocationHandler handler = (proxy, method, args) -> {
            if ("get".equals(method.getName()) && (args == null || args.length == 0)) {
                return delegate.get();
            }
            if ("get".equals(method.getName()) && args != null && args.length == 2) {
                return delegate.get(((Number) args[0]).longValue(), (TimeUnit) args[1]);
            }
            if ("isDone".equals(method.getName())) {
                return delegate.isDone();
            }
            if ("toString".equals(method.getName())) {
                return "FakeRFuture[" + delegate + "]";
            }
            throw new UnsupportedOperationException("unexpected RFuture call: " + method.getName());
        };
        return (RFuture<Object>) Proxy.newProxyInstance(RFuture.class.getClassLoader(),
                new Class<?>[] {RFuture.class}, handler);
    }
}
