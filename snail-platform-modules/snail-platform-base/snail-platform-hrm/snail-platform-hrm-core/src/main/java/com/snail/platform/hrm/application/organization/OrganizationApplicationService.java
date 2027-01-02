package com.snail.platform.hrm.application.organization;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.hrm.api.dto.organization.OrganizationCreateRequest;
import com.snail.platform.hrm.api.dto.organization.OrganizationMoveRequest;
import com.snail.platform.hrm.api.dto.organization.OrganizationNode;
import com.snail.platform.hrm.api.dto.organization.OrganizationUpdateRequest;
import com.snail.platform.hrm.api.dto.organization.OrganizationView;
import com.snail.platform.hrm.api.dto.common.VersionRequest;
import com.snail.platform.hrm.api.enums.common.EnableStatus;
import com.snail.platform.hrm.api.enums.common.NameResourceType;
import com.snail.platform.hrm.api.enums.organization.OrganizationType;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import com.snail.platform.hrm.api.event.HrmEventTypes;
import com.snail.platform.hrm.api.event.organization.OrganizationSnapshot;
import com.snail.platform.hrm.application.common.HrmNameAssembler;
import com.snail.platform.hrm.application.common.HrmPersistenceErrors;
import com.snail.platform.hrm.application.domain.I18nNameData;
import com.snail.platform.hrm.application.domain.OrganizationData;
import com.snail.platform.hrm.application.repository.I18nNameRepository;
import com.snail.platform.hrm.application.repository.OrganizationRepository;
import com.snail.platform.hrm.config.BusinessDateProvider;
import com.snail.platform.hrm.config.HrmAuditContext;
import com.snail.platform.hrm.config.HrmLocaleSupport;
import com.snail.platform.hrm.config.HrmTenantContext;
import com.snail.platform.hrm.config.HrmTransactions;
import com.snail.platform.hrm.domain.common.HrmInputPolicy;
import com.snail.platform.hrm.domain.organization.OrganizationTreePolicy;
import com.snail.platform.hrm.infrastructure.event.HrmEventPublisher;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 组织主数据应用服务：组织树、详情、新建、基本信息修改、移动与启停用均在 HRM 模块事务内完成。
 */
@Service
public class OrganizationApplicationService {

    /** 组织树最大深度守卫，防止环引用导致路径计算死循环。 */
    private static final int MAX_ORG_DEPTH = 64;

    /** 组织主数据仓库。 */
    private final OrganizationRepository organizations;
    /** 多语言名称仓库。 */
    private final I18nNameRepository i18nNames;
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
     * 创建组织应用服务。
     *
     * @param organizations 组织主数据仓库
     * @param i18nNames 多语言名称仓库
     * @param names 名称装配组件
     * @param transactions 模块事务入口
     * @param tenantContext 可信租户上下文
     * @param localeSupport Locale 规则适配
     * @param audit 可信审计上下文
     * @param dates 业务日期提供者
     * @param events 事件发布适配
     */
    public OrganizationApplicationService(OrganizationRepository organizations, I18nNameRepository i18nNames,
                                           HrmNameAssembler names, HrmTransactions transactions,
                                           HrmTenantContext tenantContext, HrmLocaleSupport localeSupport,
                                           HrmAuditContext audit, BusinessDateProvider dates,
                                           HrmEventPublisher events) {
        this.organizations = organizations;
        this.i18nNames = i18nNames;
        this.names = names;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.localeSupport = localeSupport;
        this.audit = audit;
        this.dates = dates;
        this.events = events;
    }

