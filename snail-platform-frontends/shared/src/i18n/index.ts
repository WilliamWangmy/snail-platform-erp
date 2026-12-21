export const SUPPORTED_LOCALES = ['zh-CN', 'en-US'] as const;
export type SnailLocale = (typeof SUPPORTED_LOCALES)[number];

export function normalizeLocale(input?: string | null): SnailLocale {
  if (!input) return 'zh-CN';
  return input.toLowerCase().startsWith('en') ? 'en-US' : 'zh-CN';
}

export function acceptLanguage(locale: SnailLocale): string {
  return locale === 'en-US' ? 'en-US,en;q=0.9' : 'zh-CN,zh;q=0.9';
}
