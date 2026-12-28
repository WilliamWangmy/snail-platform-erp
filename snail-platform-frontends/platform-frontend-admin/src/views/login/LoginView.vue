<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus';
import { User, Lock, OfficeBuilding, Setting, DataAnalysis, Medal, Key } from '@element-plus/icons-vue';
import { authApi } from '@/api/auth';
import { ApiError } from '@snail/shared';
import { useAuthStore } from '@/stores/auth';
import { UI_CONFIG } from '@/config/ui-config';
import type { LoginMethod } from '@/api/types';

const { t, locale } = useI18n();
const route = useRoute();
const router = useRouter();
const auth = useAuthStore();

const formRef = ref<FormInstance>();
const loading = ref(false);
const ssoLoading = ref(false);
const remember = ref(!!localStorage.getItem('snail_admin_username'));
/** 409 租户消歧后动态展开租户编码输入 */
const tenantHintVisible = ref(false);

const form = reactive({
  username: localStorage.getItem('snail_admin_username') ?? '',
  password: '',
  tenantCode: '',
});

/** 登录方式动态发现（GET /auth/login-methods，permit） */
const methods = ref<LoginMethod[]>([]);
const loginTab = ref<'password' | 'sso'>('password');
let methodsSeq = 0;
const SSO_CLIENT_ID = 'snail-platform-admin';
const SSO_PENDING_KEY = 'snail_admin_sso_pending';
interface SsoPending {
  state: string;
  sessionRef: string;
  clientId: string;
}

const rules: FormRules = {
  username: [{ required: true, message: t('login.usernamePlaceholder'), trigger: 'blur' }],
  password: [{ required: true, message: t('login.passwordPlaceholder'), trigger: 'blur' }],
};

/** 拉取当前租户可用登录方式；失败时保留账号密码入口。 */
const loadMethods = async () => {
  const seq = ++methodsSeq;
  try {
    const res = await authApi.loginMethods(form.tenantCode.trim() || undefined);
    // 租户编码切换时忽略过期响应，避免旧租户的登录方式覆盖当前选择。
    if (seq !== methodsSeq) return;
    methods.value = res.methods ?? [];
    const hasPwd = methods.value.some((m) => m.mode === 'PASSWORD' && m.enabled);
    const hasSso = methods.value.some((m) => m.mode === 'OIDC' && m.enabled);
    if (!hasPwd && hasSso) {
      loginTab.value = 'sso';
    }
    if (!hasSso && loginTab.value === 'sso') loginTab.value = 'password';
  } catch {
    if (seq !== methodsSeq) return;
    methods.value = [{ mode: 'PASSWORD', enabled: true, authorizationEndpoint: null }];
  }
};

/** 清掉回调 query，避免刷新或重试复用已消费的 code/state。 */
const clearCallbackQuery = async () => {
  const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '';
  await router.replace({ path: '/login', query: redirect ? { redirect } : {} });
};

/** 处理 SSO 回调：sessionStorage 中的 state 必须与回调一致，再向后端换码并签发平台令牌。 */
const handleSsoCallback = async (code: string, state: string): Promise<boolean> => {
  const raw = sessionStorage.getItem(SSO_PENDING_KEY);
  sessionStorage.removeItem(SSO_PENDING_KEY);
  let pending: SsoPending | null = null;
  try {
    pending = raw ? JSON.parse(raw) as SsoPending : null;
  } catch {
    pending = null;
  }
  if (!pending || pending.state !== state || !pending.sessionRef || !pending.clientId) {
    ElMessage.error(t('login.ssoSessionExpired'));
    return false;
  }
  ssoLoading.value = true;
  try {
    await clearCallbackQuery();
    const res = await authApi.callback({
      sessionRef: pending.sessionRef,
      code,
      state,
      clientId: pending.clientId,
    });
    // 强制改密状态由路由守卫统一处理：登录完成后进入 /change-password。
    finishLogin(res.accessToken);
    return true;
  } catch (e) {
    ElMessage.error(e instanceof ApiError ? e.message || e.code : t('error.network'));
    return false;
  } finally {
    ssoLoading.value = false;
  }
};

