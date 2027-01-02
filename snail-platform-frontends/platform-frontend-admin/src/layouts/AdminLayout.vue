<script setup lang="ts">
import { computed, ref, watch, type Component } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { ElMessage } from 'element-plus';
import {
  Fold, Expand, Search, Bell, FullScreen, Setting, Moon, Sunny, SwitchButton, Refresh, Close,
  HomeFilled, OfficeBuilding, Stamp, Share, Key, Grid, Menu,
} from '@element-plus/icons-vue';
import { useAppStore } from '@/stores/app';
import { useAuthStore } from '@/stores/auth';
import { authApi } from '@/api/auth';
import { resetDynamicRoutes } from '@/router';
import type { MenuTreeNode } from '@/api/types';
import ThemeDrawer from '@/layouts/ThemeDrawer.vue';

const { t, te, locale } = useI18n();
const route = useRoute();
const router = useRouter();
const app = useAppStore();
const auth = useAuthStore();

const viewKey = ref(0);
const searchKw = ref('');
const themeVisible = ref(false);
const domain = ref('platform');

/** 侧边栏展示节点：key 唯一、path 可导航、label 直接展示后端菜单名。 */
interface DisplayMenu {
  key: string;
  path: string;
  icon: string;
  label: string;
  children?: DisplayMenu[];
}

interface DisplayGroup {
  title: string;
  icon: Component;
  items: DisplayMenu[];
}

/** 后端图标名（AntD 风格）→ Element Plus 图标名；未命中按类型给通用图标。 */
const iconMap: Record<string, string> = {
  SafetyOutlined: 'Lock',
  TeamOutlined: 'User',
  AppstoreOutlined: 'Grid',
  AuditOutlined: 'Stamp',
};

const displayIcon = (node: MenuTreeNode): string =>
  iconMap[node.icon ?? ''] ?? (node.menuType === 'DIRECTORY' ? 'Folder' : 'Document');

/** 菜单文案国际化转换点：语言包存在 `menu.<code>` 键时走前端 i18n，否则回退后端菜单名。 */
const menuLabel = (node: MenuTreeNode): string =>
  te(`menu.${node.code}`) ? t(`menu.${node.code}`) : node.name;

/** 工作台入口始终保留在侧边栏首位。 */
const homeMenu = (): DisplayMenu => ({ key: 'home', path: '/home', icon: 'HomeFilled', label: t('menu.home') });

/** 后端菜单树 → 展示树：跳过 BUTTON 与隐藏节点，保留层级结构（最多三级）。 */
const toDisplayMenus = (nodes: MenuTreeNode[]): DisplayMenu[] =>
  nodes
    .filter((n) => n.menuType !== 'BUTTON' && n.visible && n.status === 'ENABLED')
    .map((n) => ({
      key: n.code,
      path: n.path ?? '',
      icon: displayIcon(n),
      label: menuLabel(n),
      children: n.children?.length ? toDisplayMenus(n.children) : undefined,
    }))
    .filter((m) => (m.children?.length ?? 0) > 0 || !!m.path);

/** 静态入口：不依赖后端 /menus/my 下发，始终可见（组件总览，设计文档 V2.0 §9.1）。 */
const staticMenus = (): DisplayMenu[] => [
  { key: 'ui-kit', path: '/ui/kit', icon: 'Grid', label: t('menu.kit') },
];

/** 侧边栏菜单：优先 /menus/my 下发的授权树；为空时回退静态路由按权限过滤兜底。 */
const menus = computed<DisplayMenu[]>(() => {
  if (auth.menuTree.length) return [homeMenu(), ...toDisplayMenus(auth.menuTree), ...staticMenus()];
  const children = router.options.routes.find((r) => r.path === '/')?.children ?? [];
  return [
    homeMenu(),
    ...children
      .filter(
        (r) =>
          r.meta?.menuKey &&
          r.meta?.menuKey !== 'home' &&
          r.path !== 'ui/kit' &&
          (!r.meta?.permission || auth.has(r.meta.permission as string)),
      )
      .map((r) => ({
        key: r.meta?.menuKey as string,
        path: '/' + (r.path as string),
        icon: r.meta?.icon as string,
        label: t(`menu.${r.meta?.menuKey}`),
      })),
    ...staticMenus(),
  ];
});

