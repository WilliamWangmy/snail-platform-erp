<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { approvalApi, type ApprovalModel, type ApprovalVersion } from '@/api/approval';
import { errorText } from './approval-utils';

const router = useRouter();
const loading = ref(false);
const rows = ref<ApprovalModel[]>([]);
const total = ref(0);
const query = reactive({ page: 1, size: 20, keyword: '', status: '' });
const createDialog = reactive({ visible: false, modelKey: '', name: '', category: '', description: '', submitting: false });
const importDialog = reactive({ visible: false, json: '', submitting: false });
const simpleDialog = reactive({ visible: false, id: 0, modelKey: '', modelName: '', nodes: [{ name: '一级审批', assignee: '${initiator}', candidateUsers: '', candidateGroups: '' }], submitting: false });
const versionDialog = reactive({ visible: false, loading: false, rows: [] as ApprovalVersion[], model: null as ApprovalModel | null });

async function load(): Promise<void> {
  loading.value = true;
  try {
    const data = await approvalApi.models({ page: query.page, size: query.size, keyword: query.keyword || undefined, status: query.status || undefined });
    rows.value = data.items;
    total.value = data.total;
  } catch (error) {
    ElMessage.error(errorText(error));
  } finally {
    loading.value = false;
  }
}

function search(): void {
  query.page = 1;
  void load();
}

function goDesigner(row: ApprovalModel): void {
  void router.push({ name: 'approval-designer', params: { modelId: row.id } });
}

async function createModel(): Promise<void> {
  if (!createDialog.modelKey.trim() || !createDialog.name.trim()) {
    ElMessage.warning('请填写流程编码和流程名称');
    return;
  }
  if (!/^[a-z][a-zA-Z0-9_]{1,63}$/.test(createDialog.modelKey.trim())) {
    ElMessage.warning('流程编码需以小写字母开头，仅含字母、数字、下划线');
    return;
  }
  createDialog.submitting = true;
  try {
    const created = await approvalApi.createModel({
      modelKey: createDialog.modelKey.trim(), name: createDialog.name.trim(),
      category: createDialog.category.trim() || undefined, description: createDialog.description.trim() || undefined,
    });
    ElMessage.success('流程模型已创建');
    createDialog.visible = false;
    goDesigner(created);
  } catch (error) {
    ElMessage.error(errorText(error));
  } finally {
    createDialog.submitting = false;
  }
}

