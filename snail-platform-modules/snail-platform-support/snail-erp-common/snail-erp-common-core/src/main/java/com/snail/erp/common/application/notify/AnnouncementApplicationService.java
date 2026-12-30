package com.snail.erp.common.application.notify;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.snail.erp.common.api.dto.CursorPageResult;
import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.file.FileBindCommand;
import com.snail.erp.common.api.file.FileBindingDto;
import com.snail.erp.common.api.file.FileFacade;
import com.snail.erp.common.api.file.FileUnbindCommand;
import com.snail.erp.common.api.notify.AnnouncementAdminDetailDto;
import com.snail.erp.common.api.notify.AnnouncementContentDto;
import com.snail.erp.common.api.notify.AnnouncementContentRequest;
import com.snail.erp.common.api.notify.AnnouncementFileDto;
import com.snail.erp.common.api.notify.AnnouncementStatsDto;
import com.snail.erp.common.api.notify.AnnouncementSummaryDto;
import com.snail.erp.common.api.notify.MyAnnouncementDetailDto;
import com.snail.erp.common.api.notify.ReadResponse;
import com.snail.erp.common.api.notify.UpsertAnnouncementRequest;
import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonPersistence;
import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.config.CommonTransactions;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyAnnouncementFileMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyAnnouncementI18nMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyAnnouncementMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyAnnouncementReadMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyAnnouncementTargetMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyAnnouncementFilePo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyAnnouncementI18nPo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyAnnouncementPo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyAnnouncementReadPo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyAnnouncementTargetPo;
import com.snail.erp.common.infrastructure.persistence.po.notify.row.AnnouncementFeedRow;
import com.snail.platform.framework.core.error.BizException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 公告应用服务：管理端创建/编辑/发布/撤回/统计，以及「我的公告」可见性查询与已读登记。
 */
@Service
public class AnnouncementApplicationService {

    /** 文件绑定业务类型。 */
    public static final String FILE_BIZ_TYPE = "ANNOUNCEMENT";
    /** 文件绑定用途类型。 */
    public static final String FILE_USAGE_TYPE = "ANNOUNCEMENT";
    /** 默认分类。 */
    private static final String DEFAULT_CATEGORY = "NOTICE";
    /** 默认优先级。 */
    private static final String DEFAULT_PRIORITY = "NORMAL";
    /** 优先级合法取值。 */
    private static final Set<String> PRIORITIES = Set.of("LOW", "NORMAL", "HIGH", "URGENT");
    /** 公告编码格式。 */
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{1,63}$");
    /** 分类格式。 */
    private static final Pattern CATEGORY_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{0,31}$");
    /** 摘要截断长度。 */
    private static final int SUMMARY_LENGTH = 120;
    /** 默认分页大小。 */
    private static final int DEFAULT_SIZE = 20;
    /** 最大分页大小。 */
    private static final int MAX_SIZE = 100;
    /** 状态：草稿。 */
    private static final String ST_DRAFT = "DRAFT";
    /** 状态：定时待发布。 */
    private static final String ST_SCHEDULED = "SCHEDULED";
    /** 状态：已发布。 */
    private static final String ST_PUBLISHED = "PUBLISHED";
    /** 状态：已撤回。 */
    private static final String ST_WITHDRAWN = "WITHDRAWN";
    /** 状态：已过期。 */
    private static final String ST_EXPIRED = "EXPIRED";
    /** 调度单批上限。 */
    private static final int DUE_BATCH_SIZE = 100;

    /** 持久化入口。 */
    private final CommonPersistence persistence;
    /** 模块事务模板。 */
    private final CommonTransactions transactions;
    /** 可信上下文。 */
    private final CommonContext context;
    /** 通知配置（多语言、正文与附件上限）。 */
    private final CommonProperties properties;
    /** 文件门面（公告附件绑定/解绑/列表）。 */
    private final FileFacade fileFacade;

    /**
     * 创建公告应用服务。
     *
     * @param persistence 持久化入口
     * @param transactions 模块事务模板
     * @param context 可信上下文
     * @param properties 公共配置
     * @param fileFacade 文件门面
     */
    public AnnouncementApplicationService(CommonPersistence persistence, CommonTransactions transactions,
                                          CommonContext context, CommonProperties properties,
                                          FileFacade fileFacade) {
        this.persistence = persistence;
        this.transactions = transactions;
        this.context = context;
        this.properties = properties;
        this.fileFacade = fileFacade;
    }

    // ------------------------------------------------------------------ 管理端

