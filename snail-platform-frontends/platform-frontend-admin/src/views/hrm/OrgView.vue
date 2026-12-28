<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import { ElMessage, ElMessageBox, type FormInstance } from 'element-plus';
import { Folder, FolderOpened, OfficeBuilding, Search, Plus } from '@element-plus/icons-vue';
import { hrmApi } from '@/api/hrm';
import type { EnableStatus, OrganizationNode, OrgType } from '@/api/types';

const { t } = useI18n();

/* ---------------- 状态 ---------------- */
const loading = ref(false);
const treeData = ref<OrganizationNode[]>([]);
const filterKw = ref('');
const expandedKeys = ref<string[]>([]);
const currentNode = ref<OrganizationNode | null>(null);

const ORG_TYPES: Array<{ value: OrgType; label: string }> = [
  { value: 'COMPANY', label: '公司' },
  { value: 'FACTORY', label: '工厂' },
  { value: 'DEPARTMENT', label: '部门' },
  { value: 'OFFICE', label: '办事处' },
  { value: 'TEAM', label: '小组' },
];

/* ---------------- 树节点渲染 ---------------- */
const treeProps = { children: 'children', label: 'displayName' };

const nodeIcon = (node: OrganizationNode) =>
  node.children.length > 0 ? Folder : FolderOpened;

const badgeCount = (node: OrganizationNode) =>
  node.children.length > 0 ? String(node.children.length) : '';

const filteredTree = computed(() => {
  if (!filterKw.value) return treeData.value;
  const kw = filterKw.value.toLowerCase();
  const walk = (nodes: OrganizationNode[]): OrganizationNode[] =>
    nodes
      .map((n) => {
        const children = walk(n.children);
        if (n.displayName.toLowerCase().includes(kw) || children.length) {
          return { ...n, children };
        }
        return null;
      })
      .filter((n): n is OrganizationNode => n !== null);
  return walk(treeData.value);
});

const expandAll = () => {
  const keys: string[] = [];
  const walk = (nodes: OrganizationNode[]) => {
    nodes.forEach((n) => {
      keys.push(n.id);
      walk(n.children);
    });
  };
  walk(treeData.value);
  expandedKeys.value = keys;
};

const collapseAll = () => {
  expandedKeys.value = [];
};

/* ---------------- 弹框表单 ---------------- */
const dialogVisible = ref(false);
const editing = ref<OrganizationNode | null>(null);
const formRef = ref<FormInstance>();
const submitting = ref(false);

const form = reactive({
  code: '',
  name: '',
  orgType: 'DEPARTMENT' as OrgType,
  parentId: '' as string,
  sortOrder: 0,
});

const rules = {
  code: [{ required: true, message: t('hrm.org.codeRequired'), trigger: 'blur' }],
  name: [{ required: true, message: t('hrm.org.nameRequired'), trigger: 'blur' }],
  orgType: [{ required: true, message: t('hrm.org.typeRequired'), trigger: 'change' }],
};

const parentName = computed(() => {
  if (editing.value) return findName(treeData.value, editing.value.parentId);
  return form.parentId ? findName(treeData.value, form.parentId) : '-';
});

const findName = (nodes: OrganizationNode[], id: string | null): string => {
  for (const n of nodes) {
    if (n.id === id) return n.displayName;
    const hit = findName(n.children, id);
    if (hit !== '-') return hit;
  }
  return '-';
};

const openCreate = (parent?: OrganizationNode) => {
  editing.value = null;
  form.code = '';
  form.name = '';
  form.orgType = parent ? 'DEPARTMENT' : 'COMPANY';
  form.parentId = parent?.id ?? '';
  form.sortOrder = 0;
  dialogVisible.value = true;
};

const openEdit = (node: OrganizationNode) => {
  editing.value = node;
  form.code = node.code;
  form.name = node.displayName;
  form.orgType = node.orgType;
  form.parentId = node.parentId ?? '';
  form.sortOrder = node.sortOrder;
  dialogVisible.value = true;
};

