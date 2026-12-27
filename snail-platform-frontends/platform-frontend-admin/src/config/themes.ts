/**
 * 主题系统 —— 设计文档 §4：主题 = 品牌色 + 深浅模式 + 紧凑密度 + 侧边栏风格。
 * 对应正式工程 src/config/themes.ts + src/composables/useTheme.ts。
 */

export type AsideStyle = 'light' | 'dark';

export interface ThemePreset {
  id: string;
  primary: string;
  dark: boolean;
  compact: boolean;
  aside: AsideStyle;
  /** 展示名（i18n key theme.preset.<id> 或直接中文） */
  name: string;
}

/** 9 套内置预设（设计文档 §4.2）。 */
export const BUILTIN_THEMES: ThemePreset[] = [
  { id: 'bento', name: '云山蓝·极简', primary: '#4475a7', dark: false, compact: false, aside: 'light' },
  { id: 'classic', name: '品牌蓝·经典', primary: '#2f54eb', dark: false, compact: false, aside: 'dark' },
  { id: 'classic-dark', name: '品牌蓝·暗色', primary: '#2f54eb', dark: true, compact: false, aside: 'dark' },
  { id: 'teal', name: '青碧·紧凑', primary: '#13c2c2', dark: false, compact: true, aside: 'light' },
  { id: 'green', name: '翠绿·极简', primary: '#52c41a', dark: false, compact: false, aside: 'light' },
  { id: 'violet', name: '紫罗兰·极简', primary: '#722ed1', dark: false, compact: false, aside: 'light' },
  { id: 'pink', name: '玫红·极简', primary: '#eb2f96', dark: false, compact: false, aside: 'light' },
  { id: 'navy-dark', name: '暗夜蓝·运维', primary: '#409eff', dark: true, compact: false, aside: 'dark' },
  { id: 'darkops', name: '玫瑰暗夜·HUD', primary: '#c77575', dark: true, compact: true, aside: 'dark' },
];

/** 自建主题取色板（设计文档 §4.2）。 */
export const PRESET_COLORS = [
  '#4475a7', '#337fcc', '#2f54eb', '#3e8e9e',
  '#5e8c61', '#bb588a', '#cda884', '#8a6fa8',
];

export const DEFAULT_PRIMARY = '#4475a7';
export const DARK_MODE_MIX_TARGET = '#141414';

const CUSTOM_THEMES_KEY = 'snail_custom_themes';
const THEME_ID_KEY = 'snail_theme_id';

export function loadCustomThemes(): ThemePreset[] {
  try {
    return JSON.parse(localStorage.getItem(CUSTOM_THEMES_KEY) ?? '[]') as ThemePreset[];
  } catch {
    return [];
  }
}

export function saveCustomThemes(themes: ThemePreset[]): void {
  localStorage.setItem(CUSTOM_THEMES_KEY, JSON.stringify(themes));
}

export function loadThemeId(): string {
  return localStorage.getItem(THEME_ID_KEY) ?? '';
}

export function saveThemeId(id: string): void {
  localStorage.setItem(THEME_ID_KEY, id);
}

/* ---------------- 色阶派生（设计文档 §3.1 关键约束） ---------------- */

function hexToRgb(hex: string): [number, number, number] {
  return [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16)) as [number, number, number];
}

function toHex(rgb: number[]): string {
  return '#' + rgb.map((v) => Math.round(Math.max(0, Math.min(255, v))).toString(16).padStart(2, '0')).join('');
}

export function mixColor(base: string, target: string, weight: number): string {
  const a = hexToRgb(base);
  const b = hexToRgb(target);
  return toHex(a.map((v, i) => v * (1 - weight) + b[i] * weight));
}

/**
 * 品牌色阶随明暗模式切换（坑位 #2）：
 * 浅色 light-N 向白混；深色 light-N 向 #141414 混（对齐 EP dark/css-vars 语义），
 * dark-2 反向。派生结果同时写入 --snail-primary-* 与 --el-color-primary* 两组。
 */
export function applyPrimary(color: string, dark: boolean): void {
  const s = document.documentElement.style;
  const mixTarget = dark ? DARK_MODE_MIX_TARGET : '#ffffff';
  const dark2 = dark ? mixColor(color, '#ffffff', 0.2) : mixColor(color, '#000000', 0.2);
  const lightN = (n: number) => mixColor(color, mixTarget, n);
  const pairs: Array<[string, string]> = [
    ['--snail-primary', color],
    ['--snail-primary-dark', dark2],
    ['--snail-primary-light-3', lightN(0.3)],
    ['--snail-primary-light-5', lightN(0.5)],
    ['--snail-primary-light-7', lightN(0.7)],
    ['--snail-primary-light-8', lightN(0.8)],
    ['--snail-primary-light-9', lightN(0.9)],
    ['--el-color-primary', color],
    ['--el-color-primary-dark-2', dark2],
    ['--el-color-primary-light-3', lightN(0.3)],
    ['--el-color-primary-light-5', lightN(0.5)],
    ['--el-color-primary-light-7', lightN(0.7)],
    ['--el-color-primary-light-8', lightN(0.8)],
    ['--el-color-primary-light-9', lightN(0.9)],
  ];
  pairs.forEach(([k, v]) => s.setProperty(k, v));
}

const ASIDE_VAR_KEYS = [
  '--snail-aside-bg',
  '--snail-aside-bg-active',
  '--snail-aside-fg-muted',
  '--snail-aside-divider',
  '--snail-aside-active-ring',
];

/** 深色侧边栏内联覆写组（设计文档 §4.3 白名单）。 */
const ASIDE_DARK_PALETTE: Record<string, string> = {
  '--snail-aside-bg': '#1d2535',
  '--snail-aside-bg-active': '#262f44',
  '--snail-aside-fg-muted': 'rgba(255,255,255,.72)',
  '--snail-aside-divider': 'rgba(255,255,255,.08)',
  '--snail-aside-active-ring': '#ffffff',
};

/**
 * 侧边栏风格变量（坑位 #5）：深色模式下必须 removeProperty 清内联覆写，
 * 交还 html.dark CSS 变量接管，否则深色侧边栏配色失效。
 */
export function applyAsideVars(style: AsideStyle, dark: boolean): void {
  const s = document.documentElement.style;
  if (dark || style !== 'dark') {
    ASIDE_VAR_KEYS.forEach((k) => s.removeProperty(k));
    if (!dark && style === 'dark') {
      Object.entries(ASIDE_DARK_PALETTE).forEach(([k, v]) => s.setProperty(k, v));
    }
  }
}
