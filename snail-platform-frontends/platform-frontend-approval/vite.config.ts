import { fileURLToPath, URL } from 'node:url';

import vue from '@vitejs/plugin-vue';
import AutoImport from 'unplugin-auto-import/vite';
import Components from 'unplugin-vue-components/vite';
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers';
import { defineConfig, loadEnv } from 'vite';

/**
 * 流程管理独立前端工程（vendor 自 snail-platform-frontend-workflow，适配 snail-platform-erp 后端）。
 *
 * 与原 workflow 工程的差异：
 * - dev 代理目标默认 snail-platform-erp 后端（http://localhost:8080，可用 VITE_API_ORIGIN 覆盖），
 *   且不做 /api 剥前缀——erp 后端接口本身以 /api 开头（/api/v1/iam/*、/api/approval/*）；
 * - dev 端口 5174（管理端 5173 相邻，被占用时自动顺延）。
 */
const DEFAULT_CONFIG = {
  /** 部署 base：dev/直连部署占站点根；生产子路径由 .env.production 的 VITE_BASE=/workflow/ 覆盖 */
  base: '/',
  /** 后端接口前缀：同源反代形态，网关剥掉 /api 转给后端（deploy/nginx） */
  apiBase: '/api',
};

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), 'VITE_');
  // 空串视同未配置：env 文件里写 "VITE_API_BASE=" 不该把默认值顶掉
  const base = env.VITE_BASE?.trim() || DEFAULT_CONFIG.base;
  const apiBase = env.VITE_API_BASE?.trim() || DEFAULT_CONFIG.apiBase;
  const backend = env.VITE_API_ORIGIN?.trim() || process.env.SNAIL_API_ORIGIN?.trim() || 'http://localhost:8080';
  return {
    base,
    plugins: [
      vue(),
      AutoImport({
        imports: ['vue', 'vue-router', 'pinia'],
        resolvers: [ElementPlusResolver()],
        dts: 'src/auto-imports.d.ts',
      }),
      Components({
        resolvers: [ElementPlusResolver()],
        dts: 'src/components.d.ts',
      }),
    ],
    define: {
      'import.meta.env.VITE_API_BASE': JSON.stringify(apiBase),
    },
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
      },
    },
    server: {
      port: 5174,
      strictPort: false,
      proxy: {
        // 与生产同口径：接口一律带 /api 前缀；erp 后端自身就挂在 /api 下，dev 直接透传不剥前缀
        '/api': {
          target: backend,
          changeOrigin: true,
        },
      },
    },
    build: {
      target: 'es2022',
      outDir: 'dist',
    },
  };
});
