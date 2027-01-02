<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Download, Folder, Grid, Moon, Plus, Refresh, Search, Setting, Sunny } from '@element-plus/icons-vue';
import { useAppStore } from '@/stores/app';
import { UI_CONFIG } from '@/config/ui-config';
import ThemeDrawer from '@/layouts/ThemeDrawer.vue';

/** 组件总览（设计文档 V2.0 §9.1）：令牌 / 主题 / 组件视觉层的登记与验收入口。 */
const { t } = useI18n();
const app = useAppStore();
const themeVisible = ref(false);

/* ---------------- Design Tokens：运行时读取 CSS 变量 ---------------- */
const TOKEN_VARS = [
  '--teal', '--bg-0', '--bg-1', '--bg-2', '--bg-3', '--panel-solid', '--line',
  '--text-1', '--text-2', '--text-3', '--amber', '--danger', '--blue', '--violet',
];
const tokenValues = ref<Record<string, string>>({});

const readTokens = () => {
  const cs = getComputedStyle(document.documentElement);
  const next: Record<string, string> = {};
  TOKEN_VARS.forEach((v) => {
    next[v] = cs.getPropertyValue(v).trim();
  });
  tokenValues.value = next;
};

const swatches = computed(() =>
  TOKEN_VARS.map((name) => ({ name, value: tokenValues.value[name] || '-', color: tokenValues.value[name] || 'transparent' })),
);

const geometry = computed(() => [
  { label: t('kit.tokens.radius'), value: '--radius 9px · --radius-sm 7px' },
  { label: t('kit.tokens.font'), value: `13.5px · ${t('kit.tokens.epBase')} 12.5px` },
  { label: t('kit.tokens.size'), value: '--el-component-size 36px' },
  { label: t('kit.tokens.header'), value: '--header-h 54px' },
  { label: t('kit.tokens.aside'), value: '--aside-w 224px' },
  { label: t('kit.tokens.tags'), value: '--tags-h 34px' },
]);

watch(
  () => [app.themeId, app.dark, app.compact, app.primary],
  () => void nextTick(readTokens),
);
onMounted(readTokens);

/* ---------------- 状态胶囊 ---------------- */
const pillVariants = computed(() => [
  { cls: 'is-teal', label: t('kit.pills.teal') },
  { cls: 'is-amber', label: t('kit.pills.amber') },
  { cls: 'is-danger', label: t('kit.pills.danger') },
  { cls: 'is-blue', label: t('kit.pills.blue') },
  { cls: 'is-violet', label: t('kit.pills.violet') },
  { cls: 'is-muted', label: t('kit.pills.muted') },
]);

/* ---------------- 查询区与分组表单 ---------------- */
const query = reactive({ keyword: '', status: '', date: '' });
const resetQuery = () => {
  query.keyword = '';
  query.status = '';
  query.date = '';
};

const form = reactive({ name: '', owner: '', density: 'standard', switchOn: false, remark: '' });

const notifySuccess = () => ElMessage.success(t('kit.feedback.success'));

const confirmDanger = () => {
  ElMessageBox.confirm(t('kit.feedback.confirmText'), t('kit.feedback.confirmTitle'), {
    type: 'warning',
    confirmButtonText: t('common.confirm'),
    cancelButtonText: t('common.cancel'),
  })
    .then(() => ElMessage.success(t('kit.feedback.success')))
    .catch(() => {
      /* 取消不提示 */
    });
};

/* ---------------- 表格与分页 ---------------- */
interface DemoRow {
  code: string;
  name: string;
  ok: boolean;
  updated: string;
}

const tableRows: DemoRow[] = [
  { code: 'ui.tokens', name: 'Design Tokens', ok: true, updated: '2027-01-02 16:20' },
  { code: 'ui.table', name: 'Hairline Table', ok: true, updated: '2027-01-02 16:21' },
  { code: 'ui.pill', name: 'Status Pill', ok: true, updated: '2027-01-02 16:22' },
  { code: 'ui.sfc', name: 'Shared SFC', ok: false, updated: '2027-01-02 16:23' },
];
const page = ref(1);
const pageSize = ref(UI_CONFIG.pagination.pageSize);

/* ---------------- 树 ---------------- */
interface OrgNode {
  label: string;
  count: number;
  children?: OrgNode[];
}

