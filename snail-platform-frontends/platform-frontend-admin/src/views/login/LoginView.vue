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
const pwdFormRef = ref<FormInstance>();
const loading = ref(false);
const pwdVisible = ref(false);
const pwdLoading = ref(false);
const remember = ref(!!localStorage.getItem('snail_admin_username'));
/** 409 租户消歧后动态展开租户编码输入 */
const tenantHintVisible = ref(false);

const form = reactive({
  username: localStorage.getItem('snail_admin_username') ?? '',
  password: '',
  tenantCode: '',
});

const pwdForm = reactive({ current: '', next: '', confirm: '' });

/** 登录方式动态发现（GET /auth/login-methods，permit） */
const methods = ref<LoginMethod[]>([]);
const loginTab = ref<'password' | 'sso'>('password');

const PWD_COMPLEXITY = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).{10,128}$/;

const rules: FormRules = {
  username: [{ required: true, message: t('login.usernamePlaceholder'), trigger: 'blur' }],
  password: [{ required: true, message: t('login.passwordPlaceholder'), trigger: 'blur' }],
};

const pwdRules: FormRules = {
  current: [{ required: true, message: t('changePwd.current'), trigger: 'blur' }],
  next: [
    { required: true, message: t('changePwd.next'), trigger: 'blur' },
    {
      validator: (_r, v, cb) => {
        if (!v || PWD_COMPLEXITY.test(v)) cb();
        else cb(new Error(t('changePwd.errWeak')));
      },
      trigger: 'blur',
    },
  ],
  confirm: [
    { required: true, message: t('changePwd.confirm'), trigger: 'blur' },
    {
      validator: (_r, v, cb) => {
        if (!v || v === pwdForm.next) cb();
        else cb(new Error(t('changePwd.errConfirm')));
      },
      trigger: 'blur',
    },
  ],
};

onMounted(async () => {
  try {
    const res = await authApi.loginMethods(form.tenantCode || undefined);
    methods.value = res.methods ?? [];
    const hasPwd = methods.value.some((m) => m.mode === 'PASSWORD' && m.enabled);
    if (!hasPwd && methods.value.some((m) => m.mode === 'OIDC' && m.enabled)) {
      loginTab.value = 'sso';
    }
  } catch {
    methods.value = [{ mode: 'PASSWORD', enabled: true, authorizationEndpoint: null }];
  }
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
    if (res.mustChangePassword) {
      auth.setToken(res.accessToken);
      await auth.fetchMe();
      pwdVisible.value = true;
      return;
    }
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

/** 强改密：POST /account/{id}/password/change 成功后清会话重新登录 */
const savePwd = async () => {
  const valid = await pwdFormRef.value?.validate().then(() => true).catch(() => false);
  if (!valid) return;
  pwdLoading.value = true;
  try {
    const me = auth.me ?? (await auth.fetchMe());
    await authApi.changePassword(me.accountId, { oldPassword: pwdForm.current, newPassword: pwdForm.next });
    pwdVisible.value = false;
    auth.clear();
    form.password = '';
    ElMessage.success(t('changePwd.ok'));
  } catch (e) {
    ElMessage.error(e instanceof ApiError ? e.message || e.code : t('error.network'));
  } finally {
    pwdLoading.value = false;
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
  try {
    const res = await authApi.loginUrl('snail-platform-admin', `${window.location.origin}/login`);
    window.location.href = res.authorizationUrl;
  } catch {
    ElMessage.error(t('error.network'));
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
              <el-form-item v-if="tenantHintVisible" :label="t('login.tenant')" prop="tenantCode">
                <el-input v-model="form.tenantCode" :placeholder="t('login.tenantPlaceholder')" :prefix-icon="OfficeBuilding" />
                <div class="field-hint">{{ t('login.tenantRequired') }}</div>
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
              <el-button type="primary" size="large" style="margin-top:20px;" @click="startSso">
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

    <!-- 强改密弹窗（mustChangePassword=true，受限令牌） -->
    <el-dialog v-model="pwdVisible" :title="t('changePwd.title')" width="520px" :close-on-click-modal="false" :show-close="false">
      <el-alert :title="t('changePwd.reason')" type="warning" show-icon :closable="false" style="margin-bottom:16px;" />
      <el-form ref="pwdFormRef" :model="pwdForm" :rules="pwdRules" label-position="top">
        <el-form-item :label="t('changePwd.current')" prop="current">
          <el-input v-model="pwdForm.current" type="password" show-password />
        </el-form-item>
        <el-form-item :label="t('changePwd.next')" prop="next">
          <el-input v-model="pwdForm.next" type="password" show-password />
          <div class="field-hint">{{ t('changePwd.policy') }}</div>
        </el-form-item>
        <el-form-item :label="t('changePwd.confirm')" prop="confirm">
          <el-input v-model="pwdForm.confirm" type="password" show-password />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" :loading="pwdLoading" @click="savePwd">{{ t('changePwd.submit') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>
