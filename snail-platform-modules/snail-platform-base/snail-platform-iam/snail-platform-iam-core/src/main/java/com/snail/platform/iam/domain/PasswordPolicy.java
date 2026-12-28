package com.snail.platform.iam.domain;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.error.IamErrorCode;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 密码策略：集中强度校验、历史防复用、过期判定与失败锁定规则（详细设计 §4.2 / §3.3 配置）。
 *
 * <p>明文密码只允许以方法参数瞬时存在，禁止落库、落日志、进入事件与审计。
 * 参数来自 snail.iam.password.* 配置，由 Starter 以 @Bean 方式装配，不做组件扫描。</p>
 */
public class PasswordPolicy {

    /** 密码允许的最小长度，与 snail.iam.password.min-length 对应。 */
    private final int minLength;
    /** 防复用比对的最近历史密码条数。 */
    private final int historyCount;
    /** 密码有效期（天），超过后登录时触发 POLICY_EXPIRED 强改密。 */
    private final int expiryDays;
    /** 连续失败达到该次数后锁定账号。 */
    private final int maxFailedAttempts;
    /** 锁定时长（分钟）。 */
    private final int lockMinutes;
    /** HMAC-SHA256 摘要密钥，独立于加密密钥；生产由 Vault 注入。 */
    private final byte[] hmacKey;

    /**
     * 创建密码策略。
     *
     * @param minLength 最小长度
     * @param historyCount 历史防复用条数
     * @param expiryDays 密码有效期天数
     * @param maxFailedAttempts 最大失败次数
     * @param lockMinutes 锁定分钟数
     * @param hmacKey Base64 编码的 HMAC 密钥文本，缺失或过短时策略立即失败关闭
     */
    public PasswordPolicy(int minLength, int historyCount, int expiryDays,
                          int maxFailedAttempts, int lockMinutes, String hmacKey) {
        this.minLength = minLength;
        this.historyCount = historyCount;
        this.expiryDays = expiryDays;
        this.maxFailedAttempts = maxFailedAttempts;
        this.lockMinutes = lockMinutes;
        // 解码失败保持 null，由 validate/摘要方法失败关闭，不在构造期抛出以便本地开发降级
        this.hmacKey = decodeKey(hmacKey);
    }

    /**
     * 校验新密码强度：长度、字符类别覆盖（大写/小写/数字/特殊字符至少三类）与禁止纯重复。
     *
     * @param newPassword 新密码明文
     * @throws BizException 不满足强度时抛出 IAM_PASSWORD_WEAK
     */
    public void validateStrength(String newPassword) {
        if (newPassword == null || newPassword.length() < minLength) {
            throw new BizException(IamErrorCode.PASSWORD_WEAK);
        }
        // 四类字符各自是否出现；至少覆盖三类
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSpecial = false;
        for (int i = 0; i < newPassword.length(); i++) {
            char c = newPassword.charAt(i);
            if (Character.isUpperCase(c)) {
                hasUpper = true;
            } else if (Character.isLowerCase(c)) {
                hasLower = true;
            } else if (Character.isDigit(c)) {
                hasDigit = true;
            } else {
                hasSpecial = true;
            }
        }
        int categories = 0;
        if (hasUpper) {
            categories++;
        }
        if (hasLower) {
            categories++;
        }
        if (hasDigit) {
            categories++;
        }
        if (hasSpecial) {
            categories++;
        }
        if (categories < 3) {
            throw new BizException(IamErrorCode.PASSWORD_WEAK);
        }
        // 禁止单一字符重复填满整个密码
        char first = newPassword.charAt(0);
        boolean allSame = true;
        for (int i = 1; i < newPassword.length(); i++) {
            if (newPassword.charAt(i) != first) {
                allSame = false;
                break;
            }
        }
        if (allSame) {
            throw new BizException(IamErrorCode.PASSWORD_WEAK);
        }
    }

    /**
     * 历史防复用校验：新密码摘要不得命中最近 historyCount 条历史摘要。
     *
     * @param newPassword 新密码明文
     * @param recentHashes 最近历史摘要列表（越新越靠前），调用方截取 historyCount 条
     * @throws BizException 命中历史摘要时抛出 IAM_PASSWORD_REUSED
     */
    public void validateNotReused(String newPassword, List<String> recentHashes) {
        if (recentHashes == null || recentHashes.isEmpty()) {
            return;
        }
        String newHash = hash(newPassword);
        int limit = Math.min(historyCount, recentHashes.size());
        // 只比对最近 N 条，超出部分随密码轮换自然滑出窗口
        for (int i = 0; i < limit; i++) {
            if (newHash.equals(recentHashes.get(i))) {
                throw new BizException(IamErrorCode.PASSWORD_REUSED);
            }
        }
    }

    /**
     * 判断密码是否已过策略有效期。
     *
     * @param passwordChangedAt 上次改密时刻，可空（视为已过期）
     * @param now 当前时刻
     * @return 过期返回 true
     */
    public boolean isExpired(java.time.Instant passwordChangedAt, java.time.Instant now) {
        if (passwordChangedAt == null) {
            return true;
        }
        return now.isAfter(passwordChangedAt.plusSeconds((long) expiryDays * 86400L));
    }

    /**
     * 判断当前是否处于锁定窗口内。
     *
     * @param lockedUntil 锁定截止时刻，可空
     * @param now 当前时刻
     * @return 锁定中返回 true
     */
    public boolean isLocked(java.time.Instant lockedUntil, java.time.Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    /**
     * 计算连续失败达到阈值后的锁定截止时刻。
     *
     * @param now 当前时刻
     * @return 锁定截止时刻
     */
    public java.time.Instant lockUntil(java.time.Instant now) {
        return now.plusSeconds((long) lockMinutes * 60L);
    }

    /**
     * 返回最大失败次数阈值。
     *
     * @return 阈值
     */
    public int maxFailedAttempts() {
        return maxFailedAttempts;
    }

    /**
     * 计算密码 HMAC-SHA256 小写十六进制摘要；与 DDL CHAR(64) ascii 对应。
     *
     * @param plainPassword 明文密码
     * @return 64 位小写十六进制摘要
     * @throws BizException 密钥缺失时失败关闭（IAM_CRYPTO_UNAVAILABLE）
     */
    public String hash(String plainPassword) {
        if (hmacKey == null) {
            throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(plainPassword.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException ex) {
            // 摘要失败按不可用处理，异常信息不携带密码或密钥内容
            throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
        }
    }

    /**
     * 解码 Base64 HMAC 密钥；缺失或长度不足 32 字节时返回 null（由 hash 失败关闭）。
     *
     * @param encoded Base64 密钥文本
     * @return 密钥字节，非法时返回 null
     */
    private byte[] decodeKey(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return null;
        }
        try {
            byte[] decoded = java.util.Base64.getDecoder().decode(encoded.trim());
            return decoded.length >= 32 ? decoded : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * 返回最小长度配置。
     *
     * @return 最小长度
     */
    public int minLength() {
        return minLength;
    }

    /**
     * 返回历史防复用条数。
     *
     * @return 条数
     */
    public int historyCount() {
        return historyCount;
    }

    /**
     * 返回密码有效期天数，供凭据签发/轮换计算过期时刻。
     *
     * @return 有效期天数
     */
    public int expiryDays() {
        return expiryDays;
    }

    /**
     * 返回摘要算法名的小写显示（HMAC-SHA256），用于审计说明字段。
     *
     * @return 算法名
     */
    public static String hashAlgorithm() {
        return "hmac-sha256".toUpperCase(Locale.ROOT);
    }
}
