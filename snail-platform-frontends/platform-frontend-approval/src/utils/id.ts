/**
 * 雪花 ID 无损句柄表 —— 兼容原 workflow 视图层的 number 型 ID 契约。
 *
 * erp 后端主键为 64 位雪花 ID（19 位十进制），超过 JS Number.MAX_SAFE_INTEGER（2^53-1）。
 * request.ts 已在 JSON.parse 前把长整数转为精确字符串；本模块把精确字符串映射为
 * 安全整数「句柄」供视图层继续按 number 使用（相等比较、Map key、路由参数），
 * 适配层发请求前再用 resolveId 还原为精确字符串，全链路不丢精度、视图层零改动。
 */
const exactToHandle = new Map<string, number>();
const handleToExact = new Map<number, string>();
let nextHandle = 100000;

/** 精确 ID 字符串 → 视图层安全数字句柄；小整数原样返回 */
export function toId(value: unknown): number | undefined {
  if (value === undefined || value === null || value === '') return undefined;
  const exact = String(value);
  if (!/^\d+$/.test(exact)) {
    const parsed = Number(exact);
    return Number.isFinite(parsed) ? parsed : undefined;
  }
  const asNumber = Number(exact);
  if (Number.isSafeInteger(asNumber)) return asNumber;
  let handle = exactToHandle.get(exact);
  if (handle === undefined) {
    handle = nextHandle++;
    exactToHandle.set(exact, handle);
    handleToExact.set(handle, exact);
  }
  return handle;
}

/** 视图层数字句柄 → 后端精确 ID 字符串；已是长数字字符串则原样透出 */
export function resolveId(value: unknown): string {
  if (value === undefined || value === null) return '';
  const raw = String(value);
  if (raw === '') return '';
  if (/^\d{16,}$/.test(raw)) return raw;
  const asNumber = Number(raw);
  if (Number.isSafeInteger(asNumber)) {
    const exact = handleToExact.get(asNumber);
    if (exact !== undefined) return exact;
  }
  return raw;
}
