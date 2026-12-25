package com.snail.platform.hrm.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import com.snail.platform.hrm.config.HrmProperties;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

/**
 * 证件号信封加密、HMAC 独立性与失败关闭单测。
 */
class HrmCryptoServiceTest {

    /** 构造指定密钥的加密配置。 */
    private static HrmProperties properties(String aesKey, String hmacKey) {
        HrmProperties properties = new HrmProperties();
        properties.getCrypto().setEncryptionKey(aesKey);
        properties.getCrypto().setHmacKey(hmacKey);
        properties.getCrypto().setKeyVersion(1);
        return properties;
    }

    /** 生成指定字节数的递增内容 Base64 密钥。 */
    private static String key(int bytes) {
        byte[] raw = new byte[bytes];
        for (int i = 0; i < bytes; i++) {
            raw[i] = (byte) (i + 1);
        }
        return Base64.getEncoder().encodeToString(raw);
    }

    /** 验证随机 nonce 使密文不同、HMAC 稳定独立，且可解密与脱敏。 */
    @Test
    void encryptAndDecryptRoundTripUsesRandomNonceAndIndependentHmac() {
        HrmCryptoService crypto = new HrmCryptoService(properties(key(32), key(32)));
        HrmCryptoService.EncryptedIdNo first = crypto.encryptIdNo("110105199001011234");
        HrmCryptoService.EncryptedIdNo second = crypto.encryptIdNo("110105199001011234");

        assertThat(first.cipher()).isNotEqualTo(second.cipher());
        assertThat(first.hash()).hasSize(64).isEqualTo(second.hash());
        assertThat(new String(first.cipher(), StandardCharsets.UTF_8)).doesNotContain("110105199001011234");
        assertThat(crypto.decryptIdNo(first.cipher())).isEqualTo("110105199001011234");
        assertThat(first.hash()).isNotEqualTo(crypto.hmacIdNo("110105199001011235"));
        assertThat(HrmCryptoService.maskIdNo("110105199001011234")).isEqualTo("****1234");
    }

    /** 验证密钥缺失或过短、密文篡改、密钥版本不一致均失败关闭。 */
    @Test
    void missingOrInvalidKeysFailClosed() {
        HrmCryptoService missing = new HrmCryptoService(properties(null, null));
        assertThatThrownBy(() -> missing.encryptIdNo("X"))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.CRYPTO_UNAVAILABLE);

        HrmCryptoService shortHmac = new HrmCryptoService(properties(key(16), key(16)));
        assertThatThrownBy(() -> shortHmac.encryptIdNo("X"))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.CRYPTO_UNAVAILABLE);

        HrmProperties tamperedProperties = properties(key(32), key(32));
        HrmCryptoService service = new HrmCryptoService(tamperedProperties);
        byte[] cipher = service.encryptIdNo("ABC").cipher();
        cipher[cipher.length - 1] ^= 0x01;
        assertThatThrownBy(() -> service.decryptIdNo(cipher))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.CRYPTO_UNAVAILABLE);

        HrmProperties rotated = properties(key(32), key(32));
        rotated.getCrypto().setKeyVersion(2);
        assertThatThrownBy(() -> new HrmCryptoService(rotated).decryptIdNo(service.encryptIdNo("ABC").cipher()))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.CRYPTO_UNAVAILABLE);
    }
}
