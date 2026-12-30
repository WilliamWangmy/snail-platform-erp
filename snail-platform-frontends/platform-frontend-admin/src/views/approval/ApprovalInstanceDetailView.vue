<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { approvalApi, type ApprovalInstance, type ApprovalRecord, type ApprovalRow, type ApprovalTrace } from '@/api/approval';
import BpmnCanvas from './designer/BpmnCanvas.vue';
import { errorText, pickText } from './approval-utils';

const route = useRoute();
const router = useRouter();
const loading = ref(false);
const instance = ref<ApprovalInstance>();
const trace = ref<ApprovalTrace>();
const activeTab = ref('info');
const submitting = ref(false);
const instanceId = computed(() => Number(route.params.id));

const statusLabels: Record<string, string> = {
  RUNNING: '审批中', APPROVED: '已通过', REJECTED: '已驳回', WITHDRAWN: '已撤回', TERMINATED: '已终止',
};
const actionLabels: Record<string, string> = {
  START: '发起申请', APPROVE: '通过', REJECT: '驳回', RETURN: '退回', WITHDRAW: '撤回', TERMINATE: '终止',
  TRANSFER: '转办', DELEGATE: '委托', ADD_SIGN: '加签', REMOVE_SIGN: '减签', ADHOC_APPROVE: '加签通过', REMIND: '催办',
  CC: '抄送', CLAIM: '签收', RELEASE: '释放', AUTO_APPROVE: '自动通过', RESOLVE: '归还原任务',
};
const markers = computed(() => {
  const active = trace.value?.activeActivityIds ?? [];
  return (trace.value?.activities ?? [])
    .filter((activity) => activity.activityId || activity.id)
    .map((activity) => {
      const id = String(activity.activityId ?? activity.id);
      const running = active.includes(id) || (!activity.endTime && active.length > 0 && id === active[0]);
      const className = active.includes(id) ? 'flow-active' : activity.endTime ? 'flow-completed' : running ? 'flow-running' : 'flow-completed';
      return { id, className };
    });
});
const currentTasks = computed(() => trace.value?.tasks ?? []);
const records = computed<ApprovalRecord[]>(() => trace.value?.records ?? []);
const subjectText = computed(() => prettyJson(instance.value?.subjectSnapshotJson));
const formText = computed(() => prettyJson(instance.value?.formDataJson));
const variablesText = computed(() => prettyJson(instance.value?.variablesSnapshotJson));

function prettyJson(value: unknown): string {
  if (value === null || value === undefined || value === '') return '暂无数据';
  if (typeof value === 'object') return JSON.stringify(value, null, 2);
  try {
    return JSON.stringify(JSON.parse(String(value)), null, 2);
  } catch {
    return String(value);
  }
}

function statusType(status?: string): 'success' | 'primary' | 'danger' | 'info' | 'warning' {
  if (status === 'APPROVED') return 'success';
  if (status === 'RUNNING') return 'primary';
  if (status === 'REJECTED') return 'danger';
  return 'info';
}

async function load(): Promise<void> {
  loading.value = true;
  try {
    const [detail, chart] = await Promise.all([approvalApi.instance(instanceId.value), approvalApi.trace(instanceId.value)]);
    instance.value = detail;
    trace.value = chart;
  } catch (error) {
    ElMessage.error(errorText(error));
  } finally {
    loading.value = false;
  }
}

async function withdraw(): Promise<void> {
  try {
    const { value } = await ElMessageBox.prompt('撤回后流程将终止，请填写撤回原因', '撤回审批', {
      inputPlaceholder: '撤回原因', inputValidator: (value) => !!value?.trim() || '请填写撤回原因',
    });
    submitting.value = true;
    await approvalApi.withdraw(instanceId.value, value);
    ElMessage.success('已撤回');
    await load();
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(errorText(error));
  } finally {
    submitting.value = false;
  }
}

