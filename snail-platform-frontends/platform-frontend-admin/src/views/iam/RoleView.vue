<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { ElMessage, type FormInstance } from 'element-plus';
import { Stamp, Plus, Key, Search } from '@element-plus/icons-vue';
import { iamApi } from '@/api/iam';
import type { EnableStatus, PermissionView, RoleView } from '@/api/types';

const { t } = useI18n();

/* ---------------- 角色列表 ---------------- */
const loading = ref(false);
const roles = ref<RoleView[]>([]);
let rolesSeq = 0;

const loadRoles = async () => {
  const seq = ++rolesSeq;
  loading.value = true;
  try {
    const list = await iamApi.listRoles();
    // 仅采纳最后一次列表请求，避免保存后的刷新被更早的慢响应覆盖。
    if (seq !== rolesSeq) return;
    roles.value = list;
  } catch (e) {
    if (seq === rolesSeq) ElMessage.error((e as Error).message || t('error.server'));
  } finally {
    if (seq === rolesSeq) loading.value = false;
  }
};

const statusPill = (status: EnableStatus) =>
  status === 'ENABLED' ? ['is-success', t('sysStatus.enabled')] : ['is-info', t('sysStatus.disabled')];

/* ---------------- 角色新增 / 编辑 ---------------- */
const dialogVisible = ref(false);
const editing = ref<RoleView | null>(null);
const roleRef = ref<FormInstance>();
const submitting = ref(false);
const roleForm = reactive({ code: '', name: '' });

const openCreate = () => {
  editing.value = null;
  roleForm.code = '';
  roleForm.name = '';
  dialogVisible.value = true;
};

const openEdit = (row: RoleView) => {
  editing.value = row;
  roleForm.code = row.code;
  roleForm.name = row.name;
  dialogVisible.value = true;
};

const submitRole = async () => {
  const valid = await roleRef.value?.validate().then(() => true).catch(() => false);
  if (!valid) return;
  submitting.value = true;
  try {
    if (editing.value) {
      await iamApi.updateRole(editing.value.id, { version: editing.value.version, name: roleForm.name.trim() });
    } else {
      await iamApi.createRole({ code: roleForm.code.trim(), name: roleForm.name.trim() });
    }
    ElMessage.success(t('common.success'));
    dialogVisible.value = false;
    await loadRoles();
  } catch (e) {
    ElMessage.error((e as Error).message || t('error.server'));
  } finally {
    submitting.value = false;
  }
};

/* ---------------- 权限配置（全量覆盖 PUT） ---------------- */
const permVisible = ref(false);
const permLoading = ref(false);
const permSaving = ref(false);
const permRole = ref<RoleView | null>(null);
const permKw = ref('');
const permTreeRef = ref<{
  getCheckedKeys: (leafOnly?: boolean) => string[];
  getHalfCheckedKeys: () => string[];
  setCheckedKeys: (keys: string[]) => void;
}>();

const permissions = ref<PermissionView[]>([]);
const selectedCodes = ref<string[]>([]);
let permLoadSeq = 0;

/** 权限点按 `模块:资源:动作` 三级成树；分组节点用合成 key（前缀 @group:）。 */
interface PermGroup {
  key: string;
  label: string;
  isLeaf: boolean;
  children: PermGroup[];
}

const permTree = computed<PermGroup[]>(() => {
  const kws = permKw.value.toLowerCase();
  const list = permissions.value.filter(
    (p) => !kws || p.permissionCode.toLowerCase().includes(kws) || (p.description ?? '').toLowerCase().includes(kws),
  );
  const map = new Map<string, Map<string, PermGroup[]>>();
  for (const p of list) {
    const parts = p.permissionCode.split(':');
    const mod = parts[0] ?? 'other';
    const res = parts[1] ?? 'other';
    if (!map.has(mod)) map.set(mod, new Map());
    const resMap = map.get(mod)!;
    if (!resMap.has(res)) resMap.set(res, []);
    resMap.get(res)!.push({ key: p.permissionCode, label: p.description || p.permissionCode, isLeaf: true, children: [] });
  }
  return Array.from(map.entries()).map(([mod, resMap]) => ({
    key: `@group:${mod}`,
    label: mod,
    isLeaf: false,
    children: Array.from(resMap.entries()).map(([res, codes]) => ({
      key: `@group:${mod}:${res}`,
      label: res,
      isLeaf: false,
      children: codes,
    })),
  }));
});

const permCount = computed(() => selectedCodes.value.length);

const collectLeafKeys = (nodes: PermGroup[]): string[] =>
  nodes.flatMap((node) => (node.isLeaf ? [node.key] : collectLeafKeys(node.children)));

/** 关键词过滤后只回显当前可见权限点，已选中的隐藏权限点继续保留在 selectedCodes 中。 */
const syncVisibleChecks = () => {
  const visible = new Set(collectLeafKeys(permTree.value));
  permTreeRef.value?.setCheckedKeys(selectedCodes.value.filter((code) => visible.has(code)));
};

watch(permTree, async () => {
  await nextTick();
  syncVisibleChecks();
});

const handleCheck = () => {
  const tree = permTreeRef.value;
  if (!tree) return;
  const visible = new Set(collectLeafKeys(permTree.value));
  const checkedVisible = tree.getCheckedKeys(true) as string[];
  selectedCodes.value = Array.from(
    new Set([...selectedCodes.value.filter((code) => !visible.has(code)), ...checkedVisible]),
  );
};

