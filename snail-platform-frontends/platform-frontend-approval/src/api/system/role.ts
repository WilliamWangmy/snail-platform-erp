/**
 * 角色数据（只读消费）：设计器候选组/抄送组下拉数据源。
 * 适配 erp 审批目录（/api/approval/directory/roles，权限 approval:task:read）。
 */
import { http } from '@/utils/request';
import { toId } from '@/utils/id';
import type { PageQueryParam, PageResult } from '@/types/api';

export interface RoleVO {
  roleId: number;
  roleCode: string;
  roleName: string;
  status?: number;
}

type ErpRow = Record<string, unknown>;

/** 角色分页：erp 目录接口无分页语义，统一全量返回 */
export function pageRoles(_query: PageQueryParam & Record<string, unknown>): Promise<PageResult<RoleVO>> {
  return http<ErpRow[]>({ url: '/approval/directory/roles', method: 'GET' }).then((rows) => ({
    rows: rows.map((row) => ({
      roleId: toId(row.id ?? row.roleId) ?? 0,
      roleCode: String(row.code ?? row.roleCode ?? ''),
      roleName: String(row.name ?? row.role_name ?? row.roleCode ?? row.code ?? ''),
      status: 1,
    })),
    total: rows.length,
  }));
}
