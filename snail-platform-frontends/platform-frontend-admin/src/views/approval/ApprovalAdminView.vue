<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import {
  approvalApi, type ApprovalDefinition, type ApprovalInstance, type ApprovalJobView, type ApprovalRow,
} from '@/api/approval';
import { errorText, pick, pickText } from './approval-utils';

const router = useRouter();
const activeTab = ref('definitions');
const loading = ref(false);

const definitions = reactive({ rows: [] as ApprovalDefinition[], total: 0, page: 1, size: 20, keyword: '', status: '' });
const instances = reactive({ rows: [] as ApprovalInstance[], total: 0, page: 1, size: 20, keyword: '', status: '' });
const jobs = ref<ApprovalJobView>({ timers: [], deadLetters: [], outbox: [] });
const audit = reactive({ rows: [] as ApprovalRow[], total: 0, page: 1, size: 20, action: '' });
const config = reactive<ApprovalRow>({});
const remotes = ref<ApprovalRow[]>([]);
const templates = ref<ApprovalRow[]>([]);
const templateKeyword = ref('');
const definitionXml = ref<ApprovalRow>();
const xmlVisible = ref(false);
const remoteVisible = ref(false);
const remoteForm = reactive({ serviceKey: '', name: '', baseUrl: '', authType: 'NONE', secretRef: '', timeoutMs: 3000, enabled: true });
const templateVisible = ref(false);
const templateDetailVisible = ref(false);
const templateDetail = ref<ApprovalRow>();
const templateForm = reactive({ templateKey: '', name: '', category: '', description: '', bpmnXml: '', formSchemaJson: '' });

function messageOf(error: unknown): string {
  return errorText(error);
}

function num(row: ApprovalRow, key: string): number {
  return Number(pick(row, key) ?? 0);
}

function value(row: ApprovalRow, key: string): string {
  return pickText(row, [key], '—');
}

function chunkError(error: unknown): void {
  if (error !== 'cancel' && error !== 'close') ElMessage.error(messageOf(error));
}

async function loadDefinitions(): Promise<void> {
  loading.value = true;
  try {
    const data = await approvalApi.definitions({ page: definitions.page, size: definitions.size, keyword: definitions.keyword || undefined, status: definitions.status || undefined });
    definitions.rows = data.items;
    definitions.total = data.total;
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    loading.value = false;
  }
}

async function showXml(row: ApprovalDefinition): Promise<void> {
  try {
    definitionXml.value = await approvalApi.definitionXml(row.id);
    xmlVisible.value = true;
  } catch (error) {
    ElMessage.error(messageOf(error));
  }
}

async function toggleDefinition(row: ApprovalDefinition): Promise<void> {
  try {
    const suspend = row.status === 'ACTIVE';
    await ElMessageBox.confirm(suspend ? `停用流程定义 V${row.versionNo} 后，将不能发起新流程。` : `启用流程定义 V${row.versionNo}？`, '确认操作', { type: 'warning' });
    await (suspend ? approvalApi.suspendDefinition(row.id) : approvalApi.activateDefinition(row.id));
    ElMessage.success(suspend ? '已停用' : '已启用');
    await loadDefinitions();
  } catch (error) {
    chunkError(error);
  }
}

async function loadInstances(): Promise<void> {
  loading.value = true;
  try {
    const data = await approvalApi.adminInstances({ page: instances.page, size: instances.size, keyword: instances.keyword || undefined, status: instances.status || undefined });
    instances.rows = data.items;
    instances.total = data.total;
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    loading.value = false;
  }
}

async function loadJobs(): Promise<void> {
  loading.value = true;
  try {
    jobs.value = await approvalApi.adminJobs();
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    loading.value = false;
  }
}

async function retryJob(type: string, row: ApprovalRow): Promise<void> {
  try {
    await approvalApi.retryJob(type, value(row, 'id'));
    ElMessage.success('已提交重试');
    await loadJobs();
  } catch (error) {
    ElMessage.error(messageOf(error));
  }
}

