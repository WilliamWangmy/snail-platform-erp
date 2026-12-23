package com.snail.platform.framework.security.data;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 结构化数据权限范围。
 *
 * <p>范围必须以结构化类型表达；禁止在提供者实现中返回 SQL 片段、布尔
 * 表达式、表名或 ORM 对象。集合类范围必须携带非空、去重且已校验的 ID 集合。
 * 业务可在本契约下扩展新的结构化实现，但不得改变失败关闭语义。</p>
 */
public interface DataPermissionScope {

    /** 全部数据（仅限当前租户内）；只能由提供者显式返回，不能作为缺省值。 */
    record All() implements DataPermissionScope {
    }

    /** 仅本人数据。 */
    record Self() implements DataPermissionScope {
    }

    /** 本部门数据。 */
    record Department(long departmentId) implements DataPermissionScope {

        public Department {
            if (departmentId <= 0) {
                throw new IllegalArgumentException("departmentId must be positive");
            }
        }
    }

    /** 本部门及子部门数据。 */
    record DepartmentWithChildren(long departmentId) implements DataPermissionScope {

        public DepartmentWithChildren {
            if (departmentId <= 0) {
                throw new IllegalArgumentException("departmentId must be positive");
            }
        }
    }

    /** 指定组织集合数据；集合必须非空、去重且均为正整数。 */
    record Organizations(Set<Long> organizationIds) implements DataPermissionScope {

        public Organizations {
            organizationIds = requirePositiveDistinct(organizationIds, "organizationIds");
        }
    }

    /** 指定客户集合数据；集合必须非空、去重且均为正整数。 */
    record Customers(Set<Long> customerIds) implements DataPermissionScope {

        public Customers {
            customerIds = requirePositiveDistinct(customerIds, "customerIds");
        }
    }

    /**
     * 校验 ID 集合非空、去重且均为正整数。
     *
     * @param ids 待校验集合
     * @param name 字段名
     * @return 规整后的集合
     */
    private static Set<Long> requirePositiveDistinct(Set<Long> ids, String name) {
        if (ids == null || ids.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be empty");
        }
        Set<Long> normalized = new LinkedHashSet<>();
        for (Long id : ids) {
            if (id == null || id <= 0) {
                throw new IllegalArgumentException(name + " must contain positive values");
            }
            if (!normalized.add(id)) {
                throw new IllegalArgumentException(name + " must not contain duplicates");
            }
        }
        return normalized;
    }
}
