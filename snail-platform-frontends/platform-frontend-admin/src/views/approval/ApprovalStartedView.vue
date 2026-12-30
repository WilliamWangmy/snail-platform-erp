<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { approvalApi, type ApprovalInstance } from '@/api/approval';

const router = useRouter();
const loading = ref(false);
const rows = ref<ApprovalInstance[]>([]);
const total = ref(0);
const query = reactive({ page: 1, size: 20, status: '' });
const startVisible = ref(false);
const submitting = ref(false);
const startForm = reactive({ modelKey: '', businessType: '', businessKey: '', businessTitle: '', idempotencyKey: '', variablesText: '' });

const statusLabels: Record<string, string> = {
  RUNNING: '审批中', APPROVED: '已通过', REJECTED: '已驳回', WITHDRAWN: '已撤回', TERMINATED: '已终止',
};

function messageOf(error: unknown): string {
  return error instanceof Error ? error.message : '操作失败，请稍后重试';
}

async function load(): Promise<void> {
  loading.value = true;
  try {
    const data = await approvalApi.started({ page: query.page, size: query.size, status: query.status || undefined });
    rows.value = data.items;
    total.value = data.total;
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    loading.value = false;
  }
}

async function withdraw(row: ApprovalInstance): Promise<void> {
  try {
    const { value } = await ElMessageBox.prompt('撤回后流程终止，请填写撤回原因', '撤回审批', {
      inputPlaceholder: '撤回原因', confirmButtonText: '确认撤回', cancelButtonText: '取消',
      inputValidator: (value) => !!value?.trim() || '请填写撤回原因',
    });
    await approvalApi.withdraw(Number(row.id), value);
    ElMessage.success('已撤回');
    await load();
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(messageOf(error));
  }
}

async function remind(row: ApprovalInstance): Promise<void> {
  try {
    await approvalApi.remind(Number(row.id));
    ElMessage.success('已催办当前处理人');
  } catch (error) {
    ElMessage.error(messageOf(error));
  }
}

async function submitStart(): Promise<void> {
  if (!startForm.modelKey.trim() || !startForm.businessType.trim() || !startForm.businessKey.trim() || !startForm.businessTitle.trim()) {
    ElMessage.warning('请填写流程编码、业务类型、业务键和标题');
    return;
  }
  let variables: Record<string, unknown> | undefined;
  if (startForm.variablesText.trim()) {
    try {
      variables = JSON.parse(startForm.variablesText) as Record<string, unknown>;
    } catch {
      ElMessage.warning('流程变量必须是合法 JSON 对象');
      return;
    }
  }
  submitting.value = true;
  try {
    await approvalApi.startInstance({
      modelKey: startForm.modelKey.trim(), businessType: startForm.businessType.trim(), businessKey: startForm.businessKey.trim(),
      businessTitle: startForm.businessTitle.trim(), idempotencyKey: startForm.idempotencyKey.trim() || undefined, variables,
    });
    ElMessage.success('审批已发起');
    startVisible.value = false;
    Object.assign(startForm, { modelKey: '', businessType: '', businessKey: '', businessTitle: '', idempotencyKey: '', variablesText: '' });
    await load();
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    submitting.value = false;
  }
}

onMounted(load);
</script>

<template>
  <section class="approval-page">
    <header class="page-head">
      <div>
        <h1>我发起的</h1>
        <p>跟踪我提交的审批，支持撤回、催办与流程轨迹查看。</p>
      </div>
      <el-button type="primary" @click="startVisible = true">发起审批</el-button>
    </header>
    <el-card shadow="never">
      <div class="toolbar">
        <el-select v-model="query.status" clearable placeholder="全部状态" style="width: 160px" @change="() => { query.page = 1; load(); }">
          <el-option v-for="(label, value) in statusLabels" :key="value" :label="label" :value="value" />
        </el-select>
      </div>
      <el-table v-loading="loading" :data="rows" row-key="id" border stripe>
        <el-table-column label="审批单据" min-width="240">
          <template #default="{ row }">
            <el-link type="primary" :underline="false" @click="router.push({ name: 'approval-instance-detail', params: { id: String(row.id) } })">{{ row.businessTitle }}</el-link>
            <div class="sub">{{ row.businessType }} / {{ row.businessKey }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="modelKey" label="流程编码" min-width="140" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }"><el-tag :type="row.status === 'APPROVED' ? 'success' : row.status === 'RUNNING' ? 'primary' : 'info'">{{ statusLabels[String(row.status)] || row.status }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="startTime" label="发起时间" width="180" />
        <el-table-column label="结束时间" width="180">
          <template #default="{ row }">{{ row.endTime || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="190">
          <template #default="{ row }">
            <el-button link type="primary" @click="router.push({ name: 'approval-instance-detail', params: { id: String(row.id) } })">详情</el-button>
            <el-button v-if="row.status === 'RUNNING'" link type="warning" @click="remind(row)">催办</el-button>
            <el-button v-if="row.status === 'RUNNING'" link type="danger" @click="withdraw(row)">撤回</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination v-model:current-page="query.page" v-model:page-size="query.size" :total="total" layout="total, prev, pager, next" @current-change="load" />
      </div>
    </el-card>

    <el-dialog v-model="startVisible" title="发起审批" width="560px">
      <el-form label-width="96px">
        <el-form-item label="流程编码" required><el-input v-model="startForm.modelKey" placeholder="已发布流程模型的 modelKey" /></el-form-item>
        <el-form-item label="业务类型" required><el-input v-model="startForm.businessType" placeholder="如 PURCHASE_ORDER" /></el-form-item>
        <el-form-item label="业务键" required><el-input v-model="startForm.businessKey" placeholder="业务单据唯一键" /></el-form-item>
        <el-form-item label="审批标题" required><el-input v-model="startForm.businessTitle" /></el-form-item>
        <el-form-item label="幂等键"><el-input v-model="startForm.idempotencyKey" placeholder="可选，重复提交时返回同一实例" /></el-form-item>
        <el-form-item label="流程变量"><el-input v-model="startForm.variablesText" type="textarea" :rows="4" placeholder='可选 JSON 对象，如 {"amount":1000,"days":3}' /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="startVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitStart">发起</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.approval-page { padding: 4px; }
.page-head { display: flex; align-items: flex-start; justify-content: space-between; margin-bottom: 16px; }
.page-head h1 { margin: 0 0 6px; font-size: 22px; }
.page-head p { margin: 0; color: var(--el-text-color-secondary); font-size: 13px; }
.toolbar { margin-bottom: 14px; }
.sub { margin-top: 4px; color: var(--el-text-color-secondary); font-size: 12px; }
.pager { display: flex; justify-content: flex-end; margin-top: 14px; }
</style>