async function retryOutbox(row: ApprovalRow): Promise<void> {
  try {
    await approvalApi.retryOutbox(num(row, 'id'));
    ElMessage.success('已重新投递本地事件');
    await loadJobs();
  } catch (error) {
    ElMessage.error(messageOf(error));
  }
}

async function loadAudit(): Promise<void> {
  loading.value = true;
  try {
    const data = await approvalApi.adminAuditLogs({ page: audit.page, size: audit.size, action: audit.action || undefined });
    audit.rows = data.items;
    audit.total = data.total;
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    loading.value = false;
  }
}

async function loadConfig(): Promise<void> {
  loading.value = true;
  try {
    const data = await approvalApi.adminTenantConfig();
    Object.assign(config, {
      timezone: pick(data, 'timezone') ?? 'Asia/Shanghai',
      notificationChannelsJson: pick(data, 'notificationChannelsJson', 'notification_channels_json') ?? '',
      rejectDefault: pick(data, 'rejectDefault', 'reject_default') ?? 'REJECT',
      retentionDays: pick(data, 'retentionDays', 'retention_days') ?? 365,
      schemaMode: pick(data, 'schemaMode', 'schema_mode') ?? 'SHARED',
    });
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    loading.value = false;
  }
}

async function saveConfig(): Promise<void> {
  try {
    await approvalApi.updateTenantConfig({ ...config, retentionDays: Number(config.retentionDays), timezone: String(config.timezone ?? '') });
    ElMessage.success('租户配置已保存');
    await loadConfig();
  } catch (error) {
    ElMessage.error(messageOf(error));
  }
}

async function loadRemoteServices(): Promise<void> {
  loading.value = true;
  try {
    remotes.value = await approvalApi.adminRemoteServices();
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    loading.value = false;
  }
}

function openRemote(): void {
  Object.assign(remoteForm, { serviceKey: '', name: '', baseUrl: '', authType: 'NONE', secretRef: '', timeoutMs: 3000, enabled: true });
  remoteVisible.value = true;
}

async function saveRemote(): Promise<void> {
  if (!remoteForm.serviceKey.trim() || !remoteForm.name.trim() || !remoteForm.baseUrl.trim()) {
    ElMessage.warning('请填写服务标识、名称与地址');
    return;
  }
  try {
    await approvalApi.saveRemoteService({ ...remoteForm, serviceKey: remoteForm.serviceKey.trim(), baseUrl: remoteForm.baseUrl.trim(), enabled: remoteForm.enabled });
    ElMessage.success('远程服务已保存');
    remoteVisible.value = false;
    await loadRemoteServices();
  } catch (error) {
    ElMessage.error(messageOf(error));
  }
}

async function deleteRemote(row: ApprovalRow): Promise<void> {
  try {
    await ElMessageBox.confirm('删除后流程将不再调用该远程服务，确认删除？', '删除远程服务', { type: 'warning' });
    await approvalApi.deleteRemoteService(num(row, 'id'));
    ElMessage.success('已删除');
    await loadRemoteServices();
  } catch (error) {
    chunkError(error);
  }
}

async function loadTemplates(): Promise<void> {
  loading.value = true;
  try {
    templates.value = await approvalApi.templates({ keyword: templateKeyword.value || undefined });
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    loading.value = false;
  }
}

function openTemplate(): void {
  Object.assign(templateForm, { templateKey: '', name: '', category: '', description: '', bpmnXml: '', formSchemaJson: '' });
  templateVisible.value = true;
}

async function createTemplate(): Promise<void> {
  if (!templateForm.templateKey.trim() || !templateForm.name.trim() || !templateForm.bpmnXml.trim()) {
    ElMessage.warning('请填写模板标识、名称与 BPMN XML');
    return;
  }
  try {
    await approvalApi.createTemplate({
      templateKey: templateForm.templateKey.trim(), name: templateForm.name.trim(), category: templateForm.category || undefined,
      description: templateForm.description || undefined, bpmnXml: templateForm.bpmnXml, formSchemaJson: templateForm.formSchemaJson || undefined,
    });
    ElMessage.success('模板已创建');
    templateVisible.value = false;
    await loadTemplates();
  } catch (error) {
    ElMessage.error(messageOf(error));
  }
}