onMounted(async () => {
  const code = typeof route.query.code === 'string' ? route.query.code : '';
  const state = typeof route.query.state === 'string' ? route.query.state : '';
  if (code && state) {
    const handled = await handleSsoCallback(code, state);
    if (handled) return;
    await clearCallbackQuery();
  } else if (code || state) {
    ElMessage.error(t('login.ssoSessionExpired'));
    await clearCallbackQuery();
  }
  await loadMethods();
});

const switchLang = (l: 'zh-CN' | 'en-US') => {
  locale.value = l;
  localStorage.setItem('snail_admin_locale', l);
  document.documentElement.lang = l;
};

const submit = async () => {
  const valid = await formRef.value?.validate().then(() => true).catch(() => false);
  if (!valid) return;
  loading.value = true;
  try {
    const res = await authApi.login({
      username: form.username.trim(),
      password: form.password,
      tenantCode: form.tenantCode.trim() || undefined,
    });
    // mustChangePassword 由全局路由守卫按 /auth/me 的强改密标记统一拦截。
    finishLogin(res.accessToken);
  } catch (e) {
    // 409 租户消歧：动态显示租户编码输入并提示（对齐 TENANT_SELECTION_REQUIRED 契约）
    if (e instanceof ApiError && e.code === 'iam.login.tenant-selection-required') {
      tenantHintVisible.value = true;
      ElMessage.warning(t('login.tenantRequired'));
    } else if (e instanceof ApiError) {
      ElMessage.error(e.message || e.code);
    } else {
      ElMessage.error(t('error.network'));
    }
  } finally {
    loading.value = false;
  }
};

const finishLogin = (token: string) => {
  if (remember.value) localStorage.setItem('snail_admin_username', form.username.trim());
  else localStorage.removeItem('snail_admin_username');
  auth.setToken(token);
  const redirect = (route.query.redirect as string) || '/home';
  router.push(redirect);
};

/** SSO：GET /auth/login-url（PKCE）→ 跳转授权端点；回调由后端 /auth/callback 对账 */
const startSso = async () => {
  if (ssoLoading.value) return;
  ssoLoading.value = true;
  try {
    const methodRes = await authApi.loginMethods(form.tenantCode.trim() || undefined);
    methods.value = methodRes.methods ?? [];
    const oidcEnabled = methods.value.some((m) => m.mode === 'OIDC' && m.enabled);
    if (!oidcEnabled) {
      ElMessage.warning(t('login.ssoUnavailable'));
      return;
    }
    const res = await authApi.loginUrl(SSO_CLIENT_ID, `${window.location.origin}/login`);
    const url = new URL(res.authorizationUrl, window.location.origin);
    const state = url.searchParams.get('state');
    if (!state) throw new Error('missing state in authorization url');
    const pending: SsoPending = { state, sessionRef: res.sessionRef, clientId: SSO_CLIENT_ID };
    sessionStorage.setItem(SSO_PENDING_KEY, JSON.stringify(pending));
    window.location.assign(url.toString());
  } catch (e) {
    ElMessage.error(e instanceof ApiError ? e.message || e.code : t('login.ssoUnavailable'));
  } finally {
    ssoLoading.value = false;
  }
};

const forgot = () =>
  ElMessageBox.alert(t('login.forgotTip'), t('login.forgot'), { confirmButtonText: t('common.confirm') });
</script>

