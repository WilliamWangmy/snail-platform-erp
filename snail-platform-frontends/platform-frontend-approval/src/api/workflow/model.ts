/**
 * 流程模型与定义 API —— 适配 snail-platform-erp 审批模块（/api/approval/models|definitions）。
 *
 * 原 workflow 工程的视图层契约保持不变（函数名 / VO 字段一致），差异全部收口在本适配层：
 * - 端点：snail-function-workflow 的 /workflow/* → erp 审批模块 /api/approval/*；
 * - 状态：erp 字符串状态（DRAFT/ACTIVE/DISABLED）→ workflow 数字状态（0/1/2）；
 * - 分页：erp { items, total, page, size } → workflow { rows, total }；
 * - 乐观锁：erp 模型更新带 versionLock，保存草稿/改信息时先取详情再合并提交。
 */
import { http } from '@/utils/request';
import type { PageQueryParam, PageResult } from '@/types/api';

/** WorkflowModelVO 镜像（视图层契约，字段保持 workflow 工程原名） */
export interface WorkflowModelVO {
  modelId: number;
  modelKey: string;
  name: string;
  category?: string;
  remark?: string;
  status: number;
  templateId?: number;
  hasDraft: boolean;
  processDefinitionId?: string;
  deployedVersion?: number;
  publishTime?: string;
  createTime?: string;
  updateTime?: string;
}

/** WorkflowModelCreateRequest 镜像：draftXml 与 templateId 二选一 */
export interface WorkflowModelCreateRequest {
  modelKey: string;
  name: string;
  category?: string;
  remark?: string;
  templateId?: number;
  draftXml?: string;
}

/** WorkflowModelUpdateRequest 镜像：流程标识不可改 */
export interface WorkflowModelUpdateRequest {
  name: string;
  category?: string;
  remark?: string;
}

/** WorkflowDraftVO 镜像（GET draft 出参） */
export interface WorkflowDraftVO {
  modelId: number;
  modelKey: string;
  name: string;
  status: number;
  xml: string;
}

/** WorkflowDefinitionVO 镜像 */
export interface WorkflowDefinitionVO {
  definitionId: string;
  definitionKey: string;
  definitionName?: string;
  version: number;
  deploymentId?: string;
  suspended: boolean;
  deployed: boolean;
}

/** erp 审批模型行（camelCase 为主，个别列表为 snake_case，读取时双取） */
type ErpRow = Record<string, unknown>;

const BASE = '/approval';

/** workflow 数字状态 → erp 字符串状态 */
const STATUS_TO_ERP: Record<number, string> = { 0: 'DRAFT', 1: 'ACTIVE', 2: 'DISABLED' };

/** erp 字符串状态 → workflow 数字状态 */
function mapStatus(status: unknown): number {
  const value = String(status ?? '').toUpperCase();
  if (value === 'ACTIVE') return 1;
  if (value === 'DISABLED' || value === 'SUSPENDED') return 2;
  return 0;
}

const text = (row: ErpRow, ...keys: string[]): string | undefined => {
  for (const key of keys) {
    const value = row[key];
    if (value !== undefined && value !== null && value !== '') return String(value);
  }
  return undefined;
};

const num = (row: ErpRow, ...keys: string[]): number | undefined => {
  for (const key of keys) {
    const value = row[key];
    if (value !== undefined && value !== null && value !== '') return Number(value);
  }
  return undefined;
};

/** erp 模型行 → WorkflowModelVO */
function toModelVO(row: ErpRow): WorkflowModelVO {
  const currentDefinitionId = num(row, 'currentDefinitionId', 'current_definition_id');
  return {
    modelId: num(row, 'id', 'modelId') ?? 0,
    modelKey: String(row.modelKey ?? row.model_key ?? ''),
    name: String(row.name ?? ''),
    category: text(row, 'category'),
    remark: text(row, 'description', 'remark'),
    status: mapStatus(row.status),
    hasDraft: !!(row.draftBpmnXml ?? row.draft_bpmn_xml),
    processDefinitionId: currentDefinitionId ? String(currentDefinitionId) : undefined,
    createTime: text(row, 'createdAt', 'created_at'),
    updateTime: text(row, 'updatedAt', 'updated_at'),
  };
}

/** erp 分页 → workflow 分页（rows/total） */
function toPage<T>(result: { items?: T[]; total?: number }): PageResult<T> {
  return { rows: result.items ?? [], total: result.total ?? 0 };
}

/** 模型分页 */
export function pageModels(query: PageQueryParam & Record<string, unknown>): Promise<PageResult<WorkflowModelVO>> {
  const keyword = (query.keyword ?? query.modelKey ?? query.name) as string | undefined;
  const statusNumber = typeof query.status === 'number' ? query.status : undefined;
  return http<{ items: ErpRow[]; total: number }>({
    url: `${BASE}/models`,
    method: 'GET',
    params: {
      page: query.pageNum,
      size: query.pageSize,
      keyword: keyword || undefined,
      status: statusNumber === undefined ? undefined : STATUS_TO_ERP[statusNumber],
    },
  }).then((result) => {
    const page = toPage<ErpRow>(result);
    return { ...page, rows: page.rows.map(toModelVO) };
  });
}

/** 模型详情（不含 XML） */
export function getModel(modelId: number): Promise<WorkflowModelVO> {
  return http<ErpRow>({ url: `${BASE}/models/${modelId}`, method: 'GET' }).then(toModelVO);
}

