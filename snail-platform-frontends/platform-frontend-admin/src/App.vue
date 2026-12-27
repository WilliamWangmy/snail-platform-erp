<script setup lang="ts">
import { computed } from 'vue';
import { useI18n } from 'vue-i18n';
import zhCn from 'element-plus/es/locale/lang/zh-cn';
import en from 'element-plus/es/locale/lang/en';
import { useAppStore } from '@/stores/app';
import { UI_CONFIG } from '@/config/ui-config';

const { locale } = useI18n();
const app = useAppStore();

/** el-config-provider：紧凑密度全站联动（设计文档 §4.1）+ EP 语言随全局 locale 切换 */
const epLocale = computed(() => (locale.value === 'en-US' ? en : zhCn));
const epSize = computed(() => (app.compact ? 'small' : UI_CONFIG.componentSize));
</script>

<template>
  <el-config-provider :locale="epLocale" :size="epSize">
    <router-view />
  </el-config-provider>
</template>