const treeData: OrgNode[] = [
  {
    label: 'Snail 集团',
    count: 128,
    children: [
      {
        label: '华东大区',
        count: 64,
        children: [
          { label: '上海分公司', count: 32 },
          { label: '杭州分公司', count: 32 },
        ],
      },
      {
        label: '华南大区',
        count: 64,
        children: [
          { label: '深圳分公司', count: 40 },
          { label: '广州分公司', count: 24 },
        ],
      },
    ],
  },
];
const treeKw = ref('');
const treeRef = ref<{ filter: (value: string) => void } | null>(null);
const filterNode = (value: string, data: Record<string, unknown>) =>
  !value || String(data.label ?? '').toLowerCase().includes(value.toLowerCase());

watch(treeKw, (v) => treeRef.value?.filter(v));

/* ---------------- 弹框 ---------------- */
const dialogVisible = ref(false);
const submitDialog = () => {
  dialogVisible.value = false;
  ElMessage.success(t('kit.feedback.success'));
};

/* ---------------- 组件登记表 ---------------- */
const registry = computed(() => [
  { name: 'Design Tokens', owner: '@snail/platform-ui/styles/tokens.css', usage: t('kit.registry.uToken'), ok: true },
  { name: 'Flow 视觉层', owner: '@snail/platform-ui/styles/flow.css', usage: t('kit.registry.uFlow'), ok: true },
  { name: '主题与持久化', owner: '@snail/platform-ui/theme', usage: t('kit.registry.uTheme'), ok: true },
  { name: '请求与雪花 ID 保护', owner: '@snail/platform-shared/request', usage: t('kit.registry.uRequest'), ok: true },
  { name: 'i18n 语言包', owner: '@snail/platform-shared/locales', usage: t('kit.registry.uI18n'), ok: true },
  { name: '通用 SFC 组件', owner: '@snail/platform-ui/components', usage: t('kit.registry.uSfc'), ok: false },
]);

/** 表格操作列与单元格链接的演示反馈。 */
const onAction = (label?: string) => ElMessage.success(label ?? t('kit.feedback.success'));
</script>

