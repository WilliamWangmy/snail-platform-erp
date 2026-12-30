<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { approvalApi, type ApprovalTask } from '@/api/approval';

type Action = 'approve' | 'reject' | 'transfer' | 'addSign';

const route = useRoute();
const router = useRouter();
const isTodo = computed(() => route.name === 'approval-todo');
const loading = ref(false);
const rows = ref<ApprovalTask[]>([]);
const total = ref(0);
const selected = ref<ApprovalTask[]>([]);
const query = reactive({ page: 1, size: 20, keyword: '' });
const dialog = reactive({ visible: false, action: 'approve' as Action, taskId: '', title: '' });
const form = reactive({ comment: '', targetUserId: '', targetUserName: '', signerUserId: '', signerName: '', signType: 'BEFORE' });
const submitting = ref(false);

const actionLabels: Record<string, string> = {
  APPROVE: '通过', REJECT: '驳回', RETURN: '退回', TRANSFER: '转办', DELEGATE: '委托',
  ADD_SIGN: '加签', ADHOC_APPROVE: '加签通过', RESOLVE: '归还原任务', CLAIM: '签收', RELEASE: '释放',
};

function messageOf(error: unknown): string {
  return error instanceof Error ? error.message : '操作失败，请稍后重试';
}

async function load(): Promise<void> {
  loading.value = true;
  try {
    const api = isTodo.value ? approvalApi.todo : approvalApi.done;
    const data = await api({ page: query.page, size: query.size, keyword: query.keyword || undefined });
    rows.value = data.items;
    total.value = data.total;
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    loading.value = false;
  }
}

function search(): void {
  query.page = 1;
  void load();
}

function open(task: ApprovalTask, action: Action): void {
  Object.assign(form, { comment: '', targetUserId: '', targetUserName: '', signerUserId: '', signerName: '', signType: 'BEFORE' });
  dialog.action = action;
  dialog.taskId = String(task.id);
  dialog.title = action === 'approve' ? '审批通过' : action === 'reject' ? '审批驳回' : action === 'transfer' ? '转办任务' : '加签';
  dialog.visible = true;
}

async function submit(): Promise<void> {
  if (submitting.value) return;
  if (dialog.action === 'reject' && !form.comment.trim()) {
    ElMessage.warning('请填写驳回意见');
    return;
  }
  if ((dialog.action === 'transfer' || dialog.action === 'addSign') && !(dialog.action === 'transfer' ? form.targetUserId : form.signerUserId).trim()) {
    ElMessage.warning('请填写目标用户');
    return;
  }
  submitting.value = true;
  try {
    if (dialog.action === 'approve') await approvalApi.approve(dialog.taskId, { comment: form.comment });
    if (dialog.action === 'reject') await approvalApi.reject(dialog.taskId, { comment: form.comment });
    if (dialog.action === 'transfer') {
      await approvalApi.transfer(dialog.taskId, {
        targetUserId: form.targetUserId.trim(), targetUserName: form.targetUserName.trim() || undefined, comment: form.comment,
      });
    }
    if (dialog.action === 'addSign') {
      await approvalApi.addSign(dialog.taskId, {
        signType: form.signType, signerUserId: form.signerUserId.trim(), signerName: form.signerName.trim() || undefined, comment: form.comment,
      });
    }
    ElMessage.success('操作成功');
    dialog.visible = false;
    await load();
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    submitting.value = false;
  }
}

async function batch(action: 'approve' | 'reject'): Promise<void> {
  if (!selected.value.length) return;
  let comment = '';
  try {
    const result = await ElMessageBox.prompt(`已选择 ${selected.value.length} 条任务，填写操作意见`, action === 'approve' ? '批量通过' : '批量驳回', {
      inputPlaceholder: '操作意见（驳回必填）', inputValue: '', confirmButtonText: '确认', cancelButtonText: '取消',
      inputValidator: (value) => action === 'approve' || !!value?.trim() || '驳回意见必填',
    });
    comment = result.value;
  } catch {
    return;
  }
  try {
    const ids = selected.value.map((item) => String(item.id));
    await (action === 'approve' ? approvalApi.batchApprove(ids, comment) : approvalApi.batchReject(ids, comment));
    ElMessage.success('批量操作已完成');
    await load();
  } catch (error) {
    ElMessage.error(messageOf(error));
  }
}

function openDetail(task: ApprovalTask): void {
  void router.push({ name: 'approval-instance-detail', params: { id: String(task.instanceId) } });
}

