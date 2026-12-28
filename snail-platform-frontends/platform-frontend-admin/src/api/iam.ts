import { api } from './http';
import type {
  AccountQuery,
  AccountView,
  MeView,
  MenuTreeNode,
  PermissionView,
  RoleCreateRequest,
  RoleUpdateRequest,
  RoleView,
} from './types';
import type { PageResult } from '@snail/shared';

/** IAM：角色 / 权限 / 账号 / 菜单（全部真实端点）。 */
export const iamApi = {
  /* ---- 角色 ---- */
  listRoles() {
    return api.get<RoleView[]>('/api/v1/iam/roles');
  },
  createRole(req: RoleCreateRequest) {
    return api.post<RoleView>('/api/v1/iam/roles', req);
  },
  updateRole(id: string, req: RoleUpdateRequest) {
    return api.patch<RoleView>(`/api/v1/iam/roles/${id}`, req);
  },
  /** GET /roles/{id}/permissions —— 查询角色当前权限码（iam:grant:view）。 */
  rolePermissions(id: string) {
    return api.get<string[]>(`/api/v1/iam/roles/${id}/permissions`);
  },
  /** PUT /roles/{id}/permissions —— 全量覆盖角色权限码（iam:grant:manage）。 */
  replaceRolePermissions(id: string, version: number, permissionCodes: string[]) {
    return api.put<number>(`/api/v1/iam/roles/${id}/permissions`, { version, permissionCodes });
  },

  /* ---- 权限目录 ---- */
  listPermissions() {
    return api.get<PermissionView[]>('/api/v1/iam/permissions');
  },

  /* ---- 账号 ---- */
  listAccounts(query: AccountQuery) {
    return api.get<PageResult<AccountView>>('/api/v1/iam/accounts', { ...query });
  },
  updateAccount(id: string, req: { version: number; displayName?: string; email?: string; locale?: string; timeZone?: string }) {
    return api.patch<AccountView>(`/api/v1/iam/accounts/${id}`, req);
  },
  setAccountStatus(id: string, action: 'enable' | 'disable' | 'unlock', version: number) {
    return api.post<AccountView>(`/api/v1/iam/accounts/${id}/${action}`, { version });
  },
  /** POST /admin/accounts/{id}/password/reset —— 管理员重置（PasswordController）。 */
  resetPassword(id: string, credentialVersion: number) {
    return api.post<string>(`/api/v1/iam/admin/accounts/${id}/password/reset`, { version: credentialVersion });
  },
  /** PUT /accounts/{id}/roles —— 全量覆盖账号角色。 */
  replaceAccountRoles(id: string, version: number, roleIds: string[]) {
    return api.put<number>(`/api/v1/iam/accounts/${id}/roles`, { version, roleIds });
  },

  /* ---- 菜单 ---- */
  menuTree() {
    return api.get<MenuTreeNode[]>('/api/v1/iam/menus/tree');
  },
  /** PUT /roles/{id}/menus —— 全量覆盖角色-菜单授权。 */
  replaceRoleMenus(id: string, version: number, menuIds: string[]) {
    return api.put<number>(`/api/v1/iam/roles/${id}/menus`, { version, menuIds });
  },

  /* ---- 当前主体 ---- */
  me() {
    return api.get<MeView>('/api/v1/iam/auth/me');
  },
};
