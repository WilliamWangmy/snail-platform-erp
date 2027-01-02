<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter, onBeforeRouteLeave } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { approvalApi, type ApprovalModel } from '@/api/approval';
import BpmnCanvas from './BpmnCanvas.vue';
import { blankXml } from './flowType';
import { validateModel as validateLocalModel, validateXmlSize, type ValidationIssue } from './bpmnValidator';
import type { FlowElementLike, ModelingLike } from './flowableExtension';
import EventPanel from './panel/EventPanel.vue';
import GatewayPanel from './panel/GatewayPanel.vue';
import ProcessPanel from './panel/ProcessPanel.vue';
import SequenceFlowPanel from './panel/SequenceFlowPanel.vue';
import UserTaskPanel from './panel/UserTaskPanel.vue';

const route = useRoute();
const router = useRouter();
const canvas = ref<InstanceType<typeof BpmnCanvas>>();
const model = ref<ApprovalModel>();
const xml = ref('');
const loading = ref(true);
const saving = ref(false);
const publishing = ref(false);
const dirty = ref(false);
const zoom = ref(100);
const selection = ref<FlowElementLike | null>(null);
const revision = ref(0);
const issues = ref<ValidationIssue[]>([]);
const modelName = ref('');
const modelId = computed(() => Number(route.params.modelId));

/** 当前画布服务的轻量视图：与参考设计器面板契约保持一致。 */
interface ModelerLike extends ModelingLike {
  get(name: string): unknown;
}

const modeler = computed(() => canvas.value?.getModeler() as ModelerLike | null | undefined);
const services = computed(() => {
  const current = modeler.value;
  if (!current) return undefined;
  return {
    modeling: current.get('modeling') as ModelingLike,
    bpmnFactory: current.get('bpmnFactory') as { create: (type: string, props?: Record<string, unknown>) => Record<string, unknown> },
  };
});
const elementType = computed(() => String(selection.value?.businessObject?.$type ?? ''));
const title = computed(() => model.value?.name || '流程设计器');

async function loadModel(): Promise<void> {
  if (!Number.isFinite(modelId.value) || modelId.value <= 0) {
    ElMessage.warning('请先从流程模型列表选择要设计的模型');
    void router.replace('/approval/models');
    return;
  }
  loading.value = true;
  selection.value = null;
  issues.value = [];
  try {
    const data = await approvalApi.model(modelId.value);
    model.value = data;
    modelName.value = data.name;
    xml.value = data.draftBpmnXml || blankXml(data.modelKey, data.name);
    dirty.value = false;
    revision.value += 1;
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载模型失败');
  } finally {
    loading.value = false;
  }
}

function onSelectionChanged(element: { id: string; $type: string } | null): void {
  selection.value = element ? ((modeler.value?.get('elementRegistry') as { get: (id: string) => FlowElementLike } | undefined)?.get(element.id) ?? null) : null;
  revision.value += 1;
}

function onChanged(): void {
  dirty.value = true;
  revision.value += 1;
}

async function collectIssues(): Promise<string | null> {
  if (!canvas.value) return '画布尚未初始化';
  let exported: string;
  try {
    exported = await canvas.value.exportXml();
  } catch (error) {
    return error instanceof Error ? error.message : '流程图导出失败';
  }
  const current = modeler.value;
  const local = validateXmlSize(exported).concat(current ? validateLocalModel(current as never) : []);
  issues.value = local;
  if (local.some((issue) => issue.level === 'error')) return '流程图存在校验错误，请先修正';
  return null;
}

async function saveDraft(showMessage = true): Promise<boolean> {
  if (!model.value || saving.value) return false;
  const problem = await collectIssues();
  if (problem) {
    if (showMessage) ElMessage.warning(problem);
    return false;
  }
  const exported = await canvas.value!.exportXml();
  saving.value = true;
  try {
    const updated = await approvalApi.updateModel(modelId.value, {
      versionLock: model.value.versionLock, name: modelName.value.trim() || model.value.name,
      draftBpmnXml: exported, draftFormSchemaJson: model.value.draftFormSchemaJson,
    });
    model.value = updated;
    modelName.value = updated.name;
    dirty.value = false;
    if (showMessage) ElMessage.success('草稿已保存');
    return true;
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败');
    return false;
  } finally {
    saving.value = false;
  }
}

