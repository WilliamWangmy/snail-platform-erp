package com.snail.platform.hrm.application.datascope;

import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.data.DataPermissionDecision;
import com.snail.platform.framework.security.data.DataPermissionRequest;
import com.snail.platform.framework.security.data.DataPermissionScope;
import com.snail.platform.framework.security.data.DataPermissionService;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.hrm.application.domain.OrganizationData;
import com.snail.platform.hrm.application.repository.OrganizationRepository;
import com.snail.platform.hrm.domain.organization.OrganizationTreePolicy;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * HRM 员工查询的数据范围解析：把 IAM 数据权限决策的结构化范围映射为组织 ID 过滤集。
 *
 * <p>语义约定（G-IAM-04 / G-HRM-04）：
 * <ul>
 *   <li>安全设施或数据权限服务缺失、或当前请求无可信主体（未认证内部调用）→ 不受管，保持既有查询行为；</li>
 *   <li>业务域（hrm.employee）未配置任何数据权限规则 → 不受管，保持既有查询行为（灰度放开）；</li>
 *   <li>已受管且决策拒绝 → 空集失败关闭，查询层返回空结果而非放大；</li>
 *   <li>结构化范围映射：ALL → 不受管；DEPARTMENT → 部门 ID；DEPARTMENT_WITH_CHILDREN →
 *       用 HRM 自有组织树展开子树；ORGANIZATIONS → 集合直取；</li>
 *   <li>SELF（账号主体无法在 HRM 侧解析为员工）与 CUSTOMERS（不适用于员工域）→ 忽略不放大，
 *       仅剩不可解析范围时按空集失败关闭。</li>
 * </ul></p>
 */
@Component
public class HrmDataScopeResolver {

    /** 员工查询受管资源契约编码。 */
    public static final String EMPLOYEE_RESOURCE = "hrm.employee";
    /** 读动作契约编码。 */
    public static final String ACTION_LIST = "list";

    /** 安全日志，仅记录受控标识。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(HrmDataScopeResolver.class);

    /** 数据权限服务提供者（框架安全组件，可能缺席于裁剪上下文）。 */
    private final ObjectProvider<DataPermissionService> permissions;
    /** 安全上下文门面提供者。 */
    private final ObjectProvider<SecurityContextFacade> security;
    /** 组织主数据仓库，部门子树展开用。 */
    private final OrganizationRepository organizations;

    /**
     * 创建解析组件。
     *
     * @param permissions 数据权限服务提供者
     * @param security 安全上下文门面提供者
     * @param organizations 组织主数据仓库
     */
    public HrmDataScopeResolver(ObjectProvider<DataPermissionService> permissions,
                                ObjectProvider<SecurityContextFacade> security,
                                OrganizationRepository organizations) {
        this.permissions = permissions;
        this.security = security;
        this.organizations = organizations;
    }

    /**
     * 解析结果：不受管（unrestricted=true）或受管时必须命中的组织 ID 集合。
     *
     * @param unrestricted 是否不受数据范围限制
     * @param orgIds 允许的组织 ID 集合；无限制时为空集语义忽略，受管但空集表示失败关闭
     */
    public record OrgScope(boolean unrestricted, Set<Long> orgIds) {

        /**
         * 不受管范围：保持既有查询行为。
         *
         * @return 不受管范围
         */
        public static OrgScope all() {
            return new OrgScope(true, Set.of());
        }

        /**
         * 失败关闭范围：无任何可命中组织。
         *
         * @return 空集合受限范围
         */
        public static OrgScope none() {
            return new OrgScope(false, Set.of());
        }

        /**
         * 受限范围：仅允许命中给定组织集合。
         *
         * @param orgIds 允许的组织 ID 集合
         * @return 受限范围
         */
        public static OrgScope of(Set<Long> orgIds) {
            return new OrgScope(false, Set.copyOf(orgIds));
        }
    }

    /**
     * 解析当前请求对员工查询的数据范围。
     *
     * @param tenantId 当前租户 ID
     * @return 组织范围
     */
    public OrgScope resolveEmployeeScope(long tenantId) {
        DataPermissionService service = permissions.getIfAvailable();
        SecurityContextFacade facade = security.getIfAvailable();
        if (service == null || facade == null) {
            // 裁剪上下文未装载安全设施（如切片测试），不启用数据范围
            return OrgScope.all();
        }
        PlatformPrincipal principal = facade.currentPrincipal().orElse(null);
        if (principal == null || principal.legalEntityId() == null || principal.legalEntityId() <= 0) {
            // 无可信主体或非法人主体（如系统内部调用）不经过本查询层的数据范围管辖
            return OrgScope.all();
        }
        DataPermissionRequest request = new DataPermissionRequest(
                principal, tenantId, principal.legalEntityId(), EMPLOYEE_RESOURCE, ACTION_LIST);
        if (!service.governed(request)) {
            // 该业务域尚未配置数据权限规则：保持既有行为，避免规则上线前全量空页
            return OrgScope.all();
        }
        DataPermissionDecision decision = service.evaluate(request);
        if (!decision.allowed()) {
            LOGGER.warn("hrm employee query denied by data permission, accountId={}", principal.userId());
            return OrgScope.none();
        }
        Set<Long> allowed = new LinkedHashSet<>();
        for (DataPermissionScope scope : decision.scopes()) {
            if (scope instanceof DataPermissionScope.All) {
                return OrgScope.all();
            }
            if (scope instanceof DataPermissionScope.Department department) {
                allowed.add(department.departmentId());
            } else if (scope instanceof DataPermissionScope.DepartmentWithChildren department) {
                allowed.addAll(expandSubtree(tenantId, department.departmentId()));
            } else if (scope instanceof DataPermissionScope.Organizations orgs) {
                allowed.addAll(orgs.organizationIds());
            }
            // SELF 无法在 HRM 侧把账号解析为员工、CUSTOMERS 不适用于员工域：忽略不放大
        }
        if (allowed.isEmpty()) {
            LOGGER.warn("hrm employee query has no resolvable org scope, accountId={}", principal.userId());
            return OrgScope.none();
        }
        return OrgScope.of(allowed);
    }

    /**
     * 用 HRM 自有组织树展开部门及全部后代组织 ID。
     *
     * @param tenantId 租户 ID
     * @param rootOrgId 部门根组织 ID
     * @return 子树组织 ID 集合；根不存在时为空集
     */
    private Set<Long> expandSubtree(long tenantId, long rootOrgId) {
        List<OrganizationData> all = organizations.findAll(tenantId);
        java.util.Map<Long, Long> parentById = new java.util.HashMap<>();
        for (OrganizationData org : all) {
            parentById.put(org.getId(), org.getParentId());
        }
        return new LinkedHashSet<>(OrganizationTreePolicy.collectSubtree(rootOrgId, parentById));
    }
}
