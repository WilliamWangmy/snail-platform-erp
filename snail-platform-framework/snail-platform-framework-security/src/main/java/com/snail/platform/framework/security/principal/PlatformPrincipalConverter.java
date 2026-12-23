package com.snail.platform.framework.security.principal;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/**
 * 已验签 Jwt 到平台认证结果的转换器。
 *
 * <p>声明契约（必需性、类型与取值）由 {@code SnailJwtClaimContractValidator}
 * 在校验阶段执行；本转换器按同一契约做最终防御性检查，任一不满足即拒绝认证，
 * 不使用默认值补齐缺失声明。</p>
 */
public final class PlatformPrincipalConverter implements Converter<Jwt, PlatformAuthentication> {

    @Override
    public PlatformAuthentication convert(Jwt jwt) {
        try {
            PlatformPrincipal principal = buildPrincipal(jwt);
            return new PlatformAuthentication(principal);
        } catch (IllegalArgumentException ex) {
            // 异常信息为稳定契约描述，不携带声明原文
            throw new InvalidBearerTokenException("token claims do not satisfy the platform principal contract", ex);
        }
    }

    private PlatformPrincipal buildPrincipal(Jwt jwt) {
        PrincipalType principalType = PrincipalType.fromClaim(requiredString(jwt, "principal_type"));
        Long userId = null;
        if (jwt.getClaims().containsKey("uid")) {
            // client 令牌不得携带 uid 冒充用户
            userId = requirePositiveNumber(jwt, "uid");
        }
        if (principalType == PrincipalType.USER && userId == null) {
            throw new IllegalArgumentException("user token must carry a positive uid claim");
        }
        String displayName = null;
        if (jwt.getClaims().containsKey("display_name")) {
            String raw = requiredString(jwt, "display_name").trim();
            if (raw.isEmpty() || raw.length() > 64) {
                throw new IllegalArgumentException("display_name must be 1-64 characters after trim");
            }
            displayName = raw;
        }
        if (principalType == PrincipalType.USER && displayName == null) {
            throw new IllegalArgumentException("user token must carry a non-blank display_name claim");
        }
        Long tenantId = requirePositiveNumber(jwt, "tenant_id");
        Long legalEntityId = requirePositiveNumber(jwt, "legal_entity_id");
        Set<String> permissions = readPermissions(jwt);
        Set<Long> authorizedTenantIds = readAuthorizedTenantIds(jwt);
        return new PlatformPrincipal(
                principalType,
                userId,
                requiredString(jwt, "sub"),
                requiredString(jwt, "iss"),
                displayName,
                tenantId,
                legalEntityId,
                requiredString(jwt, "client_id"),
                jwt.getExpiresAt(),
                permissions,
                authorizedTenantIds);
    }

    private String requiredString(Jwt jwt, String claim) {
        Object value = jwt.getClaim(claim);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new IllegalArgumentException("claim " + claim + " must be a non-blank string");
        }
        return text;
    }

    private Long requirePositiveNumber(Jwt jwt, String claim) {
        Object value = jwt.getClaim(claim);
        if (!(value instanceof Number number) || !isIntegral(number)) {
            throw new IllegalArgumentException("claim " + claim + " must be an integral number");
        }
        long longValue = number.longValue();
        if (longValue <= 0) {
            throw new IllegalArgumentException("claim " + claim + " must be a positive integer");
        }
        return longValue;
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

    private Set<String> readPermissions(Jwt jwt) {
        // 缺省为空集；出现时必须为字符串集合且不含空白元素
        if (!jwt.getClaims().containsKey("permissions") || jwt.getClaim("permissions") == null) {
            return Set.of();
        }
        Object value = jwt.getClaim("permissions");
        if (!(value instanceof List<?> list)) {
            throw new IllegalArgumentException("claim permissions must be an array of strings");
        }
        Set<String> codes = new java.util.LinkedHashSet<>();
        for (Object item : list) {
            if (!(item instanceof String code) || code.isBlank()) {
                throw new IllegalArgumentException("claim permissions must not contain blank codes");
            }
            codes.add(code);
        }
        return codes;
    }

    private Set<Long> readAuthorizedTenantIds(Jwt jwt) {
        // 缺省为空集；出现时必须为正整数集合且去重
        if (!jwt.getClaims().containsKey("authorized_tenant_ids") || jwt.getClaim("authorized_tenant_ids") == null) {
            return Set.of();
        }
        Object value = jwt.getClaim("authorized_tenant_ids");
        if (!(value instanceof List<?> list)) {
            throw new IllegalArgumentException("claim authorized_tenant_ids must be an array of numbers");
        }
        Set<Long> tenantIds = new java.util.LinkedHashSet<>();
        List<Object> items = new ArrayList<>(list);
        for (Object item : items) {
            if (!(item instanceof Number number) || !isIntegral(number)) {
                throw new IllegalArgumentException("claim authorized_tenant_ids must contain integral numbers");
            }
            long tenantId = number.longValue();
            if (tenantId <= 0) {
                throw new IllegalArgumentException("claim authorized_tenant_ids must contain positive values");
            }
            if (!tenantIds.add(tenantId)) {
                throw new IllegalArgumentException("claim authorized_tenant_ids must not contain duplicates");
            }
        }
        return tenantIds;
    }
}