const submit = async () => {
  const valid = await formRef.value?.validate().then(() => true).catch(() => false);
  if (!valid) return;
  submitting.value = true;
  try {
    if (editing.value) {
      await hrmApi.updateOrg(editing.value.id, {
        version: editing.value.version,
        names: { 'zh-CN': form.name },
        sortOrder: form.sortOrder,
      });
    } else if (form.parentId) {
      await hrmApi.createOrg({
        code: form.code.trim(),
        names: { 'zh-CN': form.name.trim() },
        orgType: form.orgType,
        parentId: form.parentId,
        sortOrder: form.sortOrder,
      });
    } else {
      // 根组织：省略 parentId（后端 null = 根节点）
      await hrmApi.createOrg({
        code: form.code.trim(),
        names: { 'zh-CN': form.name.trim() },
        orgType: form.orgType,
        sortOrder: form.sortOrder,
      });
    }
    ElMessage.success(t('common.success'));
    dialogVisible.value = false;
    await loadTree();
  } catch (e) {
    ElMessage.error((e as Error).message || t('error.server'));
  } finally {
    submitting.value = false;
  }
};

const toggleStatus = async (node: OrganizationNode) => {
  const action = node.status === 'ENABLED' ? 'disable' : 'enable';
  const name = node.displayName;
  const key = action === 'disable' ? 'common.disableConfirm' : 'common.enableConfirm';
  await ElMessageBox.confirm(t(key, { name }), t('common.tip'), { type: 'warning' });
  try {
    await hrmApi.setOrgStatus(node.id, action, node.version);
    ElMessage.success(t('common.success'));
    await loadTree();
  } catch (e) {
    ElMessage.error((e as Error).message || t('error.server'));
  }
};

/* ---------------- 数据加载 ---------------- */
let treeSeq = 0;

const loadTree = async () => {
  const seq = ++treeSeq;
  loading.value = true;
  try {
    const tree = await hrmApi.orgTree();
    // 组织变更后快速刷新时只采纳最新一次树数据。
    if (seq !== treeSeq) return;
    treeData.value = tree;
    if (!expandedKeys.value.length) {
      const first: string[] = [];
      const walk = (nodes: OrganizationNode[], depth: number) => {
        nodes.forEach((n) => {
          if (depth < 2) first.push(n.id);
          walk(n.children, depth + 1);
        });
      };
      walk(treeData.value, 0);
      expandedKeys.value = first;
    }
  } catch (e) {
    if (seq === treeSeq) ElMessage.error((e as Error).message || t('error.server'));
  } finally {
    if (seq === treeSeq) loading.value = false;
  }
};

const statusPill = (status: EnableStatus) =>
  status === 'ENABLED' ? ['is-success', t('sysStatus.enabled')] : ['is-info', t('sysStatus.disabled')];

onMounted(loadTree);
</script>

