<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useI18n } from 'vue-i18n';
import { useRouter } from 'vue-router';
import { markRaw } from 'vue';
import * as echarts from 'echarts';
import { User, OfficeBuilding, Key, Stamp, DataAnalysis, Plus } from '@element-plus/icons-vue';
import { hrmApi } from '@/api/hrm';
import { iamApi } from '@/api/iam';
import { useAuthStore } from '@/stores/auth';
import { useAppStore } from '@/stores/app';
import type { OrgHeadcount, OrganizationNode } from '@/api/types';

const { t } = useI18n();
const router = useRouter();
const auth = useAuthStore();
const app = useAppStore();

const loading = ref(true);
const headcounts = ref<Array<{ orgId: string; headcount: number; orgName: string }>>([]);
const orgTree = ref<OrganizationNode[]>([]);
const areaRef = ref<HTMLElement>();
const donutRef = ref<HTMLElement>();
let areaChart: echarts.ECharts | null = null;
let donutChart: echarts.ECharts | null = null;

const stats = ref([
  { key: 'statEmployees', num: 0, icon: markRaw(User), color: 'var(--teal)' },
  { key: 'statOrgs', num: 0, icon: markRaw(OfficeBuilding), color: 'var(--amber)' },
  { key: 'statAccounts', num: 0, icon: markRaw(Key), color: 'var(--blue)' },
  { key: 'statRoles', num: 0, icon: markRaw(Stamp), color: 'var(--violet)' },
]);

/** orgId → 组织名（org-headcount 只回 orgId+headcount，名称从组织树解析） */
const orgNameOf = (id: string): string => {
  let hit = '';
  const walk = (nodes: OrganizationNode[]) => {
    for (const n of nodes) {
      if (n.id === id) { hit = n.displayName; return; }
      walk(n.children);
      if (hit) return;
    }
  };
  walk(orgTree.value);
  return hit || `#${id}`;
};

const renderCharts = () => {
  if (!areaRef.value || !donutRef.value) return;
  const css = getComputedStyle(document.documentElement);
  const palette = css.getPropertyValue('--teal').trim() || '#0f9f82';
  const textColor = css.getPropertyValue('--text-3').trim() || '#6a8682';
  const borderColor = css.getPropertyValue('--line').trim() || 'rgba(14, 66, 58, .12)';
  const surface = css.getPropertyValue('--bg-3').trim() || '#ffffff';
  const chartPalette = ['--teal', '--amber', '--blue', '--violet', '--danger']
    .map((k) => css.getPropertyValue(k).trim())
    .filter(Boolean);

  areaChart?.dispose();
  donutChart?.dispose();

  areaChart = echarts.init(areaRef.value);
  areaChart.setOption({
    grid: { left: 8, right: 8, top: 24, bottom: 0, containLabel: true },
    tooltip: { trigger: 'axis' },
    xAxis: {
      type: 'category',
      data: headcounts.value.map((h) => h.orgName),
      axisLine: { lineStyle: { color: borderColor } },
      axisLabel: { color: textColor, fontSize: 11 },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: borderColor } },
      axisLabel: { color: textColor, fontSize: 11 },
    },
    series: [{
      type: 'line',
      smooth: true,
      symbol: 'circle',
      symbolSize: 7,
      data: headcounts.value.map((h) => h.headcount),
      lineStyle: { color: palette, width: 2.5 },
      itemStyle: { color: palette },
      areaStyle: {
        color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
          { offset: 0, color: palette + '3d' },
          { offset: 1, color: palette + '05' },
        ]),
      },
    }],
  });

  const top = [...headcounts.value].sort((a, b) => b.headcount - a.headcount).slice(0, 6);
  donutChart = echarts.init(donutRef.value);
  donutChart.setOption({
    color: chartPalette,
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, textStyle: { color: textColor, fontSize: 11 } },
    series: [{
      type: 'pie',
      radius: ['46%', '68%'],
      center: ['50%', '42%'],
      label: { show: false },
      data: top.map((h) => ({ name: h.orgName, value: h.headcount })),
      itemStyle: { borderColor: surface, borderWidth: 2 },
    }],
    graphic: [{
      type: 'text',
      left: 'center',
      top: '37%',
      style: {
        text: String(headcounts.value.reduce((s, h) => s + h.headcount, 0)),
        fontSize: 24,
        fontWeight: 700,
        fill: textColor,
        textAlign: 'center',
      },
    }],
  });
};

const resize = () => {
  areaChart?.resize();
  donutChart?.resize();
};

