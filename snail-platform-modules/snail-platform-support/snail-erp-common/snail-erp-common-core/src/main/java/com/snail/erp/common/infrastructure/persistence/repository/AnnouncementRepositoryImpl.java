package com.snail.erp.common.infrastructure.persistence.repository;

import com.snail.erp.common.application.repository.AnnouncementRepository;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.snail.erp.common.application.notify.model.AnnouncementContentData;
import com.snail.erp.common.application.notify.model.AnnouncementData;
import com.snail.erp.common.application.notify.model.AnnouncementFeedItem;
import com.snail.erp.common.application.notify.model.AnnouncementWithContents;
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
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/**
 * 公告持久化仓库：封装公告主表、多语言、受众、附件关联与已读记录的 Mapper 访问及 PO 转换。
 */
@Repository
public class AnnouncementRepositoryImpl implements AnnouncementRepository {

    /** 公告主表 Mapper。 */
    private final NotifyAnnouncementMapper announcementMapper;
    /** 公告多语言 Mapper。 */
    private final NotifyAnnouncementI18nMapper i18nMapper;
    /** 公告受众 Mapper。 */
    private final NotifyAnnouncementTargetMapper targetMapper;
    /** 公告已读 Mapper。 */
    private final NotifyAnnouncementReadMapper readMapper;
    /** 公告附件关联 Mapper。 */
    private final NotifyAnnouncementFileMapper fileMapper;

    /**
     * 创建公告仓库。
     *
     * @param announcementMapper 公告主表 Mapper
     * @param i18nMapper 公告多语言 Mapper
     * @param targetMapper 公告受众 Mapper
     * @param readMapper 公告已读 Mapper
     * @param fileMapper 公告附件关联 Mapper
     */
    public AnnouncementRepositoryImpl(NotifyAnnouncementMapper announcementMapper,
                                      NotifyAnnouncementI18nMapper i18nMapper,
                                      NotifyAnnouncementTargetMapper targetMapper,
                                      NotifyAnnouncementReadMapper readMapper,
                                      NotifyAnnouncementFileMapper fileMapper) {
        this.announcementMapper = announcementMapper;
        this.i18nMapper = i18nMapper;
        this.targetMapper = targetMapper;
        this.readMapper = readMapper;
        this.fileMapper = fileMapper;
    }

    @Override
    public AnnouncementData selectByCode(long tenantId, String announcementCode) {
        return toData(announcementMapper.selectByCode(tenantId, announcementCode));
    }

    @Override
    public void insert(AnnouncementData data) {
        NotifyAnnouncementPo po = toPo(data);
        announcementMapper.insert(po);
        data.id = po.id;
    }

    @Override
    public AnnouncementData selectByIdAndTenant(long tenantId, long id) {
        return toData(announcementMapper.selectByIdAndTenant(tenantId, id));
    }

    @Override
    public AnnouncementData selectByIdAndTenantForUpdate(long tenantId, long id) {
        return toData(announcementMapper.selectByIdAndTenantForUpdate(tenantId, id));
    }

    @Override
    public List<AnnouncementWithContents> listAdmin(long tenantId, String status, String category) {
        QueryWrapper<NotifyAnnouncementPo> wrapper = new QueryWrapper<>();
        wrapper.eq("tenant_id", tenantId);
        if (status != null) {
            wrapper.eq("status", status);
        }
        if (category != null) {
            wrapper.eq("category", category);
        }
        wrapper.orderByDesc("create_time").orderByDesc("id");
        List<NotifyAnnouncementPo> all = announcementMapper.selectList(wrapper);
        Map<Long, List<AnnouncementContentData>> i18nBy = new LinkedHashMap<>();
        if (!all.isEmpty()) {
            for (NotifyAnnouncementI18nPo c : i18nMapper.selectByAnnouncementIds(tenantId,
                    all.stream().map(p -> p.id).toList())) {
                i18nBy.computeIfAbsent(c.announcementId, k -> new ArrayList<>()).add(toContent(c));
            }
        }
        List<AnnouncementWithContents> result = new ArrayList<>(all.size());
        for (NotifyAnnouncementPo po : all) {
            AnnouncementWithContents row = new AnnouncementWithContents();
            row.announcement = toData(po);
            row.contents = i18nBy.getOrDefault(po.id, List.of());
            result.add(row);
        }
        return result;
    }

    @Override
    public int updateEditableHeader(long tenantId, long id, String category, String priority, int pinned,
                                    String audienceType, Instant publishAt, Instant expireAt, long actorId,
                                    String actorName, Instant now, int expectedVersion) {
        return announcementMapper.updateEditableHeader(tenantId, id, category, priority, pinned, audienceType,
                publishAt, expireAt, actorId, actorName, now, expectedVersion);
    }

