package com.snail.platform.framework.security.jwt;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * 平台签发时间（iat）声明校验器。
 *
 * <p>按 IAM 声明契约：iat 必须存在，且不得晚于当前时间加允许时钟偏差；
 * 过期的历史 iat 不应单独拒绝，只要 exp 等时间窗口校验通过即可。
 * iat 晚于 exp 的契约检查由 {@link SnailJwtClaimContractValidator} 负责。</p>
 */
public final class SnailIssuedAtValidator implements OAuth2TokenValidator<Jwt> {

    /** 允许的时钟偏差。 */
    private final Duration clockSkew;

    /** 时钟来源，默认系统 UTC 时钟。 */
    private final Clock clock;

    /**
     * 创建签发时间校验器。
     *
     * @param clockSkew 允许的时钟偏差，不得为 null 或负数
     */
    public SnailIssuedAtValidator(Duration clockSkew) {
        this(clockSkew, Clock.systemUTC());
    }

    /**
     * 创建签发时间校验器。
     *
     * @param clockSkew 允许的时钟偏差，不得为 null 或负数
     * @param clock 时钟来源，不得为 null
     */
    public SnailIssuedAtValidator(Duration clockSkew, Clock clock) {
        this.clockSkew = Objects.requireNonNull(clockSkew, "clockSkew");
        this.clock = Objects.requireNonNull(clock, "clock");
        if (clockSkew.isNegative()) {
            throw new IllegalArgumentException("clockSkew must be non-negative");
        }
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        Instant issuedAt = jwt.getIssuedAt();
        if (issuedAt == null) {
            return failure("iat claim is required");
        }
        Instant now = Instant.now(clock);
        if (issuedAt.isAfter(now.plus(clockSkew))) {
            return failure("iat claim is in the future beyond allowed clock skew");
        }
        return OAuth2TokenValidatorResult.success();
    }

    private OAuth2TokenValidatorResult failure(String description) {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", description, null));
    }
}
