package com.snail.platform.hrm.infrastructure.security;

import com.snail.platform.framework.core.crypto.CryptoUtils;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import com.snail.platform.hrm.config.HrmProperties;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * 证件号认证加密与 HMAC 摘要组件；密钥缺失、格式错误或密文认证失败时统一失败关闭。
 *
 * <p>密文信封格式：format(1 byte, =1) || keyVersion(4 bytes, big-endian) || nonce(12 bytes)
 * || AES-GCM 密文与 16 字节认证标签。</p>
 */
@Component
public class HrmCryptoService {

    /** 信封格式版本。 */
    private static final byte FORMAT_VERSION = 1;
    /** AES-GCM 随机 nonce 字节数。 */
    private static final int NONCE_BYTES = 12;
    /** HMAC 算法。 */
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    /** 随机数生成器。 */
    private final SecureRandom secureRandom = new SecureRandom();

    /** HRM 配置，提供加密/HMAC 密钥与信封密钥版本。 */
    private final HrmProperties properties;

    /**
     * 创建加解密组件；不在构造期输出或校验密钥具体内容，避免启动日志泄漏线索。
     *
     * @param properties HRM 配置
     */
    public HrmCryptoService(HrmProperties properties) {
        this.properties = properties;
    }

    /**
     * 加密规范化证件号并同时生成独立 HMAC 摘要。
     *
     * @param plainIdNo 证件号明文
     * @return 密文信封与 64 位小写十六进制 HMAC 摘要
     */
    public EncryptedIdNo encryptIdNo(String plainIdNo) {
        byte[] aesKey = requireAesKey();
        byte[] hmacKey = requireHmacKey();
        byte[] iv = new byte[NONCE_BYTES];
        secureRandom.nextBytes(iv);
        try {
            // AES-GCM 输出密文与认证标签，再按固定信封头拼接格式版本、密钥版本与 nonce。
            byte[] cipher = CryptoUtils.aesGcmEncrypt(aesKey, iv, plainIdNo.getBytes(StandardCharsets.UTF_8));
            ByteBuffer envelope = ByteBuffer.allocate(1 + 4 + NONCE_BYTES + cipher.length);
            envelope.put(FORMAT_VERSION);
            envelope.putInt(properties.getCrypto().getKeyVersion());
            envelope.put(iv);
            envelope.put(cipher);
            return new EncryptedIdNo(envelope.array(), hmacHex(hmacKey, plainIdNo));
        } catch (GeneralSecurityException ex) {
            throw new BizException(HrmErrorCode.CRYPTO_UNAVAILABLE);
        }
    }

    /**
     * 解密密文信封；密钥缺失、版本不匹配或认证标签失败均映射为不可用，不泄漏密文或密钥细节。
     *
     * @param envelope 密文信封
     * @return 证件号明文
     */
    public String decryptIdNo(byte[] envelope) {
        byte[] aesKey = requireAesKey();
        if (envelope == null || envelope.length <= 1 + 4 + NONCE_BYTES) {
            throw new BizException(HrmErrorCode.CRYPTO_UNAVAILABLE);
        }
        try {
            // 逐段读取信封头与密文；格式版本或密钥版本不符直接失败关闭，不尝试旧密钥兼容。
            ByteBuffer buffer = ByteBuffer.wrap(envelope);
            byte format = buffer.get();
            int keyVersion = buffer.getInt();
            if (format != FORMAT_VERSION || keyVersion != properties.getCrypto().getKeyVersion()) {
                throw new BizException(HrmErrorCode.CRYPTO_UNAVAILABLE);
            }
            byte[] iv = new byte[NONCE_BYTES];
            buffer.get(iv);
            byte[] cipher = new byte[buffer.remaining()];
            buffer.get(cipher);
            return new String(CryptoUtils.aesGcmDecrypt(aesKey, iv, cipher), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | RuntimeException ex) {
            if (ex instanceof BizException biz && biz.getErrorCode() == HrmErrorCode.CRYPTO_UNAVAILABLE) {
                throw biz;
            }
            throw new BizException(HrmErrorCode.CRYPTO_UNAVAILABLE);
        }
    }

    /**
     * 仅计算证件号 HMAC 摘要，用于等值检索；摘要键与加密键分离。
     *
     * @param plainIdNo 已规范化的证件号
     * @return 64 位小写十六进制 HMAC-SHA256
     */
    public String hmacIdNo(String plainIdNo) {
        return hmacHex(requireHmacKey(), plainIdNo);
    }

    /**
     * 规范化证件号用于摘要计算；仅去除首尾空白，不改写业务大小写。
     *
     * @param rawIdNo 原始证件号
     * @return 去除首尾空白后的文本
     */
    public static String normalizeIdNo(String rawIdNo) {
        return rawIdNo == null ? null : rawIdNo.trim();
    }

    /**
     * 生成仅保留尾号的脱敏显示值。
     *
     * @param rawIdNo 证件号明文，可为空
     * @return 脱敏值；空输入返回 null
     */
    public static String maskIdNo(String rawIdNo) {
        if (rawIdNo == null || rawIdNo.isBlank()) {
            return null;
        }
        String trimmed = rawIdNo.trim();
        if (trimmed.length() <= 4) {
            return "****";
        }
        return "****" + trimmed.substring(trimmed.length() - 4);
    }

    /**
     * 计算 UTF-8 文本的 HMAC-SHA256 小写十六进制摘要。
     *
     * @param key HMAC 原始密钥字节
     * @param plainIdNo 已规范化的明文
     * @return 64 位小写十六进制摘要
     */
    private String hmacHex(byte[] key, String plainIdNo) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(key, HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(plainIdNo.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new BizException(HrmErrorCode.CRYPTO_UNAVAILABLE);
        }
    }

    /**
     * 解码并校验 AES-GCM 密钥长度为 16/24/32 字节，缺失或非法时失败关闭。
     *
     * @return 合法 AES 密钥字节
     */
    private byte[] requireAesKey() {
        byte[] decoded = decodeKey(properties.getCrypto().getEncryptionKey());
        if (decoded == null || !(decoded.length == 16 || decoded.length == 24 || decoded.length == 32)) {
            throw new BizException(HrmErrorCode.CRYPTO_UNAVAILABLE);
        }
        return decoded;
    }

    /**
     * 解码并校验 HMAC 密钥至少 32 字节，缺失或非法时失败关闭。
     *
     * @return 合法 HMAC 密钥字节
     */
    private byte[] requireHmacKey() {
        byte[] decoded = decodeKey(properties.getCrypto().getHmacKey());
        if (decoded == null || decoded.length < 32) {
            throw new BizException(HrmErrorCode.CRYPTO_UNAVAILABLE);
        }
        return decoded;
    }

    /**
     * 将 Base64 密钥文本解码为字节，空白或非法格式返回 null。
     *
     * @param encoded Base64 密钥文本，可空
     * @return 解码后的密钥字节，缺失或非法时返回 null
     */
    private byte[] decodeKey(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return null;
        }
        try {
            return Base64.getDecoder().decode(encoded.trim());
        } catch (IllegalArgumentException ex) {
            // 密钥文本非法按不可用处理，异常信息不携带密钥内容。
            return null;
        }
    }

    /**
     * 一次加密生成的密文信封与 HMAC 摘要。
     *
     * @param cipher 密文信封字节
     * @param hash 64 位 HMAC-SHA256 十六进制摘要
     */
    public record EncryptedIdNo(byte[] cipher, String hash) {
    }
}
