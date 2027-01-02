<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Key, Search, Lock, Unlock } from '@element-plus/icons-vue';
import { iamApi } from '@/api/iam';
import { UI_CONFIG } from '@/config/ui-config';
import type { AccountStatus, AccountType, AccountView } from '@/api/types';
import type { PageResult } from '@snail/shared';

const { t, te } = useI18n();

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
  PENDING_ACTIVATION: { pill: 'is-primary', label: 'sysStatus.pendingActivation' },
};

const ACCOUNT_TYPE: Record<AccountType, string> = {
  INTERNAL: 'iam.account.internal',
  EXTERNAL: 'iam.account.external',
  SERVICE: 'iam.account.service',
};

/** vue-i18n 11 对空/undefined key 会抛 Invalid arguments，未知枚举值统一回退显示原值。 */
const accountTypeLabel = (type?: string): string => {
  const key = type ? ACCOUNT_TYPE[type as AccountType] : '';
  return key && te(key) ? t(key) : (type || '-');
};
const accountStatusLabel = (status?: string): string => {
  const entry = status ? ACCOUNT_STATUS[status as AccountStatus] : undefined;
  return entry?.label && te(entry.label) ? t(entry.label) : (status || '-');
};

let loadSeq = 0;

const load = async () => {
  const seq = ++loadSeq;
  loading.value = true;
  try {
    const res: PageResult<AccountView> = await iamApi.listAccounts({
      keyword: query.keyword || undefined,
      status: query.status || undefined,
      accountType: query.accountType || undefined,
      pageNum: query.pageNum,
      pageSize: query.pageSize,
    });
    // 仅采纳最后一次查询的响应，避免慢请求覆盖新的筛选结果。
    if (seq !== loadSeq) return;
    rows.value = res.items;
    total.value = res.total;
  } catch (e) {
    if (seq === loadSeq) ElMessage.error((e as Error).message || t('error.server'));
  } finally {
    if (seq === loadSeq) loading.value = false;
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
    const name = (e as { name?: string } | null)?.name;
    if (name !== 'ElMessageBoxCancel' && e !== 'cancel' && e !== 'close') {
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

/** 管理员重置返回的一次性临时密码：只保存在内存弹窗中，不写日志、不持久化。 */
const resetVisible = ref(false);
const resetLoading = ref(false);
const resetTargetName = ref('');
const tempPassword = ref('');

/** 关闭弹窗时清空临时密码，避免继续残留在内存与 DOM 中。 */
const clearTempPassword = () => {
  tempPassword.value = '';
  resetTargetName.value = '';
};

/** 复制临时密码；非安全上下文下回退到临时 textarea 复制。 */
const copyTempPassword = async () => {
  const value = tempPassword.value;
  if (!value) return;
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(value);
    } else {
      const textarea = document.createElement('textarea');
      textarea.value = value;
      textarea.setAttribute('readonly', '');
      textarea.style.position = 'fixed';
      textarea.style.opacity = '0';
      document.body.appendChild(textarea);
      textarea.select();
      const copied = document.execCommand('copy');
      document.body.removeChild(textarea);
      if (!copied) throw new Error('copy failed');
    }
    ElMessage.success(t('iam.account.copyOk'));
  } catch {
    ElMessage.warning(t('iam.account.copyFailed'));
  }
};

/** 管理员重置（POST /admin/accounts/{id}/password/reset；提交凭据行版本 credentialVersion，不能用账号主档 version）。 */
const resetPassword = async (row: AccountView) => {
  if (resetLoading.value) return;
  try {
    await ElMessageBox.confirm(
      `${t('iam.account.resetPwdTitle', { name: row.username })}（${t('iam.account.resetPwdHint')}）`,
      t('common.tip'),
      { type: 'warning' },
    );
  } catch {
    return;
  }
  resetLoading.value = true;
  try {
    if (row.credentialVersion == null) {
      ElMessage.warning(t('iam.account.resetPwdNoCredential'));
      return;
    }
    const password = await iamApi.resetPassword(row.id, row.credentialVersion);
    resetTargetName.value = row.username;
    tempPassword.value = password;
    resetVisible.value = true;
    await load();
  } catch (e) {
    ElMessage.error((e as Error).message || t('error.server'));
  } finally {
    resetLoading.value = false;
  }
};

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
                <el-option v-for="(_, k) in ACCOUNT_TYPE" :key="k" :value="k" :label="accountTypeLabel(k)" />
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
            <template #default="{ row }"><span class="cell-muted">{{ accountTypeLabel(row.accountType) }}</span></template>
          </el-table-column>
          <el-table-column :label="t('common.status')" width="110">
            <template #default="{ row }">
              <span class="status-pill" :class="ACCOUNT_STATUS[row.status as AccountStatus]?.pill">
                <i class="dot" />{{ accountStatusLabel(row.status) }}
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
              <el-button link type="primary" :icon="Lock" :loading="resetLoading" @click="resetPassword(row)">{{ t('iam.account.resetPwd') }}</el-button>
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

    <!-- 一次性临时密码弹窗：仅展示本次重置接口返回值 -->
    <el-dialog
      v-model="resetVisible"
      :title="t('iam.account.resetPwdResultTitle')"
      width="500px"
      :close-on-click-modal="false"
      @closed="clearTempPassword"
    >
      <el-alert :title="t('iam.account.tempPasswordNotice')" type="warning" show-icon :closable="false" style="margin-bottom:16px;" />
      <div class="form-hint">{{ t('iam.account.resetTarget', { name: resetTargetName }) }}</div>
      <div class="temp-password">{{ tempPassword }}</div>
      <template #footer>
        <el-button @click="resetVisible = false">{{ t('common.close') }}</el-button>
        <el-button type="primary" @click="copyTempPassword">{{ t('iam.account.copy') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.temp-password {
  margin-top: 8px;
  padding: 12px 16px;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  background: var(--el-fill-color-light);
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 18px;
  font-weight: 600;
  letter-spacing: 0.5px;
  word-break: break-all;
  user-select: all;
}
</style>
