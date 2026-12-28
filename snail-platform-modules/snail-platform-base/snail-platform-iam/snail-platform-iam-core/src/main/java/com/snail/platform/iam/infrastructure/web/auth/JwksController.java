package com.snail.platform.iam.infrastructure.web.auth;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.snail.platform.framework.security.permission.NoPermissionRequired;
import com.snail.platform.iam.infrastructure.auth.PlatformTokenIssuer;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台令牌公钥发布端点：安全链 JWKS 解码器自拉取验签密钥（permit，无权限码）。
 */
@RestController
public class JwksController {

    /** 平台令牌签发器，公钥发布集来源。 */
    private final PlatformTokenIssuer tokenIssuer;

    /**
     * 创建 JWKS 端点控制器。
     *
     * @param tokenIssuer 平台令牌签发器
     */
    public JwksController(PlatformTokenIssuer tokenIssuer) {
        this.tokenIssuer = tokenIssuer;
    }

    /**
     * 发布可验签公钥集：ACTIVE + 宽限期内 RETIRED + 配置注入密钥。
     *
     * <p>GET /.well-known/jwks（permit）；响应允许缓存 5 分钟，与框架 JWKS 缓存一致。</p>
     *
     * @return JWKS 文档
     */
    @NoPermissionRequired
    @GetMapping(value = "/.well-known/jwks", produces = "application/json")
    public Map<String, Object> jwks() {
        // JWKSet 序列化仅含公钥参数，无私钥泄露面
        return new JWKSet(tokenIssuer.publishableKeys().stream()
                .map(JWK::toPublicJWK)
                .toList())
                .toJSONObject();
    }
}
