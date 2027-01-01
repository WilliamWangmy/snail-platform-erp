/**
 * 用户数据（只读消费）：设计器审批人/候选人、任务转办目标下拉数据源。
 * 适配 erp 审批目录（/api/approval/directory/users，权限 approval:task:read）。
 */
import { http } from '@/utils/request';
import type { PageQueryParam, PageResult } from '@/types/api';

export interface UserVO {
  userId: number;
  username: string;
  nickname: string;
  orgId?: number;
  status?: number;
}

type ErpRow = Record<string, unknown>;

/** 用户分页：erp 目录接口无分页/状态语义，统一按 keyword 检索后整页返回 */
export function pageUsers(query: PageQueryParam & Record<string, unknown>): Promise<PageResult<UserVO>> {
  const keyword = String(query.keyword ?? query.nickname ?? query.username ?? '');
  const limit = Math.min(Math.max(query.pageSize ?? 50, 1), 200);
  return http<ErpRow[]>({
    url: '/approval/directory/users',
    method: 'GET',
    params: { keyword: keyword || undefined, limit },
  }).then((rows) => ({
    rows: rows.map((row) => ({
      userId: Number(row.id ?? row.userId ?? 0),
      username: String(row.username ?? ''),
      nickname: String(row.display_name ?? row.displayName ?? row.name ?? row.username ?? ''),
      orgId: row.orgId !== undefined && row.orgId !== null ? Number(row.orgId) : undefined,
      status: 1,
    })),
    total: rows.length,
  }));
}
