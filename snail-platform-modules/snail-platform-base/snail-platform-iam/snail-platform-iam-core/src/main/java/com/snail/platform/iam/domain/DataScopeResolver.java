package com.snail.platform.iam.domain;

import com.snail.platform.framework.security.data.DataPermissionDecision;
import com.snail.platform.framework.security.data.DataPermissionRequest;
import com.snail.platform.framework.security.data.DataPermissionScope;
import com.snail.platform.iam.api.enums.DataScopeType;
import com.snail.platform.iam.infrastructure.persistence.po.datarule.DataPermissionRulePo;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 数据范围裁决器：把命中的规则行转换为 framework-security 的结构化范围，失败关闭（详细设计 §6.7）。
 *
 * <p>本类不查库、不拼 SQL；输入为服务层已按优先级取出的最高优先级规则集合，
 * 输出为 {@link DataPermissionScope} 六种记录之一。</p>
 */
@Component
public class DataScopeResolver {

    /**
     * 将最高优先级规则集合裁决为结构化范围。
     *
     * <p>多条同优先级规则指向不同 scope_type 视为冲突，默认拒绝；
     * 集合类范围 scope_ids 为空或含非法值同样拒绝。</p>
     *
     * @param rules 最高优先级有效规则（可能多条，来自账号主体与角色主体的合并）
     * @param accountId 当前账号 ID，SELF 范围回填用
     * @return 允许时携带一个结构化范围；冲突或非法时返回拒绝
     */
    public DataPermissionDecision resolve(List<DataPermissionRulePo> rules, long accountId) {
        // 无命中规则：失败关闭
        if (rules == null || rules.isEmpty()) {
            return DataPermissionDecision.deny();
        }
        // 同优先级规则必须指向同一种范围类型，否则视为配置冲突
        DataScopeType type = null;
        for (DataPermissionRulePo rule : rules) {
            DataScopeType ruleType = DataScopeType.valueOf(rule.getScopeType());
            if (type != null && type != ruleType) {
                return DataPermissionDecision.deny();
            }
            type = ruleType;
        }
        return switch (type) {
            // 全部数据：仅限当前租户内，由调用方的租户行过滤保证边界
            case ALL -> DataPermissionDecision.allow(new DataPermissionScope.All());
            // 仅本人：以账号 ID 圈定
            case SELF -> DataPermissionDecision.allow(new DataPermissionScope.Self());
            // 本部门：取账号在组织快照中的部门 ID，取不到即拒绝
            case DEPARTMENT -> resolveDepartment(rules, accountId, false);
            // 本部门及子部门：由 materialized_path 前缀查询展开子树
            case DEPARTMENT_WITH_CHILDREN -> resolveDepartment(rules, accountId, true);
            // 集合类范围：scope_ids 必须非空、去重、全为正整数
            case ORGANIZATIONS -> resolveCollection(rules, DataPermissionScope.Organizations::new);
            case CUSTOMERS -> resolveCollection(rules, DataPermissionScope.Customers::new);
        };
    }

    /**
     * 部门类范围裁决：取规则命中的部门 ID；withChildren 时由服务层以 materialized_path 展开子树。
     *
     * @param rules 命中规则
     * @param accountId 当前账号 ID（预留，当前部门 ID 以规则 scope_ids[0] 为准）
     * @param withChildren 是否含子部门
     * @return 范围决策；规则未携带部门 ID 时拒绝
     */
    private DataPermissionDecision resolveDepartment(List<DataPermissionRulePo> rules, long accountId, boolean withChildren) {
        // 部门 ID 存于 scope_ids 首元素；缺失即配置非法，拒绝
        Long departmentId = firstScopeId(rules);
        if (departmentId == null) {
            return DataPermissionDecision.deny();
        }
        return withChildren
                ? DataPermissionDecision.allow(new DataPermissionScope.DepartmentWithChildren(departmentId))
                : DataPermissionDecision.allow(new DataPermissionScope.Department(departmentId));
    }

    /**
     * 集合类范围裁决：合并全部规则的 scope_ids，校验非空去重正整数后构造范围。
     *
     * @param rules 命中规则
     * @param factory 集合范围构造器（Organizations / Customers）
     * @return 范围决策；空集或含非法值时拒绝
     */
    private DataPermissionDecision resolveCollection(List<DataPermissionRulePo> rules,
                                                     java.util.function.Function<Set<Long>, DataPermissionScope> factory) {
        Set<Long> ids = new LinkedHashSet<>();
        for (DataPermissionRulePo rule : rules) {
            List<Long> scopeIds = rule.getScopeIdsAsList();
            if (scopeIds == null) {
                return DataPermissionDecision.deny();
            }
            for (Long id : scopeIds) {
                // 集合元素必须为正整数，非法值整体拒绝而非剔除
                if (id == null || id <= 0) {
                    return DataPermissionDecision.deny();
                }
                ids.add(id);
            }
        }
        if (ids.isEmpty()) {
            return DataPermissionDecision.deny();
        }
        return DataPermissionDecision.allow(factory.apply(new LinkedHashSet<>(ids)));
    }

    /**
     * 取规则集合中第一个非空 scope_ids 的首元素，作为部门类范围的部门 ID。
     *
     * @param rules 命中规则
     * @return 部门 ID；全部为空时返回 null
     */
    private Long firstScopeId(List<DataPermissionRulePo> rules) {
        List<Long> ids = new ArrayList<>();
        for (DataPermissionRulePo rule : rules) {
            List<Long> scopeIds = rule.getScopeIdsAsList();
            if (scopeIds != null && !scopeIds.isEmpty()) {
                return scopeIds.get(0);
            }
        }
        return ids.isEmpty() ? null : ids.get(0);
    }
}
