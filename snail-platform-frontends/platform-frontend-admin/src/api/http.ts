import axios from 'axios';
import { ApiError, safeJsonParse, type ApiResponse } from '@snail/shared';
import { useAuthStore } from '@/stores/auth';
import router from '@/router';

/** 开发期经 Vite 代理同源访问；生产由 nginx 网关转发到后端。 */
export const http = axios.create({
  baseURL: '/',
  timeout: 15000,
  // parse 前保护 16+ 位雪花 ID 整数字面量，避免 Long 精度截断（设计文档 §10 坑位 #7）
  transformResponse: [(data) => {
    if (typeof data !== 'string' || !data) return data;
    try {
      return safeJsonParse(data);
    } catch {
      return data;
    }
  }],
});

http.interceptors.request.use((config) => {
  const auth = useAuthStore();
  if (auth.token) config.headers.Authorization = `Bearer ${auth.token}`;
  return config;
});

let redirectingToLogin = false;

http.interceptors.response.use(
  (res) => res,
  (error) => {
    const status = error?.response?.status;
    const body = error?.response?.data as Partial<ApiResponse<unknown>> | undefined;
    // 非 2xx 响应同样由后端统一信封返回；转换为 ApiError，保留稳定错误码、traceId 与 HTTP 状态。
    const apiError = body && typeof body.code === 'string'
      ? new ApiError(body.code || 'unknown', body.message ?? '', body.traceId ?? null, status)
      : null;
    if (status === 401) {
      const auth = useAuthStore();
      auth.clear();
      if (router.currentRoute.value.path !== '/login' && !redirectingToLogin) {
        redirectingToLogin = true;
        router.push('/login').finally(() => {
          redirectingToLogin = false;
        });
      }
    }
    // 403 只代表当前操作无权：保留登录态，由调用方展示错误信息，不能把用户踢回登录页。
    return Promise.reject(apiError ?? error);
  },
);

/** 解 ApiResponse 信封；非 "0" 抛 ApiError（含后端稳定错误码）。 */
export async function unwrap<T>(promise: Promise<{ data: ApiResponse<T>; status?: number }>): Promise<T> {
  const res = await promise;
  const body = res.data;
  if (!body || body.code !== '0') {
    throw new ApiError(body?.code ?? 'unknown', body?.message ?? '', body?.traceId ?? null, res.status);
  }
  return body.data;
}

/** HTTP 动词快捷封装（全部走信封解包）。 */
export const api = {
  get<T>(url: string, params?: Record<string, unknown>) {
    return unwrap<T>(http.get<ApiResponse<T>>(url, { params }));
  },
  post<T>(url: string, data?: unknown) {
    return unwrap<T>(http.post<ApiResponse<T>>(url, data));
  },
  put<T>(url: string, data?: unknown) {
    return unwrap<T>(http.put<ApiResponse<T>>(url, data));
  },
  patch<T>(url: string, data?: unknown) {
    return unwrap<T>(http.patch<ApiResponse<T>>(url, data));
  },
  delete<T>(url: string) {
    return unwrap<T>(http.delete<ApiResponse<T>>(url));
  },
};
