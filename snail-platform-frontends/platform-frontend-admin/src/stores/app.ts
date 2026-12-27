import { defineStore } from 'pinia';
import {
  BUILTIN_THEMES,
  applyAsideVars,
  applyPrimary,
  loadCustomThemes,
  loadThemeId,
  saveCustomThemes,
  saveThemeId,
  type AsideStyle,
  type ThemePreset,
} from '@/config/themes';

/** 应用级状态：主题四要素 + 布局态（设计文档 §4）。 */
export const useAppStore = defineStore('app', {
  state: () => ({
    themeId: loadThemeId(),
    primary: BUILTIN_THEMES[0]!.primary,
    dark: false,
    compact: false,
    aside: 'light' as AsideStyle,
    collapsed: false,
    customThemes: loadCustomThemes(),
    /** 菜单搜索弹窗 */
    searchVisible: false,
  }),
  getters: {
    builtinThemes: () => BUILTIN_THEMES,
    currentTheme(state): ThemePreset | null {
      return (
        BUILTIN_THEMES.find((t) => t.id === state.themeId) ??
        state.customThemes.find((t) => t.id === state.themeId) ??
        null
      );
    },
    asideWidth(state): string {
      return state.collapsed ? '64px' : 'var(--snail-aside-width)';
    },
  },
  actions: {
    applyTheme(theme: ThemePreset, persist = true) {
      this.themeId = persist ? theme.id : '';
      this.primary = theme.primary;
      this.dark = !!theme.dark;
      this.compact = !!theme.compact;
      this.aside = theme.aside;
      this.syncDom();
      if (persist) saveThemeId(theme.id);
    },
    /** 手动微调（不激活任何预设卡片） */
    patch(partial: { primary?: string; dark?: boolean; compact?: boolean; aside?: AsideStyle }) {
      Object.assign(this, partial);
      this.themeId = '';
      saveThemeId('');
      this.syncDom();
    },
    toggleDark() {
      this.dark = !this.dark;
      this.themeId = '';
      saveThemeId('');
      this.syncDom();
    },
    toggleCollapse() {
      this.collapsed = !this.collapsed;
    },
    /** 深浅切换后重算色阶 + 侧边栏变量（坑位 #2/#5 修复点） */
    syncDom() {
      applyPrimary(this.primary, this.dark);
      applyAsideVars(this.aside, this.dark);
      document.documentElement.classList.toggle('dark', this.dark);
    },
    upsertCustomTheme(theme: ThemePreset) {
      const idx = this.customThemes.findIndex((t) => t.id === theme.id);
      if (idx >= 0) this.customThemes.splice(idx, 1, theme);
      else this.customThemes.push(theme);
      saveCustomThemes(this.customThemes);
      this.applyTheme(theme);
    },
    removeCustomTheme(id: string) {
      this.customThemes = this.customThemes.filter((t) => t.id !== id);
      saveCustomThemes(this.customThemes);
      if (this.themeId === id) this.applyTheme(BUILTIN_THEMES[0]!);
    },
  },
});
