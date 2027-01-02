/**
 * axios 单实例 + 拦截器（骨架核心，全站唯一 HTTP 出口）——适配 snail-platform-erp 后端契约。
 * 约定：
 * - 请求拦截器：注入 Authorization；租户/法人由后端从 JWT 解析，前端不显式传。
 * - 响应拦截器：erp 信封 code==="0" 剥壳；其余弹业务错误并 reject；
 *   HTTP 401 清登录态跳登录；5xx/网络错误统一提示并去重。
 *   erp 的 403 表示当前操作无权：保留登录态，由调用方按 ApiError 提示。
 */
import axios, { AxiosError, type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios';
import { ElMessage } from 'element-plus';

import { API_BASE, REQUEST_TIMEOUT, STORAGE_KEY_TOKEN } from '@/constants';
import { getItem, removeItem } from '@/utils/storage';

declare module 'axios' {
  export interface AxiosRequestConfig {
    /** 跳过错误提示（如静默探测类请求） */
    silent?: boolean;
  }
}

/** 与 erp 信封对齐的业务错误：携带稳定错误码与 traceId，供调用方按码分支 */
export class ApiError extends Error {
  readonly code: string;
  readonly traceId: string | null;
  readonly status?: number;

  constructor(code: string, message: string, traceId: string | null = null, status?: number) {
    super(message);
    this.name = 'ApiError';
    this.code = code;
    this.traceId = traceId;
    this.status = status;
  }
}

function createTraceId(): string {
  return crypto.randomUUID().replace(/-/g, '');
}

/**
 * erp 后端 Jackson 将 64 位雪花 ID 序列化为 JSON number（19 位，超过 JS 安全整数上限 2^53-1）。
 * 在 JSON.parse 之前把 16 位及以上的纯整数字面量加引号转为字符串，避免精度静默截断；
 * 毫秒级时间戳仅 13 位、versionLock 等小整数不受影响。
 */
function preserveLongIds(raw: unknown): unknown {
  if (typeof raw !== 'string') return raw;
  const guarded = raw.replace(/(?<!\\)("(?:[a-zA-Z_][\w-]*)"\s*:\s*)(\d{16,})(?=\s*[,}\]])/g, '$1"$2"');
  try {
    return JSON.parse(guarded);
  } catch {
    return raw;
  }
}

const request = axios.create({
  baseURL: API_BASE,
  timeout: REQUEST_TIMEOUT,
  transformResponse: [preserveLongIds],
});

request.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = getItem(STORAGE_KEY_TOKEN);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  config.headers['X-Trace-Id'] = createTraceId();
  return config;
});

// 同一时刻重复错误只弹一次
let errorMessageVisible = false;

function showError(message: string): void {
  if (errorMessageVisible) return;
  errorMessageVisible = true;
  ElMessage.error(message);
  setTimeout(() => {
    errorMessageVisible = false;
  }, 1500);
}

/** 清空登录态并跳登录页（携带回跳地址） */
function redirectToLogin(): void {
  removeItem(STORAGE_KEY_TOKEN);
  // BASE_URL 以 / 结尾：同域子路径部署下裸 '/login' 会跳到站点根，必须挂 base
  const base = import.meta.env.BASE_URL;
  const loginPath = `${base}login`;
  const { pathname, search } = window.location;
  if (!pathname.startsWith(loginPath)) {
    const routePath = pathname.startsWith(base) ? `/${pathname.slice(base.length)}` : pathname;
    window.location.href = `${loginPath}?redirect=${encodeURIComponent(routePath + search)}`;
  }
}

request.interceptors.response.use(
  (response) => {
    const payload = response.data as { code?: string; message?: string | null; data?: unknown; traceId?: string | null };
    if (typeof payload?.code !== 'string') {
      // 非平台信封（如文件流），原样透出
      return response;
    }
    if (payload.code === '0') {
      // 统一剥壳：调用方直接拿到 data
      return payload.data as unknown as typeof response;
    }
    if (!response.config.silent) {
      showError(payload.message || '操作失败');
    }
    return Promise.reject(new ApiError(payload.code || 'unknown', payload.message || '操作失败', payload.traceId ?? null, response.status));
  },
  (error: AxiosError) => {
    const status = error.response?.status;
    const body = error.response?.data as { code?: string; message?: string | null; traceId?: string | null } | undefined;
    if (status === 401) {
      redirectToLogin();
      return Promise.reject(new ApiError(body?.code || 'unauthorized', body?.message || '登录已失效', body?.traceId ?? null, status));
    }
    const apiError = new ApiError(body?.code || 'unknown', body?.message || (error.response ? '服务异常，请稍后重试' : '网络异常，请检查连接'), body?.traceId ?? null, status);
    if (!error.config?.silent) {
      showError(apiError.message);
    }
    return Promise.reject(apiError);
  },
);

/** 发起请求：返回值即后端 data（剥壳后），泛型 T 为业务数据类型 */
export function http<T>(config: AxiosRequestConfig): Promise<T> {
  // 拦截器已在响应侧剥壳，运行时 data 即业务数据；此处断言抹平 axios 的信封类型
  return request.request(config) as unknown as Promise<T>;
}

export default request;
