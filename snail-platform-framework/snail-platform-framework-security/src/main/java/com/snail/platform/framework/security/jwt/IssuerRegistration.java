package com.snail.platform.framework.security.jwt;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * 单个可信发行方的登记信息与其独立解码器。
 *
 * <p>发行方逻辑名只作本地索引和日志定位，不参与信任判定；
 * iss 精确匹配、受众规则、算法白名单与 JWK Set 均以登记值为准。</p>
 */
public final class IssuerRegistration {

    /** 发行方逻辑名，仅用于日志与排查。 */
    private final String logicalName;

    /** 可信 iss 精确值。 */
    private final String issuerUri;

    /** JWK Set 可信地址。 */
    private final String jwkSetUri;

    /** 接受的受众精确值集合。 */
    private final Set<String> audiences;

    /** 签名算法白名单。 */
    private final Set<SignatureAlgorithm> algorithms;

    /** 时钟偏差。 */
    private final Duration clockSkew;

    /** 该发行方的独立 JWT 解码器（验签 + 声明校验）。 */
    private final JwtDecoder decoder;

    /**
     * 构造发行方登记信息。
     *
     * @param logicalName 逻辑名
     * @param issuerUri 可信 iss
     * @param jwkSetUri JWK Set 地址
     * @param audiences 受众集合
     * @param algorithms 算法白名单
     * @param clockSkew 时钟偏差
     * @param decoder 独立解码器
     */
    public IssuerRegistration(String logicalName, String issuerUri, String jwkSetUri,
                              List<String> audiences, List<SignatureAlgorithm> algorithms,
                              Duration clockSkew, JwtDecoder decoder) {
        this.logicalName = Objects.requireNonNull(logicalName, "logicalName");
        this.issuerUri = Objects.requireNonNull(issuerUri, "issuerUri");
        this.jwkSetUri = Objects.requireNonNull(jwkSetUri, "jwkSetUri");
        this.audiences = Set.copyOf(audiences);
        this.algorithms = Set.copyOf(algorithms);
        this.clockSkew = Objects.requireNonNull(clockSkew, "clockSkew");
        this.decoder = Objects.requireNonNull(decoder, "decoder");
    }

    public String logicalName() {
        return logicalName;
    }

    public String issuerUri() {
        return issuerUri;
    }

    public String jwkSetUri() {
        return jwkSetUri;
    }

    public Set<String> audiences() {
        return audiences;
    }

    public Set<SignatureAlgorithm> algorithms() {
        return algorithms;
    }

    public Duration clockSkew() {
        return clockSkew;
    }

    public JwtDecoder decoder() {
        return decoder;
    }
}