    /**
     * 查询组织树；includeDisabled=false 时过滤停用节点并避免出现断枝。
     *
     * @param rootId 可选子树根 ID
     * @param includeDisabled 是否包含停用节点
     * @param explicitLocale 显式 locale 参数，可为空
     * @return 组织树节点列表
     */
    public List<OrganizationNode> tree(Long rootId, boolean includeDisabled, String explicitLocale) {
        Locale locale = localeSupport.resolveOptional(explicitLocale);
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            List<OrganizationData> all = organizations.findAll(tenantId);
            Map<Long, OrganizationData> byId = new LinkedHashMap<>();
            for (OrganizationData org : all) {
                byId.put(org.getId(), org);
            }
            OrganizationData root = null;
            if (rootId != null) {
                root = byId.get(rootId);
                if (root == null || (!includeDisabled && !isEnabled(root))) {
                    throw new BizException(HrmErrorCode.ORGANIZATION_NOT_FOUND);
                }
            }
            Map<Long, Map<String, String>> nameMaps =
                    names.loadNames(tenantId, NameResourceType.ORGANIZATION, byId.keySet());
            // 按父 ID 建索引；停用节点在过滤模式下直接跳过，避免树出现断枝。
            Map<Long, List<OrganizationData>> childrenByParent = new HashMap<>();
            for (OrganizationData org : all) {
                if (!includeDisabled && !isEnabled(org)) {
                    continue;
                }
                childrenByParent.computeIfAbsent(org.getParentId(), key -> new ArrayList<>()).add(org);
            }
            List<OrganizationData> roots = new ArrayList<>();
            if (root != null) {
                roots.add(root);
            } else {
                for (OrganizationData org : all) {
                    if (org.getParentId() == null && (includeDisabled || isEnabled(org))) {
                        roots.add(org);
                    }
                }
            }
            Set<Long> visited = new HashSet<>();
            List<OrganizationNode> result = new ArrayList<>();
            for (OrganizationData rootNode : roots) {
                result.add(toNode(rootNode, childrenByParent, nameMaps, locale, visited));
            }
            return result;
        }));
    }

    /**
     * 查询单个组织详情。
     *
     * @param id 组织 ID
     * @param explicitLocale 显式 locale 参数，可为空
     * @return 组织详情
     */
    public OrganizationView get(long id, String explicitLocale) {
        Locale locale = localeSupport.resolveOptional(explicitLocale);
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            OrganizationData org = organizations.findById(tenantId, id);
            if (org == null) {
                throw new BizException(HrmErrorCode.ORGANIZATION_NOT_FOUND);
            }
            Map<String, String> orgNames = names.loadSingleNames(tenantId, NameResourceType.ORGANIZATION, id);
            return toView(org, orgNames, locale);
        }));
    }

    /**
     * 新建组织并写入各语言名称，同事务发布 created 事件。
     *
     * @param request 新建请求
     * @return 创建后的组织详情
     */
    public OrganizationView create(OrganizationCreateRequest request) {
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
        if (sortOrder < 0 || request.orgType() == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        return HrmPersistenceErrors.translate(() -> transactions.execute(() -> {
            long tenantId = tenantContext.requireTenantId();
            Locale locale = localeSupport.currentLocale();
            // 组织树写操作先锁租户全部组织行，统一加锁顺序防止树结构并发变化。
            List<OrganizationData> locked = organizations.lockAll(tenantId);
            Map<Long, Long> parentById = parentMap(locked);
            Map<Long, OrganizationData> byId = byId(locked);
            if (request.parentId() != null) {
                OrganizationData parent = byId.get(request.parentId());
                if (parent == null || !isEnabled(parent)) {
                    throw new BizException(HrmErrorCode.ORGANIZATION_PARENT_DISABLED);
                }
            }
            // 编码在租户内仅比较不区分大小写，命中直接报已存在。
            for (OrganizationData existing : locked) {
                if (existing.getCode().equalsIgnoreCase(code)) {
                    throw new BizException(HrmErrorCode.ORGANIZATION_CODE_EXISTS);
                }
            }
            // 写入组织主行并以其自增 ID 写入多语言名称，再在同一事务内发布 created 事件。
            OrganizationData po = new OrganizationData();
            po.setTenantId(tenantId);
            po.setParentId(request.parentId());
            po.setOrgType(request.orgType().name());
            po.setCode(code);
            po.setStatus(EnableStatus.ENABLED.name());
            po.setSortOrder(sortOrder);
            try {
                po = organizations.insert(po);
            } catch (DuplicateKeyException ex) {
                throw new BizException(HrmErrorCode.ORGANIZATION_CODE_EXISTS);
            }
            insertNames(tenantId, NameResourceType.ORGANIZATION, po.getId(), normalizedNames);
            publishEvent(tenantId, HrmEventTypes.ORGANIZATION_CREATED, po, locked, normalizedNames, audit.now());
            return toView(po, normalizedNames, locale);
        }));
    }

    /**
     * 修改组织名称与排序；实际无变化时返回当前详情，不增版本、不发事件。
     *
     * @param id 组织 ID
     * @param request 修改请求
     * @return 更新后的组织详情
     */
    public OrganizationView update(long id, OrganizationUpdateRequest request) {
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
            // 锁租户全部组织行；先加载当前名称映射，便于比较语言项是否实际变化。
            List<OrganizationData> locked = organizations.lockAll(tenantId);
            OrganizationData org = byId(locked).get(id);
            if (org == null) {
                throw new BizException(HrmErrorCode.ORGANIZATION_NOT_FOUND);
            }
            requireVersion(request.version(), org);
            List<I18nNameData> existingRows = i18nNames.findByResource(
                    tenantId, NameResourceType.ORGANIZATION.name(), id);
            Map<String, String> currentNames = new LinkedHashMap<>();
            Map<String, I18nNameData> rowsByLocale = new HashMap<>();
            for (I18nNameData row : existingRows) {
                currentNames.put(row.getLocale(), row.getName());
                rowsByLocale.put(row.getLocale(), row);
            }
            long actorId = audit.requireActorId();
            Instant now = audit.now();
            // 名称与排序均无变化时不增版本、不发事件，直接返回当前详情。
            boolean changed = applyNameChanges(tenantId, NameResourceType.ORGANIZATION, id, normalizedNames,
                    currentNames, rowsByLocale, actorId, now);
            int newSortOrder = request.sortOrder() == null ? org.getSortOrder() : request.sortOrder();
            if (newSortOrder != org.getSortOrder()) {
                changed = true;
            }
            if (!changed) {
                return toView(org, currentNames, locale);
            }
            int updated = organizations.updateBasic(tenantId, id, request.version(), newSortOrder, actorId, now);
            if (updated != 1) {
                throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
            }
            applyOrgUpdate(org, newSortOrder, actorId, now);
            publishEvent(tenantId, HrmEventTypes.ORGANIZATION_UPDATED, org, locked, currentNames, now);
            return toView(org, currentNames, locale);
        }));
    }

    /**
     * 移动组织上级并更新排序；校验目标父存在且启用、禁止形成任意长度环。
     *
     * @param id 组织 ID
     * @param request 移动请求
     * @return 移动后的组织详情
     */
    public OrganizationView move(long id, OrganizationMoveRequest request) {
        if (request == null || request.version() == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        if (request.sortOrder() != null && request.sortOrder() < 0) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        return HrmPersistenceErrors.translate(() -> transactions.execute(() -> {
            long tenantId = tenantContext.requireTenantId();
            Locale locale = localeSupport.currentLocale();
            // 移动同样锁租户全部组织行，并在内存映射上做环检测。
            List<OrganizationData> locked = organizations.lockAll(tenantId);
            Map<Long, OrganizationData> byId = byId(locked);
            OrganizationData org = byId.get(id);
            if (org == null) {
                throw new BizException(HrmErrorCode.ORGANIZATION_NOT_FOUND);
            }
            requireVersion(request.version(), org);
            if (request.targetParentId() != null) {
                OrganizationData targetParent = byId.get(request.targetParentId());
                if (targetParent == null || !isEnabled(targetParent)) {
                    throw new BizException(HrmErrorCode.ORGANIZATION_PARENT_DISABLED);
                }
            }
            OrganizationTreePolicy.ensureMoveAllowed(id, request.targetParentId(), parentMap(locked));
            int newSortOrder = request.sortOrder() == null ? org.getSortOrder() : request.sortOrder();
            Map<String, String> currentNames = names.loadSingleNames(
                    tenantId, NameResourceType.ORGANIZATION, id);
            boolean sameParent = java.util.Objects.equals(org.getParentId(), request.targetParentId());
            // 上级与排序号均未变化时按幂等返回，不写库也不发事件。
            if (sameParent && newSortOrder == org.getSortOrder()) {
                return toView(org, currentNames, locale);
            }
            long actorId = audit.requireActorId();
            Instant now = audit.now();
            int updated = organizations.updateMove(tenantId, id, request.version(), request.targetParentId(),
                    newSortOrder, actorId, now);
            if (updated != 1) {
                throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
            }
            org.setParentId(request.targetParentId());
            applyOrgUpdate(org, newSortOrder, actorId, now);
            publishEvent(tenantId, HrmEventTypes.ORGANIZATION_UPDATED, org, locked, currentNames, now);
            return toView(org, currentNames, locale);
        }));
    }

    /**
     * 启用或停用组织；重复动作幂等返回当前详情且不发事件。
     *
     * @param id 组织 ID
     * @param enable true 启用，false 停用
     * @param request 版本请求
     * @return 当前或更新后的组织详情
     */
    public OrganizationView changeStatus(long id, boolean enable, VersionRequest request) {
        if (request == null || request.version() == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        return HrmPersistenceErrors.translate(() -> transactions.execute(() -> {
            long tenantId = tenantContext.requireTenantId();
            Locale locale = localeSupport.currentLocale();
            // 启停用与组织树写操作共用全量加锁，保证对子树/引用的检查稳定。
            List<OrganizationData> locked = organizations.lockAll(tenantId);
            Map<Long, OrganizationData> byId = byId(locked);
            OrganizationData org = byId.get(id);
            if (org == null) {
                throw new BizException(HrmErrorCode.ORGANIZATION_NOT_FOUND);
            }
            String targetStatus = enable ? EnableStatus.ENABLED.name() : EnableStatus.DISABLED.name();
            Map<String, String> currentNames = names.loadSingleNames(
                    tenantId, NameResourceType.ORGANIZATION, id);
            // 重复启停用按幂等返回当前状态，不校验版本也不发事件。
            if (targetStatus.equals(org.getStatus())) {
                return toView(org, currentNames, locale);
            }
            requireVersion(request.version(), org);
            if (enable) {
                // 启用前要求其上级处于启用状态，避免启用后挂在停用父节点下。
                if (org.getParentId() != null) {
                    OrganizationData parent = byId.get(org.getParentId());
                    if (parent == null || !isEnabled(parent)) {
                        throw new BizException(HrmErrorCode.ORGANIZATION_PARENT_DISABLED);
                    }
                }
            } else {
                // 停用前要求子树无启用节点，且无启用岗位、有效任职或未结束的法人雇佣。
                Map<Long, Long> parentById = parentMap(locked);
                Set<Long> subtree = new HashSet<>(OrganizationTreePolicy.collectSubtree(id, parentById));
                subtree.remove(id);
                for (Long descendantId : subtree) {
                    OrganizationData descendant = byId.get(descendantId);
                    if (descendant != null && isEnabled(descendant)) {
                        throw new BizException(HrmErrorCode.ORGANIZATION_HAS_REFERENCES);
                    }
                }
                LocalDate today = dates.today();
                if (organizations.countEnabledPositions(tenantId, id) > 0
                        || organizations.countEffectiveAssignments(tenantId, id, today) > 0
                        || organizations.countActiveLegalEntityEmployments(tenantId, id) > 0) {
                    throw new BizException(HrmErrorCode.ORGANIZATION_HAS_REFERENCES);
                }
            }
            long actorId = audit.requireActorId();
            Instant now = audit.now();
            int updated = organizations.updateStatus(tenantId, id, request.version(), targetStatus, actorId, now);
            if (updated != 1) {
                throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
            }
            org.setStatus(targetStatus);
            org.setVersion(nextVersion(org));
            org.setUpdaterId(actorId);
            org.setUpdateTime(now);
            publishEvent(tenantId, HrmEventTypes.ORGANIZATION_UPDATED, org, locked, currentNames, now);
            return toView(org, currentNames, locale);
        }));
    }

    /**
     * 递归构建组织树节点，并用 visited 防止异常父子数据导致死循环。
     *
     * @param po 当前组织持久化对象
     * @param childrenByParent 父 ID 到子节点列表的索引
     * @param nameMaps 资源 ID 到 locale→name 映射
     * @param locale 请求 Locale
     * @param visited 已访问节点集合
     * @return 当前组织及其子树节点
     */
    private OrganizationNode toNode(OrganizationData po, Map<Long, List<OrganizationData>> childrenByParent,
                                    Map<Long, Map<String, String>> nameMaps, Locale locale, Set<Long> visited) {
        visited.add(po.getId());
        List<OrganizationNode> childNodes = new ArrayList<>();
        for (OrganizationData child : childrenByParent.getOrDefault(po.getId(), List.of())) {
            if (!visited.contains(child.getId())) {
                childNodes.add(toNode(child, childrenByParent, nameMaps, locale, visited));
            }
        }
        return new OrganizationNode(po.getId(), po.getCode(), po.getParentId(),
                OrganizationType.valueOf(po.getOrgType()), EnableStatus.valueOf(po.getStatus()),
                po.getSortOrder(), safeVersion(po),
                OrganizationTreePolicy.resolveDisplayName(
                        nameMaps.get(po.getId()), locale, localeSupport.defaultLocale(), po.getCode()),
                childNodes);
    }

    /**
     * 将组织持久化对象转换为详情视图。
     *
     * @param po 组织持久化对象
     * @param orgNames locale→name 映射
     * @param locale 请求 Locale
     * @return 组织详情视图
     */
    private OrganizationView toView(OrganizationData po, Map<String, String> orgNames, Locale locale) {
        return new OrganizationView(po.getId(), po.getCode(), po.getParentId(),
                OrganizationType.valueOf(po.getOrgType()), EnableStatus.valueOf(po.getStatus()),
                po.getSortOrder(), safeVersion(po), orgNames,
                OrganizationTreePolicy.resolveDisplayName(
                        orgNames, locale, localeSupport.defaultLocale(), po.getCode()),
                po.getCreatorId(), po.getCreatorName(), po.getCreateTime(),
                po.getUpdaterId(), po.getUpdateTime());
    }

    /**
     * 批量写入组织多语言名称，唯一键冲突按并发冲突处理。
     *
     * @param tenantId 租户 ID
     * @param resourceType 名称资源类型
     * @param resourceId 资源 ID
     * @param nameMap locale→name 映射
     */
    private void insertNames(long tenantId, NameResourceType resourceType, long resourceId,
                             Map<String, String> nameMap) {
        for (Map.Entry<String, String> entry : nameMap.entrySet()) {
            I18nNameData row = new I18nNameData();
            row.setTenantId(tenantId);
            row.setResourceType(resourceType.name());
            row.setResourceId(resourceId);
            row.setLocale(entry.getKey());
            row.setName(entry.getValue());
            try {
                i18nNames.insert(row);
            } catch (DuplicateKeyException ex) {
                throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
            }
        }
    }

    /**
     * 增量更新或新增多语言名称，返回名称是否实际发生变化。
     *
     * @param tenantId 租户 ID
     * @param resourceType 名称资源类型
     * @param resourceId 资源 ID
     * @param normalizedNames 规范化后的 locale→name 映射
     * @param currentNames 当前 locale→name 映射，处理中被就地更新
     * @param rowsByLocale 当前 locale→持久化行映射，处理中被就地更新
     * @param actorId 可信操作者 ID
     * @param now 更新时刻
     * @return 至少一项名称发生变化返回 true
     */
    private boolean applyNameChanges(long tenantId, NameResourceType resourceType, long resourceId,
                                     Map<String, String> normalizedNames, Map<String, String> currentNames,
                                     Map<String, I18nNameData> rowsByLocale, long actorId, Instant now) {
        boolean changed = false;
        for (Map.Entry<String, String> entry : normalizedNames.entrySet()) {
            String locale = entry.getKey();
            if (entry.getValue().equals(currentNames.get(locale))) {
                continue;
            }
            I18nNameData existing = rowsByLocale.get(locale);
            if (existing != null) {
                int updated = i18nNames.updateName(tenantId, existing.getId(), entry.getValue(), actorId, now);
                if (updated != 1) {
                    throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
                }
                currentNames.put(locale, entry.getValue());
            } else {
                I18nNameData row = new I18nNameData();
                row.setTenantId(tenantId);
                row.setResourceType(resourceType.name());
                row.setResourceId(resourceId);
                row.setLocale(locale);
                row.setName(entry.getValue());
                try {
                    row = i18nNames.insert(row);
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
     * 以当前组织快照发布组织事件。
     *
     * @param tenantId 租户 ID
     * @param eventType 事件类型
     * @param po 组织持久化对象
     * @param currentNames 当前 locale→name 映射
     * @param occurredAt 事件发生时刻
     */
    private void publishEvent(long tenantId, String eventType, OrganizationData po,
                              List<OrganizationData> allOrgs, Map<String, String> currentNames,
                              Instant occurredAt) {
        // 物化路径与法人归属由生产方按组织树现值计算后随事件发布，IAM 快照投影免回查。
        OrganizationSnapshot snapshot = new OrganizationSnapshot(po.getId(), po.getCode(), po.getParentId(),
                OrganizationType.valueOf(po.getOrgType()), EnableStatus.valueOf(po.getStatus()),
                po.getSortOrder(), safeVersion(po), resolveLegalEntityId(po, allOrgs),
                materializedPath(po, allOrgs), new LinkedHashMap<>(currentNames));
        events.publish(eventType, tenantId, po.getId(), snapshot, occurredAt);
    }

    /**
     * 计算组织物化路径（含自身），形如 /1/5/12/。
     *
     * <p>沿上级链回溯组装，深度守卫防止环引用导致死循环；上级缺失视为树损坏，按请求非法拒绝。</p>
     *
     * @param org 当前组织
     * @param allOrgs 租户全量组织列表（事务内已锁）
     * @return 物化路径
     */
    private String materializedPath(OrganizationData org, List<OrganizationData> allOrgs) {
        Map<Long, OrganizationData> byId = byId(allOrgs);
        Deque<Long> chain = new ArrayDeque<>();
        OrganizationData current = org;
        int depth = 0;
        while (current != null) {
            chain.addFirst(current.getId());
            if (++depth > MAX_ORG_DEPTH) {
                throw new BizException(HrmErrorCode.REQUEST_INVALID);
            }
            Long parentId = current.getParentId();
            if (parentId == null) {
                break;
            }
            OrganizationData parent = byId.get(parentId);
            if (parent == null) {
                // 上级在租户内缺失属于数据损坏，事件不可发布，失败关闭
                throw new BizException(HrmErrorCode.REQUEST_INVALID);
            }
            current = parent;
        }
        StringBuilder path = new StringBuilder();
        for (Long id : chain) {
            path.append('/').append(id);
        }
        return path.append('/').toString();
    }

    /**
     * 解析组织归属法人：自身或最近 LEGAL_ENTITY 祖先；租户根非法人时为空。
     *
     * @param org 当前组织
     * @param allOrgs 租户全量组织列表（事务内已锁）
     * @return 法人组织 ID，可空
     */
    private Long resolveLegalEntityId(OrganizationData org, List<OrganizationData> allOrgs) {
        Map<Long, OrganizationData> byId = byId(allOrgs);
        OrganizationData current = org;
        int depth = 0;
        while (current != null) {
            if (OrganizationType.LEGAL_ENTITY.name().equals(current.getOrgType())) {
                return current.getId();
            }
            if (++depth > MAX_ORG_DEPTH) {
                throw new BizException(HrmErrorCode.REQUEST_INVALID);
            }
            Long parentId = current.getParentId();
            current = parentId == null ? null : byId.get(parentId);
            if (parentId != null && current == null) {
                throw new BizException(HrmErrorCode.REQUEST_INVALID);
            }
        }
        return null;
    }

    /**
     * 按组织 ID 建立有序索引。
     *
     * @param orgs 组织列表
     * @return 按 ID 索引的组织映射
     */
    private static Map<Long, OrganizationData> byId(List<OrganizationData> orgs) {
        Map<Long, OrganizationData> map = new LinkedHashMap<>();
        for (OrganizationData org : orgs) {
            map.put(org.getId(), org);
        }
        return map;
    }

    /**
     * 构建组织 ID 到父 ID 的映射。
     *
     * @param orgs 组织列表
     * @return 子 ID→父 ID 映射，根节点父 ID 为 null
     */
    private static Map<Long, Long> parentMap(List<OrganizationData> orgs) {
        Map<Long, Long> map = new HashMap<>();
        for (OrganizationData org : orgs) {
            map.put(org.getId(), org.getParentId());
        }
        return map;
    }

    /** 判断组织状态是否为启用。 */
    private static boolean isEnabled(OrganizationData org) {
        return EnableStatus.ENABLED.name().equals(org.getStatus());
    }

    /**
     * 取组织乐观锁版本号，空值按 0 处理。
     *
     * @param org 组织持久化对象
     * @return 版本号
     */
    private static int safeVersion(OrganizationData org) {
        return org.getVersion() == null ? 0 : org.getVersion();
    }

    /**
     * 校验请求版本号非空且与组织当前版本一致。
     *
     * @param requested 请求携带的版本号
     * @param org 组织持久化对象
     */
    private static void requireVersion(Integer requested, OrganizationData org) {
        if (requested == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        if (requested != safeVersion(org)) {
            throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
        }
    }

    /**
     * 将排序号、版本号与更新审计回写到组织对象。
     *
     * @param org 组织持久化对象
     * @param sortOrder 新排序号
     * @param actorId 可信操作者 ID
     * @param now 更新时刻
     */
    private static void applyOrgUpdate(OrganizationData org, int sortOrder, long actorId, Instant now) {
        org.setSortOrder(sortOrder);
        org.setVersion(nextVersion(org));
        org.setUpdaterId(actorId);
        org.setUpdateTime(now);
    }

    /**
     * 计算组织下一乐观锁版本号。
     *
     * @param org 组织持久化对象
     * @return 当前版本号加 1
     */
    private static int nextVersion(OrganizationData org) {
        return safeVersion(org) + 1;
    }
}
