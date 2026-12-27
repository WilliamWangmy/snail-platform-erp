import { createI18n } from 'vue-i18n';
import { UI_CONFIG } from '@/config/ui-config';
import zhCN from '@snail/shared/locales/zh-CN.json';
import enUS from '@snail/shared/locales/en-US.json';
import type { SnailLocale } from '@snail/shared';

const LOCALE_KEY = 'snail_admin_locale';

export function loadLocale(): SnailLocale {
  const saved = localStorage.getItem(LOCALE_KEY);
  return saved === 'en-US' ? 'en-US' : saved === 'zh-CN' ? 'zh-CN' : UI_CONFIG.defaultLocale;
}

export function persistLocale(locale: SnailLocale): void {
  localStorage.setItem(LOCALE_KEY, locale);
  document.documentElement.lang = locale;
}

/** 语言资源唯一来源：@snail/shared/src/locales（设计文档 §8）。 */
export const i18n = createI18n({
  legacy: false,
  locale: loadLocale(),
  fallbackLocale: 'zh-CN',
  messages: {
    'zh-CN': zhCN,
    'en-US': enUS,
  },
});

document.documentElement.lang = loadLocale();
