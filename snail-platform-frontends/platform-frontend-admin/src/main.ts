import { createApp } from 'vue';
import { createPinia } from 'pinia';
import ElementPlus from 'element-plus';
import * as ElementPlusIconsVue from '@element-plus/icons-vue';
import App from './App.vue';
import router from './router';
import { i18n } from './i18n';
import { useAppStore } from './stores/app';
import { useAuthStore } from './stores/auth';
import { UI_CONFIG } from './config/ui-config';
import './styles';

const app = createApp(App);

app.use(createPinia());
app.use(router);
app.use(i18n);

// Element Plus 全量注册（设计文档 §2：避免 unplugin 复杂度，包体优化延后）
app.use(ElementPlus, { size: UI_CONFIG.componentSize });
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component);
}

// 主题：恢复持久化主题 → syncDom（坑位 #2/#5 的统一修复入口）
const appStore = useAppStore();
const saved = appStore.builtinThemes.find((t) => t.id === appStore.themeId)
  ?? appStore.customThemes.find((t) => t.id === appStore.themeId);
if (saved) appStore.applyTheme(saved, false);
else appStore.syncDom();

// 登录态恢复：有令牌先取 /auth/me，失败清令牌（路由守卫兜底）
const auth = useAuthStore();
if (auth.isLoggedIn) {
  auth.fetchMe().catch(() => auth.clear());
}

app.mount('#app');
