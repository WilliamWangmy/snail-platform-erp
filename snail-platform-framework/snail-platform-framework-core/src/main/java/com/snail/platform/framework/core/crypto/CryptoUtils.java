package com.snail.platform.framework.core.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Security;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.HexFormat;
import java.util.Objects;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.bouncycastle.jcajce.spec.SM2ParameterSpec;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

/**
 * 国密与对称加密通用工具。
 *
 * <p>提供 SM3 摘要、SM4 加解密、AES-GCM 加解密及 SM2 签名验签；密码哈希、JWT 与密钥管理仍归 framework-security。</p>
 */
public final class CryptoUtils {

    /** BouncyCastle Provider 名称。 */
    private static final String PROVIDER = BouncyCastleProvider.PROVIDER_NAME;

    /** AES-GCM 认证标签长度（bit）。 */
    private static final int GCM_TAG_BITS = 128;

    /** AES-GCM 推荐 IV 长度（byte）。 */
    private static final int GCM_IV_BYTES = 12;

    static {
        // 首次加载时注册 BouncyCastle Provider，避免影响 JVM 默认 Provider 顺序
        if (Security.getProvider(PROVIDER) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    private CryptoUtils() {
    }

    /**
     * 计算 SM3 摘要。
     *
     * @param data 原始字节
     * @return 32 字节摘要
     * @throws GeneralSecurityException 算法不可用时抛出
     */
    public static byte[] sm3(byte[] data) throws GeneralSecurityException {
        Objects.requireNonNull(data, "data must not be null");
        // 使用 BC 提供的 SM3 摘要算法
        MessageDigest digest = MessageDigest.getInstance("SM3", PROVIDER);
        return digest.digest(data);
    }

    /**
     * 计算字符串的 SM3 十六进制摘要。
     *
     * @param text UTF-8 文本
     * @return 小写十六进制摘要
     * @throws GeneralSecurityException 算法不可用时抛出
     */
    public static String sm3Hex(String text) throws GeneralSecurityException {
        Objects.requireNonNull(text, "text must not be null");
        // 文本统一按 UTF-8 编码后摘要
        return HexFormat.of().formatHex(sm3(text.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * SM4-CBC 加密。
     *
     * @param key 16 字节密钥
     * @param iv 16 字节初始向量
     * @param plain 明文
     * @return 密文字节
     * @throws GeneralSecurityException 算法不可用或参数非法时抛出
     */
    public static byte[] sm4Encrypt(byte[] key, byte[] iv, byte[] plain) throws GeneralSecurityException {
        return sm4(Cipher.ENCRYPT_MODE, key, iv, plain);
    }

    /**
     * SM4-CBC 解密。
     *
     * @param key 16 字节密钥
     * @param iv 16 字节初始向量
     * @param cipher 密文字节
     * @return 明文字节
     * @throws GeneralSecurityException 算法不可用或参数非法时抛出
     */
    public static byte[] sm4Decrypt(byte[] key, byte[] iv, byte[] cipher) throws GeneralSecurityException {
        return sm4(Cipher.DECRYPT_MODE, key, iv, cipher);
    }

    /**
     * 执行 SM4-CBC 加解密。
     *
     * @param mode Cipher.ENCRYPT_MODE 或 DECRYPT_MODE
     * @param key 密钥
     * @param iv 初始向量
     * @param data 输入数据
     * @return 输出数据
     * @throws GeneralSecurityException 加解密失败时抛出
     */
    private static byte[] sm4(int mode, byte[] key, byte[] iv, byte[] data) throws GeneralSecurityException {
        requireLength(key, 16, "SM4 key must be 16 bytes");
        requireLength(iv, 16, "SM4 iv must be 16 bytes");
        Objects.requireNonNull(data, "data must not be null");
        // 使用 PKCS7Padding 处理任意长度明文
        Cipher cipher = Cipher.getInstance("SM4/CBC/PKCS7Padding", PROVIDER);
        cipher.init(mode, new SecretKeySpec(key, "SM4"), new IvParameterSpec(iv));
        return cipher.doFinal(data);
    }

    /**
     * AES-GCM 加密。
     *
     * @param key 16/24/32 字节密钥
     * @param iv 12 字节初始向量
     * @param plain 明文
     * @return 含认证标签的密文
     * @throws GeneralSecurityException 算法不可用或参数非法时抛出
     */
    public static byte[] aesGcmEncrypt(byte[] key, byte[] iv, byte[] plain) throws GeneralSecurityException {
        return aesGcm(Cipher.ENCRYPT_MODE, key, iv, plain);
    }

    /**
     * AES-GCM 解密。
     *
     * @param key 16/24/32 字节密钥
     * @param iv 12 字节初始向量
     * @param cipher 含认证标签的密文
     * @return 明文
     * @throws GeneralSecurityException 认证失败或算法不可用时抛出
     */
    public static byte[] aesGcmDecrypt(byte[] key, byte[] iv, byte[] cipher) throws GeneralSecurityException {
        return aesGcm(Cipher.DECRYPT_MODE, key, iv, cipher);
    }

    /**
     * 执行 AES-GCM 加解密。
     *
     * @param mode Cipher.ENCRYPT_MODE 或 DECRYPT_MODE
     * @param key 密钥
     * @param iv 初始向量
     * @param data 输入数据
     * @return 输出数据
     * @throws GeneralSecurityException 加解密失败时抛出
     */
    private static byte[] aesGcm(int mode, byte[] key, byte[] iv, byte[] data) throws GeneralSecurityException {
        // 仅允许 AES 标准密钥长度
        int keyLength = key == null ? 0 : key.length;
        if (keyLength != 16 && keyLength != 24 && keyLength != 32) {
            throw new IllegalArgumentException("AES key must be 16, 24 or 32 bytes");
        }
        requireLength(iv, GCM_IV_BYTES, "AES-GCM iv must be 12 bytes");
        Objects.requireNonNull(data, "data must not be null");
        // JDK 默认 Provider 支持 AES-GCM，无需指定 BC
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
        return cipher.doFinal(data);
    }

    /**
     * 生成 SM2 密钥对。
     *
     * @return SM2 密钥对
     * @throws GeneralSecurityException 算法不可用时抛出
     */
    public static KeyPair generateSm2KeyPair() throws GeneralSecurityException {
        // 使用国密推荐曲线 sm2p256v1
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC", PROVIDER);
        generator.initialize(new ECGenParameterSpec("sm2p256v1"));
        return generator.generateKeyPair();
    }

    /**
     * 使用默认用户 ID 对数据做 SM2 签名。
     *
     * @param privateKey SM2 私钥
     * @param data 待签名数据
     * @return DER 格式签名
     * @throws GeneralSecurityException 签名失败时抛出
     */
    public static byte[] sm2Sign(PrivateKey privateKey, byte[] data) throws GeneralSecurityException {
        return sm2Sign(privateKey, data, null);
    }

    /**
     * 使用指定用户 ID 对数据做 SM2 签名。
     *
     * @param privateKey SM2 私钥
     * @param data 待签名数据
     * @param userId 用户 ID，空表示使用算法默认 ID
     * @return DER 格式签名
     * @throws GeneralSecurityException 签名失败时抛出
     */
    public static byte[] sm2Sign(PrivateKey privateKey, byte[] data, byte[] userId) throws GeneralSecurityException {
        Objects.requireNonNull(privateKey, "privateKey must not be null");
        Objects.requireNonNull(data, "data must not be null");
        Signature signature = Signature.getInstance("SM3withSM2", PROVIDER);
        // 指定自定义用户 ID 时设置 SM2 参数
        if (userId != null && userId.length > 0) {
            signature.setParameter(new SM2ParameterSpec(userId));
        }
        signature.initSign(privateKey);
        signature.update(data);
        return signature.sign();
    }

    /**
     * 使用默认用户 ID 校验 SM2 签名。
     *
     * @param publicKey SM2 公钥
     * @param data 原始数据
     * @param signatureBytes DER 格式签名
     * @return 验签通过返回 true
     * @throws GeneralSecurityException 验签过程异常时抛出
     */
    public static boolean sm2Verify(PublicKey publicKey, byte[] data, byte[] signatureBytes)
            throws GeneralSecurityException {
        return sm2Verify(publicKey, data, signatureBytes, null);
    }

    /**
     * 使用指定用户 ID 校验 SM2 签名。
     *
     * @param publicKey SM2 公钥
     * @param data 原始数据
     * @param signatureBytes DER 格式签名
     * @param userId 用户 ID，空表示使用算法默认 ID
     * @return 验签通过返回 true
     * @throws GeneralSecurityException 验签过程异常时抛出
     */
    public static boolean sm2Verify(PublicKey publicKey, byte[] data, byte[] signatureBytes, byte[] userId)
            throws GeneralSecurityException {
        Objects.requireNonNull(publicKey, "publicKey must not be null");
        Objects.requireNonNull(data, "data must not be null");
        Objects.requireNonNull(signatureBytes, "signatureBytes must not be null");
        Signature signature = Signature.getInstance("SM3withSM2", PROVIDER);
        // 指定自定义用户 ID 时设置 SM2 参数
        if (userId != null && userId.length > 0) {
            signature.setParameter(new SM2ParameterSpec(userId));
        }
        signature.initVerify(publicKey);
        signature.update(data);
        return signature.verify(signatureBytes);
    }

    /**
     * 校验字节数组长度。
     *
     * @param value 待校验数组
     * @param expectedLength 期望长度
     * @param message 异常提示
     */
    private static void requireLength(byte[] value, int expectedLength, String message) {
        if (value == null || value.length != expectedLength) {
            throw new IllegalArgumentException(message);
        }
    }
}
