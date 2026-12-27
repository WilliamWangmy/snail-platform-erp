/**
 * snail-platform 统一响应契约（对齐后端 framework-core ApiResponse / PageResult）。
 */

/** 统一 HTTP 响应信封：成功码固定 "0"，失败码为稳定错误码（如 iam.login.tenant-selection-required）。 */
export interface ApiResponse<T = unknown> {
  code: string;
  message: string | null;
  data: T;
  traceId: string | null;
  timestamp: string;
}

/** 分页查询结果信封。 */
export interface PageResult<T> {
  items: T[];
  total: number;
  page: number;
  size: number;
}

/** 分页查询参数基类。 */
export interface PageQuery {
  pageNum?: number;
  pageSize?: number;
}
