package com.snail.platform.framework.security.jwt;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * 已验签访问令牌的吊销判定扩展点。
 *
 * <p>框架在发行方验签与声明契约校验通过后、构建认证主体前调用本接口。
 * 实现抛出运行时异常时，解码器按令牌无效处理（失败关闭）。</p>
 */
@FunctionalInterface
public interface TokenRevocationChecker {

    /**
     * 判断已验签令牌是否已被吊销。
     *
     * @param jwt 已验签令牌
     * @return true 表示令牌已失效，必须拒绝本次认证
     */
    boolean isRevoked(Jwt jwt);
}
