/**
 * 全站统一主题模型（设计文档 V2.0 §4）。
 * 主题 = 预设皮肤（明暗 + 色板） + 紧凑密度 + 自定义主色；
 * 换肤只操作 html.dark/html.light + data-flow-theme + html.compact + --teal，无双轨映射。
 */

export type FlowThemeMode = 'light' | 'dark';
export type AsideStyle = 'light' | 'dark';

export interface FlowTheme {
  id: string;
  name: string;
  mode: FlowThemeMode;
  primary: string;
  dark: boolean;
  compact: boolean;
  /** 兼容字段：公共 UI 不再使用侧栏变量组，保留以便旧表单迁移 */
  aside: AsideStyle;
  /** 自建主题所依托的内置皮肤 */
  base?: string;
}

export const FLOW_THEMES: FlowTheme[] = [
  { id: 'mist-light', name: '雾松青·默认', mode: 'light', primary: '#0f9f82', dark: false, compact: false, aside: 'dark' },
  { id: 'light', name: '晨航青', mode: 'light', primary: '#0da284', dark: false, compact: false, aside: 'dark' },
  { id: 'cb-light', name: '海盐蓝', mode: 'light', primary: '#2563c9', dark: false, compact: false, aside: 'dark' },
  { id: 'dark', name: '夜航青', mode: 'dark', primary: '#1ec9a5', dark: true, compact: false, aside: 'dark' },
  { id: 'obsidian-dark', name: '曜石黑', mode: 'dark', primary: '#35d6b5', dark: true, compact: false, aside: 'dark' },
  { id: 'cb-dark', name: '深海蓝', mode: 'dark', primary: '#7cb8ff', dark: true, compact: false, aside: 'dark' },
];

/** 自建主题取色板 */
export const PRESET_COLORS = [
  '#0f9f82', '#13c2c2', '#2f54eb', '#2563c9',
  '#52c41a', '#722ed1', '#eb2f96', '#fa8c16',
];

export const DEFAULT_THEME_ID = 'mist-light';
export const THEME_ID_KEY = 'snail-flow-theme';
export const CUSTOM_THEMES_KEY = 'snail_flow_custom_themes';

export function loadFlowThemeId(): string {
  try {
    return localStorage.getItem(THEME_ID_KEY) || DEFAULT_THEME_ID;
  } catch {
    return DEFAULT_THEME_ID;
  }
}

export function saveFlowThemeId(id: string): void {
  try {
    localStorage.setItem(THEME_ID_KEY, id);
  } catch {
    /* 隐私模式下存储不可用，不阻塞换肤 */
  }
}

export function loadCustomFlowThemes(): FlowTheme[] {
  try {
    const parsed = JSON.parse(localStorage.getItem(CUSTOM_THEMES_KEY) ?? '[]');
    return Array.isArray(parsed) ? (parsed as FlowTheme[]) : [];
  } catch {
    return [];
  }
}

export function saveCustomFlowThemes(themes: FlowTheme[]): void {
  try {
    localStorage.setItem(CUSTOM_THEMES_KEY, JSON.stringify(themes));
  } catch {
    /* 同上 */
  }
}

/** 应用主题到 DOM：唯一入口，无 applyPrimary / applyAsideVars 双轨。 */
export function applyFlowTheme(theme: FlowTheme): void {
  const el = document.documentElement;
  const isBuiltin = FLOW_THEMES.some((t) => t.id === theme.id);
  el.classList.toggle('dark', theme.dark);
  el.classList.toggle('light', !theme.dark);
  el.classList.toggle('compact', theme.compact);
  el.style.colorScheme = theme.dark ? 'dark' : 'light';
  el.setAttribute('data-flow-theme', isBuiltin ? theme.id : (theme.base ?? DEFAULT_THEME_ID));
  if (isBuiltin) el.style.removeProperty('--teal');
  else el.style.setProperty('--teal', theme.primary);
}

/** 手动微调主色/明暗/密度时，保持当前皮肤预设并覆写 --teal。 */
export function applyFlowPatch(patch: Partial<Pick<FlowTheme, 'primary' | 'dark' | 'compact'>>, baseId = DEFAULT_THEME_ID): void {
  const el = document.documentElement;
  if (patch.dark !== undefined) {
    el.classList.toggle('dark', patch.dark);
    el.classList.toggle('light', !patch.dark);
    el.style.colorScheme = patch.dark ? 'dark' : 'light';
  }
  if (patch.compact !== undefined) el.classList.toggle('compact', patch.compact);
  if (patch.primary) el.style.setProperty('--teal', patch.primary);
  if (!el.getAttribute('data-flow-theme')) el.setAttribute('data-flow-theme', baseId);
}
