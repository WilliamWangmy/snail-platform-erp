/**
 * 雪花 ID 精度保护（全站请求层统一收敛，设计文档 V2.0 §10 坑位 #7）。
 *
 * 后端 Long 雪花 ID 为 19 位，超过 JS Number.MAX_SAFE_INTEGER（2^53-1）。
 * 在 JSON.parse 之前把 16 位及以上的整数字面量转为字符串，避免精度截断
 * 导致详情/办理接口出现 404 或 /tasks/undefined/approve。
 */

const LARGE_INT_LITERAL = /("(?:[a-zA-Z_][\w-]*)"\s*:\s*)(\d{16,})(?=\s*[,}\]])/g;

export function protectLargeIntegers(raw: string): string {
  return raw.replace(LARGE_INT_LITERAL, '$1"$2"');
}

export function safeJsonParse<T = unknown>(raw: string): T {
  return JSON.parse(protectLargeIntegers(raw)) as T;
}
