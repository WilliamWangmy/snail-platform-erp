/**
 * 任务中心 API —— 适配 snail-platform-erp 审批模块（/api/approval/tasks）。
 *
 * 原 workflow 工程的视图层契约保持不变（函数名 / VO 字段一致），差异收口在本适配层：
 * - erp 任务行 id 为字符串（Long 序列化），workflow Todo/Done 的 taskId 同为字符串；
 * - claimed 由 assignee 是否为空推导；erp 签收无意见参数，claim 的 comment 仅保留原签名；
 * - next-nodes：erp 的 blockedReason 在「可多选」时也会返回，适配层只在致命（无候选）时透传，
 *   条件分支场景翻译为 requireSelect=true，交由视图层弹目标节点选择。
 */
import { http } from '@/utils/request';
import { resolveId, toId } from '@/utils/id';
import type { PageQueryParam, PageResult } from '@/types/api';

/** WorkflowTodoVO 镜像 */
export interface WorkflowTodoVO {
  taskId: string;
  taskDefinitionKey: string;
  taskName: string;
  instanceId: string;
  definitionKey?: string;
  businessKey?: string;
  instanceName?: string;
  initiatorId?: number;
  initiatorName?: string;
  assigneeId?: number | null;
  assigneeName?: string | null;
  claimed: boolean;
  createTime?: string;
  dueDate?: string;
}

/** WorkflowDoneVO 镜像 */
export interface WorkflowDoneVO {
  taskId: string;
  taskDefinitionKey: string;
  taskName: string;
  instanceId: string;
  definitionKey?: string;
  businessKey?: string;
  instanceName?: string;
  initiatorId?: number;
  initiatorName?: string;
  createTime?: string;
  handledAt?: string;
}

/** WorkflowNextNodesVO.Node 镜像：单个候选出口节点 */
export interface WorkflowNextNode {
  activityId: string;
  nodeName: string;
  nodeType: 'USER_TASK' | 'END';
}

/** WorkflowNextNodesVO 镜像：下一节点预测结论 */
export interface WorkflowNextNodesResult {
  nodes: WorkflowNextNode[];
  requireSelect: boolean;
  /** 有条出线算不出来（变量缺失/越界语法）时的点名文案；为空代表判定成功 */
  blockedReason?: string;
  /** 本节点走在并行支路上：此时「驳回」是整单不通过（支路画不出退回目标），按钮文案要跟着改 */
  parallelBranch?: boolean;
  /** 还有兄弟支线没办完的说明；非空时下一节点要等同组全部到齐才生成，提示不能写成"立刻流转" */
  waitingReason?: string;
}

/** erp 任务/记录行（字段 camelCase 为主，读取时双取） */
type ErpRow = Record<string, unknown>;

const BASE = '/approval/tasks';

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

function toPage<T>(result: { items?: T[]; total?: number }): PageResult<T> {
  return { rows: result.items ?? [], total: result.total ?? 0 };
}

/** erp 任务行 → WorkflowTodoVO */
function toTodoVO(row: ErpRow): WorkflowTodoVO {
  const assignee = text(row, 'assignee', 'assigneeName');
  return {
    taskId: String(row.id ?? row.taskId ?? ''),
    taskDefinitionKey: String(row.taskDefinitionKey ?? row.task_definition_key ?? ''),
    taskName: String(row.taskName ?? row.name ?? ''),
    instanceId: String(row.instanceId ?? row.processInstanceId ?? ''),
    definitionKey: text(row, 'modelKey', 'definitionKey'),
    businessKey: text(row, 'businessKey'),
    instanceName: text(row, 'businessTitle'),
    initiatorId: num(row, 'startUserId'),
    initiatorName: text(row, 'startUserName'),
    assigneeId: assignee && /^\d+$/.test(assignee) ? (toId(assignee) ?? null) : null,
    assigneeName: text(row, 'assigneeName') ?? assignee,
    claimed: !!text(row, 'assignee'),
    createTime: text(row, 'startTime', 'createdAt'),
    dueDate: text(row, 'dueTime', 'dueDate'),
  };
}

