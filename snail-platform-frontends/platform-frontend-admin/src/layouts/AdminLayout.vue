<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { ElMessage } from 'element-plus';
import {
  Fold, Expand, Search, Bell, FullScreen, Setting, Moon, Sunny, SwitchButton, User, Refresh, Close,
} from '@element-plus/icons-vue';
import { useAppStore } from '@/stores/app';
import { useAuthStore } from '@/stores/auth';
import { authApi } from '@/api/auth';
import ThemeDrawer from '@/layouts/ThemeDrawer.vue';

const { t, locale } = useI18n();
const route = useRoute();
const router = useRouter();
const app = useAppStore();
const auth = useAuthStore();

const viewKey = ref(0);
const searchKw = ref('');
const themeVisible = ref(false);

/** 菜单 = 静态路由 children 按权限过滤（权限码对齐后端 @RequiresPermission）。
 *  后端 /menus/my 树已下发时由路由守卫侧合并；此处为最小可用兜底。 */
const menus = computed(() => {
  const children = router.options.routes.find((r) => r.path === '/')?.children ?? [];
  return children
    .filter((r) => r.meta?.menuKey && (!r.meta?.permission || auth.has(r.meta.permission as string)))
    .map((r) => ({
      path: '/' + r.path,
      key: r.meta?.menuKey as string,
      icon: r.meta?.icon as string,
    }));
});

const flatMenus = computed(() => menus.value.map((m) => ({ ...m, label: t(`menu.${m.key}`) })));

const searchedMenus = computed(() =>
  flatMenus.value.filter(
    (m) => !searchKw.value || m.label.includes(searchKw.value) || m.path.includes(searchKw.value),
  ),
);

const activePath = computed(() => route.path);

/** tags-view：访问过即成签，首页固定不可关 */
const visitedList = ref<Array<{ path: string; label: string; fixed?: boolean }>>([
  { path: '/home', label: '', fixed: true },
]);

watch(
  () => route.path,
  (p) => {
    if (p === '/login') return;
    const label = t(`menu.${route.meta?.menuKey ?? 'home'}`);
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

/** 登出：POST /auth/logout（best-effort）→ 清本地会话 */
const onUserCmd = async (cmd: string | object) => {
  if (cmd === 'logout') {
    try {
      await authApi.logout(`${window.location.origin}/login`);
    } catch {
      /* 会话清理为 best-effort，登出不应被后端失败阻塞 */
    }
    auth.clear();
    ElMessage.success(t('common.logout'));
    router.push('/login');
  }
};
</script>

<template>
  <div class="layout">
    <!-- 侧边栏 -->
    <aside class="layout-aside" :class="{ 'is-collapsed': app.collapsed }">
      <div class="layout-logo">
        <span class="logo-mark">S</span>
        <span class="logo-text">Snail ERP</span>
      </div>
      <el-menu :default-active="activePath" :collapse="app.collapsed" :collapse-transition="false" router>
        <el-menu-item v-for="m in menus" :key="m.key" :index="m.path">
          <el-icon><component :is="m.icon" /></el-icon>
          <template #title>{{ t(`menu.${m.key}`) }}</template>
        </el-menu-item>
      </el-menu>
    </aside>

    <!-- 主面板 -->
    <div class="layout-main-pane">
      <header class="layout-header">
        <el-icon class="header-action" size="18" :aria-label="t('common.collapse')" @click="app.toggleCollapse()">
          <Expand v-if="app.collapsed" />
          <Fold v-else />
        </el-icon>
        <el-tooltip :content="t('common.menuSearch')" placement="bottom">
          <el-icon class="header-action" size="18" :aria-label="t('common.menuSearch')" @click="app.searchVisible = true">
            <Search />
          </el-icon>
        </el-tooltip>
        <el-tooltip :content="t('common.refresh')" placement="bottom">
          <el-icon class="header-action" size="18" :aria-label="t('common.refresh')" @click="refresh">
            <Refresh />
          </el-icon>
        </el-tooltip>

        <span class="spacer" />

        <el-tooltip :content="app.dark ? t('common.lightMode') : t('common.darkMode')" placement="bottom">
          <el-icon
            class="header-action"
            size="18"
            :aria-label="app.dark ? t('common.lightMode') : t('common.darkMode')"
            @click="app.toggleDark()"
          >
            <Moon v-if="!app.dark" />
            <Sunny v-else />
          </el-icon>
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
        <el-dropdown trigger="click">
          <span class="user-chip" :aria-label="t('common.notify')">
            <el-icon :size="18"><Bell /></el-icon>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <div class="notify-empty">{{ t('common.notifyEmpty') }}</div>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <el-tooltip :content="t('common.fullscreen')" placement="bottom">
          <el-icon class="header-action" size="18" :aria-label="t('common.fullscreen')" @click="toggleFullscreen">
            <FullScreen />
          </el-icon>
        </el-tooltip>
        <el-tooltip :content="t('theme.title')" placement="bottom">
          <el-icon class="header-action" size="18" :aria-label="t('theme.title')" @click="themeVisible = true">
            <Setting />
          </el-icon>
        </el-tooltip>

        <el-dropdown trigger="click" @command="onUserCmd">
          <span class="user-chip">
            <el-icon><User /></el-icon>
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
      </header>

      <!-- tags-view -->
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

      <main class="layout-content">
        <router-view :key="viewKey" />
      </main>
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

<style scoped>
.user-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  font-size: 13px;
  padding: 4px 10px;
  border-radius: 6px;
}

.lang-chip { font-weight: 600; }

.user-chip:hover {
  background: var(--el-fill-color-light);
  color: var(--snail-primary);
}

.notify-empty {
  padding: 8px 16px;
  font-size: 13px;
  color: var(--snail-text-secondary);
}

.menu-search-item {
  padding: 9px 12px;
  font-size: 13px;
  border-radius: 6px;
  cursor: pointer;
  display: flex;
  justify-content: space-between;
}

.menu-search-item:hover {
  background: var(--snail-soft);
  color: var(--snail-primary);
}
</style>
