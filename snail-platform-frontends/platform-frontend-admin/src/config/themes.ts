/**
 * 主题预设入口（设计文档 V2.0 §4）。
 * 唯一来源为 @snail/platform-ui/theme，此处仅保留旧导入名兼容（BUILTIN_THEMES / ThemePreset）。
 * V1.0 的 applyPrimary / applyAsideVars / snail_theme_id 已废止。
 */
export {
  FLOW_THEMES as BUILTIN_THEMES,
  PRESET_COLORS,
  DEFAULT_THEME_ID,
  THEME_ID_KEY,
  CUSTOM_THEMES_KEY,
  applyFlowTheme,
  applyFlowPatch,
  loadFlowThemeId,
  saveFlowThemeId,
  loadCustomFlowThemes,
  saveCustomFlowThemes,
  type FlowTheme as ThemePreset,
  type FlowThemeMode,
  type AsideStyle,
} from '@snail/platform-ui/theme';