<template>
  <div style="display:grid;grid-template-columns:6fr 18fr;gap:16px;align-items:start;">
    <!-- 左：组织树 -->
    <div class="panel">
      <div class="panel__head">
        <span class="panel__title"><el-icon><OfficeBuilding /></el-icon>{{ t('hrm.org.tree') }}</span>
        <span class="panel__extra">
          <el-icon class="header-action" :size="16" :aria-label="t('common.add')" @click="openCreate()"><Plus /></el-icon>
        </span>
      </div>
      <div class="panel__body" style="padding:12px 14px;">
        <el-input v-model="filterKw" :placeholder="t('hrm.org.filterTree')" :prefix-icon="Search" clearable size="default" style="margin-bottom:10px;" />
        <el-tree
          v-loading="loading"
          :data="filteredTree"
          :props="treeProps"
          node-key="id"
          :default-expanded-keys="expandedKeys"
          :expand-on-click-node="false"
          highlight-current
          @node-click="(n: OrganizationNode) => (currentNode = n)"
        >
          <template #default="{ data }">
            <div class="tree-node">
              <el-icon class="tree-node__icon"><component :is="nodeIcon(data)" /></el-icon>
              <span style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">{{ data.displayName }}</span>
              <span v-if="badgeCount(data)" class="tree-node__badge">{{ badgeCount(data) }}</span>
            </div>
          </template>
        </el-tree>
        <div style="display:flex;gap:8px;margin-top:12px;">
          <el-button size="small" style="flex:1;" @click="expandAll">{{ t('hrm.org.expandAll') }}</el-button>
          <el-button size="small" style="flex:1;" @click="collapseAll">{{ t('hrm.org.collapseAll') }}</el-button>
        </div>
      </div>
    </div>

    <!-- 右：组织详情 / 子组织表 -->
    <div class="page-stack" style="gap:0;">
      <div class="panel">
        <div class="panel__head">
          <span class="panel__title">
            <el-icon><OfficeBuilding /></el-icon>{{ currentNode?.displayName || t('hrm.org.tree') }}
          </span>
          <span v-if="currentNode" class="status-pill" :class="statusPill(currentNode.status)[0]">
            <i class="dot" />{{ statusPill(currentNode.status)[1] }}
          </span>
          <span class="panel__extra">
            <el-button size="default" :icon="Plus" @click="currentNode ? openCreate(currentNode) : openCreate()">
              {{ t('hrm.org.addChild') }}
            </el-button>
            <el-button v-if="currentNode" size="default" @click="openEdit(currentNode)">{{ t('common.edit') }}</el-button>
            <el-button v-if="currentNode" size="default" type="warning" plain @click="toggleStatus(currentNode)">
              {{ currentNode.status === 'ENABLED' ? t('common.disable') : t('common.enable') }}
            </el-button>
          </span>
        </div>
        <div class="panel__body">
          <el-descriptions v-if="currentNode" :column="3" border size="default">
            <el-descriptions-item label="编码">{{ currentNode.code }}</el-descriptions-item>
            <el-descriptions-item :label="t('hrm.org.orgType')">{{ currentNode.orgType }}</el-descriptions-item>
            <el-descriptions-item :label="t('hrm.org.sort')">{{ currentNode.sortOrder }}</el-descriptions-item>
            <el-descriptions-item :label="t('hrm.org.parent')">{{ findName(treeData, currentNode.parentId) }}</el-descriptions-item>
            <el-descriptions-item :label="t('common.status')">{{ statusPill(currentNode.status)[1] }}</el-descriptions-item>
            <el-descriptions-item label="version">{{ currentNode.version }}</el-descriptions-item>
          </el-descriptions>
          <el-empty v-else description="请选择左侧组织节点查看详情" :image-size="90" />
        </div>
      </div>

      <div class="panel" style="margin-top:16px;">
        <div class="panel__head">
          <span class="panel__title"><el-icon><Folder /></el-icon>{{ t('hrm.org.addChild') }}</span>
          <span class="panel__count">{{ currentNode?.children.length ?? 0 }}</span>
        </div>
        <div class="panel__body--flush">
          <el-table :data="currentNode?.children ?? []" style="width:100%;">
            <el-table-column prop="code" label="编码" min-width="140" />
            <el-table-column prop="displayName" :label="t('hrm.org.name')" min-width="160" />
            <el-table-column prop="orgType" :label="t('hrm.org.orgType')" width="110" />
            <el-table-column prop="sortOrder" :label="t('hrm.org.sort')" width="80" align="center" />
            <el-table-column :label="t('common.status')" width="100">
              <template #default="{ row }">
                <span class="status-pill" :class="statusPill(row.status)[0]"><i class="dot" />{{ statusPill(row.status)[1] }}</span>
              </template>
            </el-table-column>
            <el-table-column :label="t('common.operation')" width="200" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openEdit(row)">{{ t('common.edit') }}</el-button>
                <el-button link type="primary" @click="openCreate(row)">{{ t('common.add') }}</el-button>
                <el-button link :type="row.status === 'ENABLED' ? 'warning' : 'success'" @click="toggleStatus(row)">
                  {{ row.status === 'ENABLED' ? t('common.disable') : t('common.enable') }}
                </el-button>
              </template>
            </el-table-column>
            <template #empty>
              <el-empty :description="t('common.empty')" :image-size="80" />
            </template>
          </el-table>
        </div>
      </div>
    </div>

    <!-- 新建 / 编辑弹框 -->
    <el-dialog
      v-model="dialogVisible"
      :title="editing ? t('hrm.org.editTitle') : t('hrm.org.addTitle')"
      width="520px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item v-if="!editing" label="编码" prop="code">
          <el-input v-model="form.code" maxlength="64" placeholder="ORG-XXX" />
        </el-form-item>
        <el-form-item :label="t('hrm.org.name')" prop="name">
          <el-input v-model="form.name" maxlength="128" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item :label="t('hrm.org.orgType')" prop="orgType">
              <el-select v-model="form.orgType" :disabled="!!editing" style="width:100%;">
                <el-option v-for="ty in ORG_TYPES" :key="ty.value" :value="ty.value" :label="ty.label" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('hrm.org.sort')">
              <el-input-number v-model="form.sortOrder" :min="0" style="width:100%;" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item v-if="!editing" :label="t('hrm.org.parent')">
          <span class="cell-strong">{{ parentName }}</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">{{ t('common.save') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>
