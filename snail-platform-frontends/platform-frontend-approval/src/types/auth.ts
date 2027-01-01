/**
 * 认证类型 —— 与 snail-platform-erp IAM 契约对齐（/api/v1/iam/auth）。
 * 视图层沿用的 LoginUserVO 形状保持 workflow 工程原名（nickname/tenantName/permissions），
 * 由 api/auth.ts 从 erp MeView 翻译，页面与布局零改动。
 */

/** 账号密码登录请求（erp IAM：租户编码在 409 TENANT_SELECTION_REQUIRED 时补充） */
export interface LoginRequest {
  username: string;
  password: string;
  tenantCode?: string;
}

/** 登录成功：workflow 侧只消费 token（erp 的 accessToken 翻译为 token） */
export interface LoginSuccessVO {
  token: string;
  mustChangePassword?: boolean;
}

/**
 * 当前登录人（视图层形状）：由 erp /auth/me 翻译而来。
 * - nickname 取 displayName；tenantName 暂无来源置空串；
 * - permissions 为后端下发的权限码集合（含通配时由 store.has 兜底展开）；
 * - forcePasswordChange 用于强改密引导。
 */
export interface LoginUserVO {
  accountId: string;
  username: string;
  nickname: string;
  displayName?: string;
  tenantName: string;
  permissions: string[];
  forcePasswordChange: boolean;
}

/** 登录方式（erp login-methods 动态发现：PASSWORD / OIDC） */
export interface LoginMethodVO {
  mode: 'PASSWORD' | 'OIDC';
  enabled: boolean;
}

/** OIDC 授权跳转信息（erp login-url 出参） */
export interface OAuthAuthorizeVO {
  authorizationUrl: string;
  sessionRef: string;
  expiresIn: number;
}

/** OIDC 回调换令牌出参（erp callback） */
export interface OAuthCallbackResultVO {
  accessToken: string;
  forcePasswordChange: boolean;
}
