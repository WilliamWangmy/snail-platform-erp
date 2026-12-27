<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Key, Search, Lock, Unlock } from '@element-plus/icons-vue';
import { iamApi } from '@/api/iam';
import { UI_CONFIG } from '@/config/ui-config';
import type { AccountStatus, AccountType, AccountView } from '@/api/types';
import type { PageResult } from '@snail/shared';

const { t } = useI18n();

/* ---------------- 查询 ---------------- */
const loading = ref(false);
const rows = ref<AccountView[]>([]);
const total = ref(0);

const query = reactive({
  keyword: '',
  status: '' as AccountStatus | '',
  accountType: '' as AccountType | '',
  pageNum: 1,
  pageSize: UI_CONFIG.pagination.pageSize,
});

const ACCOUNT_STATUS: Record<AccountStatus, { pill: string; label: string }> = {
  ACTIVE: { pill: 'is-success', label: 'sysStatus.enabled' },
  LOCKED: { pill: 'is-warning', label: 'sysStatus.locked' },
  DISABLED: { pill: 'is-info', label: 'sysStatus.disabled' },
  PENDING_ACTIVATION: { pill: 'is-primary', label: '待激活' },
};

const ACCOUNT_TYPE: Record<AccountType, string> = {
  LOCAL: '本地',
  EXTERNAL: '外部',
};

const load = async () => {
  loading.value = true;
  try {
    const res: PageResult<AccountView> = await iamApi.listAccounts({
      keyword: query.keyword || undefined,
      status: query.status || undefined,
      accountType: query.accountType || undefined,
      pageNum: query.pageNum,
      pageSize: query.pageSize,
    });
    rows.value = res.items;
    total.value = res.total;
  } catch (e) {
    ElMessage.error((e as Error).message || t('error.server'));
  } finally {
    loading.value = false;
  }
};

const search = () => {
  query.pageNum = 1;
  void load();
};

/* ---------------- 状态操作（乐观锁 version 全走实体行版本） ---------------- */
const withConfirm = async (message: string, fn: () => Promise<unknown>) => {
  await ElMessageBox.confirm(message, t('common.tip'), { type: 'warning' });
  try {
    await fn();
    ElMessage.success(t('common.success'));
    await load();
  } catch (e) {
    if ((e as Error).name !== 'ElMessageBoxCancel') {
      ElMessage.error((e as Error).message || t('error.server'));
    }
  }
};

const enable = (row: AccountView) =>
  withConfirm(t('common.enableConfirm', { name: row.username }), () =>
    iamApi.setAccountStatus(row.id, 'enable', row.version));

const disable = (row: AccountView) =>
  withConfirm(t('common.disableConfirm', { name: row.username }), () =>
    iamApi.setAccountStatus(row.id, 'disable', row.version));

const unlock = (row: AccountView) =>
  withConfirm(t('iam.account.unlock') + '：' + row.username + '？', () =>
    iamApi.setAccountStatus(row.id, 'unlock', row.version));

/** 管理员重置（POST /admin/accounts/{id}/password/reset；version 为凭据行版本，后端以账号视图 version 对账） */
const resetPassword = (row: AccountView) =>
  withConfirm(`${t('iam.account.resetPwdTitle', { name: row.username })}（重置后下次登录需修改密码）`, () =>
    iamApi.resetPassword(row.id, row.version));

onMounted(load);
</script>

<template>
  <div class="page-stack">
    <!-- 查询卡 -->
    <div class="panel">
      <div class="panel__body">
        <el-form inline @submit.prevent="search">
          <div class="filter-grid" style="flex:1;">
            <el-form-item :label="t('iam.account.keyword')">
              <el-input v-model="query.keyword" :placeholder="t('iam.account.keywordPlaceholder')" :prefix-icon="Search" clearable @keyup.enter="search" />
            </el-form-item>
            <el-form-item :label="t('common.status')">
              <el-select v-model="query.status" clearable style="width:100%;">
                <el-option v-for="(v, k) in ACCOUNT_STATUS" :key="k" :value="k" :label="t(v.label)" />
              </el-select>
            </el-form-item>
            <el-form-item :label="t('iam.account.accountType')">
              <el-select v-model="query.accountType" clearable style="width:100%;">
                <el-option v-for="(v, k) in ACCOUNT_TYPE" :key="k" :value="k" :label="v" />
              </el-select>
            </el-form-item>
          </div>
          <div class="filter-actions">
            <el-button type="primary" @click="search">{{ t('common.search') }}</el-button>
            <el-button @click="query.keyword = ''; query.status = ''; query.accountType = ''; search()">{{ t('common.reset') }}</el-button>
          </div>
        </el-form>
      </div>
    </div>

    <!-- 表格卡 -->
    <div class="panel">
      <div class="panel__head">
        <span class="panel__title"><el-icon><Key /></el-icon>{{ t('menu.account') }}</span>
        <span class="panel__count">{{ total }}</span>
      </div>
      <div class="panel__body--flush">
        <el-table v-loading="loading" :data="rows" style="width:100%;">
          <el-table-column prop="username" :label="t('iam.account.username')" min-width="130">
            <template #default="{ row }"><span class="cell-strong">{{ row.username }}</span></template>
          </el-table-column>
          <el-table-column prop="displayName" :label="t('iam.account.displayName')" min-width="120" />
          <el-table-column :label="t('iam.account.accountType')" width="90">
            <template #default="{ row }"><span class="cell-muted">{{ ACCOUNT_TYPE[row.accountType as AccountType] }}</span></template>
          </el-table-column>
          <el-table-column :label="t('common.status')" width="110">
            <template #default="{ row }">
              <span class="status-pill" :class="ACCOUNT_STATUS[row.status as AccountStatus]?.pill">
                <i class="dot" />{{ t(ACCOUNT_STATUS[row.status as AccountStatus]?.label ?? '') }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="employeeNo" :label="t('iam.account.employeeNo')" width="110" />
          <el-table-column prop="email" :label="t('iam.account.email')" min-width="170" class-name="cell-muted" />
          <el-table-column :label="t('common.operation')" width="260" fixed="right">
            <template #default="{ row }">
              <el-button v-if="row.status === 'ACTIVE'" link type="warning" @click="disable(row)">{{ t('common.disable') }}</el-button>
              <el-button v-if="row.status === 'DISABLED'" link type="success" @click="enable(row)">{{ t('common.enable') }}</el-button>
              <el-button v-if="row.status === 'LOCKED'" link type="primary" :icon="Unlock" @click="unlock(row)">{{ t('iam.account.unlock') }}</el-button>
              <el-button link type="primary" :icon="Lock" @click="resetPassword(row)">{{ t('iam.account.resetPwd') }}</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty :description="t('common.empty')" :image-size="80" />
          </template>
        </el-table>
      </div>
      <div class="panel__foot">
        <span class="panel__hint">{{ t('common.total', { n: total }) }}</span>
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="UI_CONFIG.pagination.pageSizes"
          :layout="UI_CONFIG.pagination.layout"
          @current-change="load"
          @size-change="search"
        />
      </div>
    </div>
  </div>
</template>
