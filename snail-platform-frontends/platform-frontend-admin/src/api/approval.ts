import type { PageResult } from '@snail/shared';
import { api } from '@/api/http';

/** 审批模块通用行记录；后端字段随资源变化，由具体页面按需消费。 */
export type ApprovalRow = Record<string, unknown>;

export interface ApprovalQuery {
  [key: string]: unknown;
  page?: number;
  size?: number;
  keyword?: string;
  status?: string;
}

export interface ApprovalModel extends ApprovalRow {
  id: number;
  modelKey: string;
  name: string;
  category?: string | null;
  description?: string | null;
  status: string;
  currentDefinitionId?: number | null;
  draftBpmnXml?: string | null;
  draftFormSchemaJson?: string | null;
  versionLock: number;
}

export interface ApprovalDefinition extends ApprovalRow {
  id: number;
  modelId: number;
  modelKey: string;
  name?: string | null;
  processDefinitionId?: string | null;
  versionNo: number;
  status: string;
  xmlChecksum?: string;
  publishedAt?: string | null;
  createdAt?: string | null;
}

export interface ApprovalVersion extends ApprovalRow {
  id: number;
  versionNo: number;
  status: string;
  processDefinitionId?: string | null;
  publishedAt?: string | null;
  createdAt?: string | null;
}

export interface ApprovalTask extends ApprovalRow {
  id: string;
  name?: string;
  taskName?: string;
  assignee?: string;
  processInstanceId?: string;
  taskDefinitionKey?: string;
  instanceId: number | string;
  businessTitle?: string;
  businessType?: string;
  businessKey?: string;
  startUserName?: string;
  startTime?: string;
  action?: string;
  comment?: string;
  occurrenceTime?: string;
  createdAt?: string;
}

export interface ApprovalInstance extends ApprovalRow {
  id: number;
  businessType: string;
  businessKey: string;
  businessTitle: string;
  modelKey: string;
  definitionId: number;
  definitionVersion: number;
  processInstanceId?: string;
  startUserId?: string;
  startUserName?: string;
  status: string;
  statusReason?: string | null;
  startTime?: string;
  endTime?: string | null;
  finishAction?: string | null;
  subjectSnapshotJson?: string | null;
  formDataJson?: string | null;
  variablesSnapshotJson?: string | null;
}

export interface ApprovalRecord extends ApprovalRow {
  id: number;
  taskId?: string;
  taskName?: string;
  action: string;
  operatorName?: string;
  comment?: string;
  occurrenceTime?: string;
  createdAt?: string;
}

export interface ApprovalTrace {
  instanceId: string;
  status: string;
  processInstanceId?: string;
  bpmnXml?: string | null;
  activities: ApprovalActivity[];
  activeActivityIds: string[];
  tasks: ApprovalRow[];
  records: ApprovalRecord[];
  cc: ApprovalRow[];
}

export interface ApprovalActivity extends ApprovalRow {
  activityId?: string;
  activityName?: string;
  activityType?: string;
  startTime?: string;
  endTime?: string;
}

export interface ApprovalJobView {
  timers?: ApprovalRow[];
  deadLetters?: ApprovalRow[];
  outbox?: ApprovalRow[];
}

export interface ApprovalNotification extends ApprovalRow {
  id: number;
  title?: string;
  content?: string;
  type?: string;
  channel?: string;
  refType?: string;
  refId?: string | number;
  readAt?: string | null;
  createdAt?: string;
}

export interface ApprovalCc extends ApprovalRow {
  id: number;
  instanceId: number;
  businessTitle?: string;
  nodeKey?: string;
  readAt?: string | null;
  createdAt?: string;
}

const base = '/api/approval';

/** erp 待办/已办行主键为 taskId，统一补齐视图层使用的 id 字段 */
function normalizeTaskPage(page: PageResult<ApprovalTask>): PageResult<ApprovalTask> {
  return {
    ...page,
    items: (page.items ?? []).map((row) => ({
      ...row,
      id: String(row.id ?? row.taskId ?? ''),
    })),
  };
}

