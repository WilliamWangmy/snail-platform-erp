/**
 * 账号自助：个人档案与改密 —— 适配 erp IAM 契约。
 * - 档案：erp IAM 未开放自助修改资料（无 /system/profile 对应端点），档案只读展示来自登录快照；
 * - 改密：POST /api/v1/iam/account/{accountId}/password/change，成功后令牌版本自增，须清本地会话重登。
 */
import { changePassword as changePasswordApi } from '@/api/auth';
import { useAuthStore } from '@/stores/auth';

/** 个人档案，视图层形状保持 workflow 工程原名（Profile） */
export interface Profile {
  userId: number;
  username: string;
  nickname: string;
  email: string | null;
  phone: string | null;
  orgName: string | null;
  tenantName: string | null;
  createTime: string | null;
}

/** 个人档案：erp MeView 未含 email/phone/组织名，仅展示账号与显示名 */
export function fetchProfile(): Promise<Profile> {
  const auth = useAuthStore();
  const me = auth.loginUser;
  return Promise.resolve({
    userId: 0,
    username: me?.username ?? '',
    nickname: me?.nickname ?? me?.username ?? '',
    email: null,
    phone: null,
    orgName: null,
    tenantName: auth.tenantName || null,
    createTime: null,
  });
}

/** 自助改资料：erp IAM 契约未开放，明确报错而不是静默吞掉 */
export function updateProfile(_payload: { nickname: string; email: string | null; phone: string | null }): Promise<void> {
  return Promise.reject(new Error('当前平台未开放自助修改资料，请联系管理员'));
}

/** 原密码错按平台策略锁定；成功后令牌版本自增，调用方必须自行清本地会话引导重登 */
export function changePassword(payload: { oldPassword: string; newPassword: string }): Promise<void> {
  const auth = useAuthStore();
  const accountId = auth.loginUser?.accountId ?? '';
  if (!accountId) {
    return Promise.reject(new Error('登录态缺失，请重新登录后再修改密码'));
  }
  return changePasswordApi(accountId, payload);
}