/** 展示树拍平为可搜索叶子项（目录不可导航，搜索只列页面）。 */
const flattenLeaves = (list: DisplayMenu[]): DisplayMenu[] =>
  list.flatMap((m) => (m.children?.length ? flattenLeaves(m.children) : [m]));

const flatMenus = computed(() => flattenLeaves(menus.value));

const searchedMenus = computed(() =>
  flatMenus.value.filter(
    (m) => !searchKw.value || m.label.includes(searchKw.value) || m.path.includes(searchKw.value),
  ),
);

/** 顶栏业务域（设计文档 V2.0 §7：顶栏业务域 + 侧栏多级菜单混合形态） */
const domains = [
  { key: 'platform', label: '平台总览', icon: HomeFilled },
  { key: 'hrm', label: '组织人事', icon: OfficeBuilding },
  { key: 'iam', label: '身份权限', icon: Stamp },
  { key: 'approval', label: '审批中心', icon: Share },
];

const domainLabel = computed(() => domains.find((d) => d.key === domain.value)?.label ?? '平台总览');

/** 后端动态菜单按路径/名称归入四个业务域，避免全部堆在「平台总览」侧栏。 */
const domainOf = (m: DisplayMenu): string => {
  if (/\/approval\//.test(m.path) || /审批|流程|委托|会签/.test(m.label)) return 'approval';
  if (/\/iam\//.test(m.path) || /角色|账号|权限|菜单|租户|登录|审计|字典|编号/.test(m.label)) return 'iam';
  if (/\/hrm\//.test(m.path) || /组织|员工|岗位|人事|编制|异动/.test(m.label)) return 'hrm';
  return 'platform';
};

/** 按业务域归纳侧栏菜单；每个域末尾的「其他菜单」承接跨类项，保证后端动态入口不丢失。 */
const sideGroups = computed<Record<string, DisplayGroup[]>>(() => {
  const all = flatMenus.value;
  const bucket: Record<string, DisplayMenu[]> = { platform: [], hrm: [], iam: [], approval: [] };
  all.forEach((m) => bucket[domainOf(m)]?.push(m));

  const groupsOf = (key: string) => {
    const used = new Set<string>();
    const take = (pred: (m: DisplayMenu) => boolean): DisplayMenu[] => {
      const hit = (bucket[key] ?? []).filter((m) => !used.has(m.path) && pred(m));
      hit.forEach((m) => used.add(m.path));
      return hit;
    };
    const rest = (): DisplayMenu[] => (bucket[key] ?? []).filter((m) => !used.has(m.path));
    return { take, rest };
  };

  const p = groupsOf('platform');
  const h = groupsOf('hrm');
  const i = groupsOf('iam');
  const a = groupsOf('approval');
  const match = (patterns: RegExp[]) => (m: DisplayMenu) =>
    patterns.some((re) => re.test(m.path) || re.test(m.label));

  return {
    platform: [
      { title: '工作台', icon: Grid, items: p.take(match([/^\/home$/])) },
      { title: '常用入口', icon: Menu, items: p.take(match([/\/hrm\/org/, /\/hrm\/employee/, /\/iam\/role/, /\/iam\/account/, /组织管理|员工管理|角色权限|账号管理/])) },
      { title: '审批快捷', icon: Share, items: p.take(match([/\/approval\/todo/, /\/approval\/models/, /审批待办|流程模型/])) },
      { title: '平台配置', icon: Menu, items: p.rest() },
    ].filter((g) => g.items.length),
    hrm: [
      { title: '组织人事', icon: OfficeBuilding, items: h.take(() => true) },
    ].filter((g) => g.items.length),
    iam: [
      { title: '账号与认证', icon: Key, items: i.take(match([/\/iam\/account/, /账号/])) },
      { title: '权限与授权', icon: Stamp, items: i.rest() },
    ].filter((g) => g.items.length),
    approval: [
      { title: '审批办理', icon: Share, items: a.take(match([/\/approval\/(todo|done|started|cc|notifications)/, /待办|已办|我发起|抄送|消息/])) },
      { title: '流程配置', icon: Setting, items: a.rest() },
    ].filter((g) => g.items.length),
  };
});

/** 当前路由自动定位所属业务域（刷新/深链也保持准确） */
watch(
  () => route.path,
  (p) => {
    if (/\/approval\//.test(p)) domain.value = 'approval';
    else if (/\/iam\//.test(p)) domain.value = 'iam';
    else if (/\/hrm\//.test(p)) domain.value = 'hrm';
    else domain.value = 'platform';
  },
  { immediate: true },
);

const switchDomain = (key: string) => {
  domain.value = key;
  const first = sideGroups.value[key]?.[0]?.items[0];
  if (first) router.push(first.path);
};

/** tags-view：访问过即成签，首页固定不可关 */
const visitedList = ref<Array<{ path: string; label: string; fixed?: boolean }>>([
  { path: '/home', label: '', fixed: true },
]);

watch(
  () => route.path,
  (p) => {
    if (p === '/login') return;
    const label = (route.meta?.title as string) ?? t(`menu.${route.meta?.menuKey ?? 'home'}`);
    const existing = visitedList.value.find((v) => v.path === p);
    if (existing) existing.label = label;
    else visitedList.value.push({ path: p, label });
    if (visitedList.value[0]) visitedList.value[0].label = t('menu.home');
  },
  { immediate: true },
);

const closeTag = (p: string) => {
  if (p === '/home') return;
  visitedList.value = visitedList.value.filter((v) => v.path !== p);
  if (route.path === p) {
    const last = visitedList.value[visitedList.value.length - 1];
    router.push(last?.path ?? '/home');
  }
};

const isActive = (path: string) => route.path === path || (path !== '/home' && route.path.startsWith(path + '/'));

const refresh = () => {
  viewKey.value++;
  ElMessage.success(t('common.refresh'));
};

const toggleFullscreen = () => {
  if (document.fullscreenElement) void document.exitFullscreen();
  else void document.documentElement.requestFullscreen();
};

const switchLang = (l: 'zh-CN' | 'en-US') => {
  locale.value = l;
  localStorage.setItem('snail_admin_locale', l);
  document.documentElement.lang = l;
};

const goMenu = (m: { path: string }) => {
  app.searchVisible = false;
  searchKw.value = '';
  router.push(m.path);
};

/** 登出：POST /auth/logout（best-effort）→ 清本地会话与动态路由 */
const onUserCmd = async (cmd: string | object) => {
  if (cmd === 'logout') {
    try {
      await authApi.logout(`${window.location.origin}/login`);
    } catch {
      /* 会话清理为 best-effort，登出不应被后端失败阻塞 */
    }
    auth.clear();
    resetDynamicRoutes();
    ElMessage.success(t('common.logout'));
    router.push('/login');
  }
};
</script>

<template>
  <div class="flow-shell">
    <!-- 顶栏：品牌 + 业务域 + 工具区 -->
    <header class="flow-topbar">
      <div class="brand" @click="router.push('/home')">
        <span class="brand-mark">S</span>
        <div>
          <div class="brand-name">Snail ERP</div>
          <div class="brand-sub">PLATFORM CONSOLE</div>
        </div>
      </div>
      <nav class="top-nav">
        <div
          v-for="d in domains"
          :key="d.key"
          class="nav-item"
          :class="{ active: domain === d.key }"
          @click="switchDomain(d.key)"
        >
          <el-icon :size="14"><component :is="d.icon" /></el-icon>
          <span>{{ d.label }}</span>
        </div>
      </nav>
      <div class="header-tools">
        <el-tooltip :content="t('theme.title')" placement="bottom">
          <span class="icon-btn" :aria-label="t('theme.title')" @click="themeVisible = true">
            <el-icon :size="16"><Setting /></el-icon>
          </span>
        </el-tooltip>
        <el-tooltip :content="t('common.menuSearch')" placement="bottom">
          <span class="icon-btn" :aria-label="t('common.menuSearch')" @click="app.searchVisible = true">
            <el-icon :size="16"><Search /></el-icon>
          </span>
        </el-tooltip>
        <el-tooltip :content="t('common.refresh')" placement="bottom">
          <span class="icon-btn" :aria-label="t('common.refresh')" @click="refresh">
            <el-icon :size="16"><Refresh /></el-icon>
          </span>
        </el-tooltip>
        <el-dropdown trigger="click">
          <span class="icon-btn" :aria-label="t('common.notify')">
            <el-icon :size="16"><Bell /></el-icon>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <div class="notify-empty">{{ t('common.notifyEmpty') }}</div>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <el-tooltip :content="t('common.fullscreen')" placement="bottom">
          <span class="icon-btn" :aria-label="t('common.fullscreen')" @click="toggleFullscreen">
            <el-icon :size="16"><FullScreen /></el-icon>
          </span>
        </el-tooltip>
        <el-tooltip :content="app.dark ? t('common.lightMode') : t('common.darkMode')" placement="bottom">
          <span
            class="icon-btn"
            :aria-label="app.dark ? t('common.lightMode') : t('common.darkMode')"
            @click="app.toggleDark()"
          >
            <el-icon :size="16"><Sunny v-if="app.dark" /><Moon v-else /></el-icon>
          </span>
        </el-tooltip>
        <el-tooltip :content="t('common.collapse')" placement="bottom">
          <span class="icon-btn" :aria-label="t('common.collapse')" @click="app.toggleCollapse()">
            <el-icon :size="16"><Expand v-if="app.collapsed" /><Fold v-else /></el-icon>
          </span>
        </el-tooltip>
        <el-dropdown trigger="click" @command="switchLang">
          <span class="user-chip lang-chip">{{ locale === 'en-US' ? 'EN' : '中文' }}</span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="zh-CN">中文</el-dropdown-item>
              <el-dropdown-item command="en-US">English</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <el-dropdown trigger="click" @command="onUserCmd">
          <span class="user-chip">
            <span class="avatar">{{ (auth.displayName || auth.me?.username || 'U').slice(0, 1).toUpperCase() }}</span>
            <span>{{ auth.displayName || auth.me?.username || '-' }}</span>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="logout">
                <el-icon><SwitchButton /></el-icon>{{ t('common.logout') }}
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </header>

    <div class="flow-body">
      <!-- 侧栏：分组多级菜单 -->
      <aside class="flow-aside" :class="{ 'is-collapsed': app.collapsed }">
        <div class="aside-caption">{{ domainLabel }}</div>
        <div class="aside-menu">
          <div v-for="g in sideGroups[domain] || []" :key="g.title" class="aside-group">
            <div class="aside-group-title">
              <el-icon :size="13"><component :is="g.icon" /></el-icon>
              <span>{{ g.title }}</span>
            </div>
            <div
              v-for="m in g.items"
              :key="m.key"
              class="aside-item"
              :class="{ active: isActive(m.path) }"
              :title="m.label"
              @click="router.push(m.path)"
            >
              <el-icon :size="14"><component :is="m.icon" /></el-icon>
              <span>{{ m.label }}</span>
            </div>
          </div>
        </div>
      </aside>

      <!-- 主内容区 -->
      <div class="flow-main">
        <div class="tags-view">
          <span
            v-for="tag in visitedList"
            :key="tag.path"
            class="tag-item"
            :class="{ 'is-active': route.path === tag.path }"
            @click="router.push(tag.path)"
          >
            {{ tag.label }}
            <el-icon v-if="!tag.fixed" class="tag-close" :size="10" @click.stop="closeTag(tag.path)">
              <Close />
            </el-icon>
          </span>
        </div>

        <main class="flow-content">
          <router-view :key="viewKey" />
        </main>
      </div>
    </div>

    <!-- 菜单搜索 -->
    <el-dialog v-model="app.searchVisible" :title="t('common.menuSearch')" width="440px">
      <el-input v-model="searchKw" :placeholder="t('common.menuSearch')" clearable autofocus />
      <div style="margin-top:10px;">
        <div v-for="m in searchedMenus" :key="m.path" class="menu-search-item" @click="goMenu(m)">
          {{ m.label }} <span class="cell-muted">{{ m.path }}</span>
        </div>
        <el-empty v-if="!searchedMenus.length" :description="t('common.empty')" :image-size="60" />
      </div>
    </el-dialog>

    <!-- 主题设置抽屉 -->
    <ThemeDrawer v-model="themeVisible" />
  </div>
</template>
