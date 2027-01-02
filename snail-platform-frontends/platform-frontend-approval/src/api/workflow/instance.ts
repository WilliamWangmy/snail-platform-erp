/**
 * 流程实例 API —— 适配 snail-platform-erp 审批模块（/api/approval/instances）。
 *
 * 原 workflow 工程的视图层契约保持不变（函数名 / VO 字段一致），差异收口在本适配层：
 * - erp 实例状态字符串（RUNNING/APPROVED/REJECTED/WITHDRAWN/TERMINATED）→ workflow 枚举
 *   （TERMINATED 归并为 WITHDRAWN 语义）；
 * - 轨迹：erp trace { instance, records, tasks, activities, activeActivityIds, bpmnXml }
 *   → workflow { instance, steps, waiting, diagram }。
 */
import { http } from '@/utils/request';
import { toId } from '@/utils/id';
import type { PageQueryParam, PageResult } from '@/types/api';

export type WorkflowStatus = 'NONE' | 'RUNNING' | 'APPROVED' | 'REJECTED' | 'WITHDRAWN';

/** WorkflowInstanceVO 镜像 */
export interface WorkflowInstanceVO {
  instanceId: string;
  definitionKey: string;
  title?: string;
  businessKey?: string;
  status: WorkflowStatus;
  initiatorId?: number;
  startTime?: string;
  endTime?: string;
}

/** WorkflowStartRequest 镜像：直接发起（无业务单据） */
export interface InstanceStartRequest {
  definitionKey: string;
  businessType?: string;
  businessKey?: string;
  businessTitle?: string;
  variables?: Record<string, unknown>;
}

/** WorkflowApi.StartResult 镜像 */
export interface InstanceStartResult {
  instanceId: string;
  definitionId: string;
}

/** WorkflowTraceVO.Step 镜像 */
export interface WorkflowTraceStep {
  action: string;
  taskId?: string;
  taskName?: string;
  operatorId?: number;
  operatorName?: string;
  targetUserName?: string;
  comment?: string;
  time?: string;
}

/** WorkflowTraceVO.Waiting 镜像 */
export interface WorkflowTraceWaiting {
  taskId: string;
  activityId?: string;
  taskName?: string;
  assigneeId?: number | null;
  assigneeName?: string | null;
}

/** 流程图节点状态：DONE 已通过 / ACTIVE 当前停留 / REJECTED 驳回路径 / WITHDRAWN 撤销终止点 */
export type WorkflowDiagramNodeState = 'DONE' | 'ACTIVE' | 'REJECTED' | 'WITHDRAWN';

/** WorkflowTraceVO.Diagram.Node 镜像 */
export interface WorkflowDiagramNode {
  activityId: string;
  state: WorkflowDiagramNodeState;
}

/** WorkflowTraceVO.Diagram 镜像：xml 为空表示定义原文不可用 */
export interface WorkflowTraceDiagram {
  xml: string | null;
  nodes: WorkflowDiagramNode[];
}

/** WorkflowTraceVO 镜像 */
export interface WorkflowTraceVO {
  instance: WorkflowInstanceVO;
  steps: WorkflowTraceStep[];
  waiting: WorkflowTraceWaiting[];
  diagram?: WorkflowTraceDiagram | null;
}

/** erp 实例/轨迹行（camelCase 为主，读取时双取） */
type ErpRow = Record<string, unknown>;

const BASE = '/approval/instances';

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
    if (value !== undefined && value !== null && value !== '') return toId(value);
  }
  return undefined;
};

/** erp 实例状态 → workflow 枚举 */
function mapStatus(status: unknown): WorkflowStatus {
  const value = String(status ?? '').toUpperCase();
  if (value === 'RUNNING') return 'RUNNING';
  if (value === 'APPROVED') return 'APPROVED';
  if (value === 'REJECTED') return 'REJECTED';
  if (value === 'WITHDRAWN' || value === 'TERMINATED') return 'WITHDRAWN';
  return 'NONE';
}

function toPage<T>(result: { items?: T[]; total?: number }): PageResult<T> {
  return { rows: result.items ?? [], total: result.total ?? 0 };
}

/** erp 实例行 → WorkflowInstanceVO */
function toInstanceVO(row: ErpRow): WorkflowInstanceVO {
  return {
    instanceId: String(row.id ?? row.instanceId ?? ''),
    definitionKey: String(row.modelKey ?? row.definitionKey ?? row.model_key ?? ''),
    title: text(row, 'businessTitle'),
    businessKey: text(row, 'businessKey'),
    status: mapStatus(row.status),
    initiatorId: num(row, 'startUserId'),
    startTime: text(row, 'startTime'),
    endTime: text(row, 'endTime'),
  };
}

