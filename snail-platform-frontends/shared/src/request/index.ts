import { acceptLanguage, type SnailLocale } from '../i18n';
import type { ApiResponse } from '../types';
import { safeJsonParse } from './bigint';

export { protectLargeIntegers, safeJsonParse } from './bigint';

export interface RequestOptions {
  locale?: SnailLocale;
  signal?: AbortSignal;
}

export function buildHeaders(locale: SnailLocale = 'zh-CN'): Record<string, string> {
  return { 'Accept-Language': acceptLanguage(locale) };
}

/** 统一信封解析错误：携带后端稳定错误码与 traceId。 */
export class ApiError extends Error {
  readonly code: string;
  readonly traceId: string | null;
  readonly httpStatus?: number;

  constructor(code: string, message: string, traceId: string | null = null, httpStatus?: number) {
    super(message || code);
    this.name = 'ApiError';
    this.code = code;
    this.traceId = traceId;
    this.httpStatus = httpStatus;
  }
}

/**
 * HTTP 客户端契约：由具体工程注入 axios 实例，shared 只依赖结构。
 * 保持 shared 零构建可被任何前端工程以源码方式引用。
 */
export interface HttpClientLike {
  <T = unknown>(config: {
    url: string;
    method?: string;
    data?: unknown;
    params?: Record<string, unknown>;
    headers?: Record<string, string>;
    signal?: AbortSignal;
  }): Promise<{ data: ApiResponse<T>; status: number }>;
}

/** 统一请求入口：解信封、非 "0" 抛 ApiError。 */
export async function request<T>(
  client: HttpClientLike,
  config: {
    url: string;
    method?: string;
    data?: unknown;
    params?: Record<string, unknown>;
    locale?: SnailLocale;
    signal?: AbortSignal;
  },
): Promise<T> {
  const res = await client<T>({
    url: config.url,
    method: config.method ?? 'GET',
    data: config.data,
    params: config.params,
    headers: buildHeaders(config.locale),
    signal: config.signal,
  });
  const body = typeof res.data === 'string' ? safeJsonParse<ApiResponse<T>>(res.data) : res.data;
  if (!body || body.code !== '0') {
    throw new ApiError(body?.code ?? 'unknown', body?.message ?? '', body?.traceId ?? null, res.status);
  }
  return body.data;
}