<template>
  <div class="page-stack kit-page">
    <div class="page-head">
      <div>
        <div class="eyebrow">{{ t('kit.eyebrow') }}</div>
        <h1>{{ t('kit.title') }}</h1>
        <p>{{ t('kit.subtitle') }}</p>
      </div>
      <div class="page-actions">
        <el-button :icon="Refresh" @click="readTokens">{{ t('kit.refreshTokens') }}</el-button>
        <el-button :icon="app.dark ? Sunny : Moon" @click="app.toggleDark()">{{ t('kit.toggleDark') }}</el-button>
        <el-button type="primary" :icon="Setting" @click="themeVisible = true">{{ t('kit.openTheme') }}</el-button>
      </div>
    </div>

    <div class="demo-banner">{{ t('kit.note') }}</div>

    <!-- 设计令牌 -->
    <section class="panel">
      <div class="panel-head">
        <div class="panel-title"><el-icon><Grid /></el-icon>{{ t('kit.tokens.title') }}</div>
        <div class="panel-count">{{ t('kit.tokens.hint') }}</div>
      </div>
      <div class="panel-body">
        <div class="kit-grid">
          <div v-for="s in swatches" :key="s.name" class="kit-swatch">
            <div class="bar" :style="{ background: s.color }" />
            <div class="name">{{ s.name }}</div>
            <div class="val">{{ s.value }}</div>
          </div>
        </div>
        <div class="kit-meta">
          <div v-for="g in geometry" :key="g.label"><b>{{ g.label }}</b> {{ g.value }}</div>
        </div>
      </div>
    </section>

    <!-- 主题预设 -->
    <section class="panel">
      <div class="panel-head">
        <div class="panel-title"><el-icon><Setting /></el-icon>{{ t('kit.themes.title') }}</div>
        <div class="panel-count">{{ t('kit.themes.hint') }}</div>
      </div>
      <div class="panel-body">
        <div class="kit-theme-grid">
          <div
            v-for="th in app.builtinThemes"
            :key="th.id"
            class="theme-card"
            :class="{ 'is-active': app.themeId === th.id }"
            @click="app.applyTheme(th)"
          >
            <div class="kit-theme-preview" :style="{ background: th.primary }" />
            <div class="kit-theme-name">{{ th.name }}</div>
            <div class="kit-theme-id mono">{{ th.id }}</div>
            <div class="kit-theme-mode">{{ th.dark ? t('kit.themes.dark') : t('kit.themes.light') }}</div>
          </div>
        </div>
        <div class="kit-meta">
          <div><b>{{ t('kit.themes.current') }}</b> {{ app.themeId || '-' }}</div>
          <div><b>{{ t('kit.themes.primary') }}</b> <span class="mono">{{ app.primary }}</span></div>
          <div><b>{{ t('kit.themes.mode') }}</b> {{ app.dark ? t('kit.themes.dark') : t('kit.themes.light') }}</div>
          <div><b>{{ t('kit.themes.density') }}</b> {{ app.compact ? t('kit.themes.compact') : t('kit.themes.standard') }}</div>
        </div>
      </div>
    </section>

    <!-- 按钮与状态胶囊 -->
    <section class="panel">
      <div class="panel-head">
        <div class="panel-title"><el-icon><Grid /></el-icon>{{ t('kit.buttons.title') }} · {{ t('kit.pills.title') }}</div>
        <div class="panel-count">{{ t('kit.buttons.hint') }}</div>
      </div>
      <div class="panel-body">
        <div class="kit-row">
          <el-button type="primary">{{ t('kit.buttons.primary') }}</el-button>
          <el-button>{{ t('kit.buttons.default') }}</el-button>
          <el-button type="danger">{{ t('kit.buttons.danger') }}</el-button>
          <el-button text>{{ t('kit.buttons.text') }}</el-button>
          <el-button link type="primary">{{ t('kit.buttons.link') }}</el-button>
          <el-button disabled>{{ t('kit.buttons.disabled') }}</el-button>
          <el-button :loading="true">{{ t('kit.buttons.loading') }}</el-button>
        </div>
        <div class="kit-row">
          <el-button size="large">{{ t('kit.buttons.large') }}</el-button>
          <el-button>{{ t('kit.buttons.default') }}</el-button>
          <el-button size="small">{{ t('kit.buttons.small') }}</el-button>
          <el-button circle :icon="Search" :aria-label="t('kit.buttons.icon')" />
          <el-button circle :icon="Download" :aria-label="t('kit.table.export')" />
          <el-button type="primary" circle :icon="Plus" :aria-label="t('kit.table.add')" />
        </div>
        <div class="section-form">
          <div class="kit-block-title">{{ t('kit.pills.hint') }}</div>
          <div class="kit-row">
            <span v-for="p in pillVariants" :key="p.cls" class="status-pill" :class="p.cls">
              <i class="dot" />{{ p.label }}
            </span>
          </div>
        </div>
      </div>
    </section>

    <!-- 表单与查询区 -->
    <section class="panel">
      <div class="panel-head">
        <div class="panel-title"><el-icon><Search /></el-icon>{{ t('kit.form.title') }}</div>
        <div class="panel-count">{{ t('kit.form.hint') }}</div>
      </div>
      <div class="panel-body">
        <el-form :model="query" label-position="top" @submit.prevent>
          <div class="filter-grid">
            <el-form-item :label="t('kit.form.keyword')">
              <el-input v-model="query.keyword" :placeholder="t('kit.form.keywordPh')" clearable :prefix-icon="Search" />
            </el-form-item>
            <el-form-item :label="t('kit.form.status')">
              <el-select v-model="query.status" clearable :placeholder="t('kit.form.status')">
                <el-option :label="t('kit.form.statusActive')" value="ENABLED" />
                <el-option :label="t('kit.form.statusDisabled')" value="DISABLED" />
              </el-select>
            </el-form-item>
            <el-form-item :label="t('kit.form.created')">
              <el-date-picker v-model="query.date" type="date" value-format="YYYY-MM-DD" :placeholder="t('kit.form.created')" />
            </el-form-item>
            <el-form-item>
              <div class="filter-actions">
                <el-button type="primary" :icon="Search" @click="notifySuccess">{{ t('kit.form.search') }}</el-button>
                <el-button @click="resetQuery">{{ t('kit.form.reset') }}</el-button>
              </div>
            </el-form-item>
          </div>
        </el-form>

        <div class="section-form">
          <div class="section-title">{{ t('kit.form.group') }}</div>
          <div class="filter-grid">
            <el-form-item :label="t('kit.form.name')" required>
              <el-input v-model="form.name" />
              <div class="form-hint">{{ t('kit.form.nameRule') }}</div>
            </el-form-item>
            <el-form-item :label="t('kit.form.owner')">
              <el-input v-model="form.owner" />
            </el-form-item>
            <el-form-item :label="t('kit.form.density')">
              <el-radio-group v-model="form.density">
                <el-radio value="standard">{{ t('kit.themes.standard') }}</el-radio>
                <el-radio value="compact">{{ t('kit.themes.compact') }}</el-radio>
              </el-radio-group>
            </el-form-item>
            <el-form-item :label="t('kit.form.switch')">
              <el-switch v-model="form.switchOn" :aria-label="t('kit.form.switch')" />
            </el-form-item>
          </div>
          <el-form-item :label="t('kit.form.remark')">
            <el-input v-model="form.remark" type="textarea" :rows="2" />
          </el-form-item>
        </div>
      </div>
    </section>

    <!-- 发丝线表格与分页 -->
    <section class="panel">
      <div class="panel-head">
        <div class="panel-title"><el-icon><Grid /></el-icon>{{ t('kit.table.title') }}</div>
        <div class="panel-extra">
          <el-button :icon="Download">{{ t('kit.table.export') }}</el-button>
          <el-button type="primary" :icon="Plus">{{ t('kit.table.add') }}</el-button>
        </div>
      </div>
      <div class="panel-count kit-hint-pad">{{ t('kit.table.hint') }}</div>
      <div class="panel-body panel-body--flush">
        <el-table :data="tableRows" style="width: 100%">
          <el-table-column prop="code" :label="t('kit.table.code')" width="170">
            <template #default="{ row }">
              <span class="mono cell-link" @click="onAction(row.code)">{{ row.code }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="name" :label="t('kit.table.name')" min-width="180">
            <template #default="{ row }">
              <span class="cell-strong">{{ row.name }}</span>
            </template>
          </el-table-column>
          <el-table-column :label="t('kit.table.status')" width="130">
            <template #default="{ row }">
              <span class="status-pill" :class="row.ok ? 'is-teal' : 'is-amber'">
                <i class="dot" />{{ row.ok ? t('kit.registry.stable') : t('kit.registry.pending') }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="updated" :label="t('kit.table.updated')" width="180">
            <template #default="{ row }">
              <span class="cell-muted">{{ row.updated }}</span>
            </template>
          </el-table-column>
          <el-table-column :label="t('kit.table.action')" width="150" fixed="right">
            <template #default>
              <el-button link type="primary" @click="onAction()">{{ t('kit.table.view') }}</el-button>
              <el-button link type="primary" @click="onAction()">{{ t('kit.table.edit') }}</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <div class="table-footer">
        <span class="panel-count">{{ t('kit.table.total', { n: tableRows.length }) }}</span>
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="pageSize"
          :page-sizes="UI_CONFIG.pagination.pageSizes"
          :layout="UI_CONFIG.pagination.layout"
          :total="tableRows.length"
        />
      </div>
    </section>

    <!-- 树 + 反馈与弹框 -->
    <div class="kit-two-col">
      <section class="panel">
        <div class="panel-head">
          <div class="panel-title"><el-icon><Folder /></el-icon>{{ t('kit.tree.title') }}</div>
          <div class="panel-count">{{ t('kit.tree.hint') }}</div>
        </div>
        <div class="panel-body">
          <el-input v-model="treeKw" :placeholder="t('kit.tree.ph')" clearable :prefix-icon="Search" />
          <div class="tree-body kit-tree">
            <el-tree
              ref="treeRef"
              :data="treeData"
              node-key="label"
              default-expand-all
              highlight-current
              :expand-on-click-node="false"
              :filter-node-method="filterNode"
              :props="{ label: 'label', children: 'children' }"
            >
              <template #default="{ data }">
                <span class="tree-node">
                  <el-icon class="tree-node__icon"><Folder /></el-icon>
                  <span>{{ data.label }}</span>
                  <span class="tree-node__badge">{{ data.count }}</span>
                </span>
              </template>
            </el-tree>
          </div>
        </div>
      </section>

      <section class="panel">
        <div class="panel-head">
          <div class="panel-title"><el-icon><Setting /></el-icon>{{ t('kit.feedback.title') }}</div>
          <div class="panel-count">{{ t('kit.feedback.hint') }}</div>
        </div>
        <div class="panel-body">
          <div class="kit-row">
            <el-button @click="notifySuccess">{{ t('kit.feedback.message') }}</el-button>
            <el-button @click="confirmDanger">{{ t('kit.feedback.confirm') }}</el-button>
            <el-button @click="dialogVisible = true">{{ t('kit.feedback.dialog') }}</el-button>
          </div>
          <div class="section-form">
            <div class="section-title">{{ t('kit.feedback.dialogTitle') }}</div>
            <p class="kit-para">{{ t('kit.feedback.body') }}</p>
          </div>
        </div>
      </section>
    </div>

    <!-- 组件登记表 -->
    <section class="panel">
      <div class="panel-head">
        <div class="panel-title"><el-icon><Grid /></el-icon>{{ t('kit.registry.title') }}</div>
        <div class="panel-count">{{ t('kit.registry.hint') }}</div>
      </div>
      <div class="panel-body panel-body--flush">
        <el-table :data="registry" style="width: 100%">
          <el-table-column prop="name" :label="t('kit.registry.name')" width="200">
            <template #default="{ row }">
              <span class="cell-strong">{{ row.name }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="owner" :label="t('kit.registry.owner')" width="300">
            <template #default="{ row }">
              <span class="mono">{{ row.owner }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="usage" :label="t('kit.registry.usage')" min-width="280">
            <template #default="{ row }">
              <span class="cell-muted">{{ row.usage }}</span>
            </template>
          </el-table-column>
          <el-table-column :label="t('kit.registry.status')" width="110">
            <template #default="{ row }">
              <span class="status-pill" :class="row.ok ? 'is-teal' : 'is-amber'">
                <i class="dot" />{{ row.ok ? t('kit.registry.stable') : t('kit.registry.pending') }}
              </span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </section>

    <el-dialog v-model="dialogVisible" :title="t('kit.feedback.dialogTitle')" width="500px">
      <el-alert :title="t('kit.feedback.dialogSub')" type="info" :closable="false" show-icon />
      <p class="kit-para" style="margin-top: 12px">{{ t('kit.feedback.body') }}</p>
      <template #footer>
        <el-button @click="dialogVisible = false">{{ t('kit.feedback.cancel') }}</el-button>
        <el-button type="primary" @click="submitDialog">{{ t('kit.feedback.submit') }}</el-button>
      </template>
    </el-dialog>

    <ThemeDrawer v-model="themeVisible" />
  </div>
</template>

<style scoped>
.kit-page {
  gap: 12px;
}

.kit-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(150px, 1fr));
  gap: 10px;
}

.kit-swatch {
  padding: 8px;
  border: 1px solid var(--line);
  border-radius: var(--radius-sm);
  background: var(--bg-2);
}

.kit-swatch .bar {
  height: 34px;
  border-radius: 5px;
  border: 1px solid var(--line);
}

.kit-swatch .name {
  margin-top: 7px;
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--text-2);
}

.kit-swatch .val {
  margin-top: 2px;
  font-size: 10.5px;
  color: var(--text-3);
  word-break: break-all;
}

.kit-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 22px;
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
  font-size: 11.5px;
  color: var(--text-3);
}

.kit-meta b {
  margin-right: 4px;
  font-weight: 600;
  color: var(--text-1);
}

.kit-theme-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(156px, 1fr));
  gap: 10px;
}

.kit-theme-preview {
  height: 26px;
  border-radius: 5px;
  border: 1px solid var(--line);
}

.kit-theme-name {
  margin-top: 8px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-1);
}

.kit-theme-id {
  font-size: 10.5px;
  color: var(--text-3);
}

.kit-theme-mode {
  margin-top: 4px;
  font-size: 11px;
  color: var(--text-3);
}

.kit-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.kit-row + .kit-row {
  margin-top: 12px;
}

.kit-block-title {
  margin-bottom: 10px;
  font-size: 11.5px;
  color: var(--text-3);
}

.kit-hint-pad {
  padding: 10px 16px 0;
}

.kit-two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  align-items: start;
}

.kit-tree {
  margin-top: 10px;
  padding: 4px 0 0;
  max-height: 300px;
}

.kit-tree :deep(.tree-node) {
  flex: 1;
  min-width: 0;
}

.kit-para {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.7;
  color: var(--text-2);
}

@media (max-width: 1080px) {
  .kit-two-col {
    grid-template-columns: 1fr;
  }
}
</style>