/** 发起流程：erp 强制要求 businessType+businessKey，缺省时由适配层生成唯一业务标识 */
export function startInstance(data: InstanceStartRequest): Promise<InstanceStartResult> {
  const suffix = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
  return http<ErpRow>({
    url: BASE,
    method: 'POST',
    data: {
      modelKey: data.definitionKey,
      businessType: data.businessType || 'workflow',
      businessKey: data.businessKey || `${data.definitionKey}-${suffix}`,
      businessTitle: data.businessTitle || `流程发起 · ${data.definitionKey}`,
      variables: data.variables,
    },
  }).then((row) => ({
    instanceId: String(row.instanceId ?? row.id ?? ''),
    definitionId: String(row.definitionId ?? ''),
  }));
}

/** 我发起的分页 */
export function pageStartedInstances(
  query: PageQueryParam & { definitionKey?: string }
): Promise<PageResult<WorkflowInstanceVO>> {
  return http<{ items: ErpRow[]; total: number }>({
    url: `${BASE}/started`,
    method: 'GET',
    params: {
      page: query.pageNum,
      size: query.pageSize,
      modelKey: query.definitionKey || undefined,
    },
  }).then((result) => {
    const page = toPage<ErpRow>(result);
    return { ...page, rows: page.rows.map(toInstanceVO) };
  });
}

/** 流程实例详情 */
export function getInstance(instanceId: string): Promise<WorkflowInstanceVO> {
  return http<ErpRow>({ url: `${BASE}/${encodeURIComponent(instanceId)}`, method: 'GET' }).then(toInstanceVO);
}

/** 轨迹节点状态推断：有结束时间为 DONE；在途集合为 ACTIVE；余下按整单状态归为驳回/撤销路径 */
function toDiagramNode(row: ErpRow, activeIds: Set<string>, status: WorkflowStatus): WorkflowDiagramNode {
  const activityId = String(row.activityId ?? row.activity_id ?? '');
  let state: WorkflowDiagramNodeState = 'DONE';
  if (activeIds.has(activityId)) state = 'ACTIVE';
  else if (status === 'REJECTED') state = 'REJECTED';
  else if (status === 'WITHDRAWN') state = 'WITHDRAWN';
  return { activityId, state };
}

/** 流程轨迹（步骤 + 在途节点 + 流程图）；erp trace 始终携带 BPMN 原文，diagram 恒可用 */
export function getInstanceTrace(
  instanceId: string,
  _options?: { diagram?: boolean }
): Promise<WorkflowTraceVO> {
  return Promise.all([
    http<ErpRow>({ url: `${BASE}/${encodeURIComponent(instanceId)}/trace`, method: 'GET' }),
    http<ErpRow>({ url: `${BASE}/${encodeURIComponent(instanceId)}`, method: 'GET' }).catch(() => ({}) as ErpRow),
  ]).then(([trace, detail]) => {
    const instanceRow = (trace.instance ?? detail ?? {}) as ErpRow;
    const status = mapStatus(trace.status ?? instanceRow.status);
    const activeIds = new Set(
      Array.isArray(trace.activeActivityIds) ? (trace.activeActivityIds as unknown[]).map(String) : [],
    );
    const activities = Array.isArray(trace.activities) ? (trace.activities as ErpRow[]) : [];
    const records = Array.isArray(trace.records) ? (trace.records as ErpRow[]) : [];
    const tasks = Array.isArray(trace.tasks) ? (trace.tasks as ErpRow[]) : [];
    const bpmnXml = typeof trace.bpmnXml === 'string' ? trace.bpmnXml : null;
    return {
      instance: toInstanceVO({ ...instanceRow, id: instanceRow.id ?? trace.instanceId, status: trace.status ?? instanceRow.status }),
      steps: records.map((row) => ({
        action: String(row.action ?? ''),
        taskId: text(row, 'taskId'),
        taskName: text(row, 'taskName'),
        operatorId: num(row, 'operatorId'),
        operatorName: text(row, 'operatorName'),
        targetUserName: text(row, 'targetUserName'),
        comment: text(row, 'comment'),
        time: text(row, 'occurrenceTime', 'createdAt'),
      })),
      waiting: tasks.map((row) => ({
        taskId: String(row.id ?? row.taskId ?? ''),
        activityId: text(row, 'taskDefinitionKey'),
        taskName: text(row, 'name', 'taskName'),
        assigneeId: toId(text(row, 'assignee', 'assigneeId')),
        assigneeName: text(row, 'assignee', 'assigneeName'),
      })),
      diagram: bpmnXml
        ? {
            xml: bpmnXml,
            nodes: activities
              .filter((row) => text(row, 'activityId', 'activity_id'))
              .map((row) => toDiagramNode(row, activeIds, status)),
          }
        : null,
    };
  });
}

/** 撤销在途流程 */
export function withdrawInstance(instanceId: string, reason: string): Promise<void> {
  return http<ErpRow>({
    url: `${BASE}/${encodeURIComponent(instanceId)}/withdraw`,
    method: 'POST',
    data: { reason },
  }).then(() => undefined);
}