/** 审批模块 REST 客户端；全部走平台信封解包与统一 401/403 处理。 */
export const approvalApi = {
  models: (params: ApprovalQuery = {}) => api.get<PageResult<ApprovalModel>>(`${base}/models`, params),
  model: (id: number) => api.get<ApprovalModel>(`${base}/models/${id}`),
  createModel: (body: Partial<ApprovalModel> & { modelKey: string; name: string }) =>
    api.post<ApprovalModel>(`${base}/models`, body),
  updateModel: (id: number, body: ApprovalRow) => api.put<ApprovalModel>(`${base}/models/${id}`, body),
  validateModel: (id: number, body: ApprovalRow = {}) =>
    api.post<{ valid: boolean; variables: string[] }>(`${base}/models/${id}/validate`, body),
  publishModel: (id: number, body: ApprovalRow = {}) =>
    api.post<{ definitionId: number; version: number; processDefinitionId: string }>(`${base}/models/${id}/publish`, body),
  newVersion: (id: number, body: ApprovalRow = {}) => api.post<ApprovalModel>(`${base}/models/${id}/new-version`, body),
  disableModel: (id: number) => api.post<ApprovalModel>(`${base}/models/${id}/disable`),
  enableModel: (id: number) => api.post<ApprovalModel>(`${base}/models/${id}/enable`),
  modelVersions: (id: number) => api.get<ApprovalVersion[]>(`${base}/models/${id}/versions`),
  exportModel: (id: number) => api.get<ApprovalRow>(`${base}/models/${id}/export`),
  importModel: (body: ApprovalRow) => api.post<ApprovalModel>(`${base}/models/import`, body),
  getSimpleConfig: (id: number) => api.get<ApprovalRow>(`${base}/models/${id}/simple-config`),
  saveSimpleConfig: (id: number, nodes: ApprovalRow[]) =>
    api.put<ApprovalModel>(`${base}/models/${id}/simple-config`, { nodes }),
  simulateModel: (id: number, body: ApprovalRow = {}) => api.post<ApprovalRow>(`${base}/models/${id}/simulate`, body),

  definitions: (params: ApprovalQuery = {}) => api.get<PageResult<ApprovalDefinition>>(`${base}/definitions`, params),
  definitionXml: (id: number) => api.get<ApprovalRow>(`${base}/definitions/${id}/xml`),
  suspendDefinition: (id: number) => api.post<ApprovalRow>(`${base}/definitions/${id}/suspend`),
  activateDefinition: (id: number) => api.post<ApprovalRow>(`${base}/definitions/${id}/activate`),

  startInstance: (body: ApprovalRow) => api.post<ApprovalRow>(`${base}/instances`, body),
  started: (params: ApprovalQuery = {}) => api.get<PageResult<ApprovalInstance>>(`${base}/instances/started`, params),
  instance: (id: number) => api.get<ApprovalInstance>(`${base}/instances/${id}`),
  trace: (id: number) => api.get<ApprovalTrace>(`${base}/instances/${id}/trace`),
  withdraw: (id: number, reason = '') => api.post<ApprovalRow>(`${base}/instances/${id}/withdraw`, { reason }),
  terminate: (id: number, reason: string) => api.post<ApprovalRow>(`${base}/instances/${id}/terminate`, { reason }),
  remind: (id: number, message = '') => api.post<ApprovalRow>(`${base}/instances/${id}/notify`, { message }),
  migrate: (id: number, body: ApprovalRow) => api.post<ApprovalRow>(`${base}/instances/${id}/migrate`, body),

  todo: (params: ApprovalQuery = {}) => api.get<PageResult<ApprovalTask>>(`${base}/tasks/todo`, params).then(normalizeTaskPage),
  done: (params: ApprovalQuery = {}) => api.get<PageResult<ApprovalTask>>(`${base}/tasks/done`, params).then(normalizeTaskPage),
  taskCounts: () => api.get<ApprovalRow>(`${base}/tasks/counts`),
  nextNodes: (taskId: string, targetNodeId?: string) =>
    api.get<ApprovalRow>(`${base}/tasks/${encodeURIComponent(taskId)}/next-nodes`, targetNodeId ? { targetNodeId } : {}),
  claim: (taskId: string) => api.post<ApprovalRow>(`${base}/tasks/${encodeURIComponent(taskId)}/claim`),
  release: (taskId: string) => api.post<ApprovalRow>(`${base}/tasks/${encodeURIComponent(taskId)}/release`),
  approve: (taskId: string, body: ApprovalRow = {}) =>
    api.post<ApprovalRow>(`${base}/tasks/${encodeURIComponent(taskId)}/approve`, body),
  reject: (taskId: string, body: ApprovalRow = {}) =>
    api.post<ApprovalRow>(`${base}/tasks/${encodeURIComponent(taskId)}/reject`, body),
  returnTask: (taskId: string, body: ApprovalRow) =>
    api.post<ApprovalRow>(`${base}/tasks/${encodeURIComponent(taskId)}/return`, body),
  transfer: (taskId: string, body: ApprovalRow) =>
    api.post<ApprovalRow>(`${base}/tasks/${encodeURIComponent(taskId)}/transfer`, body),
  delegate: (taskId: string, body: ApprovalRow) =>
    api.post<ApprovalRow>(`${base}/tasks/${encodeURIComponent(taskId)}/delegate`, body),
  resolve: (taskId: string, body: ApprovalRow = {}) =>
    api.post<ApprovalRow>(`${base}/tasks/${encodeURIComponent(taskId)}/resolve`, body),
  addSign: (taskId: string, body: ApprovalRow) =>
    api.post<ApprovalRow>(`${base}/tasks/${encodeURIComponent(taskId)}/add-sign`, body),
  removeSign: (body: ApprovalRow) => api.post<ApprovalRow>(`${base}/tasks/remove-sign`, body),
  comments: (taskId: string) => api.get<ApprovalRow[]>(`${base}/tasks/${encodeURIComponent(taskId)}/comments`),
  batchApprove: (taskIds: string[], comment = '') =>
    api.post<ApprovalRow>(`${base}/tasks/batch-approve`, { taskIds, comment }),
  batchReject: (taskIds: string[], comment = '') =>
    api.post<ApprovalRow>(`${base}/tasks/batch-reject`, { taskIds, comment }),

  cc: (params: ApprovalQuery & { unreadOnly?: boolean } = {}) => api.get<PageResult<ApprovalCc>>(`${base}/cc`, params),
  readCc: (id: number) => api.post<ApprovalRow>(`${base}/cc/${id}/read`),
  readAllCc: () => api.post<ApprovalRow>(`${base}/cc/read-all`),
  notifications: (params: ApprovalQuery & { unreadOnly?: boolean } = {}) =>
    api.get<PageResult<ApprovalNotification>>(`${base}/notifications`, params),
  readNotification: (id: number) => api.post<ApprovalRow>(`${base}/notifications/${id}/read`),
  readAllNotifications: () => api.post<ApprovalRow>(`${base}/notifications/read-all`),

  directoryUsers: (keyword = '', limit = 20) =>
    api.get<ApprovalRow[]>(`${base}/directory/users`, { keyword, limit }),
  directoryRoles: () => api.get<ApprovalRow[]>(`${base}/directory/roles`),
  directoryOrgLeaders: (keyword = '') => api.get<ApprovalRow[]>(`${base}/directory/org-leaders`, { keyword }),

  templates: (params: ApprovalRow = {}) => api.get<ApprovalRow[]>(`${base}/templates`, params),
  template: (id: number) => api.get<ApprovalRow>(`${base}/templates/${id}`),
  createTemplate: (body: ApprovalRow) => api.post<ApprovalRow>(`${base}/templates`, body),
  deleteTemplate: (id: number) => api.delete<ApprovalRow>(`${base}/templates/${id}`),

  adminInstances: (params: ApprovalQuery = {}) => api.get<PageResult<ApprovalInstance>>(`${base}/admin/instances`, params),
  adminJobs: () => api.get<ApprovalJobView>(`${base}/admin/jobs`),
  retryJob: (type: string, jobId: string) =>
    api.post<ApprovalRow>(`${base}/admin/jobs/${encodeURIComponent(type)}/${encodeURIComponent(jobId)}/retry`),
  retryOutbox: (id: number) => api.post<ApprovalRow>(`${base}/admin/outbox/${id}/retry`),
  adminAuditLogs: (params: ApprovalQuery & { action?: string } = {}) =>
    api.get<PageResult<ApprovalRow>>(`${base}/admin/audit-logs`, params),
  adminTenantConfig: () => api.get<ApprovalRow>(`${base}/admin/tenant-config`),
  updateTenantConfig: (body: ApprovalRow) => api.put<ApprovalRow>(`${base}/admin/tenant-config`, body),
  adminRemoteServices: () => api.get<ApprovalRow[]>(`${base}/admin/remote-services`),
  saveRemoteService: (body: ApprovalRow) => api.post<ApprovalRow>(`${base}/admin/remote-services`, body),
  deleteRemoteService: (id: number) => api.delete<ApprovalRow>(`${base}/admin/remote-services/${id}`),
  health: () => api.get<ApprovalRow>(`${base}/health`),
};
