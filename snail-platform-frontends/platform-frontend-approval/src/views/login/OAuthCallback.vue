<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';

import { exchangeOAuthCallback } from '@/api/auth';
import AppIcon from '@/components/AppIcon.vue';
import { useAuthStore } from '@/stores/auth';

/**
 * SSO 授权码回调页（erp IAM OIDC）：Keycloak 回跳带 code/state 落在这里，与登录页无共享状态。
 * 流程：取 sessionStorage 会话引用 → 校验 state → 服务端换码签发平台令牌 → 回站内目标。
 */
const PENDING_KEY = 'snail_workflow_sso_pending';
const REDIRECT_KEY = 'snail_workflow_sso_redirect';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();

const status = ref<'exchanging' | 'success' | 'failed'>('exchanging');
const statusText = ref('正在完成企业账号登录…');

onMounted(async () => {
  const code = typeof route.query.code === 'string' ? route.query.code : '';
  const state = typeof route.query.state === 'string' ? route.query.state : '';
  const raw = sessionStorage.getItem(PENDING_KEY);

  if (!code || !state || !raw) {
    status.value = 'failed';
    statusText.value = '登录会话缺失或已过期，请返回重新发起 SSO 登录';
    return;
  }

  let pending: { sessionRef: string; state: string; clientId: string };
  try {
    pending = JSON.parse(raw) as { sessionRef: string; state: string; clientId: string };
  } catch {
    pending = { sessionRef: '', state: '', clientId: '' };
  }

  if (!pending.sessionRef || pending.state !== state) {
    status.value = 'failed';
    statusText.value = 'SSO 状态校验失败，请返回重新发起登录';
    sessionStorage.removeItem(PENDING_KEY);
    return;
  }

  try {
    const result = await exchangeOAuthCallback({
      sessionRef: pending.sessionRef,
      code,
      state,
      clientId: pending.clientId,
    });
    auth.applyLoginSuccess({ token: result.accessToken, mustChangePassword: result.forcePasswordChange });
    sessionStorage.removeItem(PENDING_KEY);
    status.value = 'success';
    statusText.value = '登录成功，正在进入流程管理平台…';

    const redirect = sessionStorage.getItem(REDIRECT_KEY) ?? '/dashboard';
    sessionStorage.removeItem(REDIRECT_KEY);
    await router.push(redirect.startsWith('/') ? redirect : '/dashboard');
  } catch {
    // 失败文案由请求拦截器统一弹出（授权码过期 / 客户端未登记回调等）
    status.value = 'failed';
    statusText.value = 'SSO 登录失败，请返回登录页重试';
    sessionStorage.removeItem(PENDING_KEY);
    ElMessage.error('SSO 登录失败，请返回登录页重试');
  }
});

function backToLogin(): void {
  void router.push('/login');
}
</script>

<template>
  <main class="login-page">
    <section class="login-panel-wrap">
      <div class="login-panel">
        <div class="login-panel-top">
          <span>SECURE ACCESS</span>
          <span class="login-status">OAUTH CALLBACK</span>
        </div>

        <h2>企业账号登录</h2>
        <p class="login-lead">{{ statusText }}</p>

        <div
          v-if="status === 'exchanging'"
          class="callback-state"
        >
          <AppIcon
            name="refresh"
            :size="18"
          />
        </div>
        <el-button
          v-else
          class="login-submit"
          type="primary"
          size="large"
          @click="backToLogin"
        >
          返回登录页
        </el-button>

        <div class="login-foot">
          <span>© {{ new Date().getFullYear() }} Snail Flow</span>
          <span class="mono">WORKFLOW PLATFORM</span>
        </div>
      </div>
    </section>
  </main>
</template>

<style scoped lang="scss">
.callback-state {
  display: flex;
  justify-content: center;
  padding: 18px 0;
  color: var(--teal, #1ec9a5);
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
