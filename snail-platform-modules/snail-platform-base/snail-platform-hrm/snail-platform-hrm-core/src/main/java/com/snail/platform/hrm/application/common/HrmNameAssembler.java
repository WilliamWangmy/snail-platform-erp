package com.snail.platform.hrm.application.common;

import com.snail.platform.hrm.api.enums.common.NameResourceType;
import com.snail.platform.hrm.domain.organization.OrganizationTreePolicy;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistence;
import com.snail.platform.hrm.infrastructure.persistence.mapper.common.I18nNameMapper;
import com.snail.platform.hrm.infrastructure.persistence.mapper.organization.OrganizationMapper;
import com.snail.platform.hrm.infrastructure.persistence.mapper.position.PositionMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.common.I18nNamePo;
import com.snail.platform.hrm.infrastructure.persistence.po.organization.OrganizationPo;
import com.snail.platform.hrm.infrastructure.persistence.po.position.PositionPo;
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

    /** HRM Mapper 获取入口。 */
    private final HrmPersistence persistence;

    /**
     * 创建装配组件。
     *
     * @param persistence HRM Mapper 获取入口
     */
    public HrmNameAssembler(HrmPersistence persistence) {
        this.persistence = persistence;
    }

    /**
     * 批量读取组织主数据。
     *
     * @param tenantId 租户 ID
     * @param ids 组织 ID 集合
     * @return 按 ID 索引的组织映射
     */
    public Map<Long, OrganizationPo> loadOrganizations(long tenantId, Collection<Long> ids) {
        Map<Long, OrganizationPo> result = new LinkedHashMap<>();
        List<Long> distinct = distinctIds(ids);
        if (distinct.isEmpty()) {
            return result;
        }
        for (OrganizationPo po : persistence.mapper(OrganizationMapper.class).selectCurrentByIds(tenantId, distinct)) {
            result.put(po.getId(), po);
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
    public Map<Long, PositionPo> loadPositions(long tenantId, Collection<Long> ids) {
        Map<Long, PositionPo> result = new LinkedHashMap<>();
        List<Long> distinct = distinctIds(ids);
        if (distinct.isEmpty()) {
            return result;
        }
        for (PositionPo po : persistence.mapper(PositionMapper.class).selectCurrentByIds(tenantId, distinct)) {
            result.put(po.getId(), po);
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
        List<I18nNamePo> rows = persistence.mapper(I18nNameMapper.class)
                .selectByResources(tenantId, resourceType.name(), distinct);
        for (I18nNamePo row : rows) {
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
        for (I18nNamePo row : persistence.mapper(I18nNameMapper.class)
                .selectByResource(tenantId, resourceType.name(), id)) {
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
        Map<Long, OrganizationPo> orgs = loadOrganizations(tenantId, ids);
        Map<Long, Map<String, String>> names = loadNames(tenantId, NameResourceType.ORGANIZATION, ids);
        Map<Long, String> result = new LinkedHashMap<>();
        for (Long id : orgs.keySet()) {
            OrganizationPo org = orgs.get(id);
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
        Map<Long, PositionPo> positions = loadPositions(tenantId, ids);
        Map<Long, Map<String, String>> names = loadNames(tenantId, NameResourceType.POSITION, ids);
        Map<Long, String> result = new LinkedHashMap<>();
        for (Long id : positions.keySet()) {
            PositionPo position = positions.get(id);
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
