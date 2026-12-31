package com.snail.platform.hrm.application.common;

import com.snail.platform.hrm.api.enums.common.NameResourceType;
import com.snail.platform.hrm.application.domain.I18nNameData;
import com.snail.platform.hrm.application.domain.OrganizationData;
import com.snail.platform.hrm.application.domain.PositionData;
import com.snail.platform.hrm.application.repository.I18nNameRepository;
import com.snail.platform.hrm.application.repository.OrganizationRepository;
import com.snail.platform.hrm.application.repository.PositionRepository;
import com.snail.platform.hrm.domain.organization.OrganizationTreePolicy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 名称与组织/岗位批量装配组件：按集合批量读取并解析显示名，避免列表页 N+1 回表。
 */
@Component
public class HrmNameAssembler {

    /** 组织主数据仓库。 */
    private final OrganizationRepository organizations;
    /** 岗位主数据仓库。 */
    private final PositionRepository positions;
    /** 多语言名称仓库。 */
    private final I18nNameRepository i18nNames;

    /**
     * 创建装配组件。
     *
     * @param organizations 组织主数据仓库
     * @param positions 岗位主数据仓库
     * @param i18nNames 多语言名称仓库
     */
    public HrmNameAssembler(OrganizationRepository organizations, PositionRepository positions,
                            I18nNameRepository i18nNames) {
        this.organizations = organizations;
        this.positions = positions;
        this.i18nNames = i18nNames;
    }

    /**
     * 批量读取组织主数据。
     *
     * @param tenantId 租户 ID
     * @param ids 组织 ID 集合
     * @return 按 ID 索引的组织映射
     */
    public Map<Long, OrganizationData> loadOrganizations(long tenantId, Collection<Long> ids) {
        Map<Long, OrganizationData> result = new LinkedHashMap<>();
        List<Long> distinct = distinctIds(ids);
        if (distinct.isEmpty()) {
            return result;
        }
        for (OrganizationData organization : organizations.findByIds(tenantId, distinct)) {
            result.put(organization.getId(), organization);
        }
        return result;
    }

    /**
     * 批量读取岗位主数据。
     *
     * @param tenantId 租户 ID
     * @param ids 岗位 ID 集合
     * @return 按 ID 索引的岗位映射
     */
    public Map<Long, PositionData> loadPositions(long tenantId, Collection<Long> ids) {
        Map<Long, PositionData> result = new LinkedHashMap<>();
        List<Long> distinct = distinctIds(ids);
        if (distinct.isEmpty()) {
            return result;
        }
        for (PositionData position : positions.findByIds(tenantId, distinct)) {
            result.put(position.getId(), position);
        }
        return result;
    }

    /**
     * 批量读取资源已维护的 locale→name 映射。
     *
     * @param tenantId 租户 ID
     * @param resourceType 资源类型
     * @param ids 资源 ID 集合
     * @return 按资源 ID 索引的名称映射
     */
    public Map<Long, Map<String, String>> loadNames(long tenantId, NameResourceType resourceType,
                                                    Collection<Long> ids) {
        Map<Long, Map<String, String>> result = new LinkedHashMap<>();
        List<Long> distinct = distinctIds(ids);
        if (distinct.isEmpty()) {
            return result;
        }
        List<I18nNameData> rows = i18nNames.findByResources(tenantId, resourceType.name(), distinct);
        for (I18nNameData row : rows) {
            result.computeIfAbsent(row.getResourceId(), key -> new LinkedHashMap<>())
                    .put(row.getLocale(), row.getName());
        }
        return result;
    }

    /**
     * 读取单个资源名称映射；不存在时返回空映射。
     *
     * @param tenantId 租户 ID
     * @param resourceType 资源类型
     * @param id 资源 ID
     * @return locale→name 映射
     */
    public Map<String, String> loadSingleNames(long tenantId, NameResourceType resourceType, long id) {
        Map<String, String> names = new LinkedHashMap<>();
        for (I18nNameData row : i18nNames.findByResource(tenantId, resourceType.name(), id)) {
            names.put(row.getLocale(), row.getName());
        }
        return names;
    }

    /**
     * 批量解析组织显示名称（请求语言 → 默认语言 → 编码兜底）。
     *
     * @param tenantId 租户 ID
     * @param ids 组织 ID 集合
     * @param locale 请求 Locale
     * @param defaultLocale 默认回退 Locale
     * @return 按组织 ID 索引的显示名
     */
    public Map<Long, String> resolveOrgDisplayNames(long tenantId, Collection<Long> ids, Locale locale,
                                                    Locale defaultLocale) {
        Map<Long, OrganizationData> orgs = loadOrganizations(tenantId, ids);
        Map<Long, Map<String, String>> names = loadNames(tenantId, NameResourceType.ORGANIZATION, ids);
        Map<Long, String> result = new LinkedHashMap<>();
        for (Long id : orgs.keySet()) {
            OrganizationData org = orgs.get(id);
            result.put(id, OrganizationTreePolicy.resolveDisplayName(
                    names.get(id), locale, defaultLocale, org.getCode()));
        }
        return result;
    }

    /**
     * 批量解析岗位显示名称（请求语言 → 默认语言 → 编码兜底）。
     *
     * @param tenantId 租户 ID
     * @param ids 岗位 ID 集合
     * @param locale 请求 Locale
     * @param defaultLocale 默认回退 Locale
     * @return 按岗位 ID 索引的显示名
     */
    public Map<Long, String> resolvePositionDisplayNames(long tenantId, Collection<Long> ids, Locale locale,
                                                         Locale defaultLocale) {
        Map<Long, PositionData> positionMap = loadPositions(tenantId, ids);
        Map<Long, Map<String, String>> names = loadNames(tenantId, NameResourceType.POSITION, ids);
        Map<Long, String> result = new LinkedHashMap<>();
        for (Long id : positionMap.keySet()) {
            PositionData position = positionMap.get(id);
            result.put(id, OrganizationTreePolicy.resolveDisplayName(
                    names.get(id), locale, defaultLocale, position.getCode()));
        }
        return result;
    }

    /**
     * 去空去重保持顺序，供 SQL IN 查询使用。
     *
     * @param ids 原始 ID 集合
     * @return 非空不重复 ID 列表
     */
    public static List<Long> distinctIds(Collection<Long> ids) {
        List<Long> result = new ArrayList<>();
        if (ids == null) {
            return result;
        }
        for (Long id : new java.util.LinkedHashSet<>(ids)) {
            if (id != null) {
                result.add(id);
            }
        }
        return result;
    }
}
