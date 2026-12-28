package com.snail.platform.iam.application.auth;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.error.IamErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;

/**
 * 登录尝试限流：按客户端 IP + 用户名与客户端 IP 分别做固定窗口计数，抑制密码爆破与伪校验早退枚举。
 *
 * <p>单实例内存计数用于当前单节点部署；后续多实例应替换为 Redis 原子计数。</p>
 */
@Component
public class LoginRateLimiter {

    /** 单窗口时长（秒）。 */
    private static final long WINDOW_SECONDS = 60L;
    /** 同一 IP + 用户名的每窗口最大尝试次数。 */
    private static final int MAX_PER_IDENTITY = 20;
    /** 同一 IP 的每窗口最大尝试次数。 */
    private static final int MAX_PER_IP = 100;
    /** 计数表容量上限，超限时清理过期窗口。 */
    private static final int MAX_ENTRIES = 10000;

    /** 固定窗口计数表；key 为 identity 摘要或 IP。 */
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    /**
     * 记录一次登录尝试；超过任一窗口阈值时统一抛出凭据无效，避免暴露限流细节。
     *
     * @param clientIp 客户端 IP
     * @param username 登录名（仅用于摘要 key，不落内存明文）
     */
    public void checkAndRecord(String clientIp, String username) {
        Instant now = Instant.now();
        if (windows.size() > MAX_ENTRIES) {
            windows.entrySet().removeIf(e -> now.isAfter(e.getValue().start.plusSeconds(WINDOW_SECONDS)));
        }
        String ip = clientIp == null ? "unknown" : clientIp;
        increment("id:" + ip + ":" + sha256(username), MAX_PER_IDENTITY, now);
        increment("ip:" + ip, MAX_PER_IP, now);
    }

    /**
     * 登录成功后清除 IP + 用户名维度的失败计数；IP 总计数保留用于持续限流。
     *
     * @param clientIp 客户端 IP
     * @param username 登录名
     */
    public void reset(String clientIp, String username) {
        String ip = clientIp == null ? "unknown" : clientIp;
        windows.remove("id:" + ip + ":" + sha256(username));
    }

    /**
     * 对单个 key 原子递增并校验窗口上限。
     *
     * @param key 计数 key
     * @param max 窗口上限
     * @param now 当前时刻
     */
    private void increment(String key, int max, Instant now) {
        AtomicBoolean denied = new AtomicBoolean(false);
        windows.compute(key, (k, current) -> {
            Window window = current;
            if (window == null || now.isAfter(window.start.plusSeconds(WINDOW_SECONDS))) {
                window = new Window(now, 0);
            }
            if (window.count >= max) {
                denied.set(true);
                return window;
            }
            return new Window(window.start, window.count + 1);
        });
        if (denied.get()) {
            throw new BizException(IamErrorCode.CREDENTIAL_INVALID);
        }
    }

    /**
     * 计算登录名 SHA-256 摘要，避免在计数表中保存明文账号。
     *
     * @param value 原始文本
     * @return 小写十六进制摘要
     */
    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest((value == null ? "" : value).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    /**
     * 固定窗口计数条目。
     *
     * @param start 窗口起始时刻
     * @param count 窗口内已尝试次数
     */
    private record Window(Instant start, int count) {
    }
}