/** 新增模型（可直接给草稿，或从平台模板落地），返回新模型 ID */
export function createModel(data: WorkflowModelCreateRequest): Promise<number> {
  const payload: Record<string, unknown> = {
    modelKey: data.modelKey,
    name: data.name,
    category: data.category,
    description: data.remark,
  };
  const prepare = data.draftXml
    ? Promise.resolve({ ...payload, draftBpmnXml: data.draftXml })
    : data.templateId
      ? // erp 模板落地：取模板 BPMN 原文作为初始草稿（erp 无 templateId 直挂语义）
        http<ErpRow>({ url: `${BASE}/templates/${data.templateId}`, method: 'GET' })
          .then((row) => ({ ...payload, draftBpmnXml: row.bpmnXml ?? row.xml ?? row.draftBpmnXml }))
          .catch(() => payload)
      : Promise.resolve(payload);
  return prepare.then((body) =>
    http<ErpRow>({ url: `${BASE}/models`, method: 'POST', data: body }).then((created) => Number(created.id)),
  );
}

/** 修改模型展示信息（流程标识不可改；erp 乐观锁：先取 versionLock 再合并提交） */
export function updateModel(modelId: number, data: WorkflowModelUpdateRequest): Promise<void> {
  return http<ErpRow>({ url: `${BASE}/models/${modelId}`, method: 'GET' })
    .then((model) => ({
      versionLock: Number(model.versionLock ?? 0),
      name: data.name,
      category: data.category,
      description: data.remark,
    }))
    .then((body) => http<ErpRow>({ url: `${BASE}/models/${modelId}`, method: 'PUT', data: body }))
    .then(() => undefined);
}

/** 删除模型（有在途实例时后端拒绝） */
export function deleteModel(modelId: number): Promise<void> {
  return http<ErpRow>({ url: `${BASE}/models/${modelId}`, method: 'DELETE' }).then(() => undefined);
}

/** 取设计器草稿 */
export function getModelDraft(modelId: number): Promise<WorkflowDraftVO> {
  return http<ErpRow>({ url: `${BASE}/models/${modelId}`, method: 'GET' }).then((row) => ({
    modelId,
    modelKey: String(row.modelKey ?? row.model_key ?? ''),
    name: String(row.name ?? ''),
    status: mapStatus(row.status),
    xml: String(row.draftBpmnXml ?? row.draft_bpmn_xml ?? ''),
  }));
}

/** 保存设计器草稿（整份覆盖；erp 乐观锁：先取 versionLock 再提交） */
export function saveModelDraft(modelId: number, xml: string): Promise<void> {
  return http<ErpRow>({ url: `${BASE}/models/${modelId}`, method: 'GET' })
    .then((model) => ({
      versionLock: Number(model.versionLock ?? 0),
      name: String(model.name ?? ''),
      draftBpmnXml: xml,
    }))
    .then((body) => http<ErpRow>({ url: `${BASE}/models/${modelId}`, method: 'PUT', data: body }))
    .then(() => undefined);
}

/** 发布模型（校验 + 部署 + 回写版本指针） */
export function publishModel(modelId: number): Promise<WorkflowDefinitionVO> {
  return Promise.all([
    http<{ definitionId: number; version: number; processDefinitionId: string }>({
      url: `${BASE}/models/${modelId}/publish`,
      method: 'POST',
      data: {},
    }),
    http<ErpRow>({ url: `${BASE}/models/${modelId}`, method: 'GET' }).catch(() => ({}) as ErpRow),
  ]).then(([published, model]) => ({
    definitionId: String(published.definitionId),
    definitionKey: String(model.modelKey ?? model.model_key ?? ''),
    definitionName: text(model, 'name'),
    version: published.version,
    deploymentId: published.processDefinitionId,
    suspended: false,
    deployed: true,
  }));
}

/** 版本列表（当前指针标 deployed） */
export function listModelDefinitions(modelId: number): Promise<WorkflowDefinitionVO[]> {
  return Promise.all([
    http<ErpRow[]>({ url: `${BASE}/models/${modelId}/versions`, method: 'GET' }),
    http<ErpRow>({ url: `${BASE}/models/${modelId}`, method: 'GET' }).catch(() => ({}) as ErpRow),
  ]).then(([versions, model]) => {
    const currentId = String(model.currentDefinitionId ?? model.current_definition_id ?? '');
    return versions.map((row) => ({
      definitionId: String(num(row, 'id', 'definitionId') ?? ''),
      definitionKey: String(model.modelKey ?? model.model_key ?? ''),
      definitionName: text(model, 'name'),
      version: num(row, 'versionNo', 'version') ?? 0,
      deploymentId: text(row, 'processDefinitionId', 'process_definition_id'),
      suspended: String(row.status ?? '').toUpperCase() === 'SUSPENDED',
      deployed: currentId !== '' && String(num(row, 'id', 'definitionId') ?? '') === currentId,
    }));
  });
}

/** 停用流程（停用当前模型，禁止新发起） */
export function suspendModel(modelId: number): Promise<void> {
  return http<ErpRow>({ url: `${BASE}/models/${modelId}/disable`, method: 'POST' }).then(() => undefined);
}

/** 启用流程（启用当前模型，恢复可发起） */
export function activateModel(modelId: number): Promise<void> {
  return http<ErpRow>({ url: `${BASE}/models/${modelId}/enable`, method: 'POST' }).then(() => undefined);
}

/** 已发布版本的 BPMN 原文（只读回显） */
export function getDefinitionXml(definitionId: string): Promise<{ xml: string }> {
  return http<ErpRow>({ url: `${BASE}/definitions/${encodeURIComponent(definitionId)}/xml`, method: 'GET' }).then(
    (row) => ({ xml: String(row.xml ?? row.bpmnXml ?? row.definitionXml ?? '') }),
  );
}
