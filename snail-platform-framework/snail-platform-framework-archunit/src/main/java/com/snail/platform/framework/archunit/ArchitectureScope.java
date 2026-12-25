package com.snail.platform.framework.archunit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 一次架构基线检查覆盖的作用域。
 *
 * <p>作用域只声明包与命名空间，不扫描磁盘；服务根包、子域根包和适配器命名空间都由调用方显式提供。
 * 实例不可变，可在多次检查之间安全复用。</p>
 */
public final class ArchitectureScope {

    private static final Pattern PACKAGE_NAME =
            Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*");

    private final List<String> serviceRootPackages;
    private final Map<String, List<String>> subdomainPackages;
    private final List<String> infrastructureAdapterPackages;
    private final List<String> i18nAdapterPackages;
    private final boolean emptySelfTestScope;

    private ArchitectureScope(List<String> serviceRootPackages,
                              Map<String, List<String>> subdomainPackages,
                              List<String> infrastructureAdapterPackages,
                              List<String> i18nAdapterPackages,
                              boolean emptySelfTestScope) {
        this.serviceRootPackages = List.copyOf(serviceRootPackages);
        Map<String, List<String>> subdomains = new LinkedHashMap<>();
        subdomainPackages.forEach((service, packages) -> subdomains.put(service, List.copyOf(packages)));
        this.subdomainPackages = Collections.unmodifiableMap(subdomains);
        this.infrastructureAdapterPackages = List.copyOf(infrastructureAdapterPackages);
        this.i18nAdapterPackages = List.copyOf(i18nAdapterPackages);
        this.emptySelfTestScope = emptySelfTestScope;
    }

    /**
     * 创建作用域构造器。生产门禁必须至少声明一个服务根包。
     *
     * @return 新的作用域构造器
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 仅用于规则库自测的显式空作用域。该作用域允许空匹配通过，不能作为业务门禁配置。
     *
     * @return 空的自测作用域
     */
    public static ArchitectureScope emptyForRuleSelfTest() {
        return new ArchitectureScope(List.of(), Map.of(), List.of(), List.of(), true);
    }

    /**
     * 已声明的业务服务根包，按声明顺序返回。
     *
     * @return 不可变服务根包列表
     */
    public List<String> serviceRootPackages() {
        return serviceRootPackages;
    }

    /**
     * 已声明的多子域服务子域根包，按服务根包分组。
     *
     * @return 不可变的“服务根包 → 子域根包列表”映射
     */
    public Map<String, List<String>> subdomainPackages() {
        return subdomainPackages;
    }

    /**
     * 允许直接依赖可选基础设施客户端的适配器命名空间。
     *
     * @return 不可变命名空间列表
     */
    public List<String> infrastructureAdapterPackages() {
        return infrastructureAdapterPackages;
    }

    /**
     * 允许直接使用 Spring/JDK 消息解析入口的国际化适配器命名空间。
     *
     * @return 不可变命名空间列表
     */
    public List<String> i18nAdapterPackages() {
        return i18nAdapterPackages;
    }

    /**
     * 是否为显式创建的空自测作用域。
     *
     * @return 仅 {@link #emptyForRuleSelfTest()} 返回 {@code true}
     */
    public boolean isEmptyForRuleSelfTest() {
        return emptySelfTestScope;
    }

    /**
     * 用于规则描述与空匹配失败信息的作用域摘要。
     *
     * @return 包含服务、子域和适配器声明的可读摘要
     */
    public String describe() {
        if (emptySelfTestScope) {
            return "selfTestEmpty=true";
        }
        List<String> subdomains = new ArrayList<>();
        subdomainPackages.forEach((service, packages) -> subdomains.addAll(packages));
        return "services=" + serviceRootPackages
                + ", subdomains=" + subdomains
                + ", infrastructureAdapters=" + infrastructureAdapterPackages
                + ", i18nAdapters=" + i18nAdapterPackages;
    }

    /**
     * 作用域构造器。所有列表保留声明顺序并去除重复项。
     */
    public static final class Builder {

