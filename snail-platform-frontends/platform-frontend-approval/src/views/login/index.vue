<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { type FormInstance, type FormRules } from 'element-plus';

import { getLoginMethods, getOAuthAuthorize } from '@/api/auth';
import { ApiError } from '@/utils/request';
import AppIcon from '@/components/AppIcon.vue';
import { useAuthStore } from '@/stores/auth';

/**
 * 登录页 —— 适配 snail-platform-erp IAM 契约：
 * 登录方式动态发现（PASSWORD/OIDC）→ 账号密码登录（409 租户消歧补 tenantCode）→ Keycloak 授权码回调。
 * 原 workflow 工程的图形验证码 / 短信登录 / 第三方扫码在 erp IAM 无对应契约，已裁剪。
 */

/** 与管理端共用同一 OIDC 客户端；独立回调地址需在 Keycloak/IAM 客户端登记（见 README） */
const SSO_CLIENT_ID = 'snail-platform-admin';
const SSO_PENDING_KEY = 'snail_workflow_sso_pending';
const CALLBACK_PATH = '/oauth-callback/keycloak';

const router = useRouter();
const route = useRoute();
const auth = useAuthStore();

const formRef = ref<FormInstance>();
const submitting = ref(false);
const ssoRedirecting = ref(false);

/** 409 租户消歧后动态展开租户编码输入（对齐 TENANT_SELECTION_REQUIRED 契约） */
const tenantHintVisible = ref(false);

const form = reactive({
  username: '',
  password: '',
  tenantCode: '',
});

const year = new Date().getFullYear();

const rules: FormRules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
};

function redirectTarget(): string {
  const raw = typeof route.query.redirect === 'string' ? route.query.redirect : '/dashboard';
  return raw.startsWith('/') && !raw.startsWith('//') ? raw : '/dashboard';
}

/** 登录方式动态发现：OIDC 可用时展示企业 SSO 入口；失败静默保留密码登录 */
const ssoAvailable = ref(false);

async function loadLoginMethods(): Promise<void> {
  try {
    const res = await getLoginMethods(form.tenantCode.trim() || undefined);
    ssoAvailable.value = (res.methods ?? []).some((m) => m.mode === 'OIDC' && m.enabled);
  } catch {
    ssoAvailable.value = false;
  }
}

async function handleSubmit(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false);
  if (!valid) return;

  submitting.value = true;
  try {
    await auth.login({
      username: form.username.trim(),
      password: form.password,
      tenantCode: form.tenantCode.trim() || undefined,
    });
    await router.push(redirectTarget());
  } catch (error) {
    // 409 租户消歧：动态显示租户编码输入并提示（错误文案已由拦截器弹出）
    if (error instanceof ApiError && error.code === 'iam.login.tenant-selection-required') {
      tenantHintVisible.value = true;
      void loadLoginMethods();
    }
  } finally {
    submitting.value = false;
  }
}

/** 发起企业 SSO：记下站内跳转目标与会话引用，从授权 URL 解出 state 备回调校验，整页跳转 */
async function startSso(): Promise<void> {
  if (ssoRedirecting.value) return;
  ssoRedirecting.value = true;
  try {
    sessionStorage.setItem('snail_workflow_sso_redirect', redirectTarget());
    const redirectUri = `${window.location.origin}${CALLBACK_PATH}`;
    const authorize = await getOAuthAuthorize(SSO_CLIENT_ID, redirectUri);
    const state = new URL(authorize.authorizationUrl).searchParams.get('state') ?? '';
    sessionStorage.setItem(SSO_PENDING_KEY, JSON.stringify({ sessionRef: authorize.sessionRef, state, clientId: SSO_CLIENT_ID }));
    window.location.href = authorize.authorizationUrl;
  } catch {
    ssoRedirecting.value = false;
  }
}

const ssoLabel = computed(() => (ssoRedirecting.value ? '正在跳转…' : '使用企业账号登录（SSO）'));

onMounted(() => {
  void loadLoginMethods();
});
</script>

