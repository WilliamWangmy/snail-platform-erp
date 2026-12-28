<script setup lang="ts">
import { reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';
import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
import { Lock } from '@element-plus/icons-vue';
import { authApi } from '@/api/auth';
import { ApiError } from '@snail/shared';
import { useAuthStore } from '@/stores/auth';
import { UI_CONFIG } from '@/config/ui-config';

const { t } = useI18n();
const route = useRoute();
const router = useRouter();
const auth = useAuthStore();

const formRef = ref<FormInstance>();
const loading = ref(false);
const form = reactive({ current: '', next: '', confirm: '' });

const PWD_COMPLEXITY = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).{10,128}$/;

const rules: FormRules = {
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
    {
      validator: (_r, v, cb) => {
        if (!v || v !== form.current) cb();
        else cb(new Error(t('changePwd.errSame')));
      },
      trigger: 'blur',
    },
  ],
  confirm: [
    { required: true, message: t('changePwd.confirm'), trigger: 'blur' },
    {
      validator: (_r, v, cb) => {
        if (!v || v === form.next) cb();
        else cb(new Error(t('changePwd.errConfirm')));
      },
      trigger: 'blur',
    },
  ],
};

/** 只接受站内相对路径，避免 redirect 参数造成开放重定向。 */
const redirectTarget = (): string => {
  const redirect = route.query.redirect;
  return typeof redirect === 'string' && redirect.startsWith('/') && !redirect.startsWith('//')
    ? redirect
    : '/home';
};

/** 强制改密提交：成功后重新拉取 /auth/me 确认标记已清除，再进入系统。 */
const submit = async () => {
  const valid = await formRef.value?.validate().then(() => true).catch(() => false);
  if (!valid || loading.value) return;
  const me = auth.me ?? (await auth.fetchMe().catch(() => null));
  if (!me) return;
  loading.value = true;
  try {
    await authApi.changePassword(me.accountId, { oldPassword: form.current, newPassword: form.next });
    // 改密成功后后端已清除强改密标记，再拉取 /auth/me 确认；
    // 若仅确认请求网络异常，则在本地同步清除，避免密码已改却停留在改密页。
    try {
      const refreshed = await auth.fetchMe();
      if (refreshed.forcePasswordChange) {
        ElMessage.warning(t('changePwd.stillRequired'));
        return;
      }
    } catch {
      if (!auth.isLoggedIn) return;
      if (auth.me) auth.me.forcePasswordChange = false;
    }
    form.current = '';
    form.next = '';
    form.confirm = '';
    ElMessage.success(t('changePwd.ok'));
    await router.replace(redirectTarget());
  } catch (e) {
    // 401 已由 http 拦截器清空会话并跳转登录页，此处仅提示其余错误。
    if (auth.isLoggedIn) {
      ElMessage.error(e instanceof ApiError ? e.message || e.code : t('error.network'));
    }
  } finally {
    loading.value = false;
  }
};

/** 放弃改密时必须清除本地令牌，避免受限令牌被继续持有。 */
const logout = async () => {
  try {
    await authApi.logout(`${window.location.origin}/login`);
  } catch {
    /* 会话清理为 best-effort，登出不应被后端失败阻塞 */
  }
  auth.clear();
  await router.replace('/login');
};
</script>

<template>
  <div class="login-page">
    <div class="login-card" style="width:520px;min-height:auto;">
      <div class="login-form-pane" style="flex:1;">
        <div class="logo" style="display:flex;align-items:center;gap:10px;font-size:19px;font-weight:700;margin-bottom:24px;">
          <span class="logo-mark" style="background:var(--snail-primary);color:#fff;">S</span>{{ UI_CONFIG.brand }}
        </div>
        <h2>{{ t('changePwd.title') }}</h2>
        <el-alert :title="t('changePwd.reason')" type="warning" show-icon :closable="false" style="margin-bottom:16px;" />
        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @keyup.enter="submit">
          <el-form-item :label="t('changePwd.current')" prop="current">
            <el-input v-model="form.current" type="password" :prefix-icon="Lock" show-password autocomplete="current-password" />
          </el-form-item>
          <el-form-item :label="t('changePwd.next')" prop="next">
            <el-input v-model="form.next" type="password" :prefix-icon="Lock" show-password autocomplete="new-password" />
            <div class="field-hint">{{ t('changePwd.policy') }}</div>
          </el-form-item>
          <el-form-item :label="t('changePwd.confirm')" prop="confirm">
            <el-input v-model="form.confirm" type="password" :prefix-icon="Lock" show-password autocomplete="new-password" />
          </el-form-item>
          <el-button class="submit-btn" type="primary" size="large" :loading="loading" @click="submit">
            {{ t('changePwd.submit') }}
          </el-button>
          <el-button link type="primary" style="margin-top:12px;" @click="logout">{{ t('common.logout') }}</el-button>
        </el-form>
      </div>
    </div>
  </div>
</template>

<style scoped>
.logo-mark {
  width: 28px;
  height: 28px;
  border-radius: 6px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 15px;
}
</style>
