package com.snail.platform.iam.infrastructure.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.config.IamProperties;
import com.snail.platform.iam.infrastructure.persistence.po.token.TokenKeyPo;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.text.ParseException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * 平台令牌签发器：账号密码登录的 RS256 JWT 签发与 JWKS 公钥发布，签发验签在同一服务闭环。
 *
 * <p>私钥来源二选一：配置注入 PEM（不落库，公钥由私钥推导随 JWKS 发布）或首次使用自动生成
 * 并信封加密落 iam_token_key；签发恒用当前密钥，claims 契约与框架 PlatformPrincipalConverter
 * 严格对齐，业务接口零适配。</p>
 */
@Component
public class PlatformTokenIssuer {

    /** RSA 公指数，与 nimbus 生成器默认一致。 */
    private static final java.math.BigInteger PUBLIC_EXPONENT = java.math.BigInteger.valueOf(65537);

    /** IAM 配置。 */
    private final IamProperties properties;
    /** 密钥存取组件。 */
    private final TokenKeyStore keyStore;

    /** 当前签发私钥（懒加载，仅内存持有）。 */
    private volatile RSAPrivateCrtKey signingKey;
    /** 当前签发密钥的 kid，写入 JWT header。 */
    private volatile String signingKid;
    /** 配置注入公钥对应 JWK；CONFIG 模式无库行，公钥在内存中随 JWKS 发布。 */
    private volatile RSAKey configPublicJwk;
    /** 懒加载初始化锁。 */
    private final Object initLock = new Object();

    /**
     * 创建平台令牌签发器。
     *
     * @param properties IAM 配置
     * @param keyStore 密钥存取组件
     */
    public PlatformTokenIssuer(IamProperties properties, TokenKeyStore keyStore) {
        this.properties = properties;
        this.keyStore = keyStore;
    }

    /**
     * 签发请求值对象。
     *
     * @param accountId 账号 ID（sub/uid）
     * @param displayName 显示名
     * @param tenantId 主租户 ID
     * @param legalEntityId 法人 ID
     * @param permissions 权限码集合；强改密受限令牌为空集
     * @param ttlSeconds 有效期（秒）
     * @param forceChange true 时携带 force_password_change 声明
     */
    public record TokenSubject(long accountId, String displayName, long tenantId, long legalEntityId,
                               List<String> permissions, int ttlSeconds, boolean forceChange) {
    }