    @Override
    public int updatePublish(long tenantId, long id, String status, Instant publishAt, Instant publishedAt,
                             long publisherId, String publisherName, long actorId, String actorName, Instant now,
                             int expectedVersion) {
        return announcementMapper.updatePublish(tenantId, id, status, publishAt, publishedAt, publisherId,
                publisherName, actorId, actorName, now, expectedVersion);
    }

    @Override
    public int casToWithdrawn(long tenantId, long id, long actorId, String actorName, Instant now,
                              int expectedVersion) {
        return announcementMapper.casToWithdrawn(tenantId, id, actorId, actorName, now, expectedVersion);
    }

    @Override
    public AnnouncementData selectVisibleById(long tenantId, long userId, long id, Instant now) {
        return toData(announcementMapper.selectVisibleById(tenantId, userId, id, now));
    }

    @Override
    public List<AnnouncementFeedItem> selectFeed(long tenantId, long userId, Instant now, String category,
                                                 boolean unreadOnly, boolean hasCursor, int cursorPinned,
                                                 int cursorRank, Instant cursorPublishAt, long cursorId, int limit) {
        List<AnnouncementFeedRow> rows = announcementMapper.selectFeed(tenantId, userId, now, category, unreadOnly,
                hasCursor, cursorPinned, cursorRank, cursorPublishAt, cursorId, limit);
        List<AnnouncementFeedItem> result = new ArrayList<>(rows.size());
        for (AnnouncementFeedRow row : rows) {
            AnnouncementFeedItem item = new AnnouncementFeedItem();
            item.id = row.id;
            item.announcementCode = row.announcementCode;
            item.category = row.category;
            item.priority = row.priority;
            item.pinned = row.pinned;
            item.publishAt = row.publishAt;
            item.expireAt = row.expireAt;
            item.readAt = row.readAt;
            result.add(item);
        }
        return result;
    }

    @Override
    public long countVisibleUnread(long tenantId, long userId, Instant now) {
        return announcementMapper.countVisibleUnread(tenantId, userId, now);
    }

    @Override
    public List<AnnouncementData> selectDueScheduled(long tenantId, Instant now, int limit) {
        return toDataList(announcementMapper.selectDueScheduled(tenantId, now, limit));
    }

    @Override
    public List<AnnouncementData> selectDueExpired(long tenantId, Instant now, int limit) {
        return toDataList(announcementMapper.selectDueExpired(tenantId, now, limit));
    }

    @Override
    public int casScheduledToPublished(long tenantId, long id, int expectedVersion, Instant now, long actorId,
                                       String actorName) {
        return announcementMapper.casScheduledToPublished(tenantId, id, expectedVersion, now, actorId, actorName);
    }

    @Override
    public int casToExpired(long tenantId, long id, String fromStatus, int expectedVersion, Instant now,
                            long actorId, String actorName) {
        return announcementMapper.casToExpired(tenantId, id, fromStatus, expectedVersion, now, actorId, actorName);
    }

    @Override
    public List<AnnouncementContentData> listContents(long tenantId, long announcementId) {
        List<NotifyAnnouncementI18nPo> rows = i18nMapper.selectByAnnouncementId(tenantId, announcementId);
        List<AnnouncementContentData> result = new ArrayList<>(rows.size());
        for (NotifyAnnouncementI18nPo row : rows) {
            result.add(toContent(row));
        }
        return result;
    }

    @Override
    public Map<Long, List<AnnouncementContentData>> groupContents(long tenantId, Collection<Long> announcementIds) {
        Map<Long, List<AnnouncementContentData>> map = new LinkedHashMap<>();
        if (announcementIds == null || announcementIds.isEmpty()) {
            return map;
        }
        for (NotifyAnnouncementI18nPo c : i18nMapper.selectByAnnouncementIds(tenantId, announcementIds)) {
            map.computeIfAbsent(c.announcementId, k -> new ArrayList<>()).add(toContent(c));
        }
        return map;
    }

    @Override
    public void deleteContents(long tenantId, long announcementId) {
        i18nMapper.deleteByAnnouncementId(tenantId, announcementId);
    }

    @Override
    public void insertContent(long tenantId, long announcementId, String locale, String title, String content,
                              Instant now) {
        NotifyAnnouncementI18nPo po = new NotifyAnnouncementI18nPo();
        po.tenantId = tenantId;
        po.announcementId = announcementId;
        po.locale = locale;
        po.title = title;
        po.content = content;
        po.createTime = now;
        po.updateTime = now;
        i18nMapper.insert(po);
    }

    @Override
    public long countTargets(long tenantId, long announcementId) {
        return targetMapper.countByAnnouncementId(tenantId, announcementId);
    }

    @Override
    public List<Long> listTargetUserIds(long tenantId, long announcementId) {
        return targetMapper.selectUserIds(tenantId, announcementId);
    }

    @Override
    public void deleteTargets(long tenantId, long announcementId) {
        targetMapper.deleteByAnnouncementId(tenantId, announcementId);
    }

