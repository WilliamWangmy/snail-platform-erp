/**
 * 顶栏消息铃铛 —— 适配 erp 审批消息（/api/approval/notifications，权限 approval:task:read）。
 * 原 workflow 工程对接 snail-platform-backend NotifyController 的契约在 erp 侧为审批模块消息端点，
 * 字段翻译在本适配层完成，TopNav 消费形状不变。
 */
import { http } from '@/utils/request';
import type { PageResult } from '@/types/api';

/** 收件箱条目，视图层形状保持 workflow 工程原名（NotifyInboxItem） */
export interface NotifyInboxItem {
  recipientId: number;
  messageId: number;
  title: string;
  content: string;
  bizType: string | null;
  bizId: number | null;
  senderName: string | null;
  sendTime: string | null;
  /** 0 未读 1 已读 */
  readStatus: number;
  readTime: string | null;
}

type ErpRow = Record<string, unknown>;

/** 未读数：erp 无专用计数端点，用未读分页 total（size=1）充当 */
export function fetchUnreadCount(): Promise<number> {
  return http<{ items: ErpRow[]; total: number }>({
    url: '/approval/notifications',
    method: 'GET',
    params: { page: 1, size: 1, unreadOnly: true },
    silent: true,
  }).then((result) => result.total ?? 0);
}

/** 铃铛面板只取最新几条未读，读与清仍在管理端做 */
export function pageLatestUnread(pageSize = 6): Promise<PageResult<NotifyInboxItem>> {
  return http<{ items: ErpRow[]; total: number }>({
    url: '/approval/notifications',
    method: 'GET',
    params: { page: 1, size: pageSize, unreadOnly: true },
    silent: true,
  }).then((result) => ({
    rows: (result.items ?? []).map((row) => ({
      recipientId: Number(row.id ?? 0),
      messageId: Number(row.id ?? 0),
      title: String(row.title ?? ''),
      content: String(row.content ?? ''),
      bizType: row.refType ? String(row.refType) : null,
      bizId: row.refId !== undefined && row.refId !== null && row.refId !== '' ? Number(row.refId) : null,
      senderName: null,
      sendTime: row.createdAt ? String(row.createdAt) : null,
      readStatus: 0,
      readTime: null,
    })),
    total: result.total ?? 0,
  }));
}
