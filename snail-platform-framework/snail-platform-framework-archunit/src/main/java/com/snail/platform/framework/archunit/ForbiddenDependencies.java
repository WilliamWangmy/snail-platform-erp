package com.snail.platform.framework.archunit;

import com.tngtech.archunit.core.domain.JavaClass;

import java.util.List;
import java.util.Set;

/**
 * 架构规则集中维护的禁用依赖清单与目标类型判定。
 */
final class ForbiddenDependencies {

    static final List<String> OPTIONAL_INFRASTRUCTURE = List.of(
            "com.alibaba.nacos",
            "com.alibaba.cloud.nacos",
            "org.apache.rocketmq",
            "org.apache.rocketmq.spring",
            "com.rabbitmq",
            "org.springframework.amqp",
            "org.apache.apisix",
            "com.apisix");

    private static final List<String> PERSISTENCE_OR_WEB = List.of(
            "org.apache.ibatis",
            "org.mybatis",
            "com.baomidou.mybatisplus",
            "org.springframework.jdbc",
            "org.springframework.data",
            "org.springframework.dao",
            "org.springframework.orm",
            "jakarta.persistence",
            "javax.persistence",
            "org.hibernate",
            "org.jooq",
            "org.flywaydb",
            "com.zaxxer.hikari",
            "jakarta.servlet",
            "javax.servlet",
            "org.springframework.web.servlet",
            "org.springframework.web.method",
            "org.springframework.web.context",
            "org.springframework.web.filter",
            "org.springframework.web.reactive",
            "org.springframework.web.server");

    private static final List<String> API_PERSISTENCE_SUFFIXES = List.of(
            "Mapper", "Repository", "Dao", "Entity");

    private static final List<String> DATA_ACCESS_SUFFIXES = List.of(
            "Mapper", "Repository", "Dao", "DataAccess", "DataSource", "JdbcTemplate",
            "TransactionManager", "EntityManager", "SqlSession", "Flyway", "Entity");

    private static final List<String> SERVICE_DATA_ACCESS_PACKAGE_SEGMENTS = List.of(
            "mapper", "mappers", "repository", "repositories", "dao",
            "persistence", "jdbc", "datasource", "transaction", "flyway");

    private static final Set<String> DIRECT_MESSAGE_ENTRY_POINTS = Set.of(
            "java.util.ResourceBundle",
            "org.springframework.context.MessageSource",
            "org.springframework.context.HierarchicalMessageSource",
            "org.springframework.context.support.MessageSourceAccessor",
            "org.springframework.context.support.MessageSourceSupport",
            "org.springframework.context.support.AbstractMessageSource",
            "org.springframework.context.support.ResourceBundleMessageSource",
            "org.springframework.context.support.ReloadableResourceBundleMessageSource",
            "org.springframework.context.support.StaticMessageSource");

    private ForbiddenDependencies() {
    }

    static boolean isOptionalInfrastructure(JavaClass target) {
        return PackageNames.isInAny(target.getPackageName(), OPTIONAL_INFRASTRUCTURE);
    }

    static boolean isApiImplementationLeak(ArchitectureScope scope, JavaClass target) {
        String packageName = target.getPackageName();
        for (String serviceRoot : scope.serviceRootPackages()) {
            if (PackageNames.isSameOrSubpackage(packageName, serviceRoot)
                    && !RuleScopes.isApiPackage(scope, packageName)) {
                return true;
            }
        }
        return false;
    }

    static boolean isApiPersistenceOrWeb(JavaClass target) {
        String packageName = target.getPackageName();
        if (PackageNames.isInAny(packageName, PERSISTENCE_OR_WEB)) {
            return true;
        }
        if (PackageNames.isSameOrSubpackage(packageName, "org.springframework.transaction")
                && !PackageNames.isSameOrSubpackage(packageName, "org.springframework.transaction.annotation")) {
            return true;
        }
        String simpleName = target.getSimpleName();
        for (String suffix : API_PERSISTENCE_SUFFIXES) {
            if (simpleName.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    static boolean isForeignServiceInternal(ArchitectureScope scope, String originServiceRoot, JavaClass target) {
        for (String serviceRoot : scope.serviceRootPackages()) {
            if (serviceRoot.equals(originServiceRoot)) {
                continue;
            }
            String packageName = target.getPackageName();
            if (PackageNames.isSameOrSubpackage(packageName, serviceRoot)
                    && !RuleScopes.isApiPackage(scope, packageName)) {
                return true;
            }
        }
        return false;
    }

    static boolean isControllerForbiddenTarget(ArchitectureScope scope, String controllerServiceRoot,
                                               JavaClass target) {
        String packageName = target.getPackageName();
        if (RuleScopes.isInSubdomainInfrastructureOrDomain(scope, controllerServiceRoot, packageName)) {
            return true;
        }
        if (looksLikeMapperOrRepositoryType(target)) {
            return true;
        }
        return PackageNames.containsSegment(packageName, "mapper")
                || PackageNames.containsSegment(packageName, "repository")
                || PackageNames.containsSegment(packageName, "repositories");
    }

    static boolean isForeignSubdomainInternal(String originSubdomain, List<String> siblingSubdomains, JavaClass target) {
        String packageName = target.getPackageName();
        for (String sibling : siblingSubdomains) {
            if (sibling.equals(originSubdomain)) {
                continue;
            }
            if (PackageNames.isSameOrSubpackage(packageName, sibling)
                    && !PackageNames.isSameOrSubpackage(packageName, sibling + ".api")) {
                return true;
            }
        }
        return false;
    }

    static boolean isForeignServiceDataAccess(ArchitectureScope scope, String originServiceRoot, JavaClass target) {
        for (String serviceRoot : scope.serviceRootPackages()) {
            if (serviceRoot.equals(originServiceRoot)) {
                continue;
            }
            String packageName = target.getPackageName();
            if (PackageNames.isSameOrSubpackage(packageName, serviceRoot)
                    && (looksLikeDataAccessType(target)
                    || hasServiceDataAccessPackage(packageName))) {
                return true;
            }
        }
        return false;
    }

    static boolean isDirectMessageEntryPoint(JavaClass target) {
        return DIRECT_MESSAGE_ENTRY_POINTS.contains(target.getName());
    }

    static boolean looksLikeDataAccessType(JavaClass target) {
        return hasAnySuffix(target.getSimpleName(), DATA_ACCESS_SUFFIXES);
    }

    private static boolean looksLikeMapperOrRepositoryType(JavaClass target) {
        String simpleName = target.getSimpleName();
        return simpleName.endsWith("Mapper")
                || simpleName.endsWith("Repository")
                || simpleName.endsWith("Dao");
    }

    private static boolean hasServiceDataAccessPackage(String packageName) {
        for (String segment : SERVICE_DATA_ACCESS_PACKAGE_SEGMENTS) {
            if (PackageNames.containsSegment(packageName, segment)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasAnySuffix(String value, List<String> suffixes) {
        for (String suffix : suffixes) {
            if (value.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }
}
