<script setup lang="ts">
import { computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';

const { t } = useI18n();
const route = useRoute();
const router = useRouter();

/** 被拦截的原始地址，仅用于提示；不参与权限判断。 */
const fromPath = computed(() => (typeof route.query.from === 'string' ? route.query.from : ''));
</script>

<template>
  <div class="error-page">
    <div class="error-code">403</div>
    <h2>{{ t('error.forbidden') }}</h2>
    <p>{{ t('error.forbiddenDesc') }}</p>
    <code v-if="fromPath" class="error-path">{{ fromPath }}</code>
    <div class="error-actions">
      <el-button @click="router.back()">{{ t('error.back') }}</el-button>
      <el-button type="primary" @click="router.push('/home')">{{ t('error.backHome') }}</el-button>
    </div>
  </div>
</template>

<style scoped>
.error-page {
  min-height: 70vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 24px;
  text-align: center;
  color: var(--snail-text-primary, #1f2937);
}
.error-code {
  font-size: 88px;
  line-height: 1;
  font-weight: 800;
  color: var(--snail-primary, #4475a7);
}
.error-page h2 {
  margin: 0;
  font-size: 22px;
}
.error-page p {
  margin: 0;
  color: var(--snail-text-secondary, #6b7280);
}
.error-path {
  padding: 4px 10px;
  border-radius: 6px;
  background: var(--el-fill-color-light, #f5f7fa);
  color: var(--snail-text-secondary, #6b7280);
  font-size: 12px;
  word-break: break-all;
}
.error-actions {
  display: flex;
  gap: 12px;
  margin-top: 8px;
}
</style>
