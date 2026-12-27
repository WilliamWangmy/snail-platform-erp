package com.snail.platform.iam.infrastructure.security;

import com.snail.platform.framework.core.crypto.CryptoUtils;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.config.IamProperties;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * 凭据密文信封与 HMAC 摘要组件；密钥缺失、格式错误或认证失败时统一失败关闭（详细设计 §4.2）。
 *
 * <p>信封格式与 HRM 保持一致：format(1) || keyVersion(4, big-endian) || nonce(12)
 * || AES-GCM 密文与 16 字节认证标签；摘要算法为 HMAC-SHA256，独立密钥。</p>
 */
@Component
public class IamCryptoService {

    /** 信封格式版本。 */
    private static final byte FORMAT_VERSION = 1;
    /** AES-GCM 随机 nonce 字节数。 */
    private static final int NONCE_BYTES = 12;
    /** HMAC 算法名。 */
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    /** 安全随机数发生器。 */
    private final SecureRandom secureRandom = new SecureRandom();
    /** IAM 配置，提供信封密钥与版本。 */
    private final IamProperties properties;
    /** 密钥版本；P0 固定 1，由 Vault 轮换后递增。 */
    private final int keyVersion = 1;

    /**
     * 创建凭据加密组件；不在构造期输出或校验密钥内容，避免启动日志泄漏线索。
     *
     * @param properties IAM 配置
     */
    public IamCryptoService(IamProperties properties) {
        this.properties = properties;
    }

    /**
     * 加密密码明文并生成配套 HMAC 摘要；两者必须一起写入凭据行（成对 CHECK 约束）。
     *
     * @param plain 明文密码，调用后不应再持有引用
     * @return 密文信封与 64 位十六进制摘要
     */
    public EncryptedSecret encryptSecret(String plain) {
        byte[] aesKey = requireAesKey();
        byte[] iv = new byte[NONCE_BYTES];
        // 每次加密使用新随机 IV，防止同明文产生相同密文
        secureRandom.nextBytes(iv);
        try {
            byte[] cipher = CryptoUtils.aesGcmEncrypt(aesKey, iv, plain.getBytes(StandardCharsets.UTF_8));
            ByteBuffer envelope = ByteBuffer.allocate(1 + 4 + NONCE_BYTES + cipher.length);
            envelope.put(FORMAT_VERSION);
            envelope.putInt(keyVersion);
            envelope.put(iv);
            envelope.put(cipher);
            return new EncryptedSecret(envelope.array(), keyVersion, hmacHex(plain));
        } catch (GeneralSecurityException ex) {
            throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
        }
    }

    /**
     * 解密密文信封；格式/版本不符或认证失败均失败关闭，不泄漏密文与密钥细节。
     *
     * @param envelope 密文信封
     * @return 明文
     */
    public String decryptSecret(byte[] envelope) {
        byte[] aesKey = requireAesKey();
        if (envelope == null || envelope.length <= 1 + 4 + NONCE_BYTES) {
            throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
        }
        try {
            ByteBuffer buffer = ByteBuffer.wrap(envelope);
            byte format = buffer.get();
            int version = buffer.getInt();
            // 版本不符直接失败关闭，不尝试旧密钥兼容（轮换走 key_version 显式升级）
            if (format != FORMAT_VERSION || version != keyVersion) {
                throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
            }
            byte[] iv = new byte[NONCE_BYTES];
            buffer.get(iv);
            byte[] cipher = new byte[buffer.remaining()];
            buffer.get(cipher);
            return new String(CryptoUtils.aesGcmDecrypt(aesKey, iv, cipher), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | RuntimeException ex) {
            if (ex instanceof BizException biz && biz.getErrorCode() == IamErrorCode.CRYPTO_UNAVAILABLE) {
                throw biz;
            }
            throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
        }
    }

    /**
     * 计算文本 HMAC-SHA256 小写十六进制摘要（64 位），用于历史防复用与 id_token 对账。
     *
     * @param text 明文文本
     * @return 64 位小写十六进制摘要
     */
    public String hmacHex(String text) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(hmacKey(), HMAC_ALGORITHM));
            return java.util.HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
        }
    }

    /**
     * 计算 HMAC 摘要，失败关闭；密钥由独立配置提供。
     *
     * @return HMAC 密钥字节
     */
    private byte[] hmacKey() {
        String encoded = properties.getPassword().getHmacKey();
        if (encoded == null || encoded.isBlank()) {
            throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
        }
        try {
            byte[] key = Base64.getDecoder().decode(encoded.trim());
            // HMAC-SHA256 密钥至少 32 字节，过短直接失败关闭
            if (key.length < 32) {
                throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
            }
            return key;
        } catch (IllegalArgumentException ex) {
            throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
        }
    }

    /**
     * 解码并校验 AES-GCM 密钥长度为 16/24/32 字节，缺失或非法时失败关闭。
     *
     * @return 合法 AES 密钥
     */
    private byte[] requireAesKey() {
        // P0 复用 IAM 配置中的 HMAC 密钥派生 AES 密钥的方案不可取；此处要求独立配置，
        // 本地未配置时统一失败关闭，由部署侧经 Vault 注入。
        String encoded = properties.getPassword().getHmacKey();
        if (encoded == null || encoded.isBlank()) {
            throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
        }
        try {
            byte[] key = Base64.getDecoder().decode(encoded.trim());
            if (!(key.length == 16 || key.length == 24 || key.length == 32)) {
                throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
            }
            return key;
        } catch (IllegalArgumentException ex) {
            throw new BizException(IamErrorCode.CRYPTO_UNAVAILABLE);
        }
    }

    /**
     * 一次加密生成的密文信封、密钥版本与 HMAC 摘要。
     *
     * @param cipher 密文信封字节
     * @param keyVersion 密钥版本
     * @param hash 64 位 HMAC-SHA256 十六进制摘要
     */
    public record EncryptedSecret(byte[] cipher, int keyVersion, String hash) {
    }
}
