package com.snail.platform.hrm.config;

import com.snail.platform.framework.i18n.SupportedLocaleMatcher;
import java.time.ZoneId;
import java.util.Locale;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * HRM 自有配置（snail.hrm.*）：业务日期时区、默认名称回退语言与敏感资料密钥。
 */
@ConfigurationProperties(prefix = "snail.hrm")
public class HrmProperties implements InitializingBean {

    /** 业务时区，用于把 SnailClock 的 UTC 瞬时换算为业务日；默认 Asia/Shanghai。 */
    private String businessZone = "Asia/Shanghai";

    /** 动态名称回退语言，必须属于框架 supported-locales；默认 zh-CN。 */
    private Locale defaultLocale = Locale.SIMPLIFIED_CHINESE;

    /** 敏感资料加密与 HMAC 密钥配置，仅由部署秘密管理/环境变量注入。 */
    private Crypto crypto = new Crypto();

    public String getBusinessZone() {
        return businessZone;
    }

    public void setBusinessZone(String businessZone) {
        this.businessZone = businessZone;
    }

    public Locale getDefaultLocale() {
        return defaultLocale;
    }

    public void setDefaultLocale(Locale defaultLocale) {
        this.defaultLocale = defaultLocale;
    }

    public Crypto getCrypto() {
        return crypto;
    }

    public void setCrypto(Crypto crypto) {
        this.crypto = crypto;
    }

    /**
     * 解析并校验业务时区。
     *
     * @return 业务时区
     */
    public ZoneId resolvedBusinessZone() {
        if (businessZone == null || businessZone.isBlank()) {
            throw new IllegalStateException("snail.hrm.business-zone must not be blank");
        }
        try {
            return ZoneId.of(businessZone.trim());
        } catch (RuntimeException ex) {
            throw new IllegalStateException("snail.hrm.business-zone is not a valid ZoneId: " + businessZone, ex);
        }
    }

    /**
     * 校验配置项；默认语言是否在受支持列表由 HrmLocaleSupport 结合框架匹配器二次校验。
     */
    @Override
    public void afterPropertiesSet() {
        resolvedBusinessZone();
        if (defaultLocale == null) {
            throw new IllegalStateException("snail.hrm.default-locale must not be null");
        }
        Locale normalized = SupportedLocaleMatcher.normalizeTag(defaultLocale.toLanguageTag());
        if (!normalized.equals(defaultLocale)) {
            throw new IllegalStateException("snail.hrm.default-locale must be a canonical BCP 47 locale");
        }
        if (crypto == null) {
            crypto = new Crypto();
        }
    }

    /**
     * 敏感资料密钥配置；密钥内容为 Base64 文本，缺失时接口失败关闭而非回退明文。
     */
    public static class Crypto {

        /** AES-GCM 密钥（Base64，解码后 16/24/32 字节，推荐 32 字节）。 */
        private String encryptionKey;

        /** 独立 HMAC-SHA256 密钥（Base64，解码后至少 32 字节）。 */
        private String hmacKey;

        /** 密文信封中记录的密钥版本，默认 1。 */
        private int keyVersion = 1;

        public String getEncryptionKey() {
            return encryptionKey;
        }

        public void setEncryptionKey(String encryptionKey) {
            this.encryptionKey = encryptionKey;
        }

        public String getHmacKey() {
            return hmacKey;
        }

        public void setHmacKey(String hmacKey) {
            this.hmacKey = hmacKey;
        }

        public int getKeyVersion() {
            return keyVersion;
        }

        public void setKeyVersion(int keyVersion) {
            this.keyVersion = keyVersion;
        }
    }
}
