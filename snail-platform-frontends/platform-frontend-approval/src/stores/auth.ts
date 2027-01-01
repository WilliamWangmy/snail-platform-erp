/**
 * 登录态：token、当前登录人。
 * 页面不直接调 auth api，统一走本 store 的 action。
 * 适配 erp IAM：权限码为 approval:*（通配 `*` 时 has 直接命中），
 * mustChangePassword 供布局自动弹改密对话框。
 */
import { computed, ref } from 'vue';
import { defineStore } from 'pinia';

import * as authApi from '@/api/auth';
import { STORAGE_KEY_TOKEN } from '@/constants';
import { getItem, removeItem, setItem } from '@/utils/storage';
import type { LoginRequest, LoginSuccessVO, LoginUserVO } from '@/types/auth';

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string>(getItem(STORAGE_KEY_TOKEN) ?? '');
  const loginUser = ref<LoginUserVO | null>(null);

  const isLoggedIn = computed(() => token.value !== '');
  const tenantName = computed(() => loginUser.value?.tenantName ?? '');
  const displayName = computed(() => loginUser.value?.nickname ?? loginUser.value?.username ?? '');
  const mustChangePassword = computed(() => loginUser.value?.forcePasswordChange === true);

  function setToken(value: string): void {
    token.value = value;
    if (value) {
      setItem(STORAGE_KEY_TOKEN, value);
    } else {
      removeItem(STORAGE_KEY_TOKEN);
    }
  }

  /** 权限判定唯一入口：登录人快照里的权限码集合（通配 `*` 命中全部）。 */
  function has(code: string): boolean {
    const permissions = loginUser.value?.permissions ?? [];
    return permissions.includes('*') || permissions.includes(code);
  }

  /** 静默拉取当前登录人（守卫在 token 存在但用户为空时调用） */
  async function fetchMe(): Promise<LoginUserVO> {
    const me = await authApi.getMe();
    loginUser.value = me;
    return me;
  }

  async function login(payload: LoginRequest): Promise<void> {
    const success = await authApi.login(payload);
    setToken(success.token);
  }

  /** 登录成功的统一落点：密码/SSO 两链共用（页面不直接调 auth api 的约定保持） */
  function applyLoginSuccess(success: LoginSuccessVO): void {
    setToken(success.token);
  }

  /** 登出：后端失效 + 清本地态；页面跳转由调用方负责 */
  async function logout(): Promise<void> {
    try {
      await authApi.logout(`${window.location.origin}/login`);
    } finally {
      setToken('');
      loginUser.value = null;
    }
  }

  /** 仅清本地态（401 时由请求拦截器触发，不再等后端） */
  function clearLocal(): void {
    setToken('');
    loginUser.value = null;
  }

  return { token, loginUser, isLoggedIn, tenantName, displayName, mustChangePassword, has, setToken, fetchMe, login, applyLoginSuccess, logout, clearLocal };
});
