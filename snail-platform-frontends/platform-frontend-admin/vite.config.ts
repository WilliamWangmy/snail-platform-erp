import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';
import { fileURLToPath, URL } from 'node:url';

const BACKEND = process.env.SNAIL_API_ORIGIN ?? 'http://localhost:8080';

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
      // shared / platform-ui 以源码方式引用（无独立构建），统一走 alias 保证 HMR 与类型直通
      '@snail/shared': fileURLToPath(new URL('../shared/src', import.meta.url)),
      '@snail/platform-ui': fileURLToPath(new URL('../platform-ui/src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    host: true,
    // 后端未开 CORS：开发期同源代理，生产由 nginx 网关转发（deploy/）
    proxy: {
      '/api': { target: BACKEND, changeOrigin: true },
    },
  },
  css: {
    preprocessorOptions: {
      scss: { silenceDeprecations: ['legacy-js-api'] },
    },
  },
  build: {
    chunkSizeWarningLimit: 1600,
  },
});
