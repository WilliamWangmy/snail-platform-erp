package com.snail.platform.hrm.application.position;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.query.PageQuery;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.data.mybatis.PageAssembler;
import com.snail.platform.hrm.api.dto.position.PositionCreateRequest;
import com.snail.platform.hrm.api.dto.position.PositionQuery;
import com.snail.platform.hrm.api.dto.position.PositionSummary;
import com.snail.platform.hrm.api.dto.position.PositionUpdateRequest;
import com.snail.platform.hrm.api.dto.position.PositionView;
import com.snail.platform.hrm.api.dto.common.VersionRequest;
import com.snail.platform.hrm.api.enums.common.EnableStatus;
import com.snail.platform.hrm.api.enums.common.NameResourceType;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import com.snail.platform.hrm.api.event.HrmEventTypes;
import com.snail.platform.hrm.api.event.position.PositionSnapshot;
import com.snail.platform.hrm.application.common.HrmNameAssembler;
import com.snail.platform.hrm.config.BusinessDateProvider;
import com.snail.platform.hrm.config.HrmAuditContext;
import com.snail.platform.hrm.config.HrmLocaleSupport;
import com.snail.platform.hrm.config.HrmTenantContext;
import com.snail.platform.hrm.config.HrmTransactions;
import com.snail.platform.hrm.domain.common.HrmInputPolicy;
import com.snail.platform.hrm.domain.organization.OrganizationTreePolicy;
import com.snail.platform.hrm.infrastructure.event.HrmEventPublisher;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistence;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistenceErrors;
import com.snail.platform.hrm.infrastructure.persistence.mapper.common.I18nNameMapper;
import com.snail.platform.hrm.infrastructure.persistence.mapper.organization.OrganizationMapper;
import com.snail.platform.hrm.infrastructure.persistence.mapper.position.PositionMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.common.I18nNamePo;
import com.snail.platform.hrm.infrastructure.persistence.po.organization.OrganizationPo;
import com.snail.platform.hrm.infrastructure.persistence.po.position.PositionPo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 岗位主数据应用服务：分页查询、详情、新建、名称/排序修改与启停用。
 */
@Service
public class PositionApplicationService {

    /** HRM Mapper 获取入口。 */
    private final HrmPersistence persistence;
    /** 名称装配组件。 */
    private final HrmNameAssembler names;
    /** HRM 模块事务入口。 */
    private final HrmTransactions transactions;
    /** 可信租户上下文。 */
    private final HrmTenantContext tenantContext;
    /** Locale 规则适配。 */
    private final HrmLocaleSupport localeSupport;
    /** 可信审计上下文。 */
    private final HrmAuditContext audit;
    /** 业务日期提供者。 */
    private final BusinessDateProvider dates;
    /** 领域事件发布适配。 */
    private final HrmEventPublisher events;

    /**
     * 创建岗位应用服务。
     *
     * @param persistence Mapper 入口
     * @param names 名称装配组件
     * @param transactions 模块事务入口
     * @param tenantContext 可信租户上下文
     * @param localeSupport Locale 规则适配
     * @param audit 可信审计上下文
     * @param dates 业务日期提供者
     * @param events 事件发布适配
     */
    public PositionApplicationService(HrmPersistence persistence, HrmNameAssembler names,
                                      HrmTransactions transactions, HrmTenantContext tenantContext,
                                      HrmLocaleSupport localeSupport, HrmAuditContext audit,
                                      BusinessDateProvider dates, HrmEventPublisher events) {
        this.persistence = persistence;
        this.names = names;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.localeSupport = localeSupport;
        this.audit = audit;
        this.dates = dates;
        this.events = events;
    }

