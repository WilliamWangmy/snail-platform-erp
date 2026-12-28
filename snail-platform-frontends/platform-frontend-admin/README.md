# platform-frontend-admin

平台管理端（组织人事 / 身份权限 / 菜单与配置）。已按《platform-frontend-admin-UI设计系统-详细设计》V1.0 实现，接入 **真实后端接口**（`snail-platform-app` :8080，经 Vite 代理同源访问）。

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

登录：种子账号（admin / EMP1001~1006，演示密码见 `scripts/seed_demo_data.py` 文件头）。409 `TENANT_SELECTION_REQUIRED` 会动态展开租户编码输入；SSO 回调复用 `/login?code=&state=` 处理；`mustChangePassword` 触发统一落地到 `/change-password` 的强改密路由（对齐 IAM 契约）。

## 结构（设计文档 §9 映射）

| 位置 | 内容 |
| --- | --- |
| `src/styles/tokens.scss` | Design Tokens 唯一来源（§3） |
| `src/styles/components.scss` | 组件精修层：面板/表格/固定列 sticky/status-pill/树/弹框/表单/分页（§5） |
| `src/styles/layout.scss` | 布局框架 + 登录页 + 工作台样式（§6/§7） |
| `src/config/ui-config.ts` | 全局 UI 配置（分页规格/尺寸/语言清单） |
| `src/config/themes.ts` | 9 套主题预设 + 色阶派生 `applyPrimary`（明暗混色目标切换）+ 侧边栏变量组 |
| `src/composables/` / `src/stores/app.ts` | 主题应用与持久化（`syncDom` 为坑位 #2/#5 统一修复入口） |
| `src/api/http.ts` | axios 实例 + `ApiResponse` 信封解包（`code!=='0'` 抛 `ApiError`）；401 清除登录态回登录，403 保留会话并提示无权限（不回登录） |
| `src/api/{auth,iam,hrm}.ts` | 真实端点封装（全部对齐后端 Controller 签名与乐观锁 version） |
| `src/api/types.ts` | 后端 DTO 镜像（ID 均为 string，后端 `ToStringSerializer`） |
| `src/views/**` | 登录 / 工作台 / 组织 / 员工 / 角色权限 / 账号 |

## 已接入的真实接口

| 页面 | 端点 |
| --- | --- |
| 登录页 / 强改密 | `GET /auth/login-methods`、`POST /auth/login`（409 租户消歧）、`GET /auth/login-url`（SSO PKCE）、`POST /auth/callback`、`POST /account/{id}/password/change` |
| 布局 / 路由 | `GET /auth/me`（权限码过滤菜单）、`GET /menus/my`（菜单树下发）、`POST /auth/logout`；受保护路由按 `meta.permission` 拦截无权限页面到 `/403` |
| 工作台 | `GET /hrm/reports/org-headcount`、`GET /hrm/organizations/tree`、`GET /iam/roles`、`GET /iam/accounts` |
| 组织管理 | `GET/POST /hrm/organizations`、`PATCH /{id}`、`POST /{id}/enable|disable`（根组织省略 parentId） |
| 员工管理 | `GET /hrm/employees`、`GET /{id}`（取 version）、`PATCH /{id}`、`POST /hrm/employee-changes/onboard`、`GET /hrm/positions` |
| 角色权限 | `GET/POST/PATCH /iam/roles`、`GET /roles/{id}/permissions`（回显已授权限）、`PUT /roles/{id}/permissions`（全量覆盖）、`GET /iam/permissions`（三级权限树） |
| 账号管理 | `GET /iam/accounts`、`POST /{id}/enable|disable|unlock`、`POST /iam/admin/accounts/{id}/password/reset`（管理员重置返回临时密码，随后进入强改密流程） |

## 与 shared 的关系

- 工程为 `snail-platform-frontends` npm workspaces 成员；`@snail/platform-shared` 以**源码方式**引用（Vite alias `@snail/shared` → `../shared/src`，无独立构建）。
- 语言资源唯一来源：`shared/src/locales/{zh-CN,en-US}.json`（设计文档 §8）；请求封装基类与响应契约（`ApiResponse`/`PageResult`/`ApiError`）同源。

## 约定

- 页面禁止写死颜色/尺寸（白名单：status-pill 语义色、侧边栏深色调色板）；
- 破坏性操作（停用/解锁/重置密码）一律 MessageBox 二次确认 + 乐观锁 `version` 透传；
- ID 一律按 string 处理；角色/账号授权为全量覆盖语义（PUT）；
- 新组件先按设计文档 §5 规格评审，落到 `components.scss`，页面零定制样式。
