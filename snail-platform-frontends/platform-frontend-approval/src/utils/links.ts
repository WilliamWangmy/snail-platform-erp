/**
 * 跨端跳转（适配 erp）：流程端与管理端（platform-frontend-admin）为不同源的两个应用，
 * erp IAM 无 ssotoken 免登契约，跳转仅携带目标地址，由管理端自身的 SSO/登录态承接。
 */

const ADMIN_URL = import.meta.env.VITE_ADMIN_URL ?? 'http://localhost:5173/';
const SCREEN_URL = import.meta.env.VITE_SCREEN_URL ?? '';

export const SYSTEM_LINKS = {
  admin: ADMIN_URL,
  screen: SCREEN_URL,
} as const;

export type SystemKey = keyof typeof SYSTEM_LINKS;

/** 目标端地址；传 path 则深链到目标端站内路由（如管理端审批通知页）。 */
export function crossAppUrl(key: SystemKey, _token: string, path?: string): string {
  const base = SYSTEM_LINKS[key];
  if (!base) return '';
  const target = path ? `${base.replace(/\/+$/, '')}/${path.replace(/^\/+/, '')}` : base;
  return target;
}

export function openCrossApp(key: SystemKey, token: string, path?: string): void {
  const target = crossAppUrl(key, token, path);
  if (target) window.open(target, '_blank', 'noopener');
}