/** erp 已办行 → WorkflowDoneVO */
function toDoneVO(row: ErpRow): WorkflowDoneVO {
  return {
    taskId: String(row.id ?? row.taskId ?? ''),
    taskDefinitionKey: String(row.taskDefinitionKey ?? row.task_definition_key ?? ''),
    taskName: String(row.taskName ?? row.name ?? ''),
    instanceId: String(row.instanceId ?? row.processInstanceId ?? ''),
    definitionKey: text(row, 'modelKey', 'definitionKey'),
    businessKey: text(row, 'businessKey'),
    instanceName: text(row, 'businessTitle'),
    initiatorId: num(row, 'startUserId'),
    initiatorName: text(row, 'startUserName'),
    createTime: text(row, 'startTime', 'createdAt'),
    handledAt: text(row, 'occurrenceTime', 'endTime', 'handledAt'),
  };
}

/** 我的待办分页 */
export function pageTodoTasks(query: PageQueryParam): Promise<PageResult<WorkflowTodoVO>> {
  return http<{ items: ErpRow[]; total: number }>({
    url: `${BASE}/todo`,
    method: 'GET',
    params: { page: query.pageNum, size: query.pageSize },
  }).then((result) => {
    const page = toPage<ErpRow>(result);
    return { ...page, rows: page.rows.map(toTodoVO) };
  });
}

/** 我的已办分页 */
export function pageDoneTasks(query: PageQueryParam): Promise<PageResult<WorkflowDoneVO>> {
  return http<{ items: ErpRow[]; total: number }>({
    url: `${BASE}/done`,
    method: 'GET',
    params: { page: query.pageNum, size: query.pageSize },
  }).then((result) => {
    const page = toPage<ErpRow>(result);
    return { ...page, rows: page.rows.map(toDoneVO) };
  });
}

/** 签收任务：erp 契约无意见参数，审批意见由台账统一承载，这里按原签名保留 */
export function claimTask(taskId: string, _comment: string): Promise<void> {
  return http<ErpRow>({
    url: `${BASE}/${encodeURIComponent(taskId)}/claim`,
    method: 'POST',
  }).then(() => undefined);
}

/** WorkflowNextNodesVO.Node 镜像（erp nodeType 小写 → workflow 大写） */
function toNextNode(row: ErpRow): WorkflowNextNode {
  const nodeType = String(row.nodeType ?? row.node_type ?? 'userTask').toLowerCase();
  return {
    activityId: String(row.nodeId ?? row.activityId ?? ''),
    nodeName: String(row.nodeName ?? row.node_name ?? ''),
    nodeType: nodeType === 'endevent' || nodeType === 'end' ? 'END' : 'USER_TASK',
  };
}

/**
 * 预测下一节点：办理提交前的只读校验。
 * erp 返回 { nodes, requireSelect, blockedReason }；blockedReason 仅在无候选节点（致命）时透传，
 * 条件分支场景统一翻译为 requireSelect=true，由视图层弹目标节点选择。
 */
export function getNextNodes(taskId: string, _approved: boolean): Promise<WorkflowNextNodesResult> {
  return http<ErpRow>({
    url: `${BASE}/${encodeURIComponent(taskId)}/next-nodes`,
    method: 'GET',
  }).then((result) => {
    const nodes = Array.isArray(result.nodes) ? (result.nodes as ErpRow[]).map(toNextNode) : [];
    const requireSelect = result.requireSelect === true;
    const rawBlocked = text(result, 'blockedReason');
    const fatal = nodes.length === 0;
    return {
      nodes,
      requireSelect,
      blockedReason: fatal ? (rawBlocked ?? '未找到可流转的下一节点') : undefined,
    };
  });
}

/** 审批通过：审批意见必填；多分支同时满足时带 targetNodeId 直达 */
export function approveTask(taskId: string, comment: string, targetNodeId?: string): Promise<void> {
  return http<ErpRow>({
    url: `${BASE}/${encodeURIComponent(taskId)}/approve`,
    method: 'POST',
    data: { comment, targetNodeId },
  }).then(() => undefined);
}

/** 审批驳回：审批意见必填；多分支同时满足时带 targetNodeId 直达 */
export function rejectTask(taskId: string, comment: string, targetNodeId?: string): Promise<void> {
  return http<ErpRow>({
    url: `${BASE}/${encodeURIComponent(taskId)}/reject`,
    method: 'POST',
    data: { comment, targetNodeId },
  }).then(() => undefined);
}

/** 转办：目标用户 + 可选缘由（erp 侧目标账号为字符串 ID） */
export function transferTask(taskId: string, targetUserId: number, comment?: string): Promise<void> {
  return http<ErpRow>({
    url: `${BASE}/${encodeURIComponent(taskId)}/transfer`,
    method: 'POST',
    data: { targetUserId: resolveId(targetUserId), comment },
  }).then(() => undefined);
}