async function quickPublish(row: ApprovalModel): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认发布「${row.name}」当前草稿并生成新版本？`, '发布流程', { type: 'warning' });
    const result = await approvalApi.publishModel(row.id);
    ElMessage.success(`发布成功，版本 V${result.version}`);
    await load();
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(errorText(error));
  }
}

async function toggle(row: ApprovalModel): Promise<void> {
  try {
    if (row.status === 'DISABLED') await approvalApi.enableModel(row.id);
    else await approvalApi.disableModel(row.id);
    ElMessage.success(row.status === 'DISABLED' ? '已启用' : '已停用');
    await load();
  } catch (error) {
    ElMessage.error(errorText(error));
  }
}

async function newVersion(row: ApprovalModel): Promise<void> {
  try {
    await ElMessageBox.confirm('基于当前模型创建新模型副本（新流程编码），用于并行维护新流程？', '复制模型', { type: 'info' });
    const created = await approvalApi.newVersion(row.id, {});
    ElMessage.success('新模型已创建');
    goDesigner(created);
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(errorText(error));
  }
}

async function openVersions(row: ApprovalModel): Promise<void> {
  versionDialog.visible = true;
  versionDialog.loading = true;
  versionDialog.model = row;
  versionDialog.rows = [];
  try {
    versionDialog.rows = await approvalApi.modelVersions(row.id);
  } catch (error) {
    ElMessage.error(errorText(error));
  } finally {
    versionDialog.loading = false;
  }
}

async function exportModel(row: ApprovalModel): Promise<void> {
  try {
    const exported = await approvalApi.exportModel(row.id);
    const blob = new Blob([JSON.stringify(exported, null, 2)], { type: 'application/json' });
    const link = document.createElement('a');
    link.href = URL.createObjectURL(blob);
    link.download = `${row.modelKey}-model.json`;
    link.click();
    URL.revokeObjectURL(link.href);
  } catch (error) {
    ElMessage.error(errorText(error));
  }
}

async function importModel(): Promise<void> {
  let input: Record<string, unknown>;
  try {
    input = JSON.parse(importDialog.json) as Record<string, unknown>;
  } catch {
    ElMessage.warning('导入内容不是合法 JSON');
    return;
  }
  importDialog.submitting = true;
  try {
    const created = await approvalApi.importModel(input);
    ElMessage.success('流程模型已导入');
    importDialog.visible = false;
    goDesigner(created);
  } catch (error) {
    ElMessage.error(errorText(error));
  } finally {
    importDialog.submitting = false;
  }
}

function openSimple(row: ApprovalModel): void {
  simpleDialog.id = row.id;
  simpleDialog.modelKey = row.modelKey;
  simpleDialog.modelName = row.name;
  simpleDialog.nodes = [{ name: '一级审批', assignee: '${initiator}', candidateUsers: '', candidateGroups: '' }];
  simpleDialog.visible = true;
}

function addNode(): void {
  simpleDialog.nodes.push({ name: `${simpleDialog.nodes.length + 1}级审批`, assignee: '', candidateUsers: '', candidateGroups: '' });
}

async function saveSimple(): Promise<void> {
  if (!simpleDialog.nodes.length || simpleDialog.nodes.some((node) => !node.name.trim())) {
    ElMessage.warning('请至少配置一个审批节点并填写名称');
    return;
  }
  simpleDialog.submitting = true;
  try {
    await approvalApi.saveSimpleConfig(simpleDialog.id, simpleDialog.nodes.map((node) => ({
      name: node.name.trim(), assignee: node.assignee.trim() || undefined,
      candidateUsers: node.candidateUsers.trim() ? node.candidateUsers.split(',').map((v) => v.trim()).filter(Boolean) : undefined,
      candidateGroups: node.candidateGroups.trim() ? node.candidateGroups.split(',').map((v) => v.trim()).filter(Boolean) : undefined,
    })));
    ElMessage.success('已按审批节点生成线性流程草稿');
    simpleDialog.visible = false;
    await load();
  } catch (error) {
    ElMessage.error(errorText(error));
  } finally {
    simpleDialog.submitting = false;
  }
}

onMounted(load);
</script>

<template>
  <section class="approval-page">
    <header class="page-head">
      <div>
        <h1>流程模型</h1>
        <p>创建与维护 BPMN 审批流程，发布生成不可变版本。</p>
      </div>
      <div class="head-actions">
        <el-button @click="importDialog.visible = true">导入模型</el-button>
        <el-button type="primary" @click="createDialog.visible = true">新建流程</el-button>
      </div>
    </header>
    <el-card shadow="never">
      <div class="toolbar">
        <el-input v-model="query.keyword" clearable placeholder="搜索流程编码 / 名称" class="search" @keyup.enter="search" />
        <el-select v-model="query.status" clearable placeholder="全部状态" style="width: 150px" @change="search">
          <el-option label="草稿" value="DRAFT" />
          <el-option label="已发布" value="PUBLISHED" />
          <el-option label="已停用" value="DISABLED" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
      </div>
      <el-table v-loading="loading" :data="rows" row-key="id" border stripe>
        <el-table-column label="流程" min-width="240">
          <template #default="{ row }">
            <el-link type="primary" :underline="false" @click="goDesigner(row)">{{ row.name }}</el-link>
            <div class="sub">{{ row.modelKey }} <span v-if="row.category">· {{ row.category }}</span></div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 'PUBLISHED' ? 'success' : row.status === 'DISABLED' ? 'info' : 'warning'">
              {{ row.status === 'PUBLISHED' ? '已发布' : row.status === 'DISABLED' ? '已停用' : '草稿' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="当前定义" width="110"><template #default="{ row }">{{ row.currentDefinitionId ? `#${row.currentDefinitionId}` : '未发布' }}</template></el-table-column>
        <el-table-column prop="updatedAt" label="更新时间" width="180" />
        <el-table-column label="操作" fixed="right" width="390">
          <template #default="{ row }">
            <el-button link type="primary" @click="goDesigner(row)">设计</el-button>
            <el-button link type="primary" @click="openSimple(row)">简单配置</el-button>
            <el-button link type="primary" @click="quickPublish(row)">发布</el-button>
            <el-button link type="primary" @click="openVersions(row)">版本</el-button>
            <el-button link @click="exportModel(row)">导出</el-button>
            <el-button link @click="newVersion(row)">复制</el-button>
            <el-button link :type="row.status === 'DISABLED' ? 'success' : 'warning'" @click="toggle(row)">{{ row.status === 'DISABLED' ? '启用' : '停用' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination v-model:current-page="query.page" v-model:page-size="query.size" :total="total" layout="total, prev, pager, next" @current-change="load" />
      </div>
    </el-card>

    <el-dialog v-model="createDialog.visible" title="新建流程模型" width="520px">
      <el-form label-width="96px">
        <el-form-item label="流程编码" required><el-input v-model="createDialog.modelKey" placeholder="小写字母开头，如 purchase_approval" /></el-form-item>
        <el-form-item label="流程名称" required><el-input v-model="createDialog.name" /></el-form-item>
        <el-form-item label="分类"><el-input v-model="createDialog.category" placeholder="可选" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="createDialog.description" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="createDialog.submitting" @click="createModel">创建并设计</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="importDialog.visible" title="导入流程模型" width="600px">
      <el-input v-model="importDialog.json" type="textarea" :rows="14" placeholder="粘贴导出的流程模型 JSON" />
      <template #footer>
        <el-button @click="importDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="importDialog.submitting" @click="importModel">导入</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="simpleDialog.visible" :title="`简单配置 · ${simpleDialog.modelName}`" width="680px">
      <el-alert type="info" :closable="false" show-icon title="按顺序生成线性审批流程草稿，将覆盖当前草稿；复杂分支请使用 BPMN 设计器。" />
      <div v-for="(node, index) in simpleDialog.nodes" :key="index" class="simple-node">
        <el-input v-model="node.name" placeholder="节点名称" />
        <el-input v-model="node.assignee" placeholder="指定审批人，如 ${initiator} 或用户 ID" />
        <el-input v-model="node.candidateUsers" placeholder="候选用户，逗号分隔" />
        <el-input v-model="node.candidateGroups" placeholder="候选角色，逗号分隔" />
        <el-button type="danger" text :disabled="simpleDialog.nodes.length <= 1" @click="simpleDialog.nodes.splice(index, 1)">删除</el-button>
      </div>
      <el-button text type="primary" @click="addNode">+ 添加审批节点</el-button>
      <template #footer>
        <el-button @click="simpleDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="simpleDialog.submitting" @click="saveSimple">生成草稿</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="versionDialog.visible" :title="`版本记录 · ${versionDialog.model?.name || ''}`" width="680px">
      <el-table v-loading="versionDialog.loading" :data="versionDialog.rows" border>
        <el-table-column prop="versionNo" label="版本" width="80"><template #default="{ row }">V{{ row.versionNo }}</template></el-table-column>
        <el-table-column prop="processDefinitionId" label="Flowable 定义 ID" min-width="200" />
        <el-table-column prop="status" label="状态" width="100" />
        <el-table-column prop="publishedAt" label="发布时间" width="180" />
      </el-table>
    </el-dialog>
  </section>
</template>

<style scoped>
.approval-page { padding: 4px; }
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; margin-bottom: 16px; }
.page-head h1 { margin: 0 0 6px; font-size: 22px; }
.page-head p { margin: 0; color: var(--el-text-color-secondary); font-size: 13px; }
.head-actions { display: flex; gap: 10px; }
.toolbar { display: flex; gap: 10px; margin-bottom: 14px; flex-wrap: wrap; }
.search { max-width: 300px; }
.sub { margin-top: 4px; color: var(--el-text-color-secondary); font-size: 12px; }
.pager { display: flex; justify-content: flex-end; margin-top: 14px; }
.simple-node { display: grid; grid-template-columns: 1fr 1.2fr 1fr 1fr auto; gap: 8px; margin: 12px 0; }
</style>
