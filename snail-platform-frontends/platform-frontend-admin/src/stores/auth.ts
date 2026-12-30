import { defineStore } from 'pinia';
import { authApi } from '@/api/auth';
import type { MeView, MenuTreeNode } from '@/api/types';

const TOKEN_KEY = 'snail_admin_token';

/** 认证状态：令牌 + 当前主体（/auth/me）+ 权限码集合 + 授权菜单树（/menus/my）。 */
export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) ?? '',
    me: null as MeView | null,
    menusLoaded: false,
    menuTree: [] as MenuTreeNode[],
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
      this.menuTree = [];
      localStorage.removeItem(TOKEN_KEY);
    },
    /** 登录后拉取当前主体；失败视为令牌失效。 */
    async fetchMe() {
      this.me = await authApi.me();
      return this.me;
    },
    /**
     * 拉取当前主体已授权菜单树（GET /menus/my，后端已按角色过滤）。
     *
     * <p>失败不阻断导航：置空菜单树并标记已加载，侧边栏回退静态菜单兜底。</p>
     */
    async fetchMenus(): Promise<MenuTreeNode[]> {
      try {
        this.menuTree = await authApi.myMenus();
      } catch (ex) {
        console.warn('[auth] load my-menus failed, fallback to static menus', ex);
        this.menuTree = [];
      }
      this.menusLoaded = true;
      return this.menuTree;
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
