/**
 * 登录认证：/api/v1/iam/auth 四个端点（snail-platform-erp IAM AuthController 镜像）。
 * 原 workflow 工程的验证码/短信/第三方扫码契约在 erp IAM 中不存在，已按 erp 契约重写：
 * 登录方式动态发现 → 账号密码登录（409 时补租户编码）→ Keycloak OIDC 授权码回调。
 */
import { http } from '@/utils/request';
import type {
  LoginMethodVO,
  LoginRequest,
  LoginSuccessVO,
  LoginUserVO,
  OAuthAuthorizeVO,
  OAuthCallbackResultVO,
} from '@/types/auth';

/** 获取当前租户可用登录方式（permit；tenantCode 缺省走默认租户） */
export function getLoginMethods(tenantCode?: string): Promise<{ methods: LoginMethodVO[] }> {
  return http<{ methods: LoginMethodVO[] }>({
    url: '/v1/iam/auth/login-methods',
    method: 'GET',
    params: tenantCode ? { tenantCode } : undefined,
  });
}

/** 账号密码登录（erp 信封已剥壳；409 TENANT_SELECTION_REQUIRED 由调用方补 tenantCode 重试） */
export function login(data: LoginRequest): Promise<LoginSuccessVO> {
  return http<{ accessToken: string; mustChangePassword: boolean }>({
    url: '/v1/iam/auth/login',
    method: 'POST',
    data,
  }).then((res) => ({ token: res.accessToken, mustChangePassword: res.mustChangePassword }));
}

/** 当前登录人（erp MeView → 视图层 LoginUserVO） */
export function getMe(): Promise<LoginUserVO> {
  return http<{
    accountId: string;
    username: string;
    displayName: string;
    permissions: string[];
    forcePasswordChange: boolean;
  }>({ url: '/v1/iam/auth/me', method: 'GET' }).then((me) => ({
    accountId: me.accountId,
    username: me.username,
    nickname: me.displayName,
    displayName: me.displayName,
    tenantName: '',
    permissions: me.permissions ?? [],
    forcePasswordChange: !!me.forcePasswordChange,
  }));
}

/** 登出：标记会话终态；返回 end_session URL（本地令牌登出即可，URL 由调用方按需跳转） */
export function logout(postLogoutRedirectUri: string): Promise<string | null> {
  return http<string | null>({ url: '/v1/iam/auth/logout', method: 'POST', data: { postLogoutRedirectUri } });
}

/** 生成 Keycloak 授权 URL 与 PKCE 会话引用（permit） */
export function getOAuthAuthorize(clientId: string, redirectUri: string): Promise<OAuthAuthorizeVO> {
  return http<OAuthAuthorizeVO>({
    url: '/v1/iam/auth/login-url',
    method: 'GET',
    params: { clientId, redirectUri },
  });
}

/** 服务端交换授权码、校验 ID Token 并签发平台令牌（permit） */
export function exchangeOAuthCallback(payload: {
  sessionRef: string;
  code: string;
  state: string;
  clientId: string;
}): Promise<OAuthCallbackResultVO> {
  return http<OAuthCallbackResultVO>({ url: '/v1/iam/auth/callback', method: 'POST', data: payload });
}

/** 强改密（erp：POST /v1/iam/account/{accountId}/password/change） */
export function changePassword(accountId: string, payload: { oldPassword: string; newPassword: string }): Promise<void> {
  return http<void>({
    url: `/v1/iam/account/${encodeURIComponent(accountId)}/password/change`,
    method: 'POST',
    data: payload,
  });
}
