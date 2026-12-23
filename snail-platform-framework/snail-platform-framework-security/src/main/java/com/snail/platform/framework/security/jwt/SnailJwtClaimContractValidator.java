package com.snail.platform.framework.security.jwt;

import com.snail.platform.framework.security.principal.PrincipalType;
import java.util.ArrayList;
import java.util.List;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;

/**
 * 平台令牌声明契约校验器。
 *
 * <p>按 8.4 节冻结的 IAM 声明契约校验必需性、类型与取值：任何缺失、类型不符、
 * 取值非法都不允许建立认证；client 令牌携带 uid 视为冒充用户并拒绝。
 * 不在契约内的声明不作为信任来源，不参与授权判定。</p>
 */
public final class SnailJwtClaimContractValidator implements OAuth2TokenValidator<Jwt> {

    /** 本发行方接受的 aud 精确值集合。 */
    private final List<String> audiences;

    /**
     * 创建声明契约校验器。
     *
     * @param audiences 本发行方接受的受众集合，非空
     */
    public SnailJwtClaimContractValidator(List<String> audiences) {
        this.audiences = List.copyOf(audiences);
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        List<OAuth2Error> errors = new ArrayList<>();
        requireNonBlankString(jwt, "sub", errors);
        requireNonBlankString(jwt, "iss", errors);
        requireNonBlankString(jwt, "client_id", errors);
        validatePrincipalType(jwt, errors);
        validateAudience(jwt, errors);
        validateUid(jwt, errors);
        validateDisplayName(jwt, errors);
        validatePositiveNumber(jwt, "tenant_id", errors);
        validatePositiveNumber(jwt, "legal_entity_id", errors);
        validateIssuedAtBeforeExpiry(jwt, errors);
        validatePermissions(jwt, errors);
        validateAuthorizedTenantIds(jwt, errors);
        return errors.isEmpty()
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(errors);
    }

    private void validatePrincipalType(Jwt jwt, List<OAuth2Error> errors) {
        Object value = jwt.getClaim("principal_type");
        if (!(value instanceof String text) || text.isBlank()) {
            errors.add(error("principal_type claim is required"));
            return;
        }
        try {
            PrincipalType.fromClaim(text);
        } catch (IllegalArgumentException ex) {
            errors.add(error("principal_type claim must be user or client"));
        }
    }

    private void validateAudience(Jwt jwt, List<OAuth2Error> errors) {
        List<String> tokenAudiences = jwt.getAudience();
        if (tokenAudiences == null || tokenAudiences.isEmpty()) {
            errors.add(error("aud claim is required"));
            return;
        }
        boolean matched = tokenAudiences.stream().anyMatch(audiences::contains);
        if (!matched) {
            // 受众规则按发行方独立判定，不返回命中的具体值
            errors.add(error("aud claim does not match the configured audiences of the issuer"));
        }
    }

    private void validateUid(Jwt jwt, List<OAuth2Error> errors) {
        Object principalType = jwt.getClaim("principal_type");
        Object uid = jwt.getClaim("uid");
        if ("client".equals(principalType)) {
            // client 令牌不得携带 uid 冒充用户
            if (uid != null) {
                errors.add(error("client token must not carry a uid claim"));
            }
            return;
        }
        if (uid == null) {
            errors.add(error("uid claim is required for user tokens"));
            return;
        }
        if (!(uid instanceof Number number)) {
            errors.add(error("uid claim must be an integral number"));
            return;
        }
        requirePositiveIntegralNumber(jwt, number, "uid", errors);
    }

    private void validateDisplayName(Jwt jwt, List<OAuth2Error> errors) {
        Object principalType = jwt.getClaim("principal_type");
        if (!"user".equals(principalType)) {
            return;
        }
        Object value = jwt.getClaim("display_name");
        if (!(value instanceof String text) || text.isBlank()) {
            errors.add(error("display_name claim is required for user tokens"));
            return;
        }
        if (text.trim().isEmpty() || text.trim().length() > 64) {
            errors.add(error("display_name claim must be 1-64 characters after trim"));
        }
    }

    private void validateIssuedAtBeforeExpiry(Jwt jwt, List<OAuth2Error> errors) {
        // iat 必填与时间窗口由 JwtIssuedAtValidator/JwtTimestampValidator 校验；
        // 此处仅补充 iat 晚于 exp 的契约检查
        if (jwt.getIssuedAt() != null && jwt.getExpiresAt() != null
                && jwt.getIssuedAt().isAfter(jwt.getExpiresAt())) {
            errors.add(error("iat claim must not be later than exp claim"));
        }
    }

    private void validatePermissions(Jwt jwt, List<OAuth2Error> errors) {
        Object value = jwt.getClaim("permissions");
        if (value == null) {
            // 缺省为空集
            return;
        }
        if (!(value instanceof List<?> list)) {
            errors.add(error("permissions claim must be an array of strings"));
            return;
        }
        for (Object item : list) {
            if (!(item instanceof String code) || !StringUtils.hasText(code)) {
                errors.add(error("permissions claim must not contain blank codes"));
                return;
            }
        }
    }

    private void validateAuthorizedTenantIds(Jwt jwt, List<OAuth2Error> errors) {
        Object value = jwt.getClaim("authorized_tenant_ids");
        if (value == null) {
            // 缺省为空集
            return;
        }
        if (!(value instanceof List<?> list)) {
            errors.add(error("authorized_tenant_ids claim must be an array of numbers"));
            return;
        }
        for (Object item : list) {
            if (!(item instanceof Number number)) {
                errors.add(error("authorized_tenant_ids claim must contain positive integers"));
                return;
            }
            requirePositiveIntegralNumber(jwt, number, "authorized_tenant_ids", errors);
        }
    }

    private void validatePositiveNumber(Jwt jwt, String claim, List<OAuth2Error> errors) {
        Object value = jwt.getClaim(claim);
        if (value == null) {
            errors.add(error(claim + " claim is required"));
            return;
        }
        if (!(value instanceof Number number)) {
            errors.add(error(claim + " claim must be an integral number"));
            return;
        }
        requirePositiveIntegralNumber(jwt, number, claim, errors);
    }

    private void requirePositiveIntegralNumber(Jwt jwt, Number number, String claim, List<OAuth2Error> errors) {
        if (!isIntegral(number)) {
            errors.add(error(claim + " claim must be an integral number"));
            return;
        }
        if (number.longValue() <= 0) {
            errors.add(error(claim + " claim must be a positive integer"));
        }
    }

    private boolean isIntegral(Number number) {
        if (number instanceof Long || number instanceof Integer || number instanceof Short
                || number instanceof java.math.BigInteger) {
            return true;
        }
        if (number instanceof Double value) {
            return value == Math.floor(value) && !value.isInfinite() && !value.isNaN();
        }
        if (number instanceof Float value) {
            return value == Math.floor(value) && !value.isInfinite() && !value.isNaN();
        }
        return false;
    }

    private void requireNonBlankString(Jwt jwt, String claim, List<OAuth2Error> errors) {
        Object value = jwt.getClaim(claim);
        if (!(value instanceof String text) || text.isBlank()) {
            errors.add(error(claim + " claim must be a non-blank string"));
        }
    }

    private OAuth2Error error(String description) {
        // 错误描述为稳定契约描述，不携带声明原文或令牌内容
        return new OAuth2Error("invalid_token", description, null);
    }
}
