# platform-frontend-admin

平台管理端（组织人事 / 身份权限 / 菜单与配置）。已按《platform-frontend-admin-UI设计系统-详细设计》V1.0 实现登录/强改密、工作台、组织、员工、角色权限、账号等页面，接入 **真实后端接口**（`snail-platform-app` :8080，经 Vite 代理同源访问）。设计文档中标注「规划/未实现」的部分（动态菜单、权限弹框双栏、通知中心、`/ui/kit` 等）当前尚未实现，详见文末「与设计文档的实现差异」。

> **UI 基线演进（2027-01-02）**：全站 UI 已统一为流程前端视觉体系，设计文档已修订为 V2.0；本工程**已完成迁移**，样式与主题统一消费 `../shared`（`@snail/platform-shared` 的 `src/styles`、`src/theme`），布局改为「顶栏业务域 + 侧栏多级菜单」，`../shared` 收敛了雪花 ID 精度保护。HTML demo 在 `../ui-demo-flow/index.html`。`/ui/kit` 组件总览页已上线（静态路由 + 侧栏固定入口，`src/views/ui-kit/UiKitView.vue`）。文末「与设计文档的实现差异」为 V1.0 历史记录，现行口径以 V2.0 文档为准。

环境要求：Node.js >= 22.12.0（`package.json` 的 `engines.node`），后端 `snail-platform-app` 在 `http://localhost:8080` 运行。

## 快速开始

```bash
# 在 snail-platform-frontends 根（npm workspaces）
npm install

# 启动（需后端 8080 在线：snail-platform-assembly/snail-platform-app）
npm run admin          # http://localhost:5173

# 仅类型检查 / 类型检查 + 构建
npm run admin:typecheck
npm run admin:build
```

登录：种子账号（admin / EMP1001~EMP1006），统一演示密码 `Demo@123456!`（脚本常量 `DEMO_PWD`，见 `scripts/seed_demo_data.py`，运行时也会打印）。409 `TENANT_SELECTION_REQUIRED` 会动态展开租户编码输入；SSO 回调复用 `/login?code=&state=` 处理；`GET /auth/me` 返回的 `forcePasswordChange` 触发全局路由守卫统一落地到 `/change-password` 的强改密路由（登录/SSO 响应中的 `mustChangePassword`、`forcePasswordChange` 字段当前未直接被组件读取，以 `/auth/me` 为准）。

## 结构（设计文档 §9 映射）

| 位置 | 内容 |
| --- | --- |
| `src/styles/tokens.scss` | Design Tokens 唯一来源（§3） |
| `src/styles/components.scss` | 组件精修层：面板/表格/固定列 sticky/status-pill/树/弹框/表单/分页（§5） |
| `src/styles/layout.scss` | 布局框架 + 登录页 + 工作台样式（§6/§7） |
| `src/config/ui-config.ts` | 全局 UI 配置（分页规格/尺寸/语言清单） |
| `src/config/themes.ts` | 9 套主题预设 + 色阶派生 `applyPrimary`（明暗混色目标切换）+ 侧边栏变量组 |
| `src/stores/app.ts` | 应用状态与主题应用/持久化（`syncDom` 为坑位 #2/#5 统一修复入口）；`src/composables/` 当前不存在 |
| `src/api/http.ts` | axios 实例 + `ApiResponse` 信封解包（`code!=='0'` 抛 `ApiError`）；401 清除登录态回登录，403 保留会话并提示无权限（不回登录） |
| `src/api/{auth,iam,hrm}.ts` | 真实端点封装（与后端 Controller 签名对齐；业务写操作传实体行乐观锁 `version`；管理员重置密码提交凭据行版本 `credentialVersion`，不能用账号主档 `version`） |
| `src/api/types.ts` | 后端 DTO 镜像（ID 均为 string，后端 `ToStringSerializer`） |
| `src/views/**` | 登录 / 工作台 / 组织 / 员工 / 角色权限 / 账号 |

## 已接入的真实接口