async function remind(): Promise<void> {
  try {
    await approvalApi.remind(instanceId.value, '请尽快处理审批');
    ElMessage.success('已催办当前处理人');
  } catch (error) {
    ElMessage.error(errorText(error));
  }
}

async function terminate(): Promise<void> {
  try {
    const { value } = await ElMessageBox.prompt('仅管理员可终止流程，请填写终止原因', '终止流程', {
      inputValidator: (value) => !!value?.trim() || '请填写终止原因',
    });
    submitting.value = true;
    await approvalApi.terminate(instanceId.value, value);
    ElMessage.success('流程已终止');
    await load();
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(errorText(error));
  } finally {
    submitting.value = false;
  }
}

function taskId(task: ApprovalRow): string {
  return String(task.id ?? '');
}

onMounted(load);
</script>

<template>
  <section class="detail-page" v-loading="loading">
    <header class="detail-head">
      <div class="head-left">
        <el-button @click="router.back()">返回</el-button>
        <div>
          <h1>{{ instance?.businessTitle || '审批详情' }}</h1>
          <p>{{ instance?.businessType }} / {{ instance?.businessKey }} · 编号 #{{ instance?.id }}</p>
        </div>
      </div>
      <div class="head-right">
        <el-tag :type="statusType(instance?.status)" size="large">{{ statusLabels[String(instance?.status)] || instance?.status }}</el-tag>
        <template v-if="instance?.status === 'RUNNING'">
          <el-button @click="remind">催办</el-button>
          <el-button :loading="submitting" @click="withdraw">撤回</el-button>
          <el-button type="danger" plain :loading="submitting" @click="terminate">终止</el-button>
        </template>
      </div>
    </header>

    <el-alert v-if="instance?.statusReason" :title="`状态说明：${instance.statusReason}`" type="info" :closable="false" show-icon />

    <el-card shadow="never">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="审批信息" name="info">
          <el-descriptions :column="3" border>
            <el-descriptions-item label="流程模型">{{ instance?.modelKey }}</el-descriptions-item>
            <el-descriptions-item label="版本">V{{ instance?.definitionVersion }}</el-descriptions-item>
            <el-descriptions-item label="发起人">{{ instance?.startUserName || instance?.startUserId || '—' }}</el-descriptions-item>
            <el-descriptions-item label="发起时间">{{ instance?.startTime || '—' }}</el-descriptions-item>
            <el-descriptions-item label="结束时间">{{ instance?.endTime || '—' }}</el-descriptions-item>
            <el-descriptions-item label="结束动作">{{ actionLabels[String(instance?.finishAction)] || instance?.finishAction || '—' }}</el-descriptions-item>
          </el-descriptions>
          <div class="section-title">当前处理任务</div>
          <el-table :data="currentTasks" border size="small">
            <el-table-column label="任务" min-width="160">
              <template #default="{ row }">{{ pickText(row, ['name', 'taskName'], '—') }}</template>
            </el-table-column>
            <el-table-column label="处理人" width="140">
              <template #default="{ row }">{{ pickText(row, ['assigneeName', 'assignee'], '—') }}</template>
            </el-table-column>
            <el-table-column label="候选用户" min-width="140">
              <template #default="{ row }">{{ pickText(row, ['candidateUsers'], '—') }}</template>
            </el-table-column>
            <el-table-column label="候选角色" min-width="140">
              <template #default="{ row }">{{ pickText(row, ['candidateGroups'], '—') }}</template>
            </el-table-column>
            <el-table-column label="任务 ID" min-width="180">
              <template #default="{ row }">{{ taskId(row) }}</template>
            </el-table-column>
          </el-table>
          <div class="section-title">抄送记录</div>
          <el-table :data="trace?.cc ?? []" border size="small">
            <el-table-column label="抄送人" width="160">
              <template #default="{ row }">{{ pickText(row, ['userName', 'user_name', 'userId', 'user_id'], '—') }}</template>
            </el-table-column>
            <el-table-column label="读取时间" width="200">
              <template #default="{ row }">{{ pickText(row, ['readAt', 'read_at'], '未读') }}</template>
            </el-table-column>
            <el-table-column label="抄送时间">
              <template #default="{ row }">{{ pickText(row, ['createdAt', 'created_at'], '—') }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="流程图" name="diagram">
          <div v-if="trace?.bpmnXml" class="flow-panel">
            <div class="flow-legend">
              <span><i class="dot active"></i>当前节点</span>
              <span><i class="dot completed"></i>已完成节点</span>
            </div>
            <BpmnCanvas :xml="trace.bpmnXml" readonly :markers="markers" />
          </div>
          <el-empty v-else description="暂无流程图" />
        </el-tab-pane>

        <el-tab-pane label="审批轨迹" name="records">
          <el-timeline v-if="records.length">
            <el-timeline-item v-for="record in records" :key="record.id" :timestamp="record.occurrenceTime || record.createdAt || ''" placement="top" :type="record.action === 'REJECT' ? 'danger' : record.action === 'APPROVE' ? 'success' : 'primary'">
              <strong>{{ actionLabels[record.action] || record.action }}</strong>
              <span class="record-operator">{{ record.operatorName || '—' }}</span>
              <div v-if="record.comment" class="record-comment">{{ record.comment }}</div>
            </el-timeline-item>
          </el-timeline>
          <el-empty v-else description="暂无审批记录" />
        </el-tab-pane>

        <el-tab-pane label="业务数据" name="data">
          <div class="data-grid">
            <div><h4>业务快照</h4><pre>{{ subjectText }}</pre></div>
            <div><h4>表单数据</h4><pre>{{ formText }}</pre></div>
            <div><h4>流程变量</h4><pre>{{ variablesText }}</pre></div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </section>