    @Override
    public void insertTarget(long tenantId, long announcementId, long userId, Instant now) {
        NotifyAnnouncementTargetPo po = new NotifyAnnouncementTargetPo();
        po.tenantId = tenantId;
        po.announcementId = announcementId;
        po.userId = userId;
        po.createTime = now;
        targetMapper.insert(po);
    }

    @Override
    public List<Long> listAttachmentFileIds(long tenantId, long announcementId) {
        List<NotifyAnnouncementFilePo> rows = fileMapper.selectByAnnouncementId(tenantId, announcementId);
        List<Long> result = new ArrayList<>(rows.size());
        for (NotifyAnnouncementFilePo row : rows) {
            result.add(row.fileId);
        }
        return result;
    }

    @Override
    public void deleteAttachments(long tenantId, long announcementId) {
        fileMapper.deleteByAnnouncementId(tenantId, announcementId);
    }

    @Override
    public void insertAttachment(long tenantId, long announcementId, long fileId, int sortOrder, Instant now) {
        NotifyAnnouncementFilePo po = new NotifyAnnouncementFilePo();
        po.tenantId = tenantId;
        po.announcementId = announcementId;
        po.fileId = fileId;
        po.sortOrder = sortOrder;
        po.createTime = now;
        fileMapper.insert(po);
    }

    @Override
    public Instant selectReadAt(long tenantId, long announcementId, long userId) {
        NotifyAnnouncementReadPo po = readMapper.selectByAnnouncementAndUser(tenantId, announcementId, userId);
        return po == null ? null : po.readAt;
    }

    @Override
    public void insertRead(long tenantId, long announcementId, long userId, Instant readAt, Instant createTime) {
        NotifyAnnouncementReadPo po = new NotifyAnnouncementReadPo();
        po.tenantId = tenantId;
        po.announcementId = announcementId;
        po.userId = userId;
        po.readAt = readAt;
        po.createTime = createTime;
        readMapper.insert(po);
    }

    @Override
    public long countReads(long tenantId, long announcementId) {
        return readMapper.countByAnnouncementId(tenantId, announcementId);
    }

    /**
     * 公告 PO 转应用层数据。
     */
    private static AnnouncementData toData(NotifyAnnouncementPo po) {
        if (po == null) {
            return null;
        }
        AnnouncementData data = new AnnouncementData();
        data.id = po.id;
        data.tenantId = po.tenantId;
        data.announcementCode = po.announcementCode;
        data.category = po.category;
        data.priority = po.priority;
        data.pinned = po.pinned;
        data.status = po.status;
        data.audienceType = po.audienceType;
        data.publishAt = po.publishAt;
        data.expireAt = po.expireAt;
        data.publishedAt = po.publishedAt;
        data.withdrawnAt = po.withdrawnAt;
        data.publisherId = po.publisherId;
        data.publisherName = po.publisherName;
        data.withdrawerId = po.withdrawerId;
        data.withdrawerName = po.withdrawerName;
        data.creatorId = po.creatorId;
        data.creatorName = po.creatorName;
        data.createTime = po.createTime;
        data.updaterId = po.updaterId;
        data.updaterName = po.updaterName;
        data.updateTime = po.updateTime;
        data.version = po.version;
        return data;
    }

    /**
     * 公告应用层数据转 PO。
     */
    private static NotifyAnnouncementPo toPo(AnnouncementData data) {
        NotifyAnnouncementPo po = new NotifyAnnouncementPo();
        po.id = data.id;
        po.tenantId = data.tenantId;
        po.announcementCode = data.announcementCode;
        po.category = data.category;
        po.priority = data.priority;
        po.pinned = data.pinned;
        po.status = data.status;
        po.audienceType = data.audienceType;
        po.publishAt = data.publishAt;
        po.expireAt = data.expireAt;
        po.publishedAt = data.publishedAt;
        po.withdrawnAt = data.withdrawnAt;
        po.publisherId = data.publisherId;
        po.publisherName = data.publisherName;
        po.withdrawerId = data.withdrawerId;
        po.withdrawerName = data.withdrawerName;
        po.creatorId = data.creatorId;
        po.creatorName = data.creatorName;
        po.createTime = data.createTime;
        po.updaterId = data.updaterId;
        po.updaterName = data.updaterName;
        po.updateTime = data.updateTime;
        po.version = data.version;
        return po;
    }

    /**
     * 公告主表 PO 列表转应用层数据列表。
     */
    private static List<AnnouncementData> toDataList(List<NotifyAnnouncementPo> list) {
        List<AnnouncementData> result = new ArrayList<>(list.size());
        for (NotifyAnnouncementPo po : list) {
            result.add(toData(po));
        }
        return result;
    }

    /**
     * 多语言内容 PO 转应用层数据。
     */
    private static AnnouncementContentData toContent(NotifyAnnouncementI18nPo po) {
        AnnouncementContentData data = new AnnouncementContentData();
        data.announcementId = po.announcementId;
        data.locale = po.locale;
        data.title = po.title;
        data.content = po.content;
        return data;
    }
}