<template>
  <main class="login-page">
    <section
      class="login-brand"
      aria-label="产品介绍"
    >
      <div class="brand">
        <span class="brand-mark">
          <svg
            width="23"
            height="23"
            viewBox="0 0 24 24"
            fill="none"
            aria-hidden="true"
          >
            <path
              d="M17.8 6.2A7.2 7.2 0 1 0 18 17.4"
              stroke="currentColor"
              stroke-width="1.7"
              stroke-linecap="round"
            />
            <circle
              cx="7.6"
              cy="9.2"
              r="2.1"
              stroke="currentColor"
              stroke-width="1.5"
            />
            <circle
              cx="14.4"
              cy="14.6"
              r="1.6"
              fill="currentColor"
            />
          </svg>
        </span>
        <span class="brand-copy">
          <span class="brand-name">Snail<span>.</span>Flow</span>
          <span class="brand-sub">FLOW ORCHESTRATION</span>
        </span>
      </div>

      <div class="login-copy">
        <div class="login-kicker">
          PROCESS CONTROL ROOM / 01
        </div>
        <h1>让每一次流转<br />都<em>有迹可循</em>。</h1>
        <p>从模型设计、版本发布到实例执行与任务办理，流程资产在同一张图上被看见、被校验、被追溯。</p>

        <div
          class="login-visual"
          aria-label="流程节点示意图"
        >
          <div class="login-visual-head">
            <span>LIVE PROCESS MAP · 采购审批</span>
            <span class="live-dot">RUNNING</span>
          </div>
          <svg
            class="flow-preview"
            viewBox="0 0 580 132"
            role="img"
            aria-label="开始、部门审批、金额判断、财务复核、归档的流程示意"
          >
            <defs>
              <marker
                id="lpArrow"
                viewBox="0 0 8 8"
                refX="7"
                refY="4"
                markerWidth="6"
                markerHeight="6"
                orient="auto"
              >
                <path
                  d="M0 0 8 4 0 8Z"
                  fill="#5b7c7e"
                />
              </marker>
            </defs>
            <path
              class="lp-line hot"
              d="M54 66 H92"
            />
            <path
              class="lp-line"
              d="M202 66 H252"
              marker-end="url(#lpArrow)"
            />
            <path
              class="lp-line"
              d="M316 66 H362"
              marker-end="url(#lpArrow)"
            />
            <path
              class="lp-line"
              d="M472 66 H518"
              marker-end="url(#lpArrow)"
            />
            <circle
              cx="38"
              cy="66"
              r="13"
              fill="#0c222c"
              stroke="#1ec9a5"
              stroke-width="1.6"
            />
            <circle
              cx="38"
              cy="66"
              r="4"
              fill="#1ec9a5"
            />
            <rect
              x="92"
              y="43"
              width="110"
              height="46"
              rx="8"
              fill="#0c222c"
              stroke="#607f80"
              stroke-width="1.2"
            />
            <text
              x="147"
              y="63"
              text-anchor="middle"
              fill="#d8e8e5"
              font-size="10"
              font-family="'PingFang SC','Microsoft YaHei',sans-serif"
            >部门审批</text>
            <text
              x="147"
              y="77"
              text-anchor="middle"
              fill="#718d8a"
              font-size="8"
              font-family="'JetBrains Mono',Consolas,monospace"
            >zhang.li</text>
            <path
              d="M284 42 316 66 284 90 252 66Z"
              fill="rgba(232,173,85,.08)"
              stroke="#e8ad55"
              stroke-width="1.3"
            />
            <text
              x="284"
              y="70"
              text-anchor="middle"
              fill="#e8c891"
              font-size="10"
              font-family="'PingFang SC','Microsoft YaHei',sans-serif"
            >金额</text>
            <text
              x="284"
              y="104"
              text-anchor="middle"
              fill="#8ea6a3"
              font-size="8"
              font-family="'JetBrains Mono',Consolas,monospace"
            >amount &gt; 5000</text>
            <rect
              x="362"
              y="43"
              width="110"
              height="46"
              rx="8"
              fill="rgba(30,201,165,.07)"
              stroke="#1ec9a5"
              stroke-width="1.4"
            />
            <text
              x="417"
              y="63"
              text-anchor="middle"
              fill="#eafffb"
              font-size="10"
              font-family="'PingFang SC','Microsoft YaHei',sans-serif"
            >财务复核</text>
            <text
              x="417"
              y="77"
              text-anchor="middle"
              fill="#78bdb1"
              font-size="8"
              font-family="'JetBrains Mono',Consolas,monospace"
            >wang.min</text>
            <circle
              cx="532"
              cy="66"
              r="13"
              fill="#0c222c"
              stroke="#607f80"
              stroke-width="1.5"
            />
            <circle
              cx="532"
              cy="66"
              r="5"
              fill="none"
              stroke="#607f80"
              stroke-width="1.4"
            />
            <text
              x="147"
              y="112"
              text-anchor="middle"
              fill="#617d7b"
              font-size="8"
              font-family="'JetBrains Mono',Consolas,monospace"
            >STEP 01</text>
            <text
              x="284"
              y="118"
              text-anchor="middle"
              fill="#617d7b"
              font-size="8"
              font-family="'JetBrains Mono',Consolas,monospace"
            >GATEWAY</text>
            <text
              x="417"
              y="112"
              text-anchor="middle"
              fill="#617d7b"
              font-size="8"
              font-family="'JetBrains Mono',Consolas,monospace"
            >STEP 03</text>
          </svg>
        </div>
      </div>

      <div
        class="login-stats"
        aria-label="平台能力"
      >
        <div class="login-stat">
          <b>01</b><span>模型设计</span>
        </div>
        <div class="login-stat">
          <b>02</b><span>版本发布</span>
        </div>
        <div class="login-stat">
          <b>03</b><span>实例执行</span>
        </div>
        <div class="login-stat">
          <b>04</b><span>任务办理</span>
        </div>
      </div>
    </section>

    <section class="login-panel-wrap">
      <div class="login-panel">
        <div class="login-panel-top">
          <span>SECURE ACCESS</span>
          <span class="login-status">系统运行正常</span>
        </div>

        <h2>欢迎回来</h2>
        <p class="login-lead">
          登录 Snail Flow，继续处理你的流程资产与待办任务。
        </p>

        <el-form
          ref="formRef"
          class="login-form"
          :model="form"
          :rules="rules"
          label-position="top"
          @submit.prevent="handleSubmit"
        >
          <el-form-item
            prop="username"
            class="login-field"
          >
            <template #label>
              <span class="field-label">账号</span>
            </template>
            <el-input
              v-model="form.username"
              placeholder="请输入账号"
              size="large"
              autocomplete="username"
              autofocus
            />
          </el-form-item>

          <el-form-item
            prop="password"
            class="login-field"
          >
            <template #label>
              <span class="field-label">密码</span>
            </template>
            <el-input
              v-model="form.password"
              type="password"
              placeholder="请输入密码"
              size="large"
              show-password
              autocomplete="current-password"
              @keyup.enter="handleSubmit"
            />
          </el-form-item>

          <el-form-item
            v-if="tenantHintVisible"
            prop="tenantCode"
            class="login-field"
          >
            <template #label>
              <span class="field-label">租户编码</span>
            </template>
            <el-input
              v-model="form.tenantCode"
              placeholder="该账号归属多个租户，请输入租户编码"
              size="large"
              @keyup.enter="handleSubmit"
            />
          </el-form-item>

          <div class="login-hint-row">
            <span>{{ tenantHintVisible ? '请补全租户编码后重新登录' : '登录即代表同意平台使用规范' }}</span>
            <span class="mono">SNAIL PLATFORM</span>
          </div>

          <el-button
            class="login-submit"
            type="primary"
            size="large"
            native-type="submit"
            :loading="submitting"
            :disabled="submitting"
          >
            {{ submitting ? '正在验证…' : '登录' }}
            <AppIcon
              v-if="!submitting"
              name="arrow-right"
            />
          </el-button>
        </el-form>

        <template v-if="ssoAvailable">
          <div class="login-divider">
            <span>其他登录方式</span>
          </div>
          <div class="login-methods">
            <button
              type="button"
              class="login-method"
              @click="startSso"
            >
              <AppIcon
                name="zap"
                :size="15"
              />
              <span>{{ ssoLabel }}</span>
            </button>
          </div>
        </template>

        <div class="login-foot">
          <span>© {{ year }} Snail Flow</span>
          <span class="mono">WORKFLOW PLATFORM</span>
        </div>
      </div>
    </section>
  </main>