onMounted(async () => {
  window.addEventListener('resize', resize);
  try {
    // 按权限条件请求首页数据：无权限的管理接口直接跳过，避免 403 干扰普通用户。
    const canReport = auth.has('hrm:report:view');
    const canRole = auth.has('iam:role:view');
    const canOrg = auth.has('hrm:org:view');
    const canAccount = auth.has('iam:account:view');
    const [headcount, roles, orgs, accounts] = await Promise.all([
      canReport ? hrmApi.orgHeadcount().catch(() => [] as OrgHeadcount[]) : Promise.resolve([] as OrgHeadcount[]),
      canRole ? iamApi.listRoles().catch(() => []) : Promise.resolve([]),
      canOrg ? hrmApi.orgTree().catch(() => [] as OrganizationNode[]) : Promise.resolve([] as OrganizationNode[]),
      canAccount ? iamApi.listAccounts({ pageNum: 1, pageSize: 1 }).catch(() => null) : Promise.resolve(null),
    ]);
    orgTree.value = orgs;
    headcounts.value = headcount.map((h) => ({ ...h, orgName: orgNameOf(h.orgId) }));
    stats.value[0]!.num = headcount.reduce((s, h) => s + h.headcount, 0);
    // 组织数 = 全树节点数（org-headcount 只覆盖有人的组织）
    let orgTotal = 0;
    const countOrgs = (nodes: OrganizationNode[]) => {
      nodes.forEach((n) => { orgTotal++; countOrgs(n.children); });
    };
    countOrgs(orgs);
    stats.value[1]!.num = orgTotal;
    stats.value[2]!.num = accounts?.total ?? 0;
    stats.value[3]!.num = roles.length;
    loading.value = false;
    renderCharts();
  } catch {
    loading.value = false;
    renderCharts();
  }
});

/** 主题切换后图表颜色随 Flow tokens 重绘（demo 对齐） */
watch(() => [app.themeId, app.primary, app.dark], () => {
  if (areaRef.value && donutRef.value) renderCharts();
});

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize);
  areaChart?.dispose();
  donutChart?.dispose();
});

/** 快捷入口仅展示当前用户有权限访问的页面，避免点击后落入 403。 */
const quicks = computed(() =>
  [
    { path: '/hrm/org', key: 'org', icon: OfficeBuilding, permission: 'hrm:org:view' },
    { path: '/hrm/employee', key: 'employee', icon: User, permission: 'hrm:employee:view' },
    { path: '/iam/role', key: 'role', icon: Stamp, permission: 'iam:role:view' },
    { path: '/iam/account', key: 'account', icon: Key, permission: 'iam:account:view' },
  ].filter((q) => auth.has(q.permission)),
);

const todos = ref([
  { pill: 'warning', label: t('sysStatus.probation'), text: t('home.welcome') },
]);
</script>

<template>
  <div class="page-stack" v-loading="loading">
    <!-- KPI -->
    <div class="stat-grid">
      <div v-for="s in stats" :key="s.key" class="stat-card">
        <span class="ico" :style="{ '--accent': s.color }">
          <el-icon :size="22"><component :is="s.icon" /></el-icon>
        </span>
        <div>
          <div class="num">{{ s.num }}</div>
          <div class="lbl">{{ t(`home.${s.key}`) }}</div>
        </div>
      </div>
    </div>

    <!-- 图表 -->
    <div class="chart-grid">
      <div class="panel">
        <div class="panel__head">
          <span class="panel__title"><el-icon><DataAnalysis /></el-icon>{{ t('home.trend') }}</span>
        </div>
        <div class="panel__body"><div ref="areaRef" class="chart-box" /></div>
      </div>
      <div class="panel">
        <div class="panel__head">
          <span class="panel__title"><el-icon><OfficeBuilding /></el-icon>{{ t('home.structure') }}</span>
        </div>
        <div class="panel__body"><div ref="donutRef" class="chart-box" /></div>
      </div>
    </div>

    <!-- 快捷入口 + 待办 -->
    <div class="home-bottom">
      <div class="panel">
        <div class="panel__head">
          <span class="panel__title"><el-icon><Plus /></el-icon>{{ t('home.quick') }}</span>
        </div>
        <div class="panel__body">
          <div class="quick-grid">
            <div v-for="q in quicks" :key="q.path" class="quick-item" @click="router.push(q.path)">
              <el-icon class="qi-ico"><component :is="q.icon" /></el-icon>
              <span class="qi-txt">{{ t(`menu.${q.key}`) }}</span>
            </div>
          </div>
        </div>
      </div>
      <div class="panel">
        <div class="panel__head">
          <span class="panel__title"><el-icon><User /></el-icon>{{ t('home.todo') }}</span>
          <span class="panel__count">{{ auth.displayName }}</span>
        </div>
        <div class="panel__body">
          <div v-for="(todo, i) in todos" :key="i" class="todo-row">
            <span class="status-pill" :class="`is-${todo.pill}`"><i class="dot" />{{ todo.label }}</span>
            <span class="todo-row__text">{{ todo.text }}</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
