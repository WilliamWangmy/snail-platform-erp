package com.snail.platform.framework.archunit;

import java.util.Collection;

/**
 * 包边界判断的包内工具，避免前缀匹配把 {@code api2} 误判为 {@code api}。
 */
final class PackageNames {

    private PackageNames() {
    }

    static boolean isSameOrSubpackage(String packageName, String root) {
        return packageName.equals(root) || packageName.startsWith(root + ".");
    }

    static boolean isStrictSubpackage(String packageName, String root) {
        return packageName.startsWith(root + ".");
    }

    static boolean isInAny(String packageName, Collection<String> roots) {
        for (String root : roots) {
            if (isSameOrSubpackage(packageName, root)) {
                return true;
            }
        }
        return false;
    }

    static boolean isInLayer(String packageName, String serviceRoot, String layer) {
        return isSameOrSubpackage(packageName, serviceRoot + "." + layer);
    }

    static boolean containsSegment(String packageName, String segment) {
        for (String part : packageName.split("\\.")) {
            if (part.equals(segment)) {
                return true;
            }
        }
        return false;
    }
}
