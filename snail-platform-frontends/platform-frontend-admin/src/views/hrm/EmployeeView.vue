<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { ElMessage, type FormInstance } from 'element-plus';
import { User, Plus, Search } from '@element-plus/icons-vue';
import { hrmApi } from '@/api/hrm';
import { useAuthStore } from '@/stores/auth';
import { UI_CONFIG } from '@/config/ui-config';
import type { EmployeeSummary, OrganizationNode, EmploymentStatus } from '@/api/types';

const { t } = useI18n();
const auth = useAuthStore();

/* ---------------- 查询 ---------------- */
const loading = ref(false);
const rows = ref<EmployeeSummary[]>([]);
const total = ref(0);
const orgTree = ref<OrganizationNode[]>([]);

const query = reactive({
  keyword: '',
  orgId: '',
  asOf: '',
  pageNum: 1,
  pageSize: UI_CONFIG.pagination.pageSize,
});

const EMPLOYMENT_STATUS: Record<EmploymentStatus, { pill: string; label: string }> = {
  ACTIVE: { pill: 'is-success', label: 'sysStatus.active' },
  PROBATION: { pill: 'is-warning', label: 'sysStatus.probation' },
  RESIGNED: { pill: 'is-info', label: 'sysStatus.resigned' },
};

let loadSeq = 0;