watch(() => route.name, () => {
  query.page = 1;
  query.keyword = '';
  selected.value = [];
  void load();
});
onMounted(load);
</script>

<template>
  <section class="approval-page">
    <header class="page-head">
      <div>
        <h1>{{ isTodo ? '我的待办' : '已办任务' }}</h1>
        <p>{{ isTodo ? '处理分配给我的审批任务，可查看业务单据与流程轨迹。' : '查看我处理过的审批任务记录。' }}</p>
      </div>
      <el-button v-if="isTodo && selected.length" type="primary" plain @click="batch('approve')">批量通过</el-button>
      <el-button v-if="isTodo && selected.length" type="danger" plain @click="batch('reject')">批量驳回</el-button>
    </header>
    <el-card shadow="never">
      <div class="toolbar">
        <el-input v-model="query.keyword" clearable placeholder="搜索流程标题 / 任务名称" class="search" @keyup.enter="search" />
        <el-button type="primary" @click="search">查询</el-button>
      </div>
      <el-table v-loading="loading" :data="rows" row-key="id" border stripe @selection-change="(value: ApprovalTask[]) => (selected = value)">
        <el-table-column v-if="isTodo" type="selection" width="48" />
        <el-table-column label="审批单据" min-width="220">
          <template #default="{ row }">
            <el-link type="primary" :underline="false" @click="openDetail(row)">{{ row.businessTitle || `实例 #${row.instanceId}` }}</el-link>
            <div class="sub">{{ row.businessType }} / {{ row.businessKey }}</div>
          </template>
        </el-table-column>
        <el-table-column :label="isTodo ? '当前任务' : '办理动作'" min-width="130">
          <template #default="{ row }">{{ isTodo ? (row.taskName || row.name) : (actionLabels[String(row.action)] || row.action) }}</template>
        </el-table-column>
        <el-table-column label="发起人" width="120">
          <template #default="{ row }">{{ row.startUserName || '—' }}</template>
        </el-table-column>
        <el-table-column v-if="!isTodo" label="办理意见" min-width="160">
          <template #default="{ row }">{{ row.comment || '—' }}</template>
        </el-table-column>
        <el-table-column label="时间" width="180">
          <template #default="{ row }">{{ isTodo ? row.createTime : row.occurrenceTime || row.createdAt }}</template>
        </el-table-column>
        <el-table-column v-if="isTodo" label="操作" fixed="right" width="330">
          <template #default="{ row }">
            <el-button link type="primary" @click="open(row, 'approve')">通过</el-button>
            <el-button link type="danger" @click="open(row, 'reject')">驳回</el-button>
            <el-button link type="primary" @click="open(row, 'transfer')">转办</el-button>
            <el-button link type="primary" @click="open(row, 'addSign')">加签</el-button>
            <el-button link @click="openDetail(row)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination v-model:current-page="query.page" v-model:page-size="query.size" :total="total" layout="total, prev, pager, next" @current-change="load" />
      </div>
    </el-card>

    <el-dialog v-model="dialog.visible" :title="dialog.title" width="480px">
      <el-form label-width="88px">
        <el-form-item v-if="dialog.action === 'transfer'" label="目标用户">
          <el-input v-model="form.targetUserId" placeholder="用户 ID" />
        </el-form-item>
        <el-form-item v-if="dialog.action === 'transfer'" label="用户名称">
          <el-input v-model="form.targetUserName" placeholder="可选" />
        </el-form-item>
        <template v-if="dialog.action === 'addSign'">
          <el-form-item label="加签类型">
            <el-radio-group v-model="form.signType">
              <el-radio value="BEFORE">前加签</el-radio>
              <el-radio value="AFTER">后加签</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="加签用户"><el-input v-model="form.signerUserId" placeholder="用户 ID" /></el-form-item>
          <el-form-item label="用户名称"><el-input v-model="form.signerName" placeholder="可选" /></el-form-item>
        </template>
        <el-form-item label="意见"><el-input v-model="form.comment" type="textarea" :rows="3" placeholder="填写办理意见" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">确认</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.approval-page { padding: 4px; }
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; margin-bottom: 16px; }
.page-head h1 { margin: 0 0 6px; font-size: 22px; }
.page-head p { margin: 0; color: var(--el-text-color-secondary); font-size: 13px; }
.toolbar { display: flex; gap: 10px; margin-bottom: 14px; }
.search { max-width: 320px; }
.sub { margin-top: 4px; color: var(--el-text-color-secondary); font-size: 12px; }
.pager { display: flex; justify-content: flex-end; margin-top: 14px; }
</style>
