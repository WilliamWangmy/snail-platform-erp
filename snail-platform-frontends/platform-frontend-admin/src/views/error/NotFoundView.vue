<script setup lang="ts">
import { useRouter } from 'vue-router';
import { useI18n } from 'vue-i18n';

const { t } = useI18n();
const router = useRouter();
</script>

<template>
  <div class="error-page">
    <div class="error-code">404</div>
    <h2>{{ t('error.notFound') }}</h2>
    <p>{{ t('error.notFoundDesc') }}</p>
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
.error-actions {
  display: flex;
  gap: 12px;
  margin-top: 8px;
}
</style>
