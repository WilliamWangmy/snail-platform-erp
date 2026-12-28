# snail-platform-frontends

前端统一采用 npm workspaces 管理。当前仅有 `platform-frontend-admin`（平台管理端）接入真实后端接口并可构建运行；其余前端目录（`platform-frontend-*`、`erp-frontend-*`）目前只有设计占位 README，尚未创建工程或页面。

## 环境要求

- Node.js >= 22.12.0（`package.json` 的 `engines.node` 与 Vite 8 要求一致）
- 后端 `snail-platform-app` 运行在 `http://localhost:8080`（Vite 开发代理 `/api` 到该地址，可用环境变量 `SNAIL_API_ORIGIN` 覆盖）

## 常用命令

在 `snail-platform-frontends` 目录执行：

```bash
npm install                 # 安装工作区依赖（package-lock.json 已锁定版本）

npm run admin               # 启动平台管理端开发服务 http://localhost:5173
npm run admin:typecheck     # vue-tsc --noEmit 类型检查
npm run admin:build         # 类型检查 + Vite 生产构建
```

当前未引入 ESLint 等独立 lint 工具，也没有 lint 配置；提交前至少执行 `admin:typecheck` 与 `admin:build`。

## 共享约定

各前端共享 `shared/` 下的 SDK 与 `src/locales/{zh-CN,en-US}.json` 语言资源；`@snail/platform-shared` 以源码方式引用，由 Vite alias `@snail/shared` 指向 `../shared/src`。
