/**
 * 后端 DTO 镜像 —— 与 iam-api / hrm-api 的 Java record 字段一一对应。
 * Long 序列化为字符串（后端 ToStringSerializer），前端一律按 string 处理 ID。
 */

/* ---------- 通用 ---------- */
export type EnableStatus = 'ENABLED' | 'DISABLED';
export type OrgType = 'COMPANY' | 'DEPARTMENT' | 'FACTORY' | 'OFFICE' | 'TEAM';
export type EmploymentStatus = 'ACTIVE' | 'PROBATION' | 'RESIGNED';
export type AccountType = 'INTERNAL' | 'EXTERNAL' | 'SERVICE';
export type AccountStatus = 'ACTIVE' | 'LOCKED' | 'DISABLED' | 'PENDING_ACTIVATION';

/* ---------- auth（/api/v1/iam/auth） ---------- */
export interface LoginRequest {
  username: string;
  password: string;
  tenantCode?: string;
}

export interface LoginResponse {
  accessToken: string;
  tokenType: 'Bearer';
  expiresIn: number;
  mustChangePassword: boolean;
  account: { id: string; username: string; displayName: string };
}

export interface LoginMethod {
  mode: 'PASSWORD' | 'OIDC';
  enabled: boolean;
  authorizationEndpoint: string | null;
}

export interface LoginMethodsResponse {
  tenantCode: string | null;
  methods: LoginMethod[];
}

export interface CallbackResponse {
  accountId: string;
  displayName: string;
  forcePasswordChange: boolean;
  expiresIn: number;
  accessToken: string;
  tokenType: 'Bearer';
}

export interface MeView {
  accountId: string;
  username: string;
  displayName: string;
  tenantId: string;
  legalEntityId: string | null;
  locale: string;
  timeZone: string;
  permissions: string[];
  forcePasswordChange: boolean;
  capabilityFlags: string[];
}

/* ---------- 菜单（/api/v1/iam/menus） ---------- */
export interface MenuTreeNode {
  id: string;
  code: string;
  parentId: string | null;
  name: string;
  menuType: 'DIRECTORY' | 'MENU' | 'BUTTON';
  path: string | null;
  component: string | null;
  icon: string | null;
  permissionCode: string | null;
  sortOrder: number;
  visible: boolean;
  status: EnableStatus;
  children: MenuTreeNode[];
}

/* ---------- 角色 / 权限 / 账号（/api/v1/iam） ---------- */
export interface RoleView {
  id: string;
  tenantId: string;
  code: string;
  name: string;
  dataScopeDefault: string;
  status: EnableStatus;
  version: number;
  createTime: string;
}

export interface RoleCreateRequest {
  code: string;
  name: string;
  dataScopeDefault?: string;
}

export interface RoleUpdateRequest {
  version: number;
  name: string;
  dataScopeDefault?: string;
}

export interface PermissionView {
  permissionCode: string;
  description: string | null;
  status: EnableStatus;
  createTime: string;
}

export interface AccountView {
  id: string;
  tenantId: string;
  username: string;
  displayName: string;
  accountType: AccountType;
  status: AccountStatus;
  keycloakSub: string | null;
  employeeId: string | null;
  employeeNo: string | null;
  email: string | null;
  locale: string | null;
  timeZone: string | null;
  version: number;
  credentialVersion: number | null;
  createTime: string;
  updateTime: string;
}

export interface AccountQuery {
  status?: AccountStatus;
  accountType?: AccountType;
  keyword?: string;
  pageNum?: number;
  pageSize?: number;
}

/* ---------- 组织（/api/v1/hrm/organizations） ---------- */
export interface OrganizationNode {
  id: string;
  code: string;
  parentId: string | null;
  orgType: OrgType;
  status: EnableStatus;
  sortOrder: number;
  version: number;
  displayName: string;
  children: OrganizationNode[];
}

export interface OrganizationCreateRequest {
  code: string;
  names: Record<string, string>;
  orgType: OrgType;
  parentId: string;
  sortOrder: number;
}

export interface OrganizationUpdateRequest {
  version: number;
  names: Record<string, string>;
  orgType: OrgType;
  sortOrder: number;
}

/* ---------- 员工（/api/v1/hrm/employees） ---------- */
export interface EmployeeSummary {
  id: string;
  employeeNo: string;
  name: string;
  orgId: string;
  orgName: string;
  positionId: string;
  positionName: string;
  employmentId: string;
  employmentStatus: EmploymentStatus;
  validFrom: string;
}

/** 员工详情（GET /{id}）：含乐观锁 version 与审计字段。 */
export interface EmployeeView {
  id: string;
  employeeNo: string;
  name: string;
  version: number;
  creatorId: string;
  creatorName: string | null;
  createTime: string;
  updaterId: string;
  updateTime: string;
}

export interface EmployeeQuery {
  keyword?: string;
  orgId?: string;
  asOf?: string;
  pageNum?: number;
  pageSize?: number;
}

export interface EmployeeUpdateRequest {
  version: number;
  name: string;
}

/** 后端仅回 orgId + headcount；orgName 由前端按组织树解析。 */
export interface OrgHeadcount {
  orgId: string;
  headcount: number;
  orgName?: string;
}

export interface RosterRow {
  employeeNo: string;
  name: string;
  orgName: string;
  positionName: string;
  employmentStatus: EmploymentStatus;
  hireDate: string;
}