const load = async () => {
  const seq = ++loadSeq;
  loading.value = true;
  try {
    const res = await hrmApi.listEmployees({
      keyword: query.keyword || undefined,
      orgId: query.orgId || undefined,
      asOf: query.asOf || undefined,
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

/* ---------------- 编辑（先取详情拿 version，再 PATCH） ---------------- */
const editVisible = ref(false);
const editLoading = ref(false);
const editing = ref<{ id: string; employeeNo: string; version: number } | null>(null);
const editForm = reactive({ name: '' });
let editLoadSeq = 0;

const openEdit = async (row: EmployeeSummary) => {
  const seq = ++editLoadSeq;
  editVisible.value = true;
  editLoading.value = true;
  editing.value = null;
  try {
    const detail = await hrmApi.getEmployee(row.id);
    // 连续点击不同员工时丢弃过期详情，避免编辑到上一位员工的数据。
    if (seq !== editLoadSeq) return;
    editing.value = { id: detail.id, employeeNo: detail.employeeNo, version: detail.version };
    editForm.name = detail.name;
  } catch (e) {
    if (seq === editLoadSeq) {
      ElMessage.error((e as Error).message || t('error.server'));
      editVisible.value = false;
    }
  } finally {
    if (seq === editLoadSeq) editLoading.value = false;
  }
};

const submitEdit = async () => {
  if (!editing.value) return;
  editLoading.value = true;
  try {
    await hrmApi.updateEmployee(editing.value.id, {
      version: editing.value.version,
      name: editForm.name.trim(),
    });
    ElMessage.success(t('common.success'));
    editVisible.value = false;
    await load();
  } catch (e) {
    ElMessage.error((e as Error).message || t('error.server'));
  } finally {
    editLoading.value = false;
  }
};

/* ---------------- 录入（onboard） ---------------- */
const onboardVisible = ref(false);
const onboardLoading = ref(false);
const onboardRef = ref<FormInstance>();
const positions = ref<Array<{ id: string; displayName: string; orgId: string }>>([]);
const positionsLoading = ref(false);
let positionsSeq = 0;
let suppressOrgWatch = false;

/** 生成本地日期 YYYY-MM-DD，避免 toISOString 的 UTC 时区偏移导致日期减一天。 */
const formatLocalDate = (date = new Date()): string => {
  const pad = (value: number) => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
};

/** 读取日期字段时只截取日期部分，不做时区换算。 */
const toDateOnly = (value: string | null | undefined): string => (value ? String(value).slice(0, 10) : '');

const onboardForm = reactive({
  effectiveDate: formatLocalDate(),
  employeeNo: '',
  name: '',
  orgId: '',
  positionId: '',
  employmentType: 'FULL_TIME',
  probationEndDate: '',
  remark: '',
});

const onboardRules = {
  effectiveDate: [{ required: true, message: '请选择入职日期', trigger: 'change' }],
  employeeNo: [{ required: true, message: '请输入工号', trigger: 'blur' }],
  name: [{ required: true, message: t('hrm.employee.nameRequired'), trigger: 'blur' }],
  orgId: [{ required: true, message: t('hrm.employee.orgPlaceholder'), trigger: 'change' }],
  positionId: [{ required: true, message: '请选择岗位', trigger: 'change' }],
};

const openOnboard = async () => {
  onboardVisible.value = true;
  onboardForm.effectiveDate = formatLocalDate();
  onboardForm.positionId = '';
  suppressOrgWatch = true;
  onboardForm.orgId = query.orgId || '';
  suppressOrgWatch = false;
  // 有选中组织按该组织加载岗位，否则加载全量岗位，不再固定取首个根组织。
  await loadPositions(onboardForm.orgId || undefined);
};

/** 按组织加载岗位；orgId 为空时加载全量岗位，并用序列号丢弃过期响应。 */
const loadPositions = async (orgId?: string) => {
  const seq = ++positionsSeq;
  positions.value = [];
  onboardForm.positionId = '';
  positionsLoading.value = true;
  try {
    const res = await hrmApi.listPositions({ orgId: orgId || undefined, pageSize: 50 });
    if (seq !== positionsSeq) return;
    positions.value = res.items;
    if (res.items.length === 1) onboardForm.positionId = res.items[0]!.id;
  } catch (e) {
    if (seq === positionsSeq) ElMessage.error((e as Error).message || t('error.server'));
  } finally {
    if (seq === positionsSeq) positionsLoading.value = false;
  }
};

// 录入弹窗内切换或清空组织时重新加载岗位；打开弹窗时的初始化由 openOnboard 负责。
watch(
  () => onboardForm.orgId,
  (orgId) => {
    if (!onboardVisible.value || suppressOrgWatch) return;
    void loadPositions(orgId || undefined);
  },
  { flush: 'sync' },
);

const submitOnboard = async () => {
  const valid = await onboardRef.value?.validate().then(() => true).catch(() => false);
  if (!valid) return;
  onboardLoading.value = true;
  try {
    await hrmApi.onboard({
      effectiveDate: onboardForm.effectiveDate,
      employeeNo: onboardForm.employeeNo.trim(),
      name: onboardForm.name.trim(),
      legalEntityId: auth.me?.legalEntityId ?? '',
      orgId: onboardForm.orgId,
      positionId: onboardForm.positionId,
      employmentType: onboardForm.employmentType as 'FULL_TIME',
      probationEndDate: onboardForm.probationEndDate || undefined,
      remark: onboardForm.remark || undefined,
    });
    ElMessage.success(t('common.success'));
    onboardVisible.value = false;
    await load();
  } catch (e) {
    ElMessage.error((e as Error).message || t('error.server'));
  } finally {
    onboardLoading.value = false;
  }
};

/* ---------------- 组织树（级联选择） ---------------- */
const orgProps = { children: 'children', label: 'displayName', value: 'id' };

onMounted(async () => {
  void load();
  try {
    orgTree.value = await hrmApi.orgTree();
  } catch {
    /* 树加载失败不阻塞列表 */
  }
});
</script>

<template>
  <div class="page-stack">
    <!-- 查询卡 -->
    <div class="panel">
      <div class="panel__body">
        <el-form inline @submit.prevent="search">
          <div class="filter-grid" style="flex:1;">
            <el-form-item :label="t('hrm.employee.keyword')">
              <el-input v-model="query.keyword" :placeholder="t('hrm.employee.keywordPlaceholder')" :prefix-icon="Search" clearable @keyup.enter="search" />
            </el-form-item>
            <el-form-item :label="t('hrm.employee.org')">
              <el-tree-select
                v-model="query.orgId"
                :data="orgTree"
                :props="orgProps"
                node-key="id"
                :placeholder="t('hrm.employee.orgPlaceholder')"
                check-strictly
                clearable
                style="width:100%;"
              />
            </el-form-item>
            <el-form-item :label="t('hrm.employee.asOf')">
              <el-date-picker v-model="query.asOf" type="date" value-format="YYYY-MM-DD" clearable style="width:100%;" />
            </el-form-item>
          </div>
          <div class="filter-actions">
            <el-button type="primary" @click="search">{{ t('common.search') }}</el-button>
            <el-button @click="query.keyword = ''; query.orgId = ''; query.asOf = ''; search()">{{ t('common.reset') }}</el-button>
          </div>
        </el-form>
      </div>
    </div>

    <!-- 表格卡 -->
    <div class="panel">
      <div class="panel__head">
        <span class="panel__title"><el-icon><User /></el-icon>{{ t('menu.employee') }}</span>
        <span class="panel__count">{{ total }}</span>
        <span class="panel__extra">
          <el-button type="primary" :icon="Plus" @click="openOnboard">{{ t('hrm.employee.add') }}</el-button>
        </span>
      </div>
      <div class="panel__body--flush">
        <el-table v-loading="loading" :data="rows" style="width:100%;">
          <el-table-column prop="employeeNo" :label="t('hrm.employee.no')" min-width="110">
            <template #default="{ row }"><span class="cell-strong">{{ row.employeeNo }}</span></template>
          </el-table-column>
          <el-table-column prop="name" :label="t('hrm.employee.name')" min-width="110" />
          <el-table-column prop="orgName" :label="t('hrm.employee.org')" min-width="140" />
          <el-table-column prop="positionName" :label="t('hrm.employee.position')" min-width="120" />
          <el-table-column :label="t('hrm.employee.employmentStatus')" width="110">
            <template #default="{ row }">
              <span class="status-pill" :class="EMPLOYMENT_STATUS[row.employmentStatus as EmploymentStatus]?.pill">
                <i class="dot" />{{ t(EMPLOYMENT_STATUS[row.employmentStatus as EmploymentStatus]?.label ?? '') }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="validFrom" label="生效日" width="110">
            <template #default="{ row }">{{ toDateOnly(row.validFrom) }}</template>
          </el-table-column>
          <el-table-column :label="t('common.operation')" width="90" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openEdit(row)">{{ t('common.edit') }}</el-button>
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

    <!-- 编辑弹框 -->
    <el-dialog v-model="editVisible" :title="t('hrm.employee.editTitle')" width="440px" :close-on-click-modal="false">
      <el-form label-position="top">
        <el-form-item :label="t('hrm.employee.no')">
          <span class="cell-strong">{{ editing?.employeeNo }}</span>
        </el-form-item>
        <el-form-item :label="t('hrm.employee.name')">
          <el-input v-model="editForm.name" maxlength="128" />
        </el-form-item>
        <div class="form-hint">仅姓名可编辑；组织/岗位调整走异动流程（onboard/transfer，后续接入）。</div>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" :loading="editLoading" @click="submitEdit">{{ t('common.save') }}</el-button>
      </template>
    </el-dialog>

    <!-- 录入弹框（onboard 契约：legalEntityId 取 /auth/me；同业务日唯一） -->
    <el-dialog v-model="onboardVisible" :title="t('hrm.employee.addTitle')" width="560px" :close-on-click-modal="false">
      <el-alert
        title="同员工同业务日仅允许一次异动；当日入职次日方可转正。"
        type="info"
        show-icon
        :closable="false"
        style="margin-bottom:16px;"
      />
      <el-form ref="onboardRef" :model="onboardForm" :rules="onboardRules" label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="工号" prop="employeeNo">
              <el-input v-model="onboardForm.employeeNo" maxlength="64" placeholder="EMP1xxx" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('hrm.employee.name')" prop="name">
              <el-input v-model="onboardForm.name" maxlength="128" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item :label="t('hrm.employee.org')" prop="orgId">
              <el-tree-select
                v-model="onboardForm.orgId"
                :data="orgTree"
                :props="orgProps"
                node-key="id"
                check-strictly
                style="width:100%;"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('hrm.employee.position')" prop="positionId">
              <el-select v-model="onboardForm.positionId" style="width:100%;" :loading="positionsLoading">
                <el-option v-for="p in positions" :key="p.id" :value="p.id" :label="p.displayName" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="入职日期" prop="effectiveDate">
              <el-date-picker v-model="onboardForm.effectiveDate" type="date" value-format="YYYY-MM-DD" style="width:100%;" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="雇佣类型">
              <el-select v-model="onboardForm.employmentType" style="width:100%;">
                <el-option value="FULL_TIME" label="全职" />
                <el-option value="PART_TIME" label="兼职" />
                <el-option value="INTERN" label="实习" />
                <el-option value="DISPATCH" label="劳务派遣" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="试用期截止">
              <el-date-picker v-model="onboardForm.probationEndDate" type="date" value-format="YYYY-MM-DD" clearable style="width:100%;" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="备注">
              <el-input v-model="onboardForm.remark" maxlength="500" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="onboardVisible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" :loading="onboardLoading" @click="submitOnboard">{{ t('common.save') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>
