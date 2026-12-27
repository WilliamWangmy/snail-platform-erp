import axios from 'axios';
import { ApiError, type ApiResponse } from '@snail/shared';
import { useAuthStore } from '@/stores/auth';
import router from '@/router';

/** 开发期经 Vite 代理同源访问；生产由 nginx 网关转发到后端。 */
export const http = axios.create({
  baseURL: '/',
  timeout: 15000,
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
    if ((status === 401 || status === 403) && !redirectingToLogin) {
      redirectingToLogin = true;
      const auth = useAuthStore();
      auth.clear();
      router.push('/login').finally(() => {
        redirectingToLogin = false;
      });
    }
    return Promise.reject(error);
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
};
