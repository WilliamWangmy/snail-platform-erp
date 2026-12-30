<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { approvalApi, type ApprovalCc } from '@/api/approval';
import { errorText, pickText } from './approval-utils';

const router = useRouter();
const loading = ref(false);
const rows = ref<ApprovalCc[]>([]);
const total = ref(0);
const query = reactive({ page: 1, size: 20, unreadOnly: false });

async function load(): Promise<void> {
  loading.value = true;
  try {
    const data = await approvalApi.cc({ page: query.page, size: query.size, unreadOnly: query.unreadOnly || undefined });
    rows.value = data.items;
    total.value = data.total;
  } catch (error) {
    ElMessage.error(errorText(error));
  } finally {
    loading.value = false;
  }
}

async function open(row: ApprovalCc): Promise<void> {
  if (!row.readAt && !row.read_at) {
    try {
      await approvalApi.readCc(Number(row.id));
    } catch (error) {
      ElMessage.error(errorText(error));
      return;
    }
  }
  const instanceId = pickText(row, ['instanceId', 'instance_id'], '');
  if (instanceId) void router.push({ name: 'approval-instance-detail', params: { id: instanceId } });
  else void load();
}

async function readAll(): Promise<void> {
  try {
    await approvalApi.readAllCc();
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
        <h1>抄送我的</h1>
        <p>流程流转中抄送给我的审批单据，点击可查看流程详情。</p>
      </div>
      <el-button type="primary" plain @click="readAll">全部已读</el-button>
    </header>
    <el-card shadow="never">
      <div class="toolbar">
        <el-switch v-model="query.unreadOnly" active-text="只看未读" @change="() => { query.page = 1; load(); }" />
      </div>
      <el-table v-loading="loading" :data="rows" row-key="id" border stripe>
        <el-table-column label="审批单据" min-width="260">
          <template #default="{ row }">
            <el-link type="primary" :underline="false" @click="open(row)">
              {{ pickText(row, ['businessTitle', 'business_title', 'title'], `实例 #${pickText(row, ['instanceId', 'instance_id'], '')}`) }}
            </el-link>
            <div class="sub">{{ pickText(row, ['businessType', 'business_type'], '') }} {{ pickText(row, ['businessKey', 'business_key'], '') }}</div>
          </template>
        </el-table-column>
        <el-table-column label="节点" min-width="140">
          <template #default="{ row }">{{ pickText(row, ['nodeName', 'node_name', 'nodeKey', 'node_key'], '—') }}</template>
        </el-table-column>
        <el-table-column label="发送人" width="130">
          <template #default="{ row }">{{ pickText(row, ['senderName', 'sender_name', 'sendUserName'], '—') }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.readAt || row.read_at ? 'info' : 'primary'">{{ row.readAt || row.read_at ? '已读' : '未读' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="抄送时间" width="180">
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
.pager { display: flex; justify-content: flex-end; margin-top: 14px; }
</style>
