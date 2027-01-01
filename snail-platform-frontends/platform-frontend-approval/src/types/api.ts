/**
 * 与 snail-platform-erp 后端 framework-core 的 ApiResponse / PageResult 契约对齐。
 * 后端字段变更时对照修改即可，禁止在本文件之外再定义响应信封。
 *
 * 说明：本工程的 PageResult 保留 workflow 视图层惯用的 { rows, total } 形状，
 * 由 api 适配层把 erp 的 { items, total, page, size } 翻译过来，视图层零改动。
 */

/** 统一响应信封：code="0" 成功，其余为稳定错误码（message 可直接展示） */
export interface ApiResponse<T = unknown> {
  code: string;
  message: string | null;
  data: T;
  traceId: string | null;
}

/** 全库唯一成功码（framework-core ApiResponse.SUCCESS 镜像） */
export const SUCCESS_CODE = '0';

/** 分页数据载体：塞在 ApiResponse 的 data 里（适配层把 erp items 翻译为 rows） */
export interface PageResult<T> {
  rows: T[];
  total: number;
}

/** 分页查询入参：pageNum 从 1 起，pageSize 上限 200 */
export interface PageQueryParam {
  pageNum?: number;
  pageSize?: number;
}
