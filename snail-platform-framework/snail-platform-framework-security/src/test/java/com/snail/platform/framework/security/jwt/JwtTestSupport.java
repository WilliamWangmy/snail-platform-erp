package com.snail.platform.framework.security.jwt;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * JWT 测试支撑：生成 RSA 密钥、签发令牌并提供本地 JWKS HTTP 服务。
 */
public final class JwtTestSupport {

    private JwtTestSupport() {
    }

    /** 测试用密钥对：公私钥与固定 kid。 */
    public record TestKey(String keyId, RSAPublicKey publicKey, RSAPrivateKey privateKey) {

        /**
         * 生成新密钥对。
         *
         * @param keyId kid
         * @return 测试密钥
         */
        public static TestKey generate(String keyId) {
            try {
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(2048);
                KeyPair keyPair = generator.generateKeyPair();
                return new TestKey(keyId,
                        (RSAPublicKey) keyPair.getPublic(),
                        (RSAPrivateKey) keyPair.getPrivate());
            } catch (NoSuchAlgorithmException ex) {
                throw new IllegalStateException(ex);
            }
        }
    }

    /** 本地 JWKS HTTP 服务：支持运行期更新公钥集合。 */
    public static final class JwksServer implements AutoCloseable {

        private final HttpServer server;
        private final AtomicReference<String> jwksJson = new AtomicReference<>("{}");

        private JwksServer(HttpServer server) {
            this.server = server;
        }

        /**
         * 在本机随机端口启动 JWKS 服务。
         *
         * @return JWKS 服务
         * @throws IOException 启动失败
         */
        public static JwksServer start() throws IOException {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            JwksServer jwksServer = new JwksServer(server);
            server.createContext("/jwks", exchange -> {
                byte[] body = jwksServer.jwksJson.get().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            server.start();
            return jwksServer;
        }

        /**
         * 获取 jwk-set-uri。
         *
         * @return 本机 JWKS 地址
         */
        public String jwkSetUri() {
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/jwks";
        }

        /**
         * 更新对外发布的公钥集合。
         *
         * @param keys 要发布的公钥
         */
        public void publish(TestKey... keys) {
            java.util.List<com.nimbusds.jose.jwk.JWK> jwkList = new java.util.ArrayList<>(keys.length);
            for (TestKey key : keys) {
                jwkList.add(new RSAKey.Builder(key.publicKey()).keyID(key.keyId()).build());
            }
            jwksJson.set(new JWKSet(jwkList).toString());
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }

    /**
     * 构造符合平台契约的用户令牌声明。
     *
     * @param issuer iss
     * @return 声明构造器
     */
    public static JWTClaimsSet.Builder userClaims(String issuer) {
        Date now = new Date();
        return new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject("sub-abc")
                .audience(List.of("erp-platform"))
                .issueTime(now)
                .notBeforeTime(now)
                .expirationTime(new Date(now.getTime() + 300_000))
                .claim("principal_type", "user")
                .claim("uid", 1001)
                .claim("display_name", "张三")
                .claim("tenant_id", 10)
                .claim("legal_entity_id", 20)
                .claim("client_id", "erp-web");
    }

    /**
     * 用 RSA 密钥签发令牌。
     *
     * @param key 签名密钥
     * @param algorithm 签名算法
     * @param claims 声明
     * @return 序列化令牌
     */
    public static String sign(TestKey key, JWSAlgorithm algorithm, JWTClaimsSet.Builder claims) {
        return sign(key, algorithm, claims.build());
    }

    /**
     * 用 RSA 密钥签发令牌。
     *
     * @param key 签名密钥
     * @param algorithm 签名算法
     * @param claims 声明
     * @return 序列化令牌
     */
    public static String sign(TestKey key, JWSAlgorithm algorithm, JWTClaimsSet claims) {
        try {
            SignedJWT signedJwt = new SignedJWT(
                    new JWSHeader.Builder(algorithm).keyID(key.keyId()).build(), claims);
            JWSSigner signer = new RSASSASigner(key.privateKey());
            signedJwt.sign(signer);
            return signedJwt.serialize();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /**
     * 用 HMAC 密钥签发对称算法令牌（模拟被拒绝的 HS* 令牌）。
     *
     * @param secret 共享密钥
     * @param keyId kid
     * @param claims 声明
     * @return 序列化令牌
     */
    public static String signHmac(String secret, String keyId, JWTClaimsSet.Builder claims) {
        try {
            SignedJWT signedJwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.HS256).keyID(keyId).build(), claims.build());
            signedJwt.sign(new MACSigner(secret));
            return signedJwt.serialize();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /**
     * 构造密钥对 Map。
     *
     * @param key 测试密钥
     * @return 公私钥 Map
     */
    public static Map<String, Object> keyMaterial(TestKey key) {
        return Map.of("kty", "RSA", "n", key.publicKey().getModulus(), "e", key.publicKey().getPublicExponent());
    }
}