</template>

<style scoped>
.detail-page { display: flex; flex-direction: column; gap: 14px; padding: 4px; }
.detail-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; flex-wrap: wrap; }
.head-left, .head-right { display: flex; align-items: center; gap: 10px; }
.head-left h1 { margin: 0 0 6px; font-size: 21px; }
.head-left p { margin: 0; color: var(--el-text-color-secondary); font-size: 13px; }
.section-title { margin: 20px 0 10px; font-weight: 600; }
.flow-panel { position: relative; height: 520px; border: 1px solid var(--el-border-color-light); border-radius: 6px; background: var(--el-bg-color-page); overflow: hidden; }
.flow-panel > :deep(.bpmn-canvas) { position: absolute; inset: 0; }
.flow-legend { position: absolute; z-index: 5; left: 12px; top: 10px; display: flex; gap: 14px; padding: 5px 10px; border-radius: 4px; background: var(--el-bg-color); font-size: 12px; color: var(--el-text-color-secondary); }
.dot { display: inline-block; width: 9px; height: 9px; margin-right: 5px; border-radius: 50%; }
.dot.active { background: #409eff; }
.dot.completed { background: #67c23a; }
.record-operator { margin-left: 10px; color: var(--el-text-color-secondary); font-size: 13px; }
.record-comment { margin-top: 6px; padding: 8px 10px; border-radius: 4px; background: var(--el-fill-color-light); color: var(--el-text-color-regular); font-size: 13px; }
.data-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(280px, 1fr)); gap: 14px; }
.data-grid h4 { margin: 0 0 8px; }
.data-grid pre { margin: 0; padding: 12px; max-height: 360px; overflow: auto; border-radius: 6px; background: var(--el-fill-color-light); font-size: 12px; line-height: 1.6; white-space: pre-wrap; word-break: break-word; }
</style>

<style>
.flow-active .djs-visual > :first-child { stroke: #409eff !important; stroke-width: 2.5px !important; }
.flow-completed .djs-visual > :first-child { stroke: #67c23a !important; stroke-width: 2px !important; }
.flow-running .djs-visual > :first-child { stroke: #e6a23c !important; stroke-width: 2px !important; }
</style>