| 页面 | 端点 |
| --- | --- |
| 登录页 / 强改密 | `GET /auth/login-methods`、`POST /auth/login`（409 租户消歧）、`GET /auth/login-url`（SSO PKCE）、`POST /auth/callback`、`POST /account/{id}/password/change` |
| 布局 / 路由 | `GET /auth/me`（登录态与权限码）、`POST /auth/logout`（best-effort，失败不阻塞本地登出）；受保护路由按 `meta.permission` 拦截无权限页面到 `/403`。菜单当前由静态路由 + `meta.permission` 过滤生成，`GET /menus/my` 已封装但**未接入**（规划） |
| 工作台 | `GET /hrm/reports/org-headcount`、`GET /hrm/organizations/tree`、`GET /iam/roles`、`GET /iam/accounts` |
| 组织管理 | `GET /hrm/organizations/tree`、`POST /hrm/organizations`、`PATCH /hrm/organizations/{id}`、`POST /hrm/organizations/{id}/enable|disable`（根组织省略 parentId；当前无 `GET /hrm/organizations` 根端点） |
| 员工管理 | `GET /hrm/employees`、`GET /{id}`（取 version）、`PATCH /{id}`、`POST /hrm/employee-changes/onboard`、`GET /hrm/positions` |
| 角色权限 | `GET/POST/PATCH /iam/roles`、`GET /roles/{id}/permissions`（回显已授权限）、`PUT /roles/{id}/permissions`（全量覆盖）、`GET /iam/permissions`（三级权限树） |
| 账号管理 | `GET /iam/accounts`、`POST /iam/accounts/{id}/enable|disable|unlock`（传账号行 `version`）、`POST /iam/admin/accounts/{id}/password/reset`（请求体 `version` 传**凭据行版本 `credentialVersion`**，非账号主档 `version`；`credentialVersion` 为空时前端提示无法重置；返回一次性临时密码，用户下次登录进入强改密流程） |

## 与 shared 的关系

- 工程为 `snail-platform-frontends` npm workspaces 成员；`@snail/platform-shared` 以**源码方式**引用（Vite alias `@snail/shared` → `../shared/src`，无独立构建）。
- 语言资源唯一来源：`shared/src/locales/{zh-CN,en-US}.json`（设计文档 §8）；响应契约（`ApiResponse`/`PageResult`/`ApiError`）来自 shared。请求实例由 `src/api/http.ts` 自建 axios 完成信封解包与 401/403 处理，当前未调用 shared 的 `request()`，也未透传 `Accept-Language` 头。

## 约定

- 样式约定（目标）：颜色/尺寸优先引用 `tokens.scss` 与 `src/config/ui-config.ts`（设计白名单：status-pill 语义色、侧边栏深色调色板）。**现状未完全达标**：`HomeView.vue` 统计卡/图表存在硬编码十六进制色值，部分页面仍有 scoped 样式与内联尺寸，待整改；
- 状态/破坏性操作（启用/停用/解锁/重置密码）均经 MessageBox 二次确认；状态操作传账号行 `version`，重置密码传凭据行 `credentialVersion`；
- ID 一律按 string 处理；角色/账号授权为全量覆盖语义（PUT）；
- 约定（目标）：新组件先按设计文档 §5 规格评审并落到 `@snail/platform-shared` 视觉层（`styles/flow.css`），页面零定制样式。现状：`/ui/kit` 组件总览页已上线（`src/views/ui-kit/UiKitView.vue`，静态路由 `/ui/kit` + 侧栏固定入口），令牌、主题、组件示例与组件登记表在该页维护；部分页面仍有 scoped 样式，通用 SFC 尚未抽取。

## 与设计文档的实现差异（截至 2026-12-28）

以下设计文档（《platform-frontend-admin-UI设计系统-详细设计》）中的内容当前为**规划/未实现**，请以本节与源码为准：

- **动态菜单**：`GET /api/v1/iam/menus/my` 仅封装未调用，无 `router.addRoute` 动态路由与 `visible=0` 隐藏路由处理；菜单 = 静态路由 `children` 按 `meta.permission`（`auth.has`）过滤；
- **通知中心**：头部铃铛下拉仅空态占位（`common.notifyEmpty`），无角标、通知列表与「全部已读」；
- **角色权限弹框**：当前为单栏搜索 + `el-tree`，无右侧权限点说明双栏、无展开/收起按钮；「已选 N 个权限点」在树下方 `.form-hint`；分组节点目前渲染 `Key` 图标（设计 §5.4 要求权限树不加图标，待整改）；
- **工作台**：KPI 卡仅图标块 + 数值 + 标签，无环比箭头与 Sparkline；底部为常用入口 + 待办（1 条静态数据），无「设计规范卡」；Area 图展示按组织人数（`org-headcount`），非时间趋势；
- **登录页**：无演示账号 chips；强改密为独立页面 `/change-password`，不是弹窗；
- **组件总览 `/ui/kit`**：V1.0 时无路由、无 `src/views/ui-kit/`；**已于 2027-01-02 上线**（静态路由 `/ui/kit`，侧栏「平台总览 → 平台配置 → 组件总览」固定入口），本项仅作历史记录；
- **原型基线/校验工具**：`ui-demo/index-v7.html`、`ui-demo/tools/check-static.py`、`ui-demo/tools/shoot.js` 未随仓库提供（无 `ui-demo/` 目录）；
- **BFF**：设计中的 `snail-erp-bff-admin` 聚合尚未建设，当前经 Vite 代理（生产 nginx）直连 `snail-platform-app`。