async function validateRemote(): Promise<void> {
  if (!model.value) return;
  const problem = await collectIssues();
  if (problem) {
    ElMessage.warning(problem);
    return;
  }
  try {
    const result = await approvalApi.validateModel(modelId.value, { bpmnXml: await canvas.value!.exportXml() });
    issues.value = result.valid ? [] : [{ level: 'error', message: '后端校验未通过' }];
    ElMessage.success(result.variables?.length ? `校验通过，条件变量：${result.variables.join('、')}` : '校验通过');
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '校验失败');
  }
}

async function publish(): Promise<void> {
  if (!model.value || publishing.value) return;
  const problem = await collectIssues();
  if (problem) {
    ElMessage.warning(problem);
    return;
  }
  const exported = await canvas.value!.exportXml();
  try {
    await ElMessageBox.confirm('发布后将生成新的不可变流程版本，在途实例仍使用原版本。确认发布？', '发布流程', { type: 'warning', confirmButtonText: '发布', cancelButtonText: '取消' });
  } catch {
    return;
  }
  publishing.value = true;
  try {
    if (dirty.value) {
      const updated = await approvalApi.updateModel(modelId.value, {
        versionLock: model.value.versionLock, name: modelName.value.trim() || model.value.name, draftBpmnXml: exported,
      });
      model.value = updated;
      dirty.value = false;
    }
    const result = await approvalApi.publishModel(modelId.value, { bpmnXml: exported });
    ElMessage.success(`发布成功，版本 V${result.version}`);
    await loadModel();
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '发布失败');
  } finally {
    publishing.value = false;
  }
}

function createNode(type: string, event: MouseEvent): void {
  canvas.value?.startCreate(type, event);
}

function zoomBy(step: number): void {
  canvas.value?.zoomBy(step);
}

function fit(): void {
  canvas.value?.fitCanvas();
}

function back(): void {
  if (dirty.value) {
    void saveDraft(false).then((saved) => { if (saved) void router.push({ name: 'approval-models' }); });
    return;
  }
  void router.push({ name: 'approval-models' });
}

function beforeUnload(event: BeforeUnloadEvent): void {
  if (dirty.value) {
    event.preventDefault();
    event.returnValue = '';
  }
}

onBeforeRouteLeave(async () => {
  if (!dirty.value) return true;
  try {
    await ElMessageBox.confirm('当前流程图有未保存修改，离开前是否保存？', '未保存修改', {
      type: 'warning', distinguishCancelAndClose: true, confirmButtonText: '保存并离开', cancelButtonText: '不保存离开',
    });
    const saved = await saveDraft(false);
    return saved;
  } catch (action) {
    return action === 'cancel';
  }
});

watch(() => route.params.modelId, () => { if (route.name === 'approval-designer') void loadModel(); });
watch(selection, () => { revision.value += 1; });
onMounted(() => {
  window.addEventListener('beforeunload', beforeUnload);
  void loadModel();
});
onBeforeUnmount(() => { window.removeEventListener('beforeunload', beforeUnload); });
</script>