        private final Set<String> services = new LinkedHashSet<>();
        private final Map<String, Set<String>> subdomains = new LinkedHashMap<>();
        private final Set<String> infrastructureAdapters = new LinkedHashSet<>();
        private final Set<String> i18nAdapters = new LinkedHashSet<>();

        private Builder() {
        }

        /**
         * 声明业务服务根包，例如 {@code com.snail.erp.purchase}。
         *
         * @param serviceRootPackages 服务根包，不得为空或重叠
         * @return 当前构造器
         */
        public Builder services(String... serviceRootPackages) {
            requireArguments(serviceRootPackages, "serviceRootPackages");
            for (String serviceRootPackage : serviceRootPackages) {
                String root = requirePackage(serviceRootPackage, "serviceRootPackage");
                rejectReservedServiceRoot(root);
                services.add(root);
            }
            return this;
        }

        /**
         * 为服务声明多子域根包。子域根包是完整包名，例如 {@code com.snail.erp.wms.wms}。
         *
         * @param serviceRootPackage 所属服务根包，不存在时会同时加入服务声明
         * @param subdomainRootPackages 子域根包，必须位于服务根包之下
         * @return 当前构造器
         */
        public Builder subdomains(String serviceRootPackage, String... subdomainRootPackages) {
            requireArguments(subdomainRootPackages, "subdomainRootPackages");
            String root = requirePackage(serviceRootPackage, "serviceRootPackage");
            rejectReservedServiceRoot(root);
            services.add(root);
            Set<String> packages = subdomains.computeIfAbsent(root, ignored -> new LinkedHashSet<>());
            for (String subdomainRootPackage : subdomainRootPackages) {
                String subdomain = requirePackage(subdomainRootPackage, "subdomainRootPackage");
                if (!PackageNames.isStrictSubpackage(subdomain, root)) {
                    throw new IllegalArgumentException(
                            "子域根包必须位于服务根包 " + root + " 之下: " + subdomain);
                }
                rejectReservedSubdomain(root, subdomain);
                packages.add(subdomain);
            }
            return this;
        }

        /**
         * 声明允许直接引用 Nacos、RocketMQ、RabbitMQ、APISIX 等可选基础设施客户端的适配命名空间。
         *
         * @param adapterPackages 适配器包名，必须是已声明服务或子域 {@code infrastructure} 下的具体命名空间
         * @return 当前构造器
         */
        public Builder infrastructureAdapters(String... adapterPackages) {
            requireArguments(adapterPackages, "adapterPackages");
            for (String adapterPackage : adapterPackages) {
                String adapter = requirePackage(adapterPackage, "adapterPackage");
                infrastructureAdapters.add(adapter);
            }
            return this;
        }

        /**
         * 声明允许直接使用 Spring/JDK 消息解析入口的国际化适配命名空间。
         *
         * @param adapterPackages 国际化适配器包名，必须是已声明服务或子域 {@code infrastructure} 下的具体命名空间
         * @return 当前构造器
         */
        public Builder i18nAdapters(String... adapterPackages) {
            requireArguments(adapterPackages, "adapterPackages");
            for (String adapterPackage : adapterPackages) {
                String adapter = requirePackage(adapterPackage, "adapterPackage");
                i18nAdapters.add(adapter);
            }
            return this;
        }