<template>
  <div class="login-page">
    <div class="login-lang">
      <el-dropdown trigger="click" @command="switchLang">
        <span class="header-action" style="color:#fff;">{{ locale === 'en-US' ? 'EN' : '中文' }}</span>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="zh-CN">中文</el-dropdown-item>
            <el-dropdown-item command="en-US">English</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>

    <div class="login-card">
      <!-- 品牌区 -->
      <div class="login-brand">
        <div class="logo"><span class="logo-mark" style="background:rgba(255,255,255,.18);">S</span>{{ UI_CONFIG.brand }}</div>
        <h1>{{ t('login.slogan') }}</h1>
        <p class="brand-desc">{{ t('login.sloganDesc') }}</p>
        <div class="brand-feats">
          <div class="brand-feat">
            <span class="bf-ico"><el-icon><OfficeBuilding /></el-icon></span>
            <div>
              <div class="bf-t">{{ t('login.feat1Title') }}</div>
              <div class="bf-d">{{ t('login.feat1Desc') }}</div>
            </div>
          </div>
          <div class="brand-feat">
            <span class="bf-ico"><el-icon><Setting /></el-icon></span>
            <div>
              <div class="bf-t">{{ t('login.feat2Title') }}</div>
              <div class="bf-d">{{ t('login.feat2Desc') }}</div>
            </div>
          </div>
          <div class="brand-feat">
            <span class="bf-ico"><el-icon><Medal /></el-icon></span>
            <div>
              <div class="bf-t">{{ t('login.feat3Title') }}</div>
              <div class="bf-d">{{ t('login.feat3Desc') }}</div>
            </div>
          </div>
          <div class="brand-feat">
            <span class="bf-ico"><el-icon><DataAnalysis /></el-icon></span>
            <div>
              <div class="bf-t">{{ t('login.feat4Title') }}</div>
              <div class="bf-d">{{ t('login.feat4Desc') }}</div>
            </div>
          </div>
        </div>
        <div class="foot">© 2026 Snail Platform · {{ UI_CONFIG.brand }}</div>
      </div>

      <!-- 表单区 -->
      <div class="login-form-pane">
        <h2>{{ t('login.title') }}</h2>
        <p class="sub">{{ t('login.sub') }}</p>

        <div style="margin-bottom:14px;">
          <div style="margin-bottom:6px;font-size:14px;">{{ t('login.tenant') }}</div>
          <el-input
            v-model="form.tenantCode"
            :placeholder="t('login.tenantPlaceholder')"
            :prefix-icon="OfficeBuilding"
            clearable
            @change="loadMethods"
          />
          <div v-if="tenantHintVisible" class="field-hint">{{ t('login.tenantRequired') }}</div>
        </div>

        <el-tabs v-model="loginTab" class="login-tabs">
          <!-- 账号密码（POST /auth/login 契约：409 租户消歧 / 错误码直出） -->
          <el-tab-pane :label="t('login.pwdTab')" name="password">
            <el-form ref="formRef" :model="form" :rules="rules" label-position="top" size="large" @keyup.enter="submit">
              <el-form-item :label="t('login.username')" prop="username">
                <el-input v-model="form.username" :placeholder="t('login.usernamePlaceholder')" :prefix-icon="User" autocomplete="username" />
              </el-form-item>
              <el-form-item :label="t('login.password')" prop="password">
                <el-input v-model="form.password" type="password" :placeholder="t('login.passwordPlaceholder')" :prefix-icon="Lock" show-password autocomplete="current-password" />
              </el-form-item>
              <el-checkbox v-model="remember" :label="t('login.remember')" />
              <el-button class="submit-btn" type="primary" size="large" :loading="loading" @click="submit">
                {{ t('login.submit') }}
              </el-button>
            </el-form>
          </el-tab-pane>

          <!-- SSO（GET /auth/login-url + POST /auth/callback，PKCE） -->
          <el-tab-pane v-if="methods.some((m) => m.mode === 'OIDC' && m.enabled)" :label="t('login.ssoTab')" name="sso">
            <div class="sso-box">
              <el-icon class="sso-ico" :size="42"><Key /></el-icon>
              <div class="sso-t">{{ t('login.ssoTitle') }}</div>
              <div class="sso-d">{{ t('login.ssoDesc') }}</div>
              <el-button type="primary" size="large" style="margin-top:20px;" :loading="ssoLoading" @click="startSso">
                {{ t('login.ssoButton') }}
              </el-button>
            </div>
          </el-tab-pane>
        </el-tabs>

        <div class="login-foot">
          <el-link type="primary" underline="never" @click="forgot">{{ t('login.forgot') }}</el-link>
        </div>
      </div>
    </div>

  </div>
</template>