<template>
  <section class="designer-page" v-loading="loading">
    <header class="designer-head">
      <div class="head-left">
        <el-button @click="back">返回列表</el-button>
        <div>
          <h1>{{ title }}</h1>
          <p>{{ model?.modelKey }} <el-tag size="small" :type="model?.status === 'PUBLISHED' ? 'success' : 'info'">{{ model?.status }}</el-tag></p>
        </div>
      </div>
      <div class="head-right">
        <el-input v-model="modelName" class="name-input" placeholder="流程名称" />
        <el-button :loading="saving" @click="saveDraft()">保存草稿</el-button>
        <el-button @click="validateRemote">校验</el-button>
        <el-button type="primary" :loading="publishing" @click="publish">发布</el-button>
      </div>
    </header>

    <div v-if="issues.length" class="issue-bar">
      <el-alert v-for="(issue, index) in issues" :key="index" :type="issue.level === 'error' ? 'error' : 'warning'" :closable="false" :title="issue.message" />
    </div>

    <div class="designer-body">
      <aside class="palette">
        <div class="palette-title">流程工具</div>
        <el-button @click="canvas?.setTool('pointer', $event)">选择</el-button>
        <el-button @click="canvas?.setTool('hand', $event)">拖动画布</el-button>
        <el-button @click="canvas?.setTool('space', $event)">移动区域</el-button>
        <div class="palette-title">添加节点</div>
        <el-button @click="createNode('bpmn:StartEvent', $event)">开始事件</el-button>
        <el-button @click="createNode('bpmn:UserTask', $event)">审批任务</el-button>
        <el-button @click="createNode('bpmn:ExclusiveGateway', $event)">排他网关</el-button>
        <el-button @click="createNode('bpmn:ParallelGateway', $event)">并行网关</el-button>
        <el-button @click="createNode('bpmn:EndEvent', $event)">结束事件</el-button>
        <div class="palette-title">画布</div>
        <div class="zoom-row">
          <el-button @click="zoomBy(-10)">-</el-button>
          <span>{{ zoom }}%</span>
          <el-button @click="zoomBy(10)">+</el-button>
        </div>
        <el-button @click="fit">适应画布</el-button>
      </aside>

      <main class="canvas-wrap">
        <BpmnCanvas
          v-if="xml"
          ref="canvas"
          :xml="xml"
          :markers="issues.filter((i) => i.target).map((i) => ({ id: String(i.target), className: 'approval-issue' }))"
          @selection-changed="onSelectionChanged"
          @changed="onChanged"
          @zoom-changed="(value: number) => (zoom = value)"
          @import-error="(message: string) => ElMessage.error(`流程图加载失败：${message}`)"
        />
      </main>

      <aside class="props">
        <template v-if="selection && services">
          <div class="props-title">节点属性 <span>{{ selection.businessObject?.$type }}</span></div>
          <UserTaskPanel v-if="elementType === 'bpmn:UserTask'" :element="selection" :services="services" :revision="revision" />
          <GatewayPanel v-else-if="elementType === 'bpmn:ExclusiveGateway' || elementType === 'bpmn:ParallelGateway'" :element="selection" :modeling="services.modeling" :revision="revision" />
          <SequenceFlowPanel v-else-if="elementType === 'bpmn:SequenceFlow'" :element="selection" :services="services as never" :revision="revision" />
          <ProcessPanel v-else-if="elementType === 'bpmn:Process'" :element="selection" :model-key="model?.modelKey || ''" :modeling="services.modeling" :revision="revision" />
          <EventPanel v-else :element="selection" :modeling="services.modeling" :revision="revision" />
        </template>
        <el-empty v-else description="选中画布中的节点查看属性" :image-size="80" />
      </aside>
    </div>
  </section>
</template>

<style scoped lang="scss">
.designer-page { display: flex; flex-direction: column; gap: 12px; min-height: calc(100vh - 110px); }
.designer-head { display: flex; align-items: center; justify-content: space-between; gap: 16px; flex-wrap: wrap; }
.head-left, .head-right { display: flex; align-items: center; gap: 10px; }
.head-left h1 { margin: 0 0 2px; font-size: 19px; }
.head-left p { margin: 0; color: var(--el-text-color-secondary); font-size: 12px; }
.name-input { width: 220px; }
.issue-bar { display: grid; gap: 6px; }
.designer-body { flex: 1; display: grid; grid-template-columns: 150px 1fr 330px; min-height: 560px; border: 1px solid var(--el-border-color-light); border-radius: 8px; overflow: hidden; background: var(--el-bg-color); }
.palette { display: flex; flex-direction: column; gap: 8px; padding: 12px 10px; border-right: 1px solid var(--el-border-color-light); overflow: auto; }
.palette .el-button { margin: 0; width: 100%; justify-content: center; }
.palette-title { margin-top: 6px; font-size: 12px; color: var(--el-text-color-secondary); }
.zoom-row { display: flex; align-items: center; justify-content: space-between; font-size: 12px; }
.zoom-row .el-button { width: 36px; }
.canvas-wrap { position: relative; min-width: 0; height: 100%; min-height: 560px; background: var(--el-bg-color-page); }
.canvas-wrap > :deep(.bpmn-canvas) { position: absolute; inset: 0; height: 100%; }
.props { border-left: 1px solid var(--el-border-color-light); padding: 12px; overflow: auto; max-height: 760px; }
.props-title { margin-bottom: 12px; font-weight: 600; }
.props-title span { margin-left: 6px; font-weight: 400; font-size: 12px; color: var(--el-text-color-secondary); }
</style>

<style>
.approval-issue .djs-visual > :first-child { stroke: #f56c6c !important; stroke-width: 2px !important; }
</style>