        /**
         * 校验并生成不可变作用域。
         *
         * @return 作用域
         * @throws IllegalArgumentException 服务未声明、根包重叠或适配命名空间过宽时
         */
        public ArchitectureScope build() {
            if (services.isEmpty()) {
                throw new IllegalArgumentException(
                        "ArchitectureScope 至少需要声明一个业务服务根包；规则自测请显式使用 emptyForRuleSelfTest()");
            }
            List<String> roots = List.copyOf(services);
            for (int i = 0; i < roots.size(); i++) {
                for (int j = i + 1; j < roots.size(); j++) {
                    String left = roots.get(i);
                    String right = roots.get(j);
                    if (PackageNames.isSameOrSubpackage(left, right)
                            || PackageNames.isSameOrSubpackage(right, left)) {
                        throw new IllegalArgumentException("服务根包不得重叠: " + left + " 与 " + right);
                    }
                }
            }

            Map<String, List<String>> declaredSubdomains = new LinkedHashMap<>();
            List<String> allSubdomains = new ArrayList<>();
            for (Map.Entry<String, Set<String>> entry : subdomains.entrySet()) {
                for (String subdomain : entry.getValue()) {
                    for (String existing : allSubdomains) {
                        if (PackageNames.isSameOrSubpackage(subdomain, existing)
                                || PackageNames.isSameOrSubpackage(existing, subdomain)) {
                            throw new IllegalArgumentException("子域根包不得重叠: " + existing + " 与 " + subdomain);
                        }
                    }
                    allSubdomains.add(subdomain);
                }
                declaredSubdomains.put(entry.getKey(), List.copyOf(entry.getValue()));
            }

            validateAdapters(roots, allSubdomains, infrastructureAdapters, "基础设施适配器");
            validateAdapters(roots, allSubdomains, i18nAdapters, "国际化适配器");
            for (String infrastructureAdapter : infrastructureAdapters) {
                for (String i18nAdapter : i18nAdapters) {
                    if (PackageNames.isSameOrSubpackage(infrastructureAdapter, i18nAdapter)
                            || PackageNames.isSameOrSubpackage(i18nAdapter, infrastructureAdapter)) {
                        throw new IllegalArgumentException(
                                "基础设施适配器与国际化适配器命名空间不得重叠: "
                                        + infrastructureAdapter + " 与 " + i18nAdapter);
                    }
                }
            }
            return new ArchitectureScope(roots, declaredSubdomains,
                    List.copyOf(infrastructureAdapters), List.copyOf(i18nAdapters), false);
        }

        private static void rejectReservedServiceRoot(String root) {
            if (root.endsWith(".api") || root.endsWith(".starter")) {
                throw new IllegalArgumentException("服务根包不能是 api 或 starter 模块包: " + root);
            }
        }

        private static void rejectReservedSubdomain(String serviceRoot, String subdomain) {
            if (PackageNames.isSameOrSubpackage(subdomain, serviceRoot + ".api")
                    || PackageNames.isSameOrSubpackage(subdomain, serviceRoot + ".starter")) {
                throw new IllegalArgumentException("子域根包不能位于 api 或 starter 模块包: " + subdomain);
            }
        }

        private static void validateAdapters(List<String> serviceRoots, List<String> subdomains,
                                             Set<String> adapters, String kind) {
            List<String> owners = new ArrayList<>(serviceRoots);
            owners.addAll(subdomains);
            for (String adapter : adapters) {
                for (String serviceRoot : serviceRoots) {
                    if (PackageNames.isSameOrSubpackage(serviceRoot, adapter)) {
                        throw new IllegalArgumentException(
                                kind + "命名空间不得等于或覆盖服务根包 " + serviceRoot + ": " + adapter);
                    }
                }
                int matchedOwners = 0;
                for (String owner : owners) {
                    String infrastructureBase = owner + ".infrastructure";
                    if (PackageNames.isSameOrSubpackage(adapter, infrastructureBase)) {
                        if (adapter.equals(infrastructureBase)) {
                            throw new IllegalArgumentException(
                                    kind + "不能声明整个 infrastructure 基础层，只能声明具体适配器命名空间: " + adapter);
                        }
                        matchedOwners++;
                    }
                }
                if (matchedOwners == 0) {
                    throw new IllegalArgumentException(
                            kind + "只能声明在已声明服务或子域的 infrastructure 下的具体适配器命名空间: " + adapter);
                }
                if (matchedOwners > 1) {
                    throw new IllegalArgumentException(
                            kind + "命名空间只能归属于一个服务或子域，不得跨域重叠: " + adapter);
                }
            }
        }

        private static String requirePackage(String value, String name) {
            if (value == null || !PACKAGE_NAME.matcher(value).matches()) {
                throw new IllegalArgumentException(name + " 必须是合法 Java 包名: " + value);
            }
            return value;
        }

        private static void requireArguments(String[] values, String name) {
            if (values == null || values.length == 0) {
                throw new IllegalArgumentException(name + " 不得为空");
            }
        }
    }
}