    /**
     * 创建公告草稿：校验内容/受众/附件，写入主档、多语言、目标与附件，并通过 FileFacade 绑定附件。
     *
     * @param request 创建请求
     * @return 管理端详情
     */
    public AnnouncementAdminDetailDto createAnnouncement(UpsertAnnouncementRequest request) {
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        Normalized n = normalize(request);
        return transactions.execute(() -> {
            if (announcementMapper().selectByCode(tenantId, n.code) != null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_CODE_CONFLICT);
            }
            NotifyAnnouncementPo po = new NotifyAnnouncementPo();
            po.tenantId = tenantId;
            po.announcementCode = n.code;
            po.category = n.category;
            po.priority = n.priority;
            po.pinned = n.pinned ? 1 : 0;
            po.status = ST_DRAFT;
            po.audienceType = n.audienceType;
            po.publishAt = n.publishAt;
            po.expireAt = n.expireAt;
            po.creatorId = context.actorId();
            po.creatorName = actorName();
            po.createTime = now;
            po.updaterId = context.actorId();
            po.updaterName = actorName();
            po.updateTime = now;
            po.version = 0;
            try {
                announcementMapper().insert(po);
            } catch (DuplicateKeyException ex) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_CODE_CONFLICT);
            }
            replaceChildren(tenantId, po.id, n, now, true);
            return buildDetail(tenantId, po);
        });
    }

    /**
     * 编辑公告：仅 DRAFT/SCHEDULED 可改；编码不可改；替换多语言/目标/附件并处理附件绑定差异。
     *
     * @param id 公告 ID
     * @param request 编辑请求
     * @return 管理端详情
     */
    public AnnouncementAdminDetailDto updateAnnouncement(long id, UpsertAnnouncementRequest request) {
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        Normalized n = normalize(request);
        return transactions.execute(() -> {
            NotifyAnnouncementPo po = announcementMapper().selectByIdAndTenantForUpdate(tenantId, id);
            if (po == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_NOT_FOUND);
            }
            if (!ST_DRAFT.equals(po.status) && !ST_SCHEDULED.equals(po.status)) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_STATE_CONFLICT);
            }
            // 公告编码创建后不可修改
            if (request.announcementCode() != null && !po.announcementCode.equals(request.announcementCode().trim())) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "announcementCode");
            }
            // 客户端乐观锁：请求携带 version 时必须与当前版本一致，否则 409，防止并发编辑互相覆盖
            int dbVersion = po.version == null ? 0 : po.version;
            if (request.version() != null && request.version() != dbVersion) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_STATE_CONFLICT);
            }
            int updated = announcementMapper().updateEditableHeader(tenantId, id, n.category, n.priority,
                    n.pinned ? 1 : 0, n.audienceType, n.publishAt, n.expireAt, context.actorId(), actorName(), now,
                    dbVersion);
            if (updated == 0) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_STATE_CONFLICT);
            }
            replaceChildren(tenantId, id, n, now, false);
            return buildDetail(tenantId, announcementMapper().selectByIdAndTenant(tenantId, id));
        });
    }

    /**
     * 发布公告：DRAFT/SCHEDULED 才可发布；publishAt 空或已到则立即 PUBLISHED，否则 SCHEDULED。
     *
     * @param id 公告 ID
     * @return 管理端详情
     */
    public AnnouncementAdminDetailDto publish(long id) {
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        return transactions.execute(() -> {
            NotifyAnnouncementPo po = announcementMapper().selectByIdAndTenantForUpdate(tenantId, id);
            if (po == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_NOT_FOUND);
            }
            if (!ST_DRAFT.equals(po.status) && !ST_SCHEDULED.equals(po.status)) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_STATE_CONFLICT);
            }
            // 发布前校验：至少含默认语言内容、受众有效、附件数未超限
            List<NotifyAnnouncementI18nPo> contents = i18nMapper().selectByAnnouncementId(tenantId, id);
            if (!hasLocale(contents, properties.getNotify().getDefaultLocale())) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID);
            }
            if ("USER".equals(po.audienceType) && targetMapper().countByAnnouncementId(tenantId, id) == 0) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_AUDIENCE_EMPTY);
            }
            if (fileMapper().selectByAnnouncementId(tenantId, id).size()
                    > properties.getNotify().getMaxAnnouncementAttachments()) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_TOO_MANY_ATTACHMENTS);
            }
            boolean scheduled = po.publishAt != null && po.publishAt.isAfter(now);
            Instant publishAt = scheduled ? po.publishAt : now;
            if (po.expireAt != null && !po.expireAt.isAfter(publishAt)) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "expireAt");
            }
            long actorId = context.actorId();
            int updated = announcementMapper().updatePublish(tenantId, id, scheduled ? ST_SCHEDULED : ST_PUBLISHED,
                    publishAt, scheduled ? null : now, actorId, publisherName(), actorId, actorName(), now,
                    po.version == null ? 0 : po.version);
            if (updated == 0) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_STATE_CONFLICT);
            }
            return buildDetail(tenantId, announcementMapper().selectByIdAndTenant(tenantId, id));
        });
    }

    /**
     * 撤回公告：仅 SCHEDULED/PUBLISHED 可撤回，已撤回幂等返回。
     *
     * @param id 公告 ID
     * @return 管理端详情
     */
    public AnnouncementAdminDetailDto withdraw(long id) {
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        return transactions.execute(() -> {
            NotifyAnnouncementPo po = announcementMapper().selectByIdAndTenantForUpdate(tenantId, id);
            if (po == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_NOT_FOUND);
            }
            if (ST_WITHDRAWN.equals(po.status)) {
                // 重复撤回幂等返回
                return buildDetail(tenantId, po);
            }
            if (!ST_SCHEDULED.equals(po.status) && !ST_PUBLISHED.equals(po.status)) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_STATE_CONFLICT);
            }
            int updated = announcementMapper().casToWithdrawn(tenantId, id, context.actorId(), actorName(), now,
                    po.version == null ? 0 : po.version);
            if (updated == 0) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_STATE_CONFLICT);
            }
            return buildDetail(tenantId, announcementMapper().selectByIdAndTenant(tenantId, id));
        });
    }

    /**
     * 管理端公告分页列表：支持 status/category/keyword（标题包含，忽略大小写）+ 分页。
     *
     * @param status 状态过滤
     * @param category 分类过滤
     * @param keyword 标题关键字
     * @param page 页码（从 1 开始）
     * @param size 每页条数
     * @return 分页结果
     */
    public com.snail.platform.framework.core.response.PageResult<AnnouncementSummaryDto> listAdmin(
            String status, String category, String keyword, Integer page, Integer size) {
        long tenantId = context.requireTenantId();
        int pageNo = page == null || page < 1 ? 1 : page;
        int pageSize = size == null || size < 1 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        String st = upperOrNull(status);
        String cat = upperOrNull(category);
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim().toLowerCase(Locale.ROOT);
        return transactions.read(() -> {
            // 标题存于多语言子表且关键字匹配需忽略大小写，SQL 侧难以一次过滤，
            // 故先取当前过滤条件下的全部公告，在内存按关键字过滤后再分页（管理端数据量可控）
            QueryWrapper<NotifyAnnouncementPo> wrapper = new QueryWrapper<>();
            wrapper.eq("tenant_id", tenantId);
            if (st != null) {
                wrapper.eq("status", st);
            }
            if (cat != null) {
                wrapper.eq("category", cat);
            }
            wrapper.orderByDesc("create_time").orderByDesc("id");
            List<NotifyAnnouncementPo> all = announcementMapper().selectList(wrapper);
            Map<Long, List<NotifyAnnouncementI18nPo>> i18nBy = new LinkedHashMap<>();
            if (!all.isEmpty()) {
                for (NotifyAnnouncementI18nPo c : i18nMapper().selectByAnnouncementIds(tenantId,
                        all.stream().map(p -> p.id).toList())) {
                    i18nBy.computeIfAbsent(c.announcementId, k -> new ArrayList<>()).add(c);
                }
            }
            String defaultLocale = properties.getNotify().getDefaultLocale();
            List<AnnouncementSummaryDto> matched = new ArrayList<>();
            for (NotifyAnnouncementPo po : all) {
                List<NotifyAnnouncementI18nPo> contents = i18nBy.getOrDefault(po.id, List.of());
                if (kw != null && contents.stream().noneMatch(c -> c.title != null
                        && c.title.toLowerCase(Locale.ROOT).contains(kw))) {
                    continue;
                }
                NotifyAnnouncementI18nPo content = pickContent(contents, defaultLocale, defaultLocale);
                String title = content == null || content.title == null ? "" : content.title;
                String summary = content == null ? "" : AnnouncementHtmlSupport.summary(content.content, SUMMARY_LENGTH);
                matched.add(new AnnouncementSummaryDto(po.id, po.announcementCode, title, summary, po.category,
                        po.priority, po.pinned != null && po.pinned == 1, po.publishAt, po.expireAt, false, null));
            }
            long total = matched.size();
            int from = Math.min((pageNo - 1) * pageSize, matched.size());
            int to = Math.min(from + pageSize, matched.size());
            return com.snail.platform.framework.core.response.PageResult.of(
                    new ArrayList<>(matched.subList(from, to)), total, pageNo, pageSize);
        });
    }

    /**
     * 管理端公告详情：含全部语言、目标用户、附件、状态与发布信息。
     *
     * @param id 公告 ID
     * @return 管理端详情
     */
    public AnnouncementAdminDetailDto getAdminDetail(long id) {
        long tenantId = context.requireTenantId();
        return transactions.read(() -> {
            NotifyAnnouncementPo po = announcementMapper().selectByIdAndTenant(tenantId, id);
            if (po == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_NOT_FOUND);
            }
            return buildDetail(tenantId, po);
        });
    }

    /**
     * 公告阅读统计：readCount 为已读数；USER 受众 targetCount 为目标数、readRate=readCount/targetCount；ALL 时两者为 null。
     *
     * @param id 公告 ID
     * @return 统计结果
     */
    public AnnouncementStatsDto stats(long id) {
        long tenantId = context.requireTenantId();
        return transactions.read(() -> {
            NotifyAnnouncementPo po = announcementMapper().selectByIdAndTenant(tenantId, id);
            if (po == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_NOT_FOUND);
            }
            long readCount = readMapper().countByAnnouncementId(tenantId, id);
            if ("USER".equals(po.audienceType)) {
                long targetCount = targetMapper().countByAnnouncementId(tenantId, id);
                BigDecimal rate = targetCount == 0 ? BigDecimal.ZERO
                        : BigDecimal.valueOf(readCount).divide(BigDecimal.valueOf(targetCount), 4, RoundingMode.HALF_UP);
                return new AnnouncementStatsDto(id, readCount, targetCount, rate);
            }
            return new AnnouncementStatsDto(id, readCount, null, null);
        });
    }

    // ------------------------------------------------------------------ 我的公告

    /**
     * 我的公告游标分页：仅当前用户可见（已发布、未过期、ALL 或命中受众），按置顶/优先级/发布时间/ID 倒序。
     *
     * @param unreadOnly 是否仅未读
     * @param category 分类过滤
     * @param cursor 不透明游标
     * @param size 每页条数（默认 20，最大 100）
     * @return 游标分页结果
     */
    public CursorPageResult<AnnouncementSummaryDto> myFeed(boolean unreadOnly, String category, String cursor,
                                                           Integer size) {
        long tenantId = context.requireTenantId();
        long userId = NotifyUserSupport.requireUserId(context);
        Instant now = context.now();
        int pageSize = normalizeSize(size);
        String cat = upperOrNull(category);
        Cursor decoded = decodeCursor(cursor);
        return transactions.read(() -> {
            List<AnnouncementFeedRow> rows = announcementMapper().selectFeed(tenantId, userId, now, cat, unreadOnly,
                    decoded != null, decoded == null ? 0 : decoded.pinned, decoded == null ? 0 : decoded.rank,
                    decoded == null ? null : Instant.ofEpochMilli(decoded.publishAtMillis),
                    decoded == null ? 0L : decoded.id, pageSize + 1);
            boolean hasMore = rows.size() > pageSize;
            List<AnnouncementFeedRow> pageRows = hasMore ? rows.subList(0, pageSize) : rows;
            Map<Long, List<NotifyAnnouncementI18nPo>> i18nBy = groupI18n(tenantId,
                    pageRows.stream().map(r -> r.id).toList());
            String defaultLocale = properties.getNotify().getDefaultLocale();
            String requested = NotifyLocaleSupport.resolveRequestLocale(null, properties.getNotify());
            List<AnnouncementSummaryDto> items = new ArrayList<>();
            for (AnnouncementFeedRow row : pageRows) {
                List<NotifyAnnouncementI18nPo> contents = i18nBy.getOrDefault(row.id, List.of());
                NotifyAnnouncementI18nPo content = pickContent(contents, requested, defaultLocale);
                String title = content == null || content.title == null ? "" : content.title;
                String summary = content == null ? "" : AnnouncementHtmlSupport.summary(content.content, SUMMARY_LENGTH);
                items.add(new AnnouncementSummaryDto(row.id, row.announcementCode, title, summary, row.category,
                        row.priority, row.pinned != null && row.pinned == 1, row.publishAt, row.expireAt,
                        row.readAt != null, row.readAt));
            }
            String nextCursor = null;
            if (hasMore && !pageRows.isEmpty()) {
                AnnouncementFeedRow last = pageRows.get(pageRows.size() - 1);
                nextCursor = encodeCursor(last.pinned != null && last.pinned == 1 ? 1 : 0,
                        priorityRank(last.priority), last.publishAt, last.id);
            }
            return new CursorPageResult<>(items, nextCursor, hasMore);
        });
    }

    /**
     * 我的公告详情：校验可见性，按精确→语言主标签→默认语言回退取标题与清洗后的 HTML 正文，附附件列表。
     *
     * @param id 公告 ID
     * @return 详情
     */
    public MyAnnouncementDetailDto myDetail(long id) {
        long tenantId = context.requireTenantId();
        long userId = NotifyUserSupport.requireUserId(context);
        Instant now = context.now();
        return transactions.read(() -> {
            NotifyAnnouncementPo po = announcementMapper().selectVisibleById(tenantId, userId, id, now);
            if (po == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_NOT_VISIBLE);
            }
            List<NotifyAnnouncementI18nPo> contents = i18nMapper().selectByAnnouncementId(tenantId, id);
            String defaultLocale = properties.getNotify().getDefaultLocale();
            String requested = NotifyLocaleSupport.resolveRequestLocale(null, properties.getNotify());
            NotifyAnnouncementI18nPo content = pickContent(contents, requested, defaultLocale);
            NotifyAnnouncementReadPo read = readMapper().selectByAnnouncementAndUser(tenantId, id, userId);
            return new MyAnnouncementDetailDto(po.id, content == null ? "" : content.title,
                    content == null ? "" : content.content, content == null ? defaultLocale : content.locale,
                    po.category, po.priority, po.pinned != null && po.pinned == 1, po.publishAt, po.expireAt,
                    read != null, read == null ? null : read.readAt, loadFiles(tenantId, po.id));
        });
    }

    /**
     * 标记我的公告已读：先校验可见性，再幂等插入已读记录（重复返回原 readAt）。
     *
     * @param id 公告 ID
     * @return 已读回执
     */
    public ReadResponse markRead(long id) {
        long tenantId = context.requireTenantId();
        long userId = NotifyUserSupport.requireUserId(context);
        Instant now = context.now();
        return transactions.execute(() -> {
            NotifyAnnouncementPo po = announcementMapper().selectVisibleById(tenantId, userId, id, now);
            if (po == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_NOT_VISIBLE);
            }
            NotifyAnnouncementReadPo existing = readMapper().selectByAnnouncementAndUser(tenantId, id, userId);
            if (existing != null) {
                return new ReadResponse(id, existing.readAt);
            }
            NotifyAnnouncementReadPo po2 = new NotifyAnnouncementReadPo();
            po2.tenantId = tenantId;
            po2.announcementId = id;
            po2.userId = userId;
            po2.readAt = now;
            po2.createTime = now;
            try {
                readMapper().insert(po2);
                return new ReadResponse(id, now);
            } catch (DuplicateKeyException ex) {
                // 并发重复已读：回查原记录时间
                NotifyAnnouncementReadPo raced = readMapper().selectByAnnouncementAndUser(tenantId, id, userId);
                return new ReadResponse(id, raced == null ? now : raced.readAt);
            }
        });
    }

    /**
     * 当前用户可见未读公告数（供未读汇总使用）。
     *
     * @return 可见未读公告数
     */
    public long countUnreadAnnouncements() {
        long tenantId = context.requireTenantId();
        long userId = NotifyUserSupport.requireUserId(context);
        Instant now = context.now();
        return transactions.read(() -> announcementMapper().countVisibleUnread(tenantId, userId, now));
    }

    // ------------------------------------------------------------------ 调度（供外部调度器/测试调用）

    /**
     * 定时发布到期公告：SCHEDULED 且 publish_at<=now → PUBLISHED（CAS，记录 published_at）。
     *
     * @return 本次发布数量
     */
    public int publishDueAnnouncements() {
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        List<NotifyAnnouncementPo> due = transactions.read(() -> announcementMapper()
                .selectDueScheduled(tenantId, now, DUE_BATCH_SIZE));
        int count = 0;
        for (NotifyAnnouncementPo po : due) {
            int updated = transactions.execute(() -> announcementMapper().casScheduledToPublished(tenantId, po.id,
                    po.version == null ? 0 : po.version, now, context.actorId(), actorName()));
            if (updated > 0) {
                count++;
            }
        }
        return count;
    }

    /**
     * 定时过期公告：PUBLISHED 且 expire_at<=now → EXPIRED（CAS）。
     *
     * @return 本次过期数量
     */
    public int expireDueAnnouncements() {
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        List<NotifyAnnouncementPo> due = transactions.read(() -> announcementMapper()
                .selectDueExpired(tenantId, now, DUE_BATCH_SIZE));
        int count = 0;
        for (NotifyAnnouncementPo po : due) {
            int updated = transactions.execute(() -> announcementMapper().casToExpired(tenantId, po.id, ST_PUBLISHED,
                    po.version == null ? 0 : po.version, now, context.actorId(), actorName()));
            if (updated > 0) {
                count++;
            }
        }
        return count;
    }

    // ------------------------------------------------------------------ 内部方法

    /**
     * 校验并规范化创建/编辑请求。
     *
     * @param request 请求
     * @return 规范化结果
     */
    private Normalized normalize(UpsertAnnouncementRequest request) {
        if (request == null) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "request");
        }
        String code = request.announcementCode() == null ? null : request.announcementCode().trim();
        if (code == null || !CODE_PATTERN.matcher(code).matches()) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "announcementCode");
        }
        String category = upperOrDefault(request.category(), DEFAULT_CATEGORY);
        if (!CATEGORY_PATTERN.matcher(category).matches()) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "category");
        }
        String priority = upperOrDefault(request.priority(), DEFAULT_PRIORITY);
        if (!PRIORITIES.contains(priority)) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "priority");
        }
        boolean pinned = Boolean.TRUE.equals(request.pinned());
        String audienceType = upperOrDefault(request.audienceType(), "ALL");
        if (!"ALL".equals(audienceType) && !"USER".equals(audienceType)) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "audienceType");
        }
        Instant publishAt = request.publishAt();
        Instant expireAt = request.expireAt();
        if (publishAt != null && expireAt != null && !expireAt.isAfter(publishAt)) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "expireAt");
        }
        // 多语言内容：locale 必须在 supportedLocales，标题纯文本，正文白名单清洗
        List<AnnouncementContentRequest> rawContents = request.contents();
        if (rawContents == null || rawContents.isEmpty()) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID);
        }
        String defaultLocale = properties.getNotify().getDefaultLocale();
        int maxContentLength = properties.getNotify().getMaxAnnouncementContentLength();
        List<AnnouncementContentDto> contents = new ArrayList<>();
        Set<String> seenLocales = new LinkedHashSet<>();
        for (AnnouncementContentRequest raw : rawContents) {
            if (raw == null || raw.locale() == null || raw.locale().isBlank()) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "locale");
            }
            String locale = NotifyLocaleSupport.requireSupported(raw.locale(), properties.getNotify());
            if (!seenLocales.add(locale)) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "contents");
            }
            String title = AnnouncementHtmlSupport.requirePlainTitle(raw.title());
            String content = AnnouncementHtmlSupport.sanitize(raw.content(), maxContentLength);
            contents.add(new AnnouncementContentDto(locale, title, content));
        }
        if (!seenLocales.contains(defaultLocale)) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID);
        }
        // 受众
        List<Long> targets;
        if ("USER".equals(audienceType)) {
            targets = dedupeIds(request.targetUserIds());
            if (targets.isEmpty()) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_AUDIENCE_EMPTY);
            }
            if (targets.stream().anyMatch(v -> v == null || v <= 0)) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "targetUserIds");
            }
        } else {
            if (request.targetUserIds() != null && !request.targetUserIds().isEmpty()) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "targetUserIds");
            }
            targets = List.of();
        }
        // 附件
        List<Long> fileIds = dedupeIds(request.fileIds());
        if (fileIds.stream().anyMatch(v -> v == null || v <= 0)) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "fileIds");
        }
        if (fileIds.size() > properties.getNotify().getMaxAnnouncementAttachments()) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_TOO_MANY_ATTACHMENTS);
        }
        return new Normalized(code, category, priority, pinned, audienceType, targets, publishAt, expireAt,
                contents, fileIds);
    }

    /**
     * 替换公告子表（多语言/目标/附件）并同步附件绑定关系。
     *
     * @param tenantId 租户 ID
     * @param announcementId 公告 ID
     * @param n 规范化请求
     * @param now 当前时刻
     * @param initialCreate 是否首次创建（记录创建/更新人）
     */
    private void replaceChildren(long tenantId, long announcementId, Normalized n, Instant now, boolean initialCreate) {
        i18nMapper().deleteByAnnouncementId(tenantId, announcementId);
        for (AnnouncementContentDto c : n.contents) {
            NotifyAnnouncementI18nPo po = new NotifyAnnouncementI18nPo();
            po.tenantId = tenantId;
            po.announcementId = announcementId;
            po.locale = c.locale();
            po.title = c.title();
            po.content = c.content();
            po.createTime = now;
            po.updateTime = now;
            i18nMapper().insert(po);
        }
        targetMapper().deleteByAnnouncementId(tenantId, announcementId);
        for (Long userId : n.targetUserIds) {
            NotifyAnnouncementTargetPo po = new NotifyAnnouncementTargetPo();
            po.tenantId = tenantId;
            po.announcementId = announcementId;
            po.userId = userId;
            po.createTime = now;
            targetMapper().insert(po);
        }
        // 附件绑定差异：旧有新无 → unbind；新有旧无（或未绑定）→ bind
        String bizId = String.valueOf(announcementId);
        List<NotifyAnnouncementFilePo> oldFiles = fileMapper().selectByAnnouncementId(tenantId, announcementId);
        Set<Long> oldIds = new LinkedHashSet<>();
        for (NotifyAnnouncementFilePo f : oldFiles) {
            oldIds.add(f.fileId);
        }
        Set<Long> newIds = new LinkedHashSet<>(n.fileIds);
        Set<Long> boundIds = new LinkedHashSet<>();
        for (FileBindingDto b : fileFacade.listByBiz(FILE_BIZ_TYPE, bizId)) {
            boundIds.add(b.fileId());
        }
        for (Long oldId : oldIds) {
            if (!newIds.contains(oldId) && boundIds.contains(oldId)) {
                fileFacade.unbind(new FileUnbindCommand(oldId, FILE_BIZ_TYPE, bizId, FILE_USAGE_TYPE));
            }
        }
        // 先绑定新附件：bind 内部校验文件在本租户存在且可用，不存在抛 COMMON_FILE_NOT_FOUND(404)；
        // 必须先于 notify_announcement_file 插入执行，否则不存在的 fileId 会触发外键约束异常（HTTP 500）
        for (Long fileId : n.fileIds) {
            if (!boundIds.contains(fileId)) {
                fileFacade.bind(new FileBindCommand(fileId, FILE_BIZ_TYPE, bizId, FILE_USAGE_TYPE));
            }
        }
        fileMapper().deleteByAnnouncementId(tenantId, announcementId);
        int order = 0;
        for (Long fileId : n.fileIds) {
            NotifyAnnouncementFilePo po = new NotifyAnnouncementFilePo();
            po.tenantId = tenantId;
            po.announcementId = announcementId;
            po.fileId = fileId;
            po.sortOrder = order++;
            po.createTime = now;
            fileMapper().insert(po);
        }
    }

    /**
     * 组装管理端详情。
     *
     * @param tenantId 租户 ID
     * @param po 公告主档
     * @return 管理端详情
     */
    private AnnouncementAdminDetailDto buildDetail(long tenantId, NotifyAnnouncementPo po) {
        List<AnnouncementContentDto> contents = i18nMapper().selectByAnnouncementId(tenantId, po.id).stream()
                .map(c -> new AnnouncementContentDto(c.locale, c.title, c.content)).toList();
        List<Long> targetUserIds = targetMapper().selectUserIds(tenantId, po.id);
        List<AnnouncementFileDto> files = loadFiles(tenantId, po.id);
        return new AnnouncementAdminDetailDto(po.id, po.announcementCode, po.category, po.priority,
                po.pinned != null && po.pinned == 1, po.status, po.audienceType, po.publishAt, po.expireAt,
                po.publishedAt, po.withdrawnAt, po.publisherId, po.publisherName, po.withdrawerId, po.withdrawerName,
                po.creatorId, po.creatorName, po.createTime, po.updaterId, po.updaterName, po.updateTime, po.version,
                contents, targetUserIds, files);
    }

    /**
     * 加载公告附件：主序取公告附件表，名称/大小/类型取自 FileFacade 绑定信息。
     *
     * @param tenantId 租户 ID
     * @param announcementId 公告 ID
     * @return 附件列表
     */
    private List<AnnouncementFileDto> loadFiles(long tenantId, long announcementId) {
        List<NotifyAnnouncementFilePo> rows = fileMapper().selectByAnnouncementId(tenantId, announcementId);
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, FileBindingDto> bindings = new LinkedHashMap<>();
        for (FileBindingDto b : fileFacade.listByBiz(FILE_BIZ_TYPE, String.valueOf(announcementId))) {
            bindings.put(b.fileId(), b);
        }
        List<AnnouncementFileDto> result = new ArrayList<>();
        for (NotifyAnnouncementFilePo row : rows) {
            FileBindingDto b = bindings.get(row.fileId);
            result.add(new AnnouncementFileDto(row.fileId, b == null ? null : b.originalName(),
                    b == null ? null : b.sizeBytes(), b == null ? null : b.contentType()));
        }
        return result;
    }

    /**
     * 批量查询并分组多语言内容。
     *
     * @param tenantId 租户 ID
     * @param ids 公告 ID 列表
     * @return 公告 ID → 多语言列表
     */
    private Map<Long, List<NotifyAnnouncementI18nPo>> groupI18n(long tenantId, List<Long> ids) {
        Map<Long, List<NotifyAnnouncementI18nPo>> map = new LinkedHashMap<>();
        if (ids == null || ids.isEmpty()) {
            return map;
        }
        for (NotifyAnnouncementI18nPo c : i18nMapper().selectByAnnouncementIds(tenantId, ids)) {
            map.computeIfAbsent(c.announcementId, k -> new ArrayList<>()).add(c);
        }
        return map;
    }

    /**
     * 多语言回退：精确→语言主标签→默认语言。
     *
     * @param contents 多语言列表
     * @param requested 期望 locale
     * @param defaultLocale 默认 locale
     * @return 命中的内容或 null
     */
    private NotifyAnnouncementI18nPo pickContent(List<NotifyAnnouncementI18nPo> contents, String requested,
                                                 String defaultLocale) {
        if (contents == null || contents.isEmpty()) {
            return null;
        }
        List<String> locales = contents.stream().map(c -> c.locale).toList();
        String hit = NotifyLocaleSupport.resolveContentLocale(locales, requested, defaultLocale);
        if (hit != null) {
            for (NotifyAnnouncementI18nPo c : contents) {
                if (hit.equals(c.locale)) {
                    return c;
                }
            }
        }
        return contents.get(0);
    }

    /**
     * 判断内容是否包含指定语言（忽略大小写）。
     *
     * @param contents 多语言列表
     * @param locale 语言
     * @return 是否包含
     */
    private static boolean hasLocale(List<NotifyAnnouncementI18nPo> contents, String locale) {
        return contents.stream().anyMatch(c -> c.locale != null && c.locale.equalsIgnoreCase(locale));
    }

    /**
     * 优先级数值化：URGENT=4、HIGH=3、NORMAL=2、LOW=1。
     *
     * @param priority 优先级
     * @return 排序权值
     */
    private static int priorityRank(String priority) {
        if (priority == null) {
            return 1;
        }
        return switch (priority) {
            case "URGENT" -> 4;
            case "HIGH" -> 3;
            case "NORMAL" -> 2;
            default -> 1;
        };
    }

    /**
     * 编码公告游标：base64url(pinned|priorityRank|publishAtMillis|id)。
     *
     * @param pinned 是否置顶（0/1）
     * @param rank 优先级权值
     * @param publishAt 发布时间
     * @param id 公告 ID
     * @return 不透明游标
     */
    private static String encodeCursor(int pinned, int rank, Instant publishAt, long id) {
        String raw = pinned + "|" + rank + "|" + publishAt.toEpochMilli() + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 解码公告游标；非法游标抛 COMMON_VALIDATION_ERROR。
     *
     * @param cursor 游标字符串
     * @return 解析结果，空游标返回 null
     */
    private static Cursor decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor.trim()), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", -1);
            if (parts.length != 4) {
                throw new IllegalArgumentException("cursor parts");
            }
            int pinned = Integer.parseInt(parts[0]);
            int rank = Integer.parseInt(parts[1]);
            long millis = Long.parseLong(parts[2]);
            long id = Long.parseLong(parts[3]);
            if ((pinned != 0 && pinned != 1) || rank < 1 || rank > 4 || id <= 0 || millis < 0) {
                throw new IllegalArgumentException("cursor range");
            }
            return new Cursor(pinned, rank, millis, id);
        } catch (IllegalArgumentException ex) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "cursor");
        }
    }

    /**
     * 规范化分页大小：默认 20，上限 100，非正数报参数错误。
     *
     * @param size 请求条数
     * @return 生效条数
     */
    private static int normalizeSize(Integer size) {
        if (size == null) {
            return DEFAULT_SIZE;
        }
        if (size < 1) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "size");
        }
        return Math.min(size, MAX_SIZE);
    }

    /**
     * ID 列表去重（保留首次出现顺序，跳过 null 以便后续统一校验）。
     *
     * @param ids 原始 ID 列表
     * @return 去重后的列表
     */
    private static List<Long> dedupeIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return new ArrayList<>();
        }
        return new ArrayList<>(new LinkedHashSet<>(ids));
    }

    /**
     * 操作人姓名：有操作人时取上下文姓名，否则 SYSTEM。
     *
     * @return 操作人姓名
     */
    private String actorName() {
        long actorId = context.actorId();
        if (actorId <= 0) {
            return "SYSTEM";
        }
        String name = context.actorName();
        if (name == null || name.isBlank() || "system".equalsIgnoreCase(name)) {
            return String.valueOf(actorId);
        }
        return name;
    }

    /**
     * 发布人姓名：无操作人时 SYSTEM。
     *
     * @return 发布人姓名
     */
    private String publisherName() {
        return actorName();
    }

    /**
     * 字符串去空白转大写，空值返回 null。
     *
     * @param value 原始值
     * @return 大写值或 null
     */
    private static String upperOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * 字符串去空白转大写，空值返回默认值。
     *
     * @param value 原始值
     * @param defaultValue 默认值
     * @return 大写值或默认值
     */
    private static String upperOrDefault(String value, String defaultValue) {
        String v = upperOrNull(value);
        return v == null ? defaultValue : v;
    }

    /** @return 公告主档 Mapper */
    private NotifyAnnouncementMapper announcementMapper() {
        return persistence.mapper(NotifyAnnouncementMapper.class);
    }

    /** @return 公告多语言 Mapper */
    private NotifyAnnouncementI18nMapper i18nMapper() {
        return persistence.mapper(NotifyAnnouncementI18nMapper.class);
    }

    /** @return 公告目标用户 Mapper */
    private NotifyAnnouncementTargetMapper targetMapper() {
        return persistence.mapper(NotifyAnnouncementTargetMapper.class);
    }

    /** @return 公告已读记录 Mapper */
    private NotifyAnnouncementReadMapper readMapper() {
        return persistence.mapper(NotifyAnnouncementReadMapper.class);
    }

    /** @return 公告附件 Mapper */
    private NotifyAnnouncementFileMapper fileMapper() {
        return persistence.mapper(NotifyAnnouncementFileMapper.class);
    }

    /**
     * 规范化后的公告请求。
     *
     * @param code 公告编码
     * @param category 分类
     * @param priority 优先级
     * @param pinned 是否置顶
     * @param audienceType 受众类型
     * @param targetUserIds 去重后的目标用户
     * @param publishAt 计划发布时刻
     * @param expireAt 过期时刻
     * @param contents 清洗后的多语言内容
     * @param fileIds 去重后的附件文件 ID
     */
    private record Normalized(String code, String category, String priority, boolean pinned, String audienceType,
                              List<Long> targetUserIds, Instant publishAt, Instant expireAt,
                              List<AnnouncementContentDto> contents, List<Long> fileIds) {
    }

    /**
     * 解析后的公告游标。
     *
     * @param pinned 是否置顶（0/1）
     * @param rank 优先级权值
     * @param publishAtMillis 发布时刻毫秒
     * @param id 公告 ID
     */
    private record Cursor(int pinned, int rank, long publishAtMillis, long id) {
    }
}
