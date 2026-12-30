package com.snail.erp.common.application.notify;

import com.snail.erp.common.api.dto.CursorPageResult;
import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.notify.InboxMessageDetailDto;
import com.snail.erp.common.api.notify.InboxMessageDto;
import com.snail.erp.common.api.notify.ReadAllResponse;
import com.snail.erp.common.api.notify.UnreadSummaryDto;
import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonPersistence;
import com.snail.erp.common.config.CommonTransactions;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyAnnouncementMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyInboxMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.row.InboxMessageRow;
import com.snail.platform.framework.core.error.BizException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * 站内信收件箱服务（「我的」接口）：列表、详情、已读、全部已读、归档、软删除与未读汇总。
 * 所有操作的用户 ID 只取当前安全上下文，且数据范围限定为本人。
 */
@Service
public class NotificationInboxService {

    /** 默认分页大小。 */
    private static final int DEFAULT_SIZE = 20;
    /** 最大分页大小。 */
    private static final int MAX_SIZE = 100;
    /** 列表摘要最大长度。 */
    private static final int SUMMARY_LENGTH = 120;
    /** 连续空白压缩。 */
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    /** 持久化入口。 */
    private final CommonPersistence persistence;
    /** 模块事务模板。 */
    private final CommonTransactions transactions;
    /** 可信上下文。 */
    private final CommonContext context;

    /**
     * 创建收件箱服务。
     *
     * @param persistence 持久化入口
     * @param transactions 模块事务模板
     * @param context 可信上下文
     */
    public NotificationInboxService(CommonPersistence persistence, CommonTransactions transactions,
                                    CommonContext context) {
        this.persistence = persistence;
        this.transactions = transactions;
        this.context = context;
    }

    /**
     * 我的通知列表：按 inbox.create_time DESC, inbox.id DESC 游标分页；仅本人、未删除、未归档、未过期。
     *
     * @param unreadOnly 是否仅未读
     * @param category 分类过滤
     * @param cursor 不透明游标（base64url(createTimeMillis|id)）
     * @param size 每页条数（默认 20，最大 100）
     * @return 游标分页结果
     */
    public CursorPageResult<InboxMessageDto> listMyNotifications(boolean unreadOnly, String category, String cursor,
                                                                 Integer size) {
        long tenantId = context.requireTenantId();
        long userId = NotifyUserSupport.requireUserId(context);
        Instant now = context.now();
        int pageSize = normalizeSize(size);
        String cat = upperOrNull(category);
        InboxCursor decoded = decodeCursor(cursor);
        return transactions.read(() -> {
            List<InboxMessageRow> rows = inboxMapper().selectInboxMessages(tenantId, userId, now, unreadOnly, cat,
                    decoded != null, decoded == null ? null : Instant.ofEpochMilli(decoded.timeMillis),
                    decoded == null ? 0L : decoded.id, pageSize + 1);
            boolean hasMore = rows.size() > pageSize;
            List<InboxMessageRow> pageRows = hasMore ? rows.subList(0, pageSize) : rows;
            List<InboxMessageDto> items = new ArrayList<>();
            for (InboxMessageRow row : pageRows) {
                items.add(toDto(row));
            }
            String nextCursor = null;
            if (hasMore && !pageRows.isEmpty()) {
                InboxMessageRow last = pageRows.get(pageRows.size() - 1);
                nextCursor = encodeCursor(last.createTime, last.id);
            }
            return new CursorPageResult<>(items, nextCursor, hasMore);
        });
    }

