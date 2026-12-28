import { api } from './http';
import type {
  CallbackResponse,
  LoginMethodsResponse,
  LoginRequest,
  LoginResponse,
  MeView,
  MenuTreeNode,
} from './types';

/** 认证（/api/v1/iam/auth）+ 我的菜单。 */
export const authApi = {
  /** GET /api/v1/iam/auth/login-methods —— 登录方式动态发现（permit）。 */
  loginMethods(tenantCode?: string) {
    return api.get<LoginMethodsResponse>('/api/v1/iam/auth/login-methods', { tenantCode });
  },

  /** GET /api/v1/iam/auth/login-url —— 生成 Keycloak 授权 URL 与 PKCE 会话引用（permit）。 */
  loginUrl(clientId: string, redirectUri: string) {
    return api.get<{ authorizationUrl: string; sessionRef: string; expiresIn: number }>(
      '/api/v1/iam/auth/login-url',
      { clientId, redirectUri },
    );
  },

  /** POST /api/v1/iam/auth/callback —— 服务端交换授权码、校验 ID Token 并签发平台令牌（permit）。 */
  callback(req: { sessionRef: string; code: string; state: string; clientId: string }) {
    return api.post<CallbackResponse>('/api/v1/iam/auth/callback', req);
  },

  /** POST /api/v1/iam/auth/login —— 账号密码登录；409 TENANT_SELECTION_REQUIRED 时补 tenantCode 重试。 */
  login(req: LoginRequest) {
    return api.post<LoginResponse>('/api/v1/iam/auth/login', req);
  },

  /** GET /api/v1/iam/auth/me —— authenticated-self。 */
  me() {
    return api.get<MeView>('/api/v1/iam/auth/me');
  },

  /** POST /api/v1/iam/auth/logout —— 标记会话终态并返回 end_session URL。 */
  logout(postLogoutRedirectUri: string) {
    return api.post<string>('/api/v1/iam/auth/logout', { postLogoutRedirectUri });
  },

  /** GET /api/v1/iam/menus/my —— 权限过滤 + 主干上溯的菜单树。 */
  myMenus() {
    return api.get<MenuTreeNode[]>('/api/v1/iam/menus/my');
  },

  /** POST /api/v1/iam/account/{accountId}/password/change —— 强改密。 */
  changePassword(accountId: string, req: { oldPassword: string; newPassword: string }) {
    return api.post<void>(`/api/v1/iam/account/${accountId}/password/change`, req);
  },
};
