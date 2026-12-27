import { defineStore } from 'pinia';
import { authApi } from '@/api/auth';
import type { MeView } from '@/api/types';

const TOKEN_KEY = 'snail_admin_token';

/** 认证状态：令牌 + 当前主体（/auth/me）+ 权限码集合。 */
export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) ?? '',
    me: null as MeView | null,
    menusLoaded: false,
  }),
  getters: {
    isLoggedIn(state): boolean {
      return !!state.token;
    },
    displayName(state): string {
      return state.me?.displayName ?? '';
    },
    permissions(state): Set<string> {
      return new Set(state.me?.permissions ?? []);
    },
    forcePasswordChange(state): boolean {
      return !!state.me?.forcePasswordChange;
    },
  },
  actions: {
    setToken(token: string) {
      this.token = token;
      localStorage.setItem(TOKEN_KEY, token);
    },
    clear() {
      this.token = '';
      this.me = null;
      this.menusLoaded = false;
      localStorage.removeItem(TOKEN_KEY);
    },
    /** 登录后拉取当前主体；失败视为令牌失效。 */
    async fetchMe() {
      this.me = await authApi.me();
      return this.me;
    },
    /** 是否拥有指定权限点（通配 `*` 命中全部）。 */
    has(code: string): boolean {
      if (this.permissions.has('*')) return true;
      return this.permissions.has(code);
    },
    anyOf(codes: string[]): boolean {
      return codes.some((c) => this.has(c));
    },
  },
});