</template>

<style scoped lang="scss">
.lp-line {
  fill: none;
  stroke: #3e5d61;
  stroke-width: 1.3;
}

.lp-line.hot {
  stroke: var(--teal);
  stroke-dasharray: 5 5;
  animation: dash-flow 16s linear infinite;
}

.login-field {
  margin-bottom: 0;

  :deep(.el-form-item__label) {
    height: auto;
    padding: 0 0 6px;
    line-height: 1.4;
  }

  :deep(.el-form-item__content) {
    line-height: 1.4;
  }

  :deep(.el-input__wrapper) {
    padding: 0 12px;
    border-radius: 9px;
  }

  :deep(.el-input__inner) {
    height: 40px;
    font-size: 12.5px;
  }

  :deep(.el-input__prefix) {
    margin-right: 8px;
  }

  :deep(.el-input__prefix .ic) {
    width: 15px;
    height: 15px;
  }

  :deep(.el-form-item__error) {
    padding-top: 3px;
    font-size: 10.5px;
  }
}

.captcha-row {
  display: flex;
  width: 100%;
  gap: 10px;

  .el-input {
    min-width: 0;
    flex: 1;
  }
}

.captcha-box {
  display: grid;
  width: 104px;
  height: 42px;
  flex: none;
  place-items: center;
  overflow: hidden;
  padding: 0;
  border: 1px solid var(--line-strong);
  border-radius: 9px;
  background: var(--panel-solid);
  cursor: pointer;

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
}