    /**
     * 签发 RS256 JWT。
     *
     * @param subject 签发请求值
     * @return 序列化后的 JWT
     * @throws BizException 密钥不可用等签发侧系统错误（TOKEN_ISSUE_FAILED）
     */
    public String issue(TokenSubject subject) {
        ensureSigningKey();
        Instant now = Instant.now();
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer(properties.getToken().getIssuerUri())
                .subject(String.valueOf(subject.accountId()))
                .audience(List.of(properties.getToken().getAudience()))
                .issueTime(Date.from(now))
                .notBeforeTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(subject.ttlSeconds())))
                .jwtID(UUID.randomUUID().toString())
                // 以下声明为框架 PlatformPrincipalConverter/SnailJwtClaimContractValidator 契约
                .claim("principal_type", "user")
                .claim("client_id", properties.getToken().getAudience())
                .claim("uid", subject.accountId())
                .claim("display_name", subject.displayName())
                .claim("tenant_id", subject.tenantId())
                .claim("legal_entity_id", subject.legalEntityId())
                .claim("permissions", subject.permissions());
        // 受限令牌专属声明，前端据此跳转改密页；框架契约校验器不拒绝额外声明
        if (subject.forceChange()) {
            claims.claim("force_password_change", true);
        }
        try {
            SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKid).build(),
                    claims.build());
            jwt.sign(new RSASSASigner(signingKey));
            return jwt.serialize();
        } catch (JOSEException e) {
            // 签发失败属于系统错误，不对客户端承诺可恢复性
            throw new BizException(IamErrorCode.TOKEN_ISSUE_FAILED);
        }
    }

    /**
     * 计算可发布公钥集：ACTIVE 与宽限期内 RETIRED 库行 + 配置注入公钥（如有）。
     *
     * @return 公钥 JWK 列表，损坏行跳过
     */
    public List<JWK> publishableKeys() {
        ensureSigningKey();
        List<JWK> keys = new ArrayList<>();
        for (TokenKeyPo po : keyStore.listPublishable(properties.getToken().getKeyRotationGraceSeconds())) {
            try {
                keys.add(JWK.parse(po.getPublicJwk()).toPublicJWK());
            } catch (ParseException ignored) {
                // 单行公钥损坏不阻断其余密钥发布，由运维告警修复
            }
        }
        if (configPublicJwk != null) {
            keys.add(configPublicJwk.toPublicJWK());
        }
        return keys;
    }

    /**
     * 轮换密钥：生成新 RSA 2048 密钥对，经密钥库收口轮换事务；旧密钥进入宽限期。
     *
     * @throws BizException 生成或落库失败（TOKEN_ISSUE_FAILED）
     */
    public void rotate() {
        try {
            int version = keyStore.nextKeyVersion();
            String kid = "platform-" + version;
            // kid 必须显式设置：生成器默认不生成 thumbprint kid，缺失会导致 JWKS 无法匹配验签公钥
            RSAKey generated = new RSAKeyGenerator(2048).keyID(kid).generate();
            // 私钥明文只在本次调用的内存中出现，落库前经密钥库信封加密
            keyStore.rotate(kid, version, toPem(generated.toRSAPrivateKey()),
                    generated.toPublicJWK().toJSONString());
            // 重置内存密钥，下次签发懒加载新密钥
            signingKey = null;
            signingKid = null;
            configPublicJwk = null;
        } catch (JOSEException e) {
            throw new BizException(IamErrorCode.TOKEN_ISSUE_FAILED);
        }
    }

    /**
     * 懒加载签发密钥：优先配置注入 PEM，其次库中 ACTIVE 密钥，均无则自动生成落库。
     */
    private void ensureSigningKey() {
        if (signingKey != null) {
            return;
        }
        synchronized (initLock) {
            if (signingKey != null) {
                return;
            }
            String configuredPem = properties.getToken().getPrivateKey();
            if (configuredPem != null && !configuredPem.isBlank()) {
                // CONFIG 模式：私钥只在内存，公钥由私钥推导后随 JWKS 发布
                signingKey = parsePem(configuredPem);
                signingKid = "platform-config";
                configPublicJwk = buildPublicJwk(signingKey, signingKid);
                return;
            }
            TokenKeyPo active = keyStore.loadActive().orElse(null);
            if (active == null) {
                // 首次使用：自动生成并落库，随后按新行加载
                rotate();
                active = keyStore.loadActive().orElseThrow(() -> new BizException(IamErrorCode.TOKEN_ISSUE_FAILED));
            }
            signingKey = parsePem(keyStore.decryptPrivatePem(active));
            signingKid = active.getKid();
        }
    }

    /**
     * 解析 PKCS#8 PEM 私钥。
     *
     * @param pem PEM 文本（含或不含头尾与换行）
     * @return RSA CRT 私钥
     */
    private RSAPrivateCrtKey parsePem(String pem) {
        try {
            // 剥离 PEM 头尾与空白，兼容环境变量中的转义换行
            byte[] der = Base64.getMimeDecoder().decode(pem.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", ""));
            return (RSAPrivateCrtKey) KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (Exception e) {
            throw new BizException(IamErrorCode.TOKEN_ISSUE_FAILED);
        }
    }

    /**
     * 由 RSA CRT 私钥推导公钥 JWK：模数取自私钥，公指数固定 65537。
     *
     * @param privateKey RSA 私钥
     * @param kid 密钥 ID
     * @return 仅含公钥参数的 JWK
     */
    private RSAKey buildPublicJwk(RSAPrivateCrtKey privateKey, String kid) {
        try {
            RSAPublicKey publicKey = (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new RSAPublicKeySpec(privateKey.getModulus(), PUBLIC_EXPONENT));
            return new RSAKey.Builder(publicKey).keyID(kid).build();
        } catch (Exception e) {
            throw new BizException(IamErrorCode.TOKEN_ISSUE_FAILED);
        }
    }

    /**
     * 私钥编码为 PKCS#8 PEM 文本（落库前的明文形态）。
     *
     * @param key RSA 私钥
     * @return PEM 文本
     */
    private String toPem(PrivateKey key) {
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(key.getEncoded());
        return "-----BEGIN PRIVATE KEY-----\n" + base64 + "\n-----END PRIVATE KEY-----\n";
    }
}
