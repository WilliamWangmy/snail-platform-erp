<script setup lang="ts">
import { reactive, computed } from 'vue';
import { useI18n } from 'vue-i18n';
import { ElMessage } from 'element-plus';
import { Brush, Plus, Delete, MagicStick } from '@element-plus/icons-vue';
import { useAppStore } from '@/stores/app';
import { DEFAULT_THEME_ID, PRESET_COLORS, type ThemePreset } from '@/config/themes';

const props = defineProps<{ modelValue: boolean }>();
const emit = defineEmits<{ (e: 'update:modelValue', v: boolean): void }>();
const { t } = useI18n();
const app = useAppStore();

const visible = computed({
  get: () => props.modelValue,
  set: (v: boolean) => emit('update:modelValue', v),
});

const customForm = reactive({
  name: '',
  color: PRESET_COLORS[0]!,
  dark: false,
  compact: false,
});

const saveCustom = () => {
  if (!customForm.name.trim()) {
    ElMessage.warning(t('theme.name'));
    return;
  }
  const theme: ThemePreset = {
    id: 'custom-' + Date.now().toString(36),
    name: customForm.name.trim(),
    primary: customForm.color,
    dark: customForm.dark,
    mode: customForm.dark ? 'dark' : 'light',
    compact: customForm.compact,
    aside: 'dark',
    base: DEFAULT_THEME_ID,
  };
  app.upsertCustomTheme(theme);
  ElMessage.success(t('theme.saved'));
  customForm.name = '';
};
</script>

<template>
  <el-drawer v-model="visible" :title="t('theme.title')" size="420px">
    <!-- 6 套流程主题预设 -->
    <div class="form-section-title"><el-icon><Brush /></el-icon>{{ t('theme.presets') }}</div>
    <div class="theme-grid">
      <div
        v-for="th in app.builtinThemes"
        :key="th.id"
        class="theme-card"
        :class="{ 'is-active': app.themeId === th.id }"
        @click="app.applyTheme(th)"
      >
        <div class="token-swatch" :style="{ background: th.primary }" />
        <div class="theme-name">{{ th.name }}</div>
        <div class="cell-muted theme-mode">
          {{ th.dark ? t('theme.darkLabel') : t('theme.asideLight') }}
        </div>
      </div>
    </div>

    <!-- 自建主题 -->
    <div class="form-section-title" style="margin-top:24px;"><el-icon><Plus /></el-icon>{{ t('theme.custom') }}</div>
    <div v-if="app.customThemes.length" class="theme-grid" style="margin-bottom:14px;">
      <div
        v-for="th in app.customThemes"
        :key="th.id"
        class="theme-card"
        :class="{ 'is-active': app.themeId === th.id }"
        @click="app.applyTheme(th)"
      >
        <div class="token-swatch" :style="{ background: th.primary }" />
        <div class="theme-name">
          <span class="theme-name-text">{{ th.name }}</span>
          <el-icon :size="12" class="theme-del" @click.stop="app.removeCustomTheme(th.id)">
            <Delete />
          </el-icon>
        </div>
      </div>
    </div>

    <el-form label-position="top">
      <el-form-item :label="t('theme.name')">
        <el-input v-model="customForm.name" maxlength="24" />
      </el-form-item>
      <el-form-item :label="t('theme.primary')">
        <div class="color-row">
          <span
            v-for="c in PRESET_COLORS"
            :key="c"
            class="color-dot"
            :class="{ 'is-active': customForm.color === c }"
            :style="{ background: c }"
            @click="customForm.color = c"
          />
        </div>
      </el-form-item>
      <el-form-item :label="t('theme.darkLabel')"><el-switch v-model="customForm.dark" /></el-form-item>
      <el-form-item :label="t('theme.compactLabel')"><el-switch v-model="customForm.compact" /></el-form-item>
      <el-button type="primary" style="width:100%;" @click="saveCustom">{{ t('theme.save') }}</el-button>
    </el-form>

    <!-- 快速主色微调 -->
    <div class="form-section-title" style="margin-top:24px;"><el-icon><MagicStick /></el-icon>{{ t('theme.primary') }}</div>
    <div class="color-row" style="margin-bottom:18px;">
      <span
        v-for="c in PRESET_COLORS"
        :key="c"
        class="color-dot"
        :class="{ 'is-active': app.primary === c }"
        :style="{ background: c }"
        @click="app.patch({ primary: c })"
      />
    </div>
    <el-button style="width:100%;" @click="app.applyTheme(app.builtinThemes[0]!)">{{ t('theme.reset') }}</el-button>
  </el-drawer>
</template>

<style scoped>
.theme-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }
.theme-name { font-size: 12px; margin-top: 6px; display: flex; align-items: center; gap: 4px; }
.theme-name-text { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.theme-mode { font-size: 11px; }
.theme-del { color: var(--text-3); }
.color-row { display: flex; gap: 8px; flex-wrap: wrap; }
.color-dot { width: 24px; height: 24px; border-radius: 50%; cursor: pointer; border: 2px solid transparent; display: inline-block; }
.color-dot.is-active { border-color: var(--teal); box-shadow: 0 0 0 3px var(--teal-soft); }
</style>