async function viewTemplate(row: ApprovalRow): Promise<void> {
  try {
    templateDetail.value = await approvalApi.template(num(row, 'id'));
    templateDetailVisible.value = true;
  } catch (error) {
    ElMessage.error(messageOf(error));
  }
}

async function removeTemplate(row: ApprovalRow): Promise<void> {
  try {
    await ElMessageBox.confirm('确认删除该租户模板？系统模板不会被删除。', '删除模板', { type: 'warning' });
    await approvalApi.deleteTemplate(num(row, 'id'));
    ElMessage.success('已删除');
    await loadTemplates();
  } catch (error) {
    chunkError(error);
  }
}

function loadActive(): void {
  if (activeTab.value === 'definitions') void loadDefinitions();
  if (activeTab.value === 'instances') void loadInstances();
  if (activeTab.value === 'jobs') void loadJobs();
  if (activeTab.value === 'audit') void loadAudit();
  if (activeTab.value === 'config') void loadConfig();
  if (activeTab.value === 'remote') void loadRemoteServices();
  if (activeTab.value === 'templates') void loadTemplates();
}

onMounted(loadDefinitions);
</script>

<template>
  <section class="approval-page">
    <header class="page-head">
      <h1>审批管理</h1>
      <p>流程定义、运行实例、调度作业、审计日志、租户配置与远程服务集成。</p>
    </header>
    <el-card shadow="never">
      <el-tabs v-model="activeTab" @tab-change="loadActive">
        <el-tab-pane label="流程定义" name="definitions">
          <div class="toolbar">
            <el-input v-model="definitions.keyword" clearable placeholder="模型标识 / 名称" style="width: 240px" @keyup.enter="definitions.page = 1; loadDefinitions()" />
            <el-select v-model="definitions.status" clearable placeholder="状态" style="width: 140px" @change="definitions.page = 1; loadDefinitions()">
              <el-option label="ACTIVE" value="ACTIVE" /><el-option label="SUSPENDED" value="SUSPENDED" />
            </el-select>
            <el-button type="primary" @click="definitions.page = 1; loadDefinitions()">查询</el-button>
          </div>
          <el-table v-loading="loading" :data="definitions.rows" border stripe row-key="id">
            <el-table-column prop="modelKey" label="模型标识" min-width="150" />
            <el-table-column prop="name" label="名称" min-width="160" />
            <el-table-column prop="versionNo" label="版本" width="80"><template #default="{ row }">V{{ row.versionNo }}</template></el-table-column>
            <el-table-column prop="processDefinitionId" label="Flowable 定义 ID" min-width="240" />
            <el-table-column label="状态" width="110"><template #default="{ row }"><el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'">{{ row.status }}</el-tag></template></el-table-column>
            <el-table-column label="发布时间" width="180"><template #default="{ row }">{{ row.publishedAt || '—' }}</template></el-table-column>
            <el-table-column label="操作" width="170" fixed="right">
              <template #default="{ row }"><el-button link type="primary" @click="showXml(row)">XML</el-button><el-button link :type="row.status === 'ACTIVE' ? 'warning' : 'success'" @click="toggleDefinition(row)">{{ row.status === 'ACTIVE' ? '停用' : '启用' }}</el-button></template>
            </el-table-column>
          </el-table>
          <div class="pager"><el-pagination v-model:current-page="definitions.page" :page-size="definitions.size" :total="definitions.total" layout="total, prev, pager, next" @current-change="loadDefinitions" /></div>
        </el-tab-pane>

        <el-tab-pane label="运行实例" name="instances">
          <div class="toolbar">
            <el-input v-model="instances.keyword" clearable placeholder="标题 / 业务键" style="width: 240px" @keyup.enter="instances.page = 1; loadInstances()" />
            <el-select v-model="instances.status" clearable placeholder="状态" style="width: 140px" @change="instances.page = 1; loadInstances()">
              <el-option v-for="status in ['RUNNING', 'APPROVED', 'REJECTED', 'WITHDRAWN', 'TERMINATED']" :key="status" :label="status" :value="status" />
            </el-select>
            <el-button type="primary" @click="instances.page = 1; loadInstances()">查询</el-button>
          </div>
          <el-table v-loading="loading" :data="instances.rows" border stripe row-key="id">
            <el-table-column label="审批单据" min-width="240">
              <template #default="{ row }"><el-link type="primary" :underline="false" @click="router.push({ name: 'approval-instance-detail', params: { id: String(row.id) } })">{{ pickText(row, ['businessTitle', 'business_title'], `实例 #${row.id}`) }}</el-link><div class="sub">{{ pickText(row, ['businessType', 'business_type']) }} / {{ pickText(row, ['businessKey', 'business_key']) }}</div></template>
            </el-table-column>
            <el-table-column label="流程" min-width="180"><template #default="{ row }">{{ pickText(row, ['modelKey', 'model_key']) }} · V{{ pickText(row, ['definitionVersion', 'definition_version']) }}</template></el-table-column>
            <el-table-column label="发起人" width="130"><template #default="{ row }">{{ pickText(row, ['startUserName', 'start_user_name', 'startUserId', 'start_user_id'], '—') }}</template></el-table-column>
            <el-table-column label="状态" width="110"><template #default="{ row }"><el-tag>{{ pickText(row, ['status']) }}</el-tag></template></el-table-column>
            <el-table-column label="开始时间" width="180"><template #default="{ row }">{{ pickText(row, ['startTime', 'start_time'], '—') }}</template></el-table-column>
            <el-table-column label="结束时间" width="180"><template #default="{ row }">{{ pickText(row, ['endTime', 'end_time'], '—') }}</template></el-table-column>
            <el-table-column label="操作" width="100" fixed="right"><template #default="{ row }"><el-button link type="primary" @click="router.push({ name: 'approval-instance-detail', params: { id: String(row.id) } })">详情</el-button></template></el-table-column>
          </el-table>
          <div class="pager"><el-pagination v-model:current-page="instances.page" :page-size="instances.size" :total="instances.total" layout="total, prev, pager, next" @current-change="loadInstances" /></div>
        </el-tab-pane>

        <el-tab-pane label="调度作业" name="jobs">
          <div class="toolbar"><el-button type="primary" plain @click="loadJobs">刷新</el-button></div>
          <h4>定时器作业 ({{ jobs.timers?.length ?? 0 }})</h4>
          <el-table v-loading="loading" :data="jobs.timers ?? []" border size="small">
            <el-table-column label="作业 ID" min-width="240"><template #default="{ row }">{{ value(row, 'id') }}</template></el-table-column>
            <el-table-column label="类型/名称" min-width="160"><template #default="{ row }">{{ value(row, 'name') !== '—' ? value(row, 'name') : value(row, 'jobHandlerType') }}</template></el-table-column>
            <el-table-column label="实例 ID" min-width="200"><template #default="{ row }">{{ pickText(row, ['processInstanceId', 'process_instance_id'], '—') }}</template></el-table-column>
            <el-table-column label="到期时间" width="180"><template #default="{ row }">{{ pickText(row, ['dueDate', 'due_date', 'createTime', 'create_time'], '—') }}</template></el-table-column>
            <el-table-column label="操作" width="90"><template #default="{ row }"><el-button link type="primary" @click="retryJob('TIMER', row)">重试</el-button></template></el-table-column>
          </el-table>
          <h4>死信作业 ({{ jobs.deadLetters?.length ?? 0 }})</h4>
          <el-table :data="jobs.deadLetters ?? []" border size="small">
            <el-table-column label="作业 ID" min-width="240"><template #default="{ row }">{{ value(row, 'id') }}</template></el-table-column>
            <el-table-column label="实例 ID" min-width="200"><template #default="{ row }">{{ pickText(row, ['processInstanceId', 'process_instance_id'], '—') }}</template></el-table-column>
            <el-table-column label="失败原因" min-width="260"><template #default="{ row }">{{ pickText(row, ['exceptionMessage', 'exception_message', 'failedReason'], '—') }}</template></el-table-column>
            <el-table-column label="操作" width="90"><template #default="{ row }"><el-button link type="primary" @click="retryJob('DEADLETTER', row)">重试</el-button></template></el-table-column>
          </el-table>
          <h4>本地事件 Outbox ({{ jobs.outbox?.length ?? 0 }})</h4>
          <el-table :data="jobs.outbox ?? []" border size="small">
            <el-table-column label="ID" width="180"><template #default="{ row }">{{ value(row, 'id') }}</template></el-table-column>
            <el-table-column label="事件类型" min-width="220"><template #default="{ row }">{{ pickText(row, ['event_type', 'eventType'], '—') }}</template></el-table-column>
            <el-table-column label="状态" width="110"><template #default="{ row }">{{ pickText(row, ['status'], '—') }}</template></el-table-column>
            <el-table-column label="重试" width="80"><template #default="{ row }">{{ pickText(row, ['retry_count', 'retryCount'], '0') }}</template></el-table-column>
            <el-table-column label="最后错误" min-width="260"><template #default="{ row }">{{ pickText(row, ['last_error', 'lastError'], '—') }}</template></el-table-column>
            <el-table-column label="操作" width="100"><template #default="{ row }"><el-button link type="primary" @click="retryOutbox(row)">重试</el-button></template></el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="审计日志" name="audit">
          <div class="toolbar">
            <el-input v-model="audit.action" clearable placeholder="动作，如 RETRY_JOB" style="width: 220px" @keyup.enter="audit.page = 1; loadAudit()" />
            <el-button type="primary" @click="audit.page = 1; loadAudit()">查询</el-button>
          </div>
          <el-table v-loading="loading" :data="audit.rows" border stripe>
            <el-table-column label="时间" width="180"><template #default="{ row }">{{ pickText(row, ['created_at', 'createdAt'], '—') }}</template></el-table-column>
            <el-table-column label="操作人" width="130"><template #default="{ row }">{{ pickText(row, ['operator_id', 'operatorId', 'operator_name'], '—') }}</template></el-table-column>
            <el-table-column label="动作" width="160"><template #default="{ row }">{{ pickText(row, ['action'], '—') }}</template></el-table-column>
            <el-table-column label="对象" min-width="160"><template #default="{ row }">{{ pickText(row, ['target_type', 'targetType'], '—') }} / {{ pickText(row, ['target_id', 'targetId'], '—') }}</template></el-table-column>
            <el-table-column label="详情" min-width="300"><template #default="{ row }"><code class="json-inline">{{ pickText(row, ['detail_json', 'detailJson'], '—') }}</code></template></el-table-column>
            <el-table-column label="原因" min-width="160"><template #default="{ row }">{{ pickText(row, ['reason'], '—') }}</template></el-table-column>
          </el-table>
          <div class="pager"><el-pagination v-model:current-page="audit.page" :page-size="audit.size" :total="audit.total" layout="total, prev, pager, next" @current-change="loadAudit" /></div>
        </el-tab-pane>

        <el-tab-pane label="租户配置" name="config">
          <el-form v-loading="loading" label-width="160px" class="config-form">
            <el-form-item label="时区"><el-input v-model="config.timezone" placeholder="Asia/Shanghai" /></el-form-item>
            <el-form-item label="拒绝默认策略"><el-select v-model="config.rejectDefault" style="width: 220px"><el-option label="整单驳回" value="REJECT" /><el-option label="退回到发起人" value="RETURN" /></el-select></el-form-item>
            <el-form-item label="历史保留天数"><el-input-number v-model="config.retentionDays" :min="1" :max="3650" /></el-form-item>
            <el-form-item label="通知渠道 JSON"><el-input v-model="config.notificationChannelsJson" type="textarea" :rows="4" placeholder="可选，如 {&quot;channels&quot;:[&quot;SITE&quot;]}" /></el-form-item>
            <el-form-item label="Schema 模式"><el-input v-model="config.schemaMode" placeholder="SHARED" /></el-form-item>
            <el-form-item><el-button type="primary" @click="saveConfig">保存配置</el-button></el-form-item>
          </el-form>
        </el-tab-pane>

        <el-tab-pane label="远程服务" name="remote">
          <div class="toolbar"><el-button type="primary" @click="openRemote">新增远程服务</el-button></div>
          <el-table v-loading="loading" :data="remotes" border stripe>
            <el-table-column label="服务标识" min-width="150"><template #default="{ row }">{{ pickText(row, ['service_key', 'serviceKey'], '—') }}</template></el-table-column>
            <el-table-column label="名称" min-width="150"><template #default="{ row }">{{ pickText(row, ['name'], '—') }}</template></el-table-column>
            <el-table-column label="基础地址" min-width="240"><template #default="{ row }">{{ pickText(row, ['base_url', 'baseUrl'], '—') }}</template></el-table-column>
            <el-table-column label="认证" width="100"><template #default="{ row }">{{ pickText(row, ['auth_type', 'authType'], '—') }}</template></el-table-column>
            <el-table-column label="超时(ms)" width="100"><template #default="{ row }">{{ pickText(row, ['timeout_ms', 'timeoutMs'], '—') }}</template></el-table-column>
            <el-table-column label="启用" width="90"><template #default="{ row }"><el-tag :type="pick(row, 'enabled') ? 'success' : 'info'">{{ pick(row, 'enabled') ? '是' : '否' }}</el-tag></template></el-table-column>
            <el-table-column label="操作" width="90" fixed="right"><template #default="{ row }"><el-button link type="danger" @click="deleteRemote(row)">删除</el-button></template></el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="流程模板" name="templates">
          <div class="toolbar">
            <el-input v-model="templateKeyword" clearable placeholder="模板名称 / 标识" style="width: 240px" @keyup.enter="loadTemplates" />
            <el-button @click="loadTemplates">查询</el-button>
            <el-button type="primary" @click="openTemplate">新建模板</el-button>
          </div>
          <el-table v-loading="loading" :data="templates" border stripe>
            <el-table-column label="模板标识" min-width="160"><template #default="{ row }">{{ pickText(row, ['templateKey'], '—') }}</template></el-table-column>
            <el-table-column label="名称" min-width="160"><template #default="{ row }">{{ pickText(row, ['name'], '—') }}</template></el-table-column>
            <el-table-column label="分类" width="120"><template #default="{ row }">{{ pickText(row, ['category'], '—') }}</template></el-table-column>
            <el-table-column label="来源" width="110"><template #default="{ row }"><el-tag :type="pick(row, 'tenantId') === 0 ? 'info' : 'primary'">{{ pick(row, 'tenantId') === 0 ? '系统模板' : '租户模板' }}</el-tag></template></el-table-column>
            <el-table-column label="版本" width="80"><template #default="{ row }">V{{ pickText(row, ['versionNo'], '1') }}</template></el-table-column>
            <el-table-column label="操作" width="170" fixed="right">
              <template #default="{ row }"><el-button link type="primary" @click="viewTemplate(row)">查看</el-button><el-button v-if="pick(row, 'tenantId') !== 0" link type="danger" @click="removeTemplate(row)">删除</el-button></template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="xmlVisible" title="流程定义 XML" width="780px">
      <div class="meta"><span>{{ pickText(definitionXml ?? {}, ['modelKey'], '') }}</span><span>V{{ pickText(definitionXml ?? {}, ['versionNo'], '') }}</span><el-tag size="small">{{ pickText(definitionXml ?? {}, ['status'], '') }}</el-tag></div>
      <pre class="xml-view">{{ pickText(definitionXml ?? {}, ['bpmnXml'], '暂无 XML') }}</pre>
    </el-dialog>

    <el-dialog v-model="remoteVisible" title="新增远程服务" width="520px">
      <el-form label-width="108px">
        <el-form-item label="服务标识" required><el-input v-model="remoteForm.serviceKey" placeholder="远程审批服务的唯一标识" /></el-form-item>
        <el-form-item label="名称" required><el-input v-model="remoteForm.name" /></el-form-item>
        <el-form-item label="基础地址" required><el-input v-model="remoteForm.baseUrl" placeholder="https://..." /></el-form-item>
        <el-form-item label="认证类型"><el-select v-model="remoteForm.authType" style="width: 200px"><el-option v-for="type in ['NONE', 'BEARER', 'HMAC', 'BASIC']" :key="type" :label="type" :value="type" /></el-select></el-form-item>
        <el-form-item label="凭据引用"><el-input v-model="remoteForm.secretRef" placeholder="密钥引用，不保存明文凭据" /></el-form-item>
        <el-form-item label="超时(ms)"><el-input-number v-model="remoteForm.timeoutMs" :min="100" :max="60000" /></el-form-item>
        <el-form-item label="是否启用"><el-switch v-model="remoteForm.enabled" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="remoteVisible = false">取消</el-button><el-button type="primary" @click="saveRemote">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="templateVisible" title="新建流程模板" width="720px">
      <el-form label-width="110px">
        <el-form-item label="模板标识" required><el-input v-model="templateForm.templateKey" placeholder="如 simple-approval" /></el-form-item>
        <el-form-item label="名称" required><el-input v-model="templateForm.name" /></el-form-item>
        <el-form-item label="分类"><el-input v-model="templateForm.category" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="templateForm.description" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="BPMN XML" required><el-input v-model="templateForm.bpmnXml" type="textarea" :rows="10" placeholder="符合审批白名单校验规则的 Flowable BPMN 2.0 XML" /></el-form-item>
        <el-form-item label="表单 Schema"><el-input v-model="templateForm.formSchemaJson" type="textarea" :rows="3" placeholder="可选 JSON" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="templateVisible = false">取消</el-button><el-button type="primary" @click="createTemplate">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="templateDetailVisible" title="模板详情" width="780px">
      <div class="meta"><strong>{{ pickText(templateDetail ?? {}, ['name'], '') }}</strong><span>{{ pickText(templateDetail ?? {}, ['templateKey'], '') }}</span></div>
      <div class="section-title">BPMN XML</div>
      <pre class="xml-view">{{ pickText(templateDetail ?? {}, ['bpmnXml'], '—') }}</pre>
      <div class="section-title">表单 Schema</div>
      <pre class="xml-view short">{{ pickText(templateDetail ?? {}, ['formSchemaJson'], '—') }}</pre>
    </el-dialog>
  </section>
</template>

<style scoped>
.approval-page { padding: 4px; }
.page-head { margin-bottom: 16px; }
.page-head h1 { margin: 0 0 6px; font-size: 22px; }
.page-head p { margin: 0; color: var(--el-text-color-secondary); font-size: 13px; }
.toolbar { display: flex; gap: 10px; margin-bottom: 14px; flex-wrap: wrap; }
.sub { margin-top: 4px; color: var(--el-text-color-secondary); font-size: 12px; }
.pager { display: flex; justify-content: flex-end; margin-top: 14px; }
h4 { margin: 18px 0 10px; }
.config-form { max-width: 720px; padding-top: 6px; }
.meta { display: flex; gap: 12px; align-items: center; margin-bottom: 10px; color: var(--el-text-color-secondary); }
.section-title { margin: 14px 0 8px; font-weight: 600; }
.xml-view { margin: 0; max-height: 460px; overflow: auto; padding: 12px; border-radius: 6px; background: var(--el-fill-color-light); font-size: 12px; line-height: 1.6; white-space: pre-wrap; word-break: break-word; }
.xml-view.short { max-height: 180px; }
.json-inline { font-size: 12px; color: var(--el-text-color-regular); word-break: break-all; }
</style>
