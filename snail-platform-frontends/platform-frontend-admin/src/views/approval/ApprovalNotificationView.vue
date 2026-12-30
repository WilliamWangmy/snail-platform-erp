<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { approvalApi, type ApprovalNotification } from '@/api/approval';
import { errorText, pickText } from './approval-utils';

const router = useRouter();
const loading = ref(false);
const rows = ref<ApprovalNotification[]>([]);
const total = ref(0);
const query = reactive({ page: 1, size: 20, unreadOnly: false });

function isRead(row: ApprovalNotification): boolean {
  return Boolean(row.readAt || row.read_at || row.isRead === true || row.is_read === true);
}

async function load(): Promise<void> {
  loading.value = true;
  try {
    const data = await approvalApi.notifications({ page: query.page, size: query.size, unreadOnly: query.unreadOnly || undefined });
    rows.value = data.items;
    total.value = data.total;
  } catch (error) {
    ElMessage.error(errorText(error));
  } finally {
    loading.value = false;
  }
}

async function open(row: ApprovalNotification): Promise<void> {
  try {
    if (!isRead(row)) await approvalApi.readNotification(Number(row.id));
  } catch (error) {
    ElMessage.error(errorText(error));
    return;
  }
  const refType = pickText(row, ['refType', 'ref_type'], '');
  const refId = pickText(row, ['refId', 'ref_id'], '');
  if (refType.toUpperCase().includes('INSTANCE') && refId) {
    void router.push({ name: 'approval-instance-detail', params: { id: refId } });
  } else {
    await load();
  }
}

async function readAll(): Promise<void> {
  try {
    await approvalApi.readAllNotifications();
    ElMessage.success('已全部标记为已读');
    await load();
  } catch (error) {
    ElMessage.error(errorText(error));
  }
}

onMounted(load);
</script>

<template>
  <section class="approval-page">
    <header class="page-head">
      <div>
        <h1>消息通知</h1>
        <p>审批待办、结果、催办与抄送通知。</p>
      </div>
      <el-button type="primary" plain @click="readAll">全部已读</el-button>
    </header>
    <el-card shadow="never">
      <div class="toolbar">
        <el-switch v-model="query.unreadOnly" active-text="只看未读" @change="() => { query.page = 1; load(); }" />
      </div>
      <el-table v-loading="loading" :data="rows" row-key="id" border stripe>
        <el-table-column label="标题" min-width="260">
          <template #default="{ row }">
            <el-badge :is-dot="!isRead(row)" class="title-badge">
              <el-link type="primary" :underline="false" @click="open(row)">{{ pickText(row, ['title'], '审批通知') }}</el-link>
            </el-badge>
            <div class="sub">{{ pickText(row, ['content'], '') }}</div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="120">
          <template #default="{ row }">{{ pickText(row, ['type', 'eventType'], '—') }}</template>
        </el-table-column>
        <el-table-column label="渠道" width="100">
          <template #default="{ row }">{{ pickText(row, ['channel'], 'IN_APP') }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }"><el-tag :type="isRead(row) ? 'info' : 'primary'">{{ isRead(row) ? '已读' : '未读' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="发送时间" width="180">
          <template #default="{ row }">{{ pickText(row, ['createdAt', 'created_at'], '—') }}</template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination v-model:current-page="query.page" v-model:page-size="query.size" :total="total" layout="total, prev, pager, next" @current-change="load" />
      </div>
    </el-card>
  </section>
</template>

<style scoped>
.approval-page { padding: 4px; }
.page-head { display: flex; align-items: flex-start; justify-content: space-between; margin-bottom: 16px; }
.page-head h1 { margin: 0 0 6px; font-size: 22px; }
.page-head p { margin: 0; color: var(--el-text-color-secondary); font-size: 13px; }
.toolbar { margin-bottom: 14px; }
.sub { margin-top: 4px; color: var(--el-text-color-secondary); font-size: 12px; }
.title-badge { line-height: 1; }
.pager { display: flex; justify-content: flex-end; margin-top: 14px; }
</style>