    /**
     * 分页查询岗位摘要，按组织/状态/关键字过滤。
     *
     * @param query 查询条件
     * @return 岗位摘要分页结果
     */
    public PageResult<PositionSummary> list(PositionQuery query) {
        if (query == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        String status = null;
        if (query.status() != null && !query.status().isBlank()) {
            try {
                // 状态过滤只接受 EnableStatus 枚举编码，大小写不敏感。
                status = EnableStatus.valueOf(query.status().trim().toUpperCase(Locale.ROOT)).name();
            } catch (IllegalArgumentException ex) {
                throw new BizException(HrmErrorCode.REQUEST_INVALID);
            }
        }
        String keyword = HrmInputPolicy.normalizeOptionalText(query.keyword(), 128);
        String statusFilter = status;
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            Locale locale = localeSupport.currentLocale();
            PositionMapper mapper = persistence.mapper(PositionMapper.class);
            var page = PageAssembler.<PositionPo>toPage((PageQuery) query);
            var result = mapper.selectPageByFilter(page, tenantId, query.orgId(), statusFilter, keyword);
            // 批量装配当前页的组织显示名与岗位多语言名称，避免 N+1。
            Map<Long, String> orgDisplayNames = names.resolveOrgDisplayNames(
                    tenantId, result.getRecords().stream().map(PositionPo::getOrgId).toList(),
                    locale, localeSupport.defaultLocale());
            Map<Long, Map<String, String>> positionNames = names.loadNames(
                    tenantId, NameResourceType.POSITION,
                    result.getRecords().stream().map(PositionPo::getId).toList());
            return PageAssembler.toResult(result, query, po -> new PositionSummary(
                    po.getId(), po.getOrgId(), orgDisplayNames.get(po.getOrgId()), po.getCode(),
                    EnableStatus.valueOf(po.getStatus()), po.getSortOrder(),
                    OrganizationTreePolicy.resolveDisplayName(positionNames.get(po.getId()), locale,
                            localeSupport.defaultLocale(), po.getCode()),
                    safeVersion(po)));
        }));
    }

    /**
     * 查询岗位详情。
     *
     * @param id 岗位 ID
     * @param explicitLocale 显式 locale 参数，可为空
     * @return 岗位详情
     */
    public PositionView get(long id, String explicitLocale) {
        Locale locale = localeSupport.resolveOptional(explicitLocale);
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            PositionPo position = persistence.mapper(PositionMapper.class).selectCurrentById(tenantId, id);
            if (position == null) {
                throw new BizException(HrmErrorCode.POSITION_NOT_FOUND);
            }
            OrganizationPo org = persistence.mapper(OrganizationMapper.class)
                    .selectCurrentById(tenantId, position.getOrgId());
            String orgName = org == null ? null : OrganizationTreePolicy.resolveDisplayName(
                    names.loadSingleNames(tenantId, NameResourceType.ORGANIZATION, org.getId()),
                    locale, localeSupport.defaultLocale(), org.getCode());
            Map<String, String> positionNames = names.loadSingleNames(
                    tenantId, NameResourceType.POSITION, id);
            return toView(position, orgName, positionNames, locale);
        }));
    }

    /**
     * 新建岗位并写入名称，同事务发布 created 事件；所属组织必须存在且启用。
     *
     * @param request 新建请求
     * @return 创建后的岗位详情
     */
    public PositionView create(PositionCreateRequest request) {
        if (request == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        String code = HrmInputPolicy.normalizeCode(request.code());
        Map<String, String> normalizedNames = HrmInputPolicy
                .normalizeNames(request.names(), localeSupport::requireSupported);
        if (normalizedNames.isEmpty()) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        int sortOrder = request.sortOrder() == null ? 0 : request.sortOrder();
        if (sortOrder < 0) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        return HrmPersistenceErrors.translate(() -> transactions.execute(() -> {
            long tenantId = tenantContext.requireTenantId();
            Locale locale = localeSupport.currentLocale();
            OrganizationMapper orgMapper = persistence.mapper(OrganizationMapper.class);
            PositionMapper positionMapper = persistence.mapper(PositionMapper.class);
            // 先锁所属组织再锁岗位，要求组织存在且处于启用状态。
            OrganizationPo org = orgMapper.selectCurrentByIdForUpdate(tenantId, request.orgId());
            if (org == null) {
                throw new BizException(HrmErrorCode.ORGANIZATION_NOT_FOUND);
            }
            if (!EnableStatus.ENABLED.name().equals(org.getStatus())) {
                throw new BizException(HrmErrorCode.POSITION_ORG_MISMATCH);
            }
            if (positionMapper.countByCode(tenantId, code) > 0) {
                throw new BizException(HrmErrorCode.POSITION_CODE_EXISTS);
            }
            // 写入岗位主行与多语言名称，再在同一事务内发布 created 事件。
            PositionPo po = new PositionPo();
            po.setTenantId(tenantId);
            po.setOrgId(org.getId());
            po.setCode(code);
            po.setStatus(EnableStatus.ENABLED.name());
            po.setSortOrder(sortOrder);
            try {
                positionMapper.insert(po);
            } catch (DuplicateKeyException ex) {
                throw new BizException(HrmErrorCode.POSITION_CODE_EXISTS);
            }
            insertNames(tenantId, po.getId(), normalizedNames);
            publishEvent(tenantId, HrmEventTypes.POSITION_CREATED, po, normalizedNames, audit.now());
            return toView(po, resolveOrgName(tenantId, org, locale), normalizedNames, locale);
        }));
    }

    /**
     * 修改岗位名称与排序；实际无变化时返回当前详情，不增版本、不发事件。
     *
     * @param id 岗位 ID
     * @param request 修改请求
     * @return 更新后的岗位详情
     */
    public PositionView update(long id, PositionUpdateRequest request) {
        if (request == null || request.version() == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        Map<String, String> normalizedNames = HrmInputPolicy
                .normalizeNames(request.names(), localeSupport::requireSupported);
        if (request.sortOrder() != null && request.sortOrder() < 0) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        return HrmPersistenceErrors.translate(() -> transactions.execute(() -> {
            long tenantId = tenantContext.requireTenantId();
            Locale locale = localeSupport.currentLocale();
            PositionMapper mapper = persistence.mapper(PositionMapper.class);
            I18nNameMapper nameMapper = persistence.mapper(I18nNameMapper.class);
            // 锁定岗位行后校验版本，并加载当前多语言名称用于差异比较。
            PositionPo position = mapper.selectCurrentByIdForUpdate(tenantId, id);
            if (position == null) {
                throw new BizException(HrmErrorCode.POSITION_NOT_FOUND);
            }
            requireVersion(request.version(), position);
            List<I18nNamePo> existingRows = nameMapper.selectByResource(
                    tenantId, NameResourceType.POSITION.name(), id);
            Map<String, String> currentNames = new LinkedHashMap<>();
            Map<String, I18nNamePo> rowsByLocale = new HashMap<>();
            for (I18nNamePo row : existingRows) {
                currentNames.put(row.getLocale(), row.getName());
                rowsByLocale.put(row.getLocale(), row);
            }
            long actorId = audit.requireActorId();
            Instant now = audit.now();
            // 名称与排序均无变化时不增版本、不发事件，直接返回当前详情。
            boolean changed = applyNameChanges(tenantId, id, normalizedNames, currentNames, rowsByLocale,
                    actorId, now);
            int newSortOrder = request.sortOrder() == null ? position.getSortOrder() : request.sortOrder();
            if (newSortOrder != position.getSortOrder()) {
                changed = true;
            }
            OrganizationPo org = persistence.mapper(OrganizationMapper.class)
                    .selectCurrentById(tenantId, position.getOrgId());
            if (!changed) {
                return toView(position, resolveOrgName(tenantId, org, locale), currentNames, locale);
            }
            int updated = mapper.updateBasic(tenantId, id, request.version(), newSortOrder, actorId, now, null);
            if (updated != 1) {
                throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
            }
            position.setSortOrder(newSortOrder);
            position.setVersion(nextVersion(position));
            position.setUpdaterId(actorId);
            position.setUpdateTime(now);
            publishEvent(tenantId, HrmEventTypes.POSITION_UPDATED, position, currentNames, now);
            return toView(position, resolveOrgName(tenantId, org, locale), currentNames, locale);
        }));
    }

    /**
     * 启用或停用岗位；重复动作幂等返回当前详情且不发事件。
     *
     * @param id 岗位 ID
     * @param enable true 启用，false 停用
     * @param request 版本请求
     * @return 当前或更新后的岗位详情
     */
    public PositionView changeStatus(long id, boolean enable, VersionRequest request) {
        if (request == null || request.version() == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        return HrmPersistenceErrors.translate(() -> transactions.execute(() -> {
            long tenantId = tenantContext.requireTenantId();
            Locale locale = localeSupport.currentLocale();
            PositionMapper mapper = persistence.mapper(PositionMapper.class);
            PositionPo probe = mapper.selectCurrentById(tenantId, id);
            if (probe == null) {
                throw new BizException(HrmErrorCode.POSITION_NOT_FOUND);
            }
            // 先锁所属组织再锁岗位，与组织停用检查保持一致的加锁顺序。
            OrganizationMapper orgMapper = persistence.mapper(OrganizationMapper.class);
            OrganizationPo org = orgMapper.selectCurrentByIdForUpdate(tenantId, probe.getOrgId());
            PositionPo position = mapper.selectCurrentByIdForUpdate(tenantId, id);
            if (position == null) {
                throw new BizException(HrmErrorCode.POSITION_NOT_FOUND);
            }
            Map<String, String> currentNames = names.loadSingleNames(
                    tenantId, NameResourceType.POSITION, id);
            String targetStatus = enable ? EnableStatus.ENABLED.name() : EnableStatus.DISABLED.name();
            // 重复启停用按幂等返回当前状态，不校验版本也不发事件。
            if (targetStatus.equals(position.getStatus())) {
                return toView(position, resolveOrgName(tenantId, org, locale), currentNames, locale);
            }
            requireVersion(request.version(), position);
            if (enable) {
                // 启用前要求所属组织处于启用状态；停用前要求当日无有效任职引用。
                if (org == null || !EnableStatus.ENABLED.name().equals(org.getStatus())) {
                    throw new BizException(HrmErrorCode.POSITION_ORG_MISMATCH);
                }
            } else if (mapper.countEffectiveAssignments(tenantId, id, dates.today()) > 0) {
                throw new BizException(HrmErrorCode.POSITION_HAS_REFERENCES);
            }
            long actorId = audit.requireActorId();
            Instant now = audit.now();
            int updated = mapper.updateStatus(tenantId, id, request.version(), targetStatus, actorId, now, null);
            if (updated != 1) {
                throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
            }
            position.setStatus(targetStatus);
            position.setVersion(nextVersion(position));
            position.setUpdaterId(actorId);
            position.setUpdateTime(now);
            publishEvent(tenantId, HrmEventTypes.POSITION_UPDATED, position, currentNames, now);
            return toView(position, resolveOrgName(tenantId, org, locale), currentNames, locale);
        }));
    }

    /**
     * 将岗位持久化对象转换为详情视图。
     *
     * @param po 岗位持久化对象
     * @param orgName 所属组织显示名
     * @param positionNames locale→name 映射
     * @param locale 请求 Locale
     * @return 岗位详情视图
     */
    private PositionView toView(PositionPo po, String orgName, Map<String, String> positionNames, Locale locale) {
        return new PositionView(po.getId(), po.getOrgId(), orgName, po.getCode(),
                EnableStatus.valueOf(po.getStatus()), po.getSortOrder(), safeVersion(po), positionNames,
                OrganizationTreePolicy.resolveDisplayName(positionNames, locale,
                        localeSupport.defaultLocale(), po.getCode()),
                po.getCreatorId(), po.getCreatorName(), po.getCreateTime(),
                po.getUpdaterId(), po.getUpdateTime());
    }

    /**
     * 解析组织显示名称；组织缺失时返回 null。
     *
     * @param tenantId 租户 ID
     * @param org 组织持久化对象，可为空
     * @param locale 请求 Locale
     * @return 组织显示名或 null
     */
    private String resolveOrgName(long tenantId, OrganizationPo org, Locale locale) {
        if (org == null) {
            return null;
        }
        return OrganizationTreePolicy.resolveDisplayName(
                names.loadSingleNames(tenantId, NameResourceType.ORGANIZATION, org.getId()),
                locale, localeSupport.defaultLocale(), org.getCode());
    }

    /**
     * 批量写入岗位多语言名称，唯一键冲突按并发冲突处理。
     *
     * @param tenantId 租户 ID
     * @param positionId 岗位 ID
     * @param nameMap locale→name 映射
     */
    private void insertNames(long tenantId, long positionId, Map<String, String> nameMap) {
        I18nNameMapper nameMapper = persistence.mapper(I18nNameMapper.class);
        for (Map.Entry<String, String> entry : nameMap.entrySet()) {
            I18nNamePo row = new I18nNamePo();
            row.setTenantId(tenantId);
            row.setResourceType(NameResourceType.POSITION.name());
            row.setResourceId(positionId);
            row.setLocale(entry.getKey());
            row.setName(entry.getValue());
            try {
                nameMapper.insert(row);
            } catch (DuplicateKeyException ex) {
                throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
            }
        }
    }

    /**
     * 增量更新或新增岗位多语言名称，返回名称是否实际发生变化。
     *
     * @param tenantId 租户 ID
     * @param positionId 岗位 ID
     * @param normalizedNames 规范化后的 locale→name 映射
     * @param currentNames 当前 locale→name 映射，处理中被就地更新
     * @param rowsByLocale 当前 locale→持久化行映射，处理中被就地更新
     * @param actorId 可信操作者 ID
     * @param now 更新时刻
     * @return 至少一项名称发生变化返回 true
     */
    private boolean applyNameChanges(long tenantId, long positionId, Map<String, String> normalizedNames,
                                     Map<String, String> currentNames, Map<String, I18nNamePo> rowsByLocale,
                                     long actorId, Instant now) {
        I18nNameMapper nameMapper = persistence.mapper(I18nNameMapper.class);
        boolean changed = false;
        for (Map.Entry<String, String> entry : normalizedNames.entrySet()) {
            String locale = entry.getKey();
            if (entry.getValue().equals(currentNames.get(locale))) {
                continue;
            }
            I18nNamePo existing = rowsByLocale.get(locale);
            if (existing != null) {
                int updated = nameMapper.updateName(tenantId, existing.getId(), entry.getValue(), actorId, now, null);
                if (updated != 1) {
                    throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
                }
                currentNames.put(locale, entry.getValue());
            } else {
                I18nNamePo row = new I18nNamePo();
                row.setTenantId(tenantId);
                row.setResourceType(NameResourceType.POSITION.name());
                row.setResourceId(positionId);
                row.setLocale(locale);
                row.setName(entry.getValue());
                try {
                    nameMapper.insert(row);
                } catch (DuplicateKeyException ex) {
                    throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
                }
                rowsByLocale.put(locale, row);
                currentNames.put(locale, entry.getValue());
            }
            changed = true;
        }
        return changed;
    }

    /**
     * 以当前岗位快照发布岗位事件。
     *
     * @param tenantId 租户 ID
     * @param eventType 事件类型
     * @param po 岗位持久化对象
     * @param currentNames 当前 locale→name 映射
     * @param occurredAt 事件发生时刻
     */
    private void publishEvent(long tenantId, String eventType, PositionPo po,
                              Map<String, String> currentNames, Instant occurredAt) {
        PositionSnapshot snapshot = new PositionSnapshot(po.getId(), po.getOrgId(), po.getCode(),
                EnableStatus.valueOf(po.getStatus()), po.getSortOrder(), safeVersion(po),
                new LinkedHashMap<>(currentNames));
        events.publish(eventType, tenantId, po.getId(), snapshot, occurredAt);
    }

    /**
     * 取岗位乐观锁版本号，空值按 0 处理。
     *
     * @param po 岗位持久化对象
     * @return 版本号
     */
    private static int safeVersion(PositionPo po) {
        return po.getVersion() == null ? 0 : po.getVersion();
    }

    /**
     * 校验请求版本号非空且与岗位当前版本一致。
     *
     * @param requested 请求携带的版本号
     * @param po 岗位持久化对象
     */
    private static void requireVersion(Integer requested, PositionPo po) {
        if (requested == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        if (requested != safeVersion(po)) {
            throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
        }
    }

    /**
     * 计算岗位下一乐观锁版本号。
     *
     * @param po 岗位持久化对象
     * @return 当前版本号加 1
     */
    private static int nextVersion(PositionPo po) {
        return safeVersion(po) + 1;
    }
}
