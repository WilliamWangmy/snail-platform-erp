package com.snail.platform.framework.cache;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * 缓存归属范围：模块、命名空间以及共享、固定租户或动态租户隔离方式。
 *
 * <p>scope 会参与物理 key 前缀；它不能替代业务权限校验，只提供缓存数据不串租户的边界。</p>
 */
public final class CacheScope {

    /** 模块与命名空间只接受小写安全段，避免路径注入及大小写别名。 */
    private static final Pattern SEGMENT = Pattern.compile("[a-z][a-z0-9_-]{0,63}");

    /** 租户标识仅禁止分隔符、空白、控制字符，允许常见 UUID 与外部业务编号。 */
    private static final Pattern TENANT = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:@-]{0,127}");

    /** 租户解析模式。 */
    public enum TenantMode {
        /** 所有租户共享同一命名空间，仅适用于明确无租户差异的数据。 */
        SHARED,
        /** 构造时固定一个租户，适合后台任务显式指定租户。 */
        FIXED,
        /** 每次访问解析当前租户，Web 请求不能缓存构造时的线程上下文。 */
        DYNAMIC
    }

    /** 规范化模块名。 */
    private final String module;
    /** 规范化命名空间。 */
    private final String namespace;
    /** 当前租户布局。 */
    private final TenantMode tenantMode;
    /** 固定租户，仅 FIXED 非空。 */
    private final String fixedTenant;
    /** 动态租户解析器，仅 DYNAMIC 非空。 */
    private final Supplier<String> tenantSupplier;

    /** 使用已完成校验的字段创建范围。 */
    private CacheScope(String module, String namespace, TenantMode tenantMode,
                       String fixedTenant, Supplier<String> tenantSupplier) {
        this.module = module;
        this.namespace = namespace;
        this.tenantMode = tenantMode;
        this.fixedTenant = fixedTenant;
        this.tenantSupplier = tenantSupplier;
    }

    /**
     * 创建不区分租户的范围，调用方必须确认该缓存不含租户私有数据。
     *
     * @param module 业务模块
     * @param namespace 模块内子域
     * @return 共享范围
     */
    public static CacheScope shared(String module, String namespace) {
        return new CacheScope(normalize(module, "module"), normalize(namespace, "namespace"),
                TenantMode.SHARED, null, null);
    }

    /**
     * 创建固定租户范围；空租户立即拒绝而不是生成通用 key。
     *
     * @param module 业务模块
     * @param namespace 模块内子域
     * @param tenant 固定租户标识
     * @return 固定租户范围
     */
    public static CacheScope tenant(String module, String namespace, String tenant) {
        return new CacheScope(normalize(module, "module"), normalize(namespace, "namespace"),
                TenantMode.FIXED, validTenant(tenant), null);
    }

    /**
     * 创建动态租户范围；解析器在每次访问时调用，缺失或异常会中止缓存访问。
     *
     * <p>解析器不参与相等判断，因此同一动态范围应复用一个 scope 实例。</p>
     *
     * @param module 业务模块
     * @param namespace 模块内子域
     * @param tenantSupplier 当前租户解析器
     * @return 动态租户范围
     */
    public static CacheScope tenant(String module, String namespace, Supplier<String> tenantSupplier) {
        Objects.requireNonNull(tenantSupplier, "tenantSupplier");
        return new CacheScope(normalize(module, "module"), normalize(namespace, "namespace"),
                TenantMode.DYNAMIC, null, tenantSupplier);
    }

    /** @return 模块名 */
    public String module() {
        return module;
    }

    /** @return 命名空间 */
    public String namespace() {
        return namespace;
    }

    /** @return 租户模式 */
    public TenantMode tenantMode() {
        return tenantMode;
    }

    /**
     * 解析本次访问实际使用的租户；共享范围返回 {@code null}。
     * 每次访问都重新解析动态租户，禁止把空值当成公共租户。
     *
     * @return 本次隔离租户或 {@code null}
     */
    public String resolveTenant() {
        if (tenantMode == TenantMode.SHARED) {
            return null;
        }
        if (tenantMode == TenantMode.FIXED) {
            return fixedTenant;
        }
        String resolved;
        try {
            resolved = tenantSupplier.get();
        } catch (RuntimeException ex) {
            throw new CacheTenantRequiredException();
        }
        return validTenant(resolved);
    }

    /** 校验并规范化租户，避免生成空租户段或含分隔符的伪造段。 */
    private static String validTenant(String tenant) {
        if (tenant == null) {
            throw new CacheTenantRequiredException();
        }
        String normalized = tenant.trim();
        if (!TENANT.matcher(normalized).matches()) {
            throw new CacheTenantRequiredException();
        }
        return normalized;
    }

    /** 规范化配置标识；非法值属于开发期配置错误，直接失败。 */
    private static String normalize(String value, String field) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (!SEGMENT.matcher(normalized).matches()) {
            throw new IllegalArgumentException("invalid cache " + field);
        }
        return normalized;
    }

    /** 范围身份包含解析模式与固定租户；动态解析器由调用方复用同一实例。 */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CacheScope scope)) {
            return false;
        }
        return module.equals(scope.module) && namespace.equals(scope.namespace)
                && tenantMode == scope.tenantMode && Objects.equals(fixedTenant, scope.fixedTenant)
                && tenantSupplier == scope.tenantSupplier;
    }

    /** 与 equals 一致的身份哈希。 */
    @Override
    public int hashCode() {
        return Objects.hash(module, namespace, tenantMode, fixedTenant, System.identityHashCode(tenantSupplier));
    }

    /** 只输出非敏感范围身份，动态解析器不输出。 */
    @Override
    public String toString() {
        return "CacheScope[" + module + ":" + namespace + ":" + tenantMode + "]";
    }
}
