package com.snail.platform.framework.security.principal;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 由已验签令牌声明或受信任系统配置构造的不可变平台主体。
 *
 * <p>字段与 8.4 节 IAM 声明契约一一对应；user 主体必须携带正整数 uid 与
 * 非空显示名，client 主体不得携带 uid；SYSTEM 主体只能由
 * {@code SystemIdentityManager} 构造，不来自任何令牌。</p>
 *
 * @param principalType 主体类型
 * @param userId 平台用户 ID；user/system 必填，client 为空
 * @param subject 令牌 sub，稳定的主体标识，只作索引不作数值 ID
 * @param issuer 令牌签发者 iss，与配置的 issuer-uri 完全相等
 * @param displayName 显示名；user 必填，client/system 按契约可空
 * @param tenantId 当前租户 ID；user/client 必须为正整数，system 可为空（由作用域绑定）
 * @param legalEntityId 当前法人 ID；user/client 必须为正整数，system 可为空
 * @param clientId 令牌所属客户端标识
 * @param expiresAt 令牌过期时间；system 本地主体为空
 * @param permissions 功能权限码集合，缺省空集，仅精确匹配
 * @param authorizedTenantIds 受控跨租户授权集合，缺省空集
 */
public record PlatformPrincipal(
        PrincipalType principalType,
        Long userId,
        String subject,
        String issuer,
        String displayName,
        Long tenantId,
        Long legalEntityId,
        String clientId,
        Instant expiresAt,
        Set<String> permissions,
        Set<Long> authorizedTenantIds) {

    private static final int MAX_DISPLAY_NAME_LENGTH = 64;

    /**
     * 紧凑构造器：按声明契约校验并规整集合字段。
     *
     * @throws IllegalArgumentException 任一契约约束不满足时抛出
     */
    public PlatformPrincipal {
        if (principalType == null) {
            throw new IllegalArgumentException("principalType must not be null");
        }
        if (principalType == PrincipalType.USER || principalType == PrincipalType.CLIENT) {
            requirePositive(tenantId, "tenantId");
            requirePositive(legalEntityId, "legalEntityId");
        }
        if (principalType == PrincipalType.USER) {
            requirePositive(userId, "userId");
        } else if (principalType == PrincipalType.CLIENT && userId != null) {
            // client 令牌不得携带 uid 冒充用户
            throw new IllegalArgumentException("client principal must not carry userId");
        } else if (principalType == PrincipalType.SYSTEM) {
            // 系统主体必须具有正整数操作者 ID 与非空显示名，防止伪造任意系统主体
            requirePositive(userId, "userId");
            if (displayName == null || displayName.isBlank()) {
                throw new IllegalArgumentException("system principal displayName must not be blank");
            }
        }
        if (subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("subject must not be blank");
        }
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalArgumentException("issuer must not be blank");
        }
        if (clientId == null || clientId.isBlank()) {
            throw new IllegalArgumentException("clientId must not be blank");
        }
        if (principalType == PrincipalType.USER
                && (displayName == null || displayName.isBlank())) {
            throw new IllegalArgumentException("user principal displayName must not be blank");
        }
        if (displayName != null && displayName.trim().length() > MAX_DISPLAY_NAME_LENGTH) {
            throw new IllegalArgumentException("displayName must not exceed 64 characters");
        }
        // 集合字段缺省为空集，元素不得为空白或非正数
        permissions = permissions == null ? Set.of() : Set.copyOf(normalizePermissions(permissions));
        authorizedTenantIds = authorizedTenantIds == null ? Set.of() : Set.copyOf(normalizeTenantIds(authorizedTenantIds));
    }

    private static Set<String> normalizePermissions(Set<String> values) {
        Set<String> normalized = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("permissions must not contain blank codes");
            }
            if (!normalized.add(value)) {
                throw new IllegalArgumentException("permissions must not contain duplicates");
            }
        }
        return normalized;
    }

    private static Set<Long> normalizeTenantIds(Set<Long> values) {
        Set<Long> normalized = new LinkedHashSet<>();
        for (Long value : values) {
            if (value == null || value <= 0) {
                throw new IllegalArgumentException("authorizedTenantIds must contain positive values");
            }
            if (!normalized.add(value)) {
                throw new IllegalArgumentException("authorizedTenantIds must not contain duplicates");
            }
        }
        return normalized;
    }

    private static void requirePositive(Long value, String name) {
        if (value == null || value <= 0) {
            throw new IllegalArgumentException(name + " must be a positive number");
        }
    }

    /**
     * 判断主体是否持有指定权限码；空白码一律视为不持有。
     *
     * @param permissionCode 权限码
     * @return 持有返回 true
     */
    public boolean hasPermission(String permissionCode) {
        return permissionCode != null && !permissionCode.isBlank() && permissions.contains(permissionCode);
    }
}
