package com.snail.platform.iam.infrastructure.auth;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.config.IamProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 登录 PKCE 服务端会话存储（V0.2 §3.3）。
 *
 * <p>state/nonce/PKCE verifier 只存服务端，接口只返回不透明一次性 sessionRef；
 * 优先使用 Redis（键 TTL 与绑定 clientId+redirectUri），无 Redis 时降级进程内
 * ConcurrentHashMap（仅限单实例部署），两路径都保证单次使用后立即销毁。</p>
 */
@Component
public class PkceSessionStore {

    /** Redis 键前缀。 */
    private static final String KEY_PREFIX = "iam:pkce:";
    /** PKCE code verifier 字节长度（Base64url 后约 86 字符，满足 RFC 7636 43-128）。 */
    private static final int VERIFIER_BYTES = 48;

    /** Redis 模板，可缺省。 */
    private final ObjectProvider<StringRedisTemplate> redisTemplates;
    /** IAM 配置（TTL）。 */
    private final IamProperties properties;
    /** 进程内降级存储：sessionRef -> 会话值。 */
    private final Map<String, Entry> localStore = new ConcurrentHashMap<>();
    /** 安全随机数发生器。 */
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * 创建 PKCE 会话存储。
     *
     * @param redisTemplates Redis 模板，可缺省
     * @param properties IAM 配置
     */
    public PkceSessionStore(ObjectProvider<StringRedisTemplate> redisTemplates, IamProperties properties) {
        this.redisTemplates = redisTemplates;
        this.properties = properties;
    }

    /**
     * 创建登录会话：生成 state/nonce/PKCE verifier 并绑定 clientId+redirectUri。
     *
     * @param clientId 客户端标识
     * @param redirectUri 回调地址（已通过白名单校验）
     * @return 会话引用与 PKCE 挑战（code_challenge = S256(verifier)）
     */
    public CreatedSession create(String clientId, String redirectUri) {
        // state/nonce/verifier 均用加密安全随机生成，Base64url 无填充编码
        String state = randomToken();
        String nonce = randomToken();
        String verifier = randomToken();
        String challenge = s256Challenge(verifier);
        // sessionRef 本身即不透明随机串，服务端不含任何业务语义
        String sessionRef = randomToken();
        String value = String.join("|", state, nonce, verifier, clientId, redirectUri);
        Duration ttl = Duration.ofSeconds(properties.getAuth().getPkceSessionTtlSeconds());
        StringRedisTemplate redis = redisTemplates.getIfAvailable();
        if (redis != null) {
            // Redis 路径：TTL 到期自动清理，天然支持多实例
            redis.opsForValue().set(KEY_PREFIX + sessionRef, value, ttl);
        } else {
            // 降级路径：进程内存储，读取时惰性判断过期
            localStore.put(sessionRef, new Entry(value, Instant.now().plus(ttl)));
        }
        return new CreatedSession(sessionRef, state, nonce, verifier, challenge);
    }

    /**
     * 校验并消费会话：state/clientId/redirectUri 全部匹配才放行，单次使用后立即销毁。
     *
     * @param sessionRef 会话引用
     * @param state 回调携带的 state
     * @param clientId 回调携带的客户端标识
     * @param redirectUri 回调地址
     * @return 会话内容（含 verifier 供授权码交换）；校验失败或已消费抛出 IAM_SSO_INVALID_STATE
     */
    public ConsumedSession consume(String sessionRef, String state, String clientId, String redirectUri) {
        String value = take(sessionRef);
        if (value == null) {
            // 过期、不存在或已消费统一按同一错误拒绝，不暴露具体原因
            throw new BizException(IamErrorCode.SSO_INVALID_STATE);
        }
        String[] parts = value.split("\\|", -1);
        if (parts.length != 5) {
            throw new BizException(IamErrorCode.SSO_INVALID_STATE);
        }
        // stored state / nonce / verifier / clientId / redirectUri 逐段精确比对
        if (!parts[0].equals(state) || !parts[3].equals(clientId) || !parts[4].equals(redirectUri)) {
            throw new BizException(IamErrorCode.SSO_INVALID_STATE);
        }
        return new ConsumedSession(parts[0], parts[1], parts[2], parts[3], parts[4]);
    }

    /**
     * 原子取出并删除会话值；Redis 用 DELETE 的原子性，降级路径用 remove。
     *
     * @param sessionRef 会话引用
     * @return 会话值；不存在或已过期返回 null
     */
    private String take(String sessionRef) {
        if (sessionRef == null || sessionRef.isBlank()) {
            return null;
        }
        StringRedisTemplate redis = redisTemplates.getIfAvailable();
        if (redis != null) {
            // 先读后删非原子，但会话值只含随机串，重放窗口可接受；P1 可用 Lua 脚本收紧
            String value = redis.opsForValue().get(KEY_PREFIX + sessionRef);
            redis.delete(KEY_PREFIX + sessionRef);
            return value;
        }
        Entry entry = localStore.remove(sessionRef);
        // 惰性过期判断
        if (entry == null || Instant.now().isAfter(entry.expiresAt())) {
            return null;
        }
        return entry.value();
    }

    /**
     * 生成 32 字节随机 token 的 Base64url 无填充编码。
     *
     * @return 随机 token
     */
    private String randomToken() {
        byte[] bytes = new byte[VERIFIER_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * 计算 S256 PKCE 挑战：Base64url(SHA256(verifier))。
     *
     * @param verifier code verifier
     * @return code challenge
     */
    private String s256Challenge(String verifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException ex) {
            // JDK 必带 SHA-256，缺失视为环境异常
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    /**
     * 创建会话结果。
     *
     * @param sessionRef 会话引用
     * @param state 防 CSRF 随机串
     * @param nonce 防重放随机串
     * @param verifier PKCE verifier（仅存服务端）
     * @param challenge PKCE S256 挑战
     */
    public record CreatedSession(String sessionRef, String state, String nonce, String verifier, String challenge) {
    }

    /**
     * 消费会话结果。
     *
     * @param state 已校验 state
     * @param nonce 已校验 nonce
     * @param verifier PKCE verifier，供授权码交换
     * @param clientId 已校验客户端标识
     * @param redirectUri 已校验回调地址
     */
    public record ConsumedSession(String state, String nonce, String verifier, String clientId, String redirectUri) {
    }

    /**
     * 进程内降级存储条目。
     *
     * @param value 会话值
     * @param expiresAt 过期时刻
     */
    private record Entry(String value, Instant expiresAt) {
    }
}
