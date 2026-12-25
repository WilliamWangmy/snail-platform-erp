package com.snail.platform.framework.archunit;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 将不可变作用域转换为规则使用的类选择与归属判断。
 */
final class RuleScopes {

    private RuleScopes() {
    }

    static DescribedPredicate<JavaClass> apiClasses(ArchitectureScope scope) {
        return DescribedPredicate.describe("classes in declared service api roots", javaClass -> {
            String packageName = javaClass.getPackageName();
            return apiRoots(scope).stream().anyMatch(root -> PackageNames.isSameOrSubpackage(packageName, root));
        });
    }

    static DescribedPredicate<JavaClass> coreClasses(ArchitectureScope scope) {
        return DescribedPredicate.describe("non-starter service core classes", javaClass -> {
            String serviceRoot = serviceRootOf(scope, javaClass);
            if (serviceRoot == null) {
                return false;
            }
            String packageName = javaClass.getPackageName();
            return !isApiPackage(scope, packageName)
                    && !PackageNames.isSameOrSubpackage(packageName, serviceRoot + ".starter");
        });
    }

    static DescribedPredicate<JavaClass> serviceClasses(ArchitectureScope scope) {
        return DescribedPredicate.describe("classes in declared business services",
                javaClass -> serviceRootOf(scope, javaClass) != null);
    }

    static DescribedPredicate<JavaClass> controllers(ArchitectureScope scope) {
        return DescribedPredicate.describe("Spring controllers in declared business services",
                javaClass -> serviceRootOf(scope, javaClass) != null && RuleConditions.isController(javaClass));
    }

    static DescribedPredicate<JavaClass> subdomainClasses(ArchitectureScope scope) {
        return DescribedPredicate.describe("classes in declared subdomain roots",
                javaClass -> subdomainOf(scope, javaClass) != null);
    }

    static DescribedPredicate<JavaClass> businessCoreAndApiOutsideInfraAdapters(ArchitectureScope scope) {
        return DescribedPredicate.describe("business api/core classes outside declared infrastructure adapters",
                javaClass -> {
                    String serviceRoot = serviceRootOf(scope, javaClass);
                    if (serviceRoot == null) {
                        return false;
                    }
                    String packageName = javaClass.getPackageName();
                    if (PackageNames.isSameOrSubpackage(packageName, serviceRoot + ".starter")) {
                        return false;
                    }
                    return !PackageNames.isInAny(packageName, scope.infrastructureAdapterPackages());
                });
    }

    static DescribedPredicate<JavaClass> businessClassesOutsideI18nAdapters(ArchitectureScope scope) {
        return DescribedPredicate.describe("business classes outside declared i18n adapters",
                javaClass -> serviceRootOf(scope, javaClass) != null
                        && !PackageNames.isInAny(javaClass.getPackageName(), scope.i18nAdapterPackages()));
    }

    static DescribedPredicate<JavaClass> platformClasses() {
        return DescribedPredicate.describe("classes under com.snail", javaClass -> {
            String packageName = javaClass.getPackageName();
            return packageName.equals("com.snail") || PackageNames.isStrictSubpackage(packageName, "com.snail");
        });
    }

    static String serviceRootOf(ArchitectureScope scope, JavaClass javaClass) {
        return serviceRootOf(scope, javaClass.getPackageName());
    }

    static String serviceRootOf(ArchitectureScope scope, String packageName) {
        for (String serviceRoot : scope.serviceRootPackages()) {
            if (PackageNames.isSameOrSubpackage(packageName, serviceRoot)) {
                return serviceRoot;
            }
        }
        return null;
    }

    static List<String> apiRoots(ArchitectureScope scope) {
        List<String> roots = new ArrayList<>();
        for (String serviceRoot : scope.serviceRootPackages()) {
            roots.add(serviceRoot + ".api");
        }
        for (String subdomain : allSubdomains(scope)) {
            roots.add(subdomain + ".api");
        }
        return roots;
    }

    static boolean isApiPackage(ArchitectureScope scope, String packageName) {
        return apiRoots(scope).stream().anyMatch(root -> PackageNames.isSameOrSubpackage(packageName, root));
    }

    static boolean isInSubdomainInfrastructureOrDomain(ArchitectureScope scope, String serviceRoot,
                                                       String packageName) {
        if (PackageNames.isInLayer(packageName, serviceRoot, "domain")
                || PackageNames.isInLayer(packageName, serviceRoot, "infrastructure")) {
            return true;
        }
        List<String> subdomains = scope.subdomainPackages().getOrDefault(serviceRoot, List.of());
        for (String subdomain : subdomains) {
            if (PackageNames.isInLayer(packageName, subdomain, "domain")
                    || PackageNames.isInLayer(packageName, subdomain, "infrastructure")) {
                return true;
            }
        }
        return false;
    }

    static String subdomainOf(ArchitectureScope scope, JavaClass javaClass) {
        String packageName = javaClass.getPackageName();
        for (String subdomain : allSubdomains(scope)) {
            if (PackageNames.isSameOrSubpackage(packageName, subdomain)) {
                return subdomain;
            }
        }
        return null;
    }

    static List<String> siblingSubdomains(ArchitectureScope scope, String originSubdomain) {
        for (Map.Entry<String, List<String>> entry : scope.subdomainPackages().entrySet()) {
            if (entry.getValue().contains(originSubdomain)) {
                return entry.getValue();
            }
        }
        return List.of();
    }

    static List<String> allSubdomains(ArchitectureScope scope) {
        List<String> subdomains = new ArrayList<>();
        scope.subdomainPackages().values().forEach(subdomains::addAll);
        return subdomains;
    }
}