.captcha-loading {
  font-size: 10.5px;
  color: var(--text-3);
}

/* ------------------------- 短信登录 ------------------------- */

.login-back {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  margin: 0 0 12px;
  padding: 0;
  border: none;
  background: none;
  color: var(--text-3);
  font-size: 11.5px;
  cursor: pointer;

  &:hover {
    color: var(--teal);
  }
}

.sms-code-row {
  display: flex;
  gap: 10px;
  width: 100%;

  .el-input {
    min-width: 0;
    flex: 1;
  }
}

.send-btn {
  width: 118px;
  flex: none;
  border-radius: 9px;
  font-size: 12.5px;
}

.login-hint-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 2px 0 14px;
  color: var(--text-3);
  font-size: 10.5px;
}

/* ------------------------- 其他登录方式 ------------------------- */

.login-divider {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 18px 0 12px;
  color: var(--text-3);
  font-size: 10px;
  letter-spacing: 0.16em;

  &::before,
  &::after {
    content: '';
    flex: 1;
    height: 1px;
    background: var(--line);
  }
}

.login-methods {
  display: flex;
  gap: 8px;
}

.login-method {
  display: flex;
  flex: 1;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 36px;
  border: 1px solid var(--line-strong);
  border-radius: 9px;
  background: transparent;
  color: var(--text-3);
  font-size: 12px;
  cursor: pointer;
  transition: border-color 0.15s, color 0.15s, background 0.15s;

  &:hover {
    border-color: var(--teal);
    color: var(--text-1);
    background: var(--panel-soft);
  }

  &.active {
    border-color: var(--teal);
    color: var(--teal);
    background: rgba(30, 201, 165, 0.08);
  }
}

/* ------------------------- 租户账号选择对话框 ------------------------- */

.pick-head {
  display: flex;
  flex-direction: column;
  gap: 3px;

  span {
    color: var(--text-3);
    font-size: 12px;
    font-weight: normal;
  }
}

.account-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.account-item {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  padding: 10px 12px;
  border: 1px solid var(--line-strong);
  border-radius: 10px;
  background: transparent;
  text-align: left;
  cursor: pointer;
  transition: border-color 0.15s, background 0.15s;

  &:hover:not(:disabled) {
    border-color: var(--teal);
    background: var(--panel-soft);
  }

  &:disabled {
    opacity: 0.6;
    cursor: wait;
  }
}

.account-avatar {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  flex: none;
  border-radius: 50%;
  color: #fff;
  background: linear-gradient(140deg, var(--teal), #2dd4bf);
  font-size: 14px;
  font-weight: 650;
}

.account-main {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 2px;
  min-width: 0;

  b {
    color: var(--text-1);
    font-size: 13.5px;
  }

  i {
    overflow: hidden;
    color: var(--text-3);
    font-size: 11.5px;
    font-style: normal;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.account-picking {
  color: var(--teal);
  font-size: 11.5px;
}

.pick-hint {
  color: var(--text-3);
  font-size: 11px;
}

.login-submit {
  width: 100%;
  margin-top: 5px;

  .ic {
    width: 15px;
    height: 15px;
  }
}

@media (max-width: 560px) {
  .captcha-box {
    width: 100%;
  }
}
</style>
