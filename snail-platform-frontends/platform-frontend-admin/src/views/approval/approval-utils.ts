import type { ApprovalRow } from '@/api/approval';

/** 读取后端行字段，兼容有别名（camelCase）与无别名（snake_case）两类查询。 */
export function pick(row: ApprovalRow | undefined, ...keys: string[]): unknown {
  if (!row) return undefined;
  for (const key of keys) {
    const value = row[key];
    if (value !== undefined && value !== null) return value;
  }
  return undefined;
}

/** 读取字符串字段，缺省返回 fallback。 */
export function pickText(row: ApprovalRow | undefined, keys: string[], fallback = '—'): string {
  const value = pick(row, ...keys);
  return value === undefined || value === '' ? fallback : String(value);
}

/** 统一提取错误提示文本。 */
export function errorText(error: unknown): string {
  return error instanceof Error ? error.message : '操作失败，请稍后重试';
}
