import { defineStore } from 'pinia';
import {
  BUILTIN_THEMES,
  DEFAULT_THEME_ID,
  applyFlowPatch,
  applyFlowTheme,
  loadCustomFlowThemes,
  loadFlowThemeId,
  saveCustomFlowThemes,
  saveFlowThemeId,
  type AsideStyle,
  type ThemePreset,
} from '@/config/themes';

/** 深浅切换的同色族预设映射（避免 html.dark 与 data-flow-theme 变量块互相覆盖）。 */
const LIGHT_TO_DARK: Record<string, string> = {
  'mist-light': 'dark',
  light: 'dark',
  'cb-light': 'cb-dark',
};
const DARK_TO_LIGHT: Record<string, string> = {
  dark: 'mist-light',
  'obsidian-dark': 'mist-light',
  'cb-dark': 'cb-light',
};

/** 应用级状态：统一流程主题 + 布局态（设计文档 V2.0 §4 / §7）。 */
export const useAppStore = defineStore('app', {
  state: () => {
    const savedId = loadFlowThemeId();
    const theme = BUILTIN_THEMES.find((t) => t.id === savedId) ?? BUILTIN_THEMES[0]!;
    return {
      themeId: theme.id,
      primary: theme.primary,
      dark: theme.dark,
      compact: theme.compact,
      aside: 'dark' as AsideStyle,
      collapsed: false,
      customThemes: loadCustomFlowThemes(),
      /** 菜单搜索弹窗 */
      searchVisible: false,
    };
  },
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
      return state.collapsed ? '56px' : 'var(--aside-w)';
    },
  },
  actions: {
    applyTheme(theme: ThemePreset, persist = true) {
      this.themeId = theme.id;
      this.primary = theme.primary;
      this.dark = theme.dark;
      this.compact = theme.compact;
      this.aside = theme.aside ?? 'dark';
      this.syncDom();
      if (persist) saveFlowThemeId(theme.id);
    },
    /** 手动微调（不激活任何预设卡片，保留当前皮肤底色） */
    patch(partial: { primary?: string; dark?: boolean; compact?: boolean; aside?: AsideStyle }) {
      Object.assign(this, partial);
      this.themeId = '';
      saveFlowThemeId('');
      this.syncDom();
    },
    /** 深浅切换：切换到同色族的目标预设，避免双套变量块冲突 */
    toggleDark() {
      const nextDark = !this.dark;
      const targetId = nextDark
        ? (LIGHT_TO_DARK[this.themeId] ?? 'dark')
        : (DARK_TO_LIGHT[this.themeId] ?? 'mist-light');
      const target = BUILTIN_THEMES.find((t) => t.id === targetId) ?? BUILTIN_THEMES[0]!;
      if (this.themeId.startsWith('custom-') || this.themeId === '') {
        // 自建主题：仅切明暗与紧凑，保留自定义主色
        this.dark = nextDark;
        applyFlowPatch({ dark: nextDark }, this.currentTheme?.base ?? DEFAULT_THEME_ID);
      } else {
        this.applyTheme(target);
      }
    },
    toggleCollapse() {
      this.collapsed = !this.collapsed;
    },
    /** 主题 DOM 同步唯一入口 */
    syncDom() {
      const theme = this.currentTheme;
      if (theme) applyFlowTheme(theme);
      else applyFlowPatch(
        { primary: this.primary, dark: this.dark, compact: this.compact },
        document.documentElement.getAttribute('data-flow-theme') ?? DEFAULT_THEME_ID,
      );
    },
    upsertCustomTheme(theme: ThemePreset) {
      const idx = this.customThemes.findIndex((t) => t.id === theme.id);
      if (idx >= 0) this.customThemes.splice(idx, 1, theme);
      else this.customThemes.push(theme);
      saveCustomFlowThemes(this.customThemes);
      this.applyTheme(theme);
    },
    removeCustomTheme(id: string) {
      this.customThemes = this.customThemes.filter((t) => t.id !== id);
      saveCustomFlowThemes(this.customThemes);
      if (this.themeId === id) this.applyTheme(BUILTIN_THEMES[0]!);
    },
  },
});
