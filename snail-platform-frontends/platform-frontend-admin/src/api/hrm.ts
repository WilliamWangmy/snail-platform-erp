import { api } from './http';
import type {
  EmployeeQuery,
  EmployeeSummary,
  EmployeeUpdateRequest,
  EmployeeView,
  OrgHeadcount,
  OrganizationNode,
  RosterRow,
} from './types';
import type { PageResult } from '@snail/shared';

/** HRM：组织 / 员工 / 报表（全部真实端点）。 */
export const hrmApi = {
  /* ---- 组织 ---- */
  orgTree() {
    return api.get<OrganizationNode[]>('/api/v1/hrm/organizations/tree');
  },
  /** 根组织省略 parentId（后端 @Positive 非空可缺省，null = 根节点）。 */
  createOrg(req: {
    code: string;
    names: Record<string, string>;
    orgType: string;
    parentId?: string;
    sortOrder: number;
  }) {
    return api.post<OrganizationNode>('/api/v1/hrm/organizations', req);
  },
  updateOrg(id: string, req: { version: number; names?: Record<string, string>; sortOrder?: number }) {
    return api.patch<OrganizationNode>(`/api/v1/hrm/organizations/${id}`, req);
  },
  moveOrg(id: string, req: { version: number; targetParentId: string; sortOrder?: number }) {
    return api.post<OrganizationNode>(`/api/v1/hrm/organizations/${id}/move`, req);
  },
  setOrgStatus(id: string, action: 'enable' | 'disable', version: number) {
    return api.post<OrganizationNode>(`/api/v1/hrm/organizations/${id}/${action}`, { version });
  },

  /* ---- 员工 ---- */
  listEmployees(query: EmployeeQuery) {
    return api.get<PageResult<EmployeeSummary>>('/api/v1/hrm/employees', { ...query });
  },
  /** 详情（含 version，编辑乐观锁用）。 */
  getEmployee(id: string) {
    return api.get<EmployeeView>(`/api/v1/hrm/employees/${id}`);
  },
  updateEmployee(id: string, req: EmployeeUpdateRequest) {
    return api.patch<EmployeeView>(`/api/v1/hrm/employees/${id}`, req);
  },
  /** 录入员工（onboard：同业务日唯一，当日入职次日转正）。 */
  onboard(req: {
    effectiveDate: string;
    employeeNo: string;
    name: string;
    legalEntityId: string;
    orgId: string;
    positionId: string;
    employmentType: 'FULL_TIME' | 'PART_TIME' | 'INTERN' | 'DISPATCH';
    probationEndDate?: string;
    reasonCode?: string;
    remark?: string;
  }) {
    return api.post<EmployeeSummary>('/api/v1/hrm/employee-changes/onboard', req);
  },

  /** 岗位分页（录入员工时选择岗位）。 */
  listPositions(params: { orgId?: string; keyword?: string; pageNum?: number; pageSize?: number }) {
    return api.get<{ items: Array<{ id: string; orgId: string; orgName: string; code: string; displayName: string; status: string; version: number }>; total: number; page: number; size: number }>(
      '/api/v1/hrm/positions',
      params,
    );
  },

  /* ---- 报表（工作台真实数据源） ---- */
  orgHeadcount(asOf?: string) {
    return api.get<OrgHeadcount[]>('/api/v1/hrm/reports/org-headcount', { asOf });
  },
  roster(params: { asOf?: string; orgId?: string; includeSubtree?: boolean; pageNum?: number; pageSize?: number }) {
    return api.get<PageResult<RosterRow>>('/api/v1/hrm/reports/roster', params);
  },
};
