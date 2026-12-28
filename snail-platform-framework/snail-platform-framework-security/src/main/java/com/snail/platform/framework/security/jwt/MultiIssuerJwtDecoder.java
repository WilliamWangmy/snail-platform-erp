package com.snail.platform.framework.security.jwt;

import com.nimbusds.jwt.SignedJWT;
import com.snail.platform.framework.core.context.TraceContext;
import java.text.ParseException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/**
 * 多发行方 JWT 解码器。
 *
 * <p>先从未验签令牌的 iss 在本地可信发行方注册表中查找，只允许已配置的
 * issuer-uri；未登记发行方直接拒绝。iss 只用于选择本地规则，不参与密钥
 * 地址拼接。每个发行方的验签、算法白名单、受众与声明契约校验由其独立
 * 解码器完成；kid 缺失或未知在解码器内拒绝，并按发行方限频刷新。</p>
 */
public final class MultiIssuerJwtDecoder implements JwtDecoder {

    private static final Logger log = LoggerFactory.getLogger(MultiIssuerJwtDecoder.class);

    /** 本地可信发行方注册表。 */
    private final TrustedIssuerRegistry registry;
    /** 已验签令牌的吊销判定器。 */
    private final List<TokenRevocationChecker> revocationCheckers;

    /**
     * 创建多发行方解码器。
     *
     * @param registry 可信发行方注册表
     */
    public MultiIssuerJwtDecoder(TrustedIssuerRegistry registry) {
        this(registry, List.of());
    }

    /**
     * 创建带吊销判定的多发行方解码器。
     *
     * @param registry 可信发行方注册表
     * @param revocationCheckers 吊销判定器列表，可为空
     */
    public MultiIssuerJwtDecoder(TrustedIssuerRegistry registry, List<TokenRevocationChecker> revocationCheckers) {
        this.registry = registry;
        this.revocationCheckers = revocationCheckers == null ? List.of() : List.copyOf(revocationCheckers);
    }

    @Override
    public Jwt decode(String token) throws JwtException {
        String issuer = parseUnverifiedIssuer(token);
        IssuerRegistration registration = registry.findByIssuerUri(issuer);
        if (registration == null) {
            // 未登记发行方直接拒绝；不记录 iss 原文，避免不可信内容进入日志
            log.warn("JWT rejected: unknown token issuer; traceId={}", TraceContext.get());
            throw new InvalidBearerTokenException("Token issuer is not a trusted issuer");
        }
        try {
            Jwt jwt = registration.decoder().decode(token);
            for (TokenRevocationChecker checker : revocationCheckers) {
                boolean revoked;
                try {
                    revoked = checker.isRevoked(jwt);
                } catch (RuntimeException ex) {
                    // 吊销状态不可判定时失败关闭，避免吊销能力失效后旧令牌继续通行
                    log.warn("JWT rejected: revocation check failed; issuer={}; traceId={}",
                            registration.logicalName(), TraceContext.get());
                    throw new InvalidBearerTokenException("Token revocation state is unavailable");
                }
                if (revoked) {
                    log.warn("JWT rejected: token revoked; issuer={}; traceId={}",
                            registration.logicalName(), TraceContext.get());
                    throw new InvalidBearerTokenException("Token has been revoked");
                }
            }
            return jwt;
        } catch (JwtException ex) {
            // 安全日志只记录错误类型、发行方逻辑名与 traceId，不记录令牌内容
            log.warn("JWT rejected: {}; issuer={}; traceId={}",
                    ex.getClass().getSimpleName(), registration.logicalName(), TraceContext.get());
            throw ex;
        }
    }

    /**
     * 从未验签令牌解析 iss 仅用于选择本地解码器；同时校验 kid 头必填。
     *
     * @param token 原始令牌
     * @return 令牌 iss，缺失时拒绝
     * @throws BadJwtException 令牌格式非法、缺失 iss 或缺失 kid 时抛出
     */
    private String parseUnverifiedIssuer(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidBearerTokenException("Bearer token is missing");
        }
        String issuer;
        String keyId;
        try {
            // 仅解析结构与声明，不校验签名；验签由选定发行方的解码器执行
            SignedJWT parsed = SignedJWT.parse(token);
            issuer = parsed.getJWTClaimsSet().getIssuer();
            keyId = parsed.getHeader().getKeyID();
        } catch (ParseException ex) {
            throw new InvalidBearerTokenException("Malformed bearer token");
        }
        if (keyId == null || keyId.isBlank()) {
            // kid 必须存在并能解析到选定发行方 JWK Set 中的可信公钥
            throw new InvalidBearerTokenException("JWT header kid is required");
        }
        if (issuer == null || issuer.isBlank()) {
            throw new InvalidBearerTokenException("Token issuer claim is missing");
        }
        return issuer;
    }
}