    /**
     * 我的通知详情：仅本人、未删除、未过期、消息未取消。
     *
     * @param id 收件箱条目 ID
     * @return 详情
     */
    public InboxMessageDetailDto getMyNotification(long id) {
        long tenantId = context.requireTenantId();
        long userId = NotifyUserSupport.requireUserId(context);
        Instant now = context.now();
        return transactions.read(() -> {
            InboxMessageRow row = inboxMapper().selectOwnMessage(tenantId, userId, id, now);
            if (row == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_MESSAGE_NOT_FOUND);
            }
            return new InboxMessageDetailDto(row.id, row.messageId, row.title, row.content, row.linkUrl, row.category,
                    row.priority, row.readAt != null, row.readAt, row.createTime, row.expireAt);
        });
    }

    /**
     * 标记单条通知已读：幂等，首次写入 read_at，后续返回原 read_at。
     *
     * @param id 收件箱条目 ID
     * @return 更新后的收件箱消息
     */
    public InboxMessageDto markRead(long id) {
        long tenantId = context.requireTenantId();
        long userId = NotifyUserSupport.requireUserId(context);
        Instant now = context.now();
        return transactions.execute(() -> {
            InboxMessageRow row = inboxMapper().selectOwnMessage(tenantId, userId, id, now);
            if (row == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_MESSAGE_NOT_FOUND);
            }
            if (row.readAt == null) {
                inboxMapper().markRead(tenantId, userId, id, now);
                row = inboxMapper().selectOwnMessage(tenantId, userId, id, now);
            }
            return toDto(row);
        });
    }

    /**
     * 全部标记已读：仅本人未读、未删除、未归档、未过期、消息未取消，可选分类过滤。
     *
     * @param category 分类过滤，可空
     * @return 更新条数
     */
    public ReadAllResponse markAllRead(String category) {
        long tenantId = context.requireTenantId();
        long userId = NotifyUserSupport.requireUserId(context);
        Instant now = context.now();
        String cat = upperOrNull(category);
        return transactions.execute(() -> {
            int updated = inboxMapper().markAllRead(tenantId, userId, cat, now);
            return new ReadAllResponse(updated);
        });
    }

    /**
     * 归档单条通知：重复归档幂等（保留原 archived_at）。
     *
     * @param id 收件箱条目 ID
     * @return 归档后的收件箱消息
     */
    public InboxMessageDto archive(long id) {
        long tenantId = context.requireTenantId();
        long userId = NotifyUserSupport.requireUserId(context);
        Instant now = context.now();
        return transactions.execute(() -> {
            InboxMessageRow row = inboxMapper().selectOwnMessage(tenantId, userId, id, now);
            if (row == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_MESSAGE_NOT_FOUND);
            }
            inboxMapper().archive(tenantId, userId, id, now);
            return toDto(inboxMapper().selectOwnMessage(tenantId, userId, id, now));
        });
    }

    /**
     * 软删除单条通知：重复删除幂等；不存在或不属于本人抛消息不存在。
     *
     * @param id 收件箱条目 ID
     */
    public void delete(long id) {
        long tenantId = context.requireTenantId();
        long userId = NotifyUserSupport.requireUserId(context);
        Instant now = context.now();
        transactions.execute(() -> {
            int updated = inboxMapper().softDelete(tenantId, userId, id, now);
            // 更新 0 行有两种可能：条目根本不存在（报错）或已软删除（幂等成功）；用计数区分
            if (updated == 0 && inboxMapper().countOwnRow(tenantId, userId, id) == 0) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_MESSAGE_NOT_FOUND);
            }
            // 已软删除的行再次删除视为幂等成功
            return null;
        });
    }

    /**
     * 未读汇总：站内信未读数 + 当前用户可见未读公告数。
     *
     * @return 未读汇总
     */
    public UnreadSummaryDto unreadSummary() {
        long tenantId = context.requireTenantId();
        long userId = NotifyUserSupport.requireUserId(context);
        Instant now = context.now();
        return transactions.read(() -> {
            long notificationUnread = inboxMapper().countUnread(tenantId, userId, now);
            long announcementUnread = persistence.mapper(NotifyAnnouncementMapper.class)
                    .countVisibleUnread(tenantId, userId, now);
            return new UnreadSummaryDto(notificationUnread, announcementUnread, notificationUnread + announcementUnread);
        });
    }

    /**
     * 行转列表 DTO：摘要为压缩空白并截断后的纯文本。
     *
     * @param row 收件箱联表行
     * @return 列表 DTO
     */
    private static InboxMessageDto toDto(InboxMessageRow row) {
        return new InboxMessageDto(row.id, row.messageId, row.title, summarize(row.content), row.linkUrl,
                row.category, row.priority, row.readAt != null, row.readAt, row.createTime, row.expireAt);
    }

    /**
     * 生成列表摘要：压缩空白并截断到 120 字符，超长追加省略号。
     *
     * @param content 纯文本正文
     * @return 摘要
     */
    private static String summarize(String content) {
        if (content == null || content.isEmpty()) {
            return "";
        }
        String text = WHITESPACE.matcher(content).replaceAll(" ").trim();
        if (text.length() <= SUMMARY_LENGTH) {
            return text;
        }
        return text.substring(0, SUMMARY_LENGTH) + "…";
    }

    /**
     * 规范化分页大小。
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
     * 编码收件箱游标：base64url(createTimeMillis|id)。
     *
     * @param createTime 收件箱创建时间
     * @param id 收件箱条目 ID
     * @return 不透明游标
     */
    private static String encodeCursor(Instant createTime, long id) {
        String raw = createTime.toEpochMilli() + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 解码收件箱游标；非法游标抛参数校验错误。
     *
     * @param cursor 游标字符串
     * @return 解析结果，空游标返回 null
     */
    private static InboxCursor decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor.trim()), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", -1);
            if (parts.length != 2) {
                throw new IllegalArgumentException("cursor parts");
            }
            long millis = Long.parseLong(parts[0]);
            long id = Long.parseLong(parts[1]);
            if (millis < 0 || id <= 0) {
                throw new IllegalArgumentException("cursor range");
            }
            return new InboxCursor(millis, id);
        } catch (IllegalArgumentException ex) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "cursor");
        }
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

    /** @return 收件箱 Mapper */
    private NotifyInboxMapper inboxMapper() {
        return persistence.mapper(NotifyInboxMapper.class);
    }

    /**
     * 解析后的收件箱游标。
     *
     * @param timeMillis 收件箱创建时刻毫秒
     * @param id 收件箱条目 ID
     */
    private record InboxCursor(long timeMillis, long id) {
    }
}