const openPerm = async (row: RoleView) => {
  const seq = ++permLoadSeq;
  permRole.value = row;
  permVisible.value = true;
  permLoading.value = true;
  permKw.value = '';
  permissions.value = [];
  selectedCodes.value = [];
  try {
    const [allPermissions, currentCodes] = await Promise.all([
      iamApi.listPermissions(),
      iamApi.rolePermissions(row.id),
    ]);
    if (seq !== permLoadSeq) return;
    permissions.value = allPermissions;
    selectedCodes.value = Array.from(new Set(currentCodes));
    await nextTick();
    syncVisibleChecks();
  } catch (e) {
    if (seq === permLoadSeq) ElMessage.error((e as Error).message || t('error.server'));
  } finally {
    if (seq === permLoadSeq) permLoading.value = false;
  }
};

const savePerm = async () => {
  if (!permRole.value || !permTreeRef.value) return;
  const visible = new Set(collectLeafKeys(permTree.value));
  const checkedVisible = permTreeRef.value.getCheckedKeys(true) as string[];
  const leafCodes = Array.from(
    new Set([...selectedCodes.value.filter((code) => !visible.has(code)), ...checkedVisible]),
  );
  permSaving.value = true;
  try {
    await iamApi.replaceRolePermissions(permRole.value.id, permRole.value.version, leafCodes);
    ElMessage.success(t('common.success'));
    permVisible.value = false;
    await loadRoles();
  } catch (e) {
    ElMessage.error((e as Error).message || t('error.server'));
  } finally {
    permSaving.value = false;
  }
};

onMounted(loadRoles);
</script>

<template>
  <div class="page-stack">
    <div class="panel">
      <div class="panel__head">
        <span class="panel__title"><el-icon><Stamp /></el-icon>{{ t('menu.role') }}</span>
        <span class="panel__count">{{ roles.length }}</span>
        <span class="panel__extra">
          <el-button type="primary" :icon="Plus" @click="openCreate">{{ t('common.add') }}</el-button>
        </span>
      </div>
      <div class="panel__body--flush">
        <el-table v-loading="loading" :data="roles" style="width:100%;">
          <el-table-column prop="code" :label="t('iam.role.code')" min-width="160">
            <template #default="{ row }"><span class="cell-strong">{{ row.code }}</span></template>
          </el-table-column>
          <el-table-column prop="name" :label="t('iam.role.name')" min-width="160" />
          <el-table-column prop="dataScopeDefault" :label="t('iam.role.dataScope')" width="140" />
          <el-table-column :label="t('common.status')" width="100">
            <template #default="{ row }">
              <span class="status-pill" :class="statusPill(row.status)[0]"><i class="dot" />{{ statusPill(row.status)[1] }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="version" :label="t('iam.role.version')" width="80" align="center" class-name="cell-num" />
          <el-table-column :label="t('common.operation')" width="230" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openPerm(row)">{{ t('iam.role.permConfig') }}</el-button>
              <el-button link type="primary" @click="openEdit(row)">{{ t('common.edit') }}</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty :description="t('common.empty')" :image-size="80" />
          </template>
        </el-table>
      </div>
    </div>

    <!-- 角色 CRUD -->
    <el-dialog v-model="dialogVisible" :title="editing ? t('iam.role.editTitle') : t('iam.role.addTitle')" width="460px" :close-on-click-modal="false">
      <el-form ref="roleRef" :model="roleForm" label-position="top">
        <el-form-item :label="t('iam.role.code')" :rules="[{ required: !editing, message: t('iam.role.codeRequired'), trigger: 'blur' }]">
          <el-input v-model="roleForm.code" :disabled="!!editing" maxlength="64" placeholder="fin-viewer" />
        </el-form-item>
        <el-form-item :label="t('iam.role.name')" :rules="[{ required: true, message: t('iam.role.nameRequired'), trigger: 'blur' }]">
          <el-input v-model="roleForm.name" maxlength="64" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" :loading="submitting" @click="submitRole">{{ t('common.save') }}</el-button>
      </template>
    </el-dialog>

    <!-- 权限配置：左树（模块/资源/权限点）+ 全量覆盖 -->
    <el-dialog v-model="permVisible" :title="`${t('iam.role.permConfig')} · ${permRole?.name ?? ''}`" width="680px" :close-on-click-modal="false">
      <div style="display:flex;gap:10px;margin-bottom:12px;">
        <el-input v-model="permKw" :placeholder="t('iam.role.permSearch')" :prefix-icon="Search" clearable style="flex:1;" />
      </div>
      <el-tree
        ref="permTreeRef"
        v-loading="permLoading"
        :data="permTree"
        show-checkbox
        node-key="key"
        :props="{ label: 'label', children: 'children' }"
        @check="handleCheck"
        style="max-height:380px;overflow:auto;"
      >
        <template #default="{ data }">
          <div class="tree-node">
            <el-icon v-if="!data.isLeaf" class="tree-node__icon"><Key /></el-icon>
            <span :class="{ 'cell-muted': data.key.startsWith('@group:') }">{{ data.label }}</span>
          </div>
        </template>
      </el-tree>
      <div class="form-hint">
        {{ t('iam.role.permSelected', { n: permCount }) }} · {{ t('iam.role.permHint') }}
      </div>
      <template #footer>
        <el-button @click="permVisible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" :loading="permSaving" @click="savePerm">{{ t('common.save') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>
