<script setup lang="ts">
import { computed } from 'vue';
import { useRoute } from 'vue-router';
import { useI18n } from 'vue-i18n';

/**
 * 未实现页面的统一占位视图。
 *
 * <p>菜单先行工作流：后端菜单已授权下发、前端页面尚未开发时，
 * 动态路由统一落到本占位页，明确告知"已授权、建设中"，避免 404。</p>
 */
const route = useRoute();
const { t, te } = useI18n();

/** 占位页标题：语言包有 menu.<code> 键走 i18n，否则用动态路由携带的后端菜单名。 */
const title = computed(() => {
  const key = route.meta?.menuKey as string | undefined;
  if (key && te(`menu.${key}`)) return t(`menu.${key}`);
  return (route.meta?.title as string) ?? key ?? '';
});
</script>

<template>
  <div class="placeholder">
    <el-card shadow="never">
      <template #header>
        <span class="placeholder-title">{{ title || '页面建设中' }}</span>
      </template>
      <el-empty description="该功能已授权，前端页面建设中（菜单先行）" />
    </el-card>
  </div>
</template>

<style scoped>
.placeholder {
  padding: 16px;
}

.placeholder-title {
  font-size: 15px;
  font-weight: 600;
}
</style>
