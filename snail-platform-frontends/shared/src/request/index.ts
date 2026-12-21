import { acceptLanguage, type SnailLocale } from '../i18n';

export interface RequestOptions {
  locale?: SnailLocale;
  signal?: AbortSignal;
}

export function buildHeaders(locale: SnailLocale = 'zh-CN'): Record<string, string> {
  return { 'Accept-Language': acceptLanguage(locale) };
}
