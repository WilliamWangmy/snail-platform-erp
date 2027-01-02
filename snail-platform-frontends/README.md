# snail-platform-frontends

前端统一采用 npm workspaces 管理。当前已创建工程并可构建运行的有两个：

- `platform-frontend-admin`（平台管理端）：组织人事、身份权限、字典与编号规则等模块页面，`http://localhost:5173`；
- `platform-frontend-approval`（流程管理独立前端）：审批模块专用工程，默认端口 `http://localhost:5174`（被占用时 Vite 自动顺延），**完整复用外部仓库 `snail-platform` 的 workflow 前端源码并已适配 erp 后端契约**，详见下文「approval 工程来源与适配说明」。

其余前端目录（`platform-frontend-*`、`erp-frontend-*`）目前只有设计占位 README，尚未创建工程或页面。

## UI 设计基线与原型 demo（2027-01-02）

全站 UI 已确定以 `platform-frontend-approval` 的**流程 UI** 为统一基准，详见《platform-frontend-admin UI 设计系统详细设计》V2.0（`docs/项目建设/模块详细设计/platform-frontend-admin-UI设计系统-详细设计.md`）：保留 admin 全部页面功能、只换 UI。

- `ui-demo-flow/index.html`：全功能 HTML demo（147 KB，浏览器直开），按 admin 真实页面源码还原字段、查询、表格、弹窗与交互，套用 6 套流程主题（默认 `mist-light`）与「顶栏业务域 + 侧栏多级菜单」混合布局；`ui-demo-flow/index-v1.html` 为早期简版对照。
- `ui-demo-flow/tools/verify-full.js`：系统 Edge 无头逐页走查脚本，截图在 `ui-demo-flow/shots-full/`，通过标志 `ERRORS: none`。
- **正式工程迁移现状**：公共包 `shared`（`@snail/platform-shared`，workspace 源码包，无独立构建）统一提供 6 套流程主题、Design Tokens、EP 覆写与 Flow 视觉层（`src/theme`、`src/styles`）、雪花 ID 大整数保护、i18n 与请求封装，**不另建 `platform-ui` 包**；`platform-frontend-approval` 与 `platform-frontend-admin` 均已消费该视觉体系（admin 采用「顶栏业务域 + 侧栏多级菜单」混合布局）。`/ui/kit` 组件总览页已上线（admin `/ui/kit`）；approval 补齐 i18n、通用 SFC 抽取与 12 个待建前端脚手架按 V2.0 文档后续推进。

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

npm run approval            # 启动流程管理独立前端开发服务 http://localhost:5174
npm run approval:typecheck  # 流程前端类型检查
npm run approval:build      # 流程前端类型检查 + 生产构建
```

提交前至少执行对应工程的 `typecheck` 与 `build`。approval 工程保留 ESLint（`npm run lint --workspace platform-frontend-approval`，工程目录内执行）。

## approval 工程来源与适配说明

`platform-frontend-approval` 的 `src/` 复制自外部仓库 `D:\workplace\snail-platform\snail-platform-frontend-workflow`（Vue 3 + Element Plus + unplugin 自动导入的 workflow 管理端），视图层（views/layout/components）保持原样，适配集中在基础设施层：

- **依赖版本对齐 erp**：vue 3.5.47、element-plus 2.14.9、pinia 4.1.0、vite 8.0.3；保留原工程的 eslint / unplugin-auto-import / unplugin-vue-components 工具链。
- **请求封装 `src/utils/request.ts`**：改用 erp 字符串信封（`code === '0'` 成功），新增 `ApiError`（含 code/traceId/status）；HTTP 401 跳登录、403 不清登录态。
- **认证 `src/api/auth.ts` + `src/stores/auth.ts`**：对接 `/api/v1/iam/auth/*`（login / login-methods / me / logout / callback），无验证码与短信登录；登录页保留品牌区，租户编码在 409（`iam.login.tenant-selection-required`）时动态展开；SSO 走 `/v1/iam/auth/login-url` + `/v1/iam/auth/callback`，客户端标识 `snail-platform-admin`，回调地址 `http://localhost:5174/oauth-callback/keycloak`（需在 Keycloak/IAM 客户端登记该重定向地址）。
- **工作流 API 适配层（`src/api/workflow/*.ts`）**：保留原函数签名与 VO 形状，内部翻译到 erp `/approval/*` 契约——模型 CRUD/发布到 `/approval/models*`（更新前先 GET 取 `versionLock` 乐观锁）；待办/已办/审批/驳回/转接到 `/approval/tasks*`（转接 targetUserId 转 String）；实例发起/追踪/撤回到 `/approval/instances*`；`PageResult {rows,total}` 由 erp `{items,total,page,size}` 翻译而来；状态枚举做 DRAFT/ACTIVE/DISABLED ↔ 0/1/2 映射。
- **权限码**：全部替换为 erp 侧 `approval:*`（model/instance/task 读、写、审批等）。
- **目录/角色搜索**：转接人选择对接 `/approval/directory/*`；erp 暂无组织目录端点，组织树返回空。
- **推送**：erp 无 SSE 端点，`useNotifyPush.ts` 中 `PUSH_ENABLED = false`，通知退回 30s 轮询。
- **跳转 `src/utils/links.ts`**：跨应用跳转目标为 admin 端 `http://localhost:5173/`，不再拼接 ssotoken。

### 已知注意事项

- **WorkBuddy 沙箱内运行 dev**：Vite 依赖再优化会清理 `node_modules/.vite/deps_temp_*` 目录，可能触发沙箱 safe-delete 守卫误伤 dev 进程。在 WorkBuddy 沙箱内启动时请使用：
  `CODEBUDDY_SAFE_DELETE_ENABLED=0 npm run approval`；普通终端无需该变量。
- 复制过程中遗留了一个空目录 `platform-frontend-approval/src/src`（无文件，不影响构建，可手工删除）。
