# platform-frontend-admin UI 设计系统详细设计

| 版本 | 日期 | 修订说明 | 作者 |
| --- | --- | --- | --- |
| V1.0 | 2026-12-27 | 首版：以 `ui-demo/index-v7.html`（已评审通过）为唯一基线，固化 Design Tokens、主题系统、组件规格、页面骨架与转正式工程映射 | 平台组 |
| V2.0 | 2027-01-02 | **设计基线切换**：全站统一采用 `platform-frontend-approval` 的流程 UI 视觉体系，以 `ui-demo-flow/index.html`（保留 admin 全部页面功能、仅换 UI 的全功能 HTML demo）为新基线；原 v7 浅色企业风设计系统（9 套预设、232px 侧栏、#4475a7 品牌色）作废并演进为本版；补充 6 套流程主题、顶栏业务域 + 侧栏多级菜单混合布局、审批中心 7 tab 与 `@snail/platform-shared` 公共包视觉层规划 | 平台组 |

> **实现现状说明（2027-01-02 更新）**：本版已在正式工程落地。`@snail/platform-shared` 已收敛雪花 ID 精度保护，并收纳全站主题、Design Tokens 与 Flow 视觉层（`src/theme`、`src/styles`），`platform-frontend-approval` 与 `platform-frontend-admin` 正式工程均已消费本版视觉体系；admin 通过 `admin:typecheck`、`admin:build` 与前后端联调（登录、主题 6 套切换、业务域与侧栏、组织/角色/审批页面，控制台 `ERRORS: none`）。`/ui/kit` 总览页已上线（admin `/ui/kit`，含令牌/主题/组件展示与登记表）；approval 的 i18n 补齐、通用 SFC 抽取与 12 个待建前端脚手架按 §9 后续推进。

## 0 决策变更摘要

| 项 | V1.0（2026-12-27） | V2.0（2027-01-02，现行） |
| --- | --- | --- |
| 视觉基准 | admin `ui-demo/index-v7.html`（云山蓝浅色企业风） | `platform-frontend-approval` 流程 UI；demo 为 `snail-platform-frontends/ui-demo-flow/index.html` |
| 适用范围 | admin，并计划推广至其余 11 个前端 | 全站统一前端设计系统（admin / approval / 待建 12 个 Web 前端；移动端仅同步 token） |
| 品牌主色 | `#4475a7` | 青绿系 `--teal`，默认主题 `mist-light` = `#0f9f82` |
| 主题预设 | 9 套（bento / classic / …），`snail_theme_id` + `applyPrimary` | 6 套流程主题（3 浅 3 深），`html.dark`/`html.light` + `data-flow-theme` + `html.compact` + `snail-flow-theme` |
| 导航形态 | 232px 侧栏 + 60px 页头 + 36px tags-view | **顶栏业务域切换 + 224px 侧栏多级菜单**混合 + 54px 顶栏 + 34px tags-view |
| 组件尺寸 | 14px 正文 / 8px 圆角 / 默认组件高 | 13.5px 正文 / 12.5px EP 基准 / 9px 圆角 / 36px 组件高 |
| 设计文档状态 | 生效 | **作废，演进为 V2.0**；v7 原型与旧 `tokens.scss`/`components.scss`/`themes.ts` 作为迁移前对照保留 |

**变更原因**：流程前端的深色控制台质感、青绿状态体系、紧凑发丝线表格在审批与数据密集场景中观感更佳，且已是完整闭环的样式实现，统一成本主要集中在 admin 一次换肤与 12 个待建工程的基线对齐。

**不变约束**：admin 的全部页面功能、接口契约、权限码与业务交互**一律保留**，本版只改 UI，不删功能、不改后端契约。

## 1 建设目标与设计基线

**目标**：以流程 UI 为唯一视觉与组件来源，固化为可执行的全站工程设计文档。所有前端页面的样式必须引用本版定义的 Tokens 与组件规格，禁止散落写死颜色 / 尺寸；组件层不依赖业务 store / API。

**设计基线**：`snail-platform-frontends/ui-demo-flow/index.html`（单文件 HTML demo，147 KB，浏览器直开，CDN 依赖 Vue 3.5.47 + Element Plus 2.14.9 + ECharts + Icons）。该 demo 依据 admin 各页面**真实源码**（`OrgView.vue`、`EmployeeView.vue`、`RoleView.vue`、`AccountView.vue`、`Approval*View.vue`、`AdminLayout.vue`、`ThemeDrawer.vue` 等）逐页还原字段、表格列、查询条件、弹窗与交互，仅替换为流程 UI 皮肤。旧简版保留为 `index-v1.html` 供对比。

**demo 校验结果（2027-01-02）**：静态标签配平与 JS 语法通过；系统 Edge 无头浏览器逐页走查所有页面、弹窗、二次确认、主题抽屉与深浅切换，约 22 张截图位于 `ui-demo-flow/shots-full/`，控制台 `ERRORS: none`；复验脚本 `ui-demo-flow/tools/verify-full.js`。

**参考来源**（视觉范式，非代码依赖）：Ant Design Pro（查询卡 + 表格卡）、Arco Design Vue（发丝线表格）、vben-admin（hover 左侧强调条）、soybean-admin（信息层级）、shadcn/ui（焦点环与发丝边）、vue-element-admin（tags-view）。

**待确认项（demo 已按下列方案实现，需正式拍板）**：① 全站默认主题采用 `mist-light`（浅色雾松青），深色与色盲友好主题作为可选项；② 导航采用"顶栏业务域 + 侧栏多级菜单"混合形态，以承载 ERP 多级菜单。

**不建设**（本版不含）：移动端 Web 组件复用（`erp-frontend-mobile` 为 uni-app + wot-design-uni，仅同步 token 与 i18n）；新增后端接口。

## 2 技术栈与工程约束

与《技术选型清单》锁定版本一致：

| 依赖 | 版本 | 用途 |
| --- | --- | --- |
| Vue | 3.5.47 | 框架（Composition API + `<script setup>`） |
| Vite | 8.0.3 | 构建（target `es2022`） |
| TypeScript | 5.9.3 | 类型（`vue-tsc` 3.2.4） |
| Element Plus | 2.14.9 | 组件库（含 `@element-plus/icons-vue` 2.3.2） |
| Pinia | 4.1.0 | 状态 |
| Vue Router | 4.6.4 | 路由 |
| Axios | 1.13.2 | HTTP 请求 |
| vue-i18n | 11.1.12 | 国际化（zh-CN / en-US） |
| ECharts | 6.1.0 | 图表（仅工作台/报表页） |
| bpmn-js | 18.31.1 | 流程设计器 / 轨迹图（approval 与 admin 同版本） |
| Sass | 1.97.3 | 样式预处理 |
| unplugin-auto-import / unplugin-vue-components | 20.3.0 / 29.1.0 | approval 工程自动引入；新工程是否沿用待统一 |

**工程约定差异（统一时需收敛）**：approval 采用 unplugin 自动引入且**当前零 i18n（中文硬编码）**，未接入 `@snail/platform-shared`；admin 为显式导入 + vue-i18n + `@snail/platform-shared`。统一后所有前端必须接入 shared 的 i18n、请求封装（含雪花 ID 大整数 parse 前保护）与统一主题入口。

接口仍经 Vite 开发代理 / nginx 直连 `snail-platform-app`（`/api/v1/iam`、`/api/v1/hrm`、`/api/approval`），`snail-erp-bff-admin` 尚未建设；`GET /api/v1/iam/menus/my` 仅封装未接入，菜单由静态路由 + `meta.permission` 过滤生成。

## 3 Design Tokens 规范

### 3.1 语义映射原则

流程 UI 原有 `--bg-0/1/2/3`、`--panel`、`--teal`、`--amber`、`--danger`、`--blue`、`--violet`、`--line`、`--text-1/2/3` 等变量直接作为视觉基线。**抽公共包时**在其上补一层 `--snail-*` 语义别名（`--snail-primary: var(--teal)`、`--snail-surface: var(--panel-solid)` 等），供主题换色与跨端（含移动端）映射；严禁重新引入 V1.0 的 `#4475a7` / `--snail-aside-*` 旧色板。

软色、透明线、hover 底**一律用 `color-mix(in srgb, var(--teal) N%, transparent)` 派生**，禁止像 `flow-ui.css` 那样枚举 `--teal-a02…--teal-a92` 数十个静态透明度别名（迁移收口要求）。

### 3.2 色彩：明暗基线

| Token | `html.light`（晨航青） | `html.dark`（夜航青） | 用途 |
| --- | --- | --- | --- |
| `--bg-0` | `#eef4f3` | `#050f14` | 页面最底层背景 |
| `--bg-1` | `#f6faf9` | `#071820` | 次级背景 |
| `--bg-2` | `#fbfdfc` | `#0a1f29` | 卡片底 / 输入底 |
| `--bg-3` | `#ffffff` | `#0d2731` | 弹层 / 浮层实底 |
| `--panel` | `rgba(255,255,255,.92)` | `rgba(12,33,43,.86)` | 卡片半透底 |
| `--panel-solid` | `#ffffff` | `#0b202a` | 卡片不透明底（固定列必用） |
| `--line` | `rgba(18,58,56,.14)` | `rgba(151,199,200,.13)` | 发丝边 / 分隔线 |
| `--line-strong` | `rgba(18,58,56,.26)` | `rgba(151,199,200,.23)` | 强调边 |
| `--text-1` | `#14282a` | `#e8f3f0` | 主文字 |
| `--text-2` | `#3f5b58` | `#a9bfbc` | 次要文字 |
| `--text-3` | `#64807c` | `#7b9592` | 表头、hint、placeholder |
| `--teal` | `#0da284` | `#1ec9a5` | 品牌主色（唯一真实来源） |
| `--amber` | `#c6801f` | `#e8ad55` | 警告 |
| `--danger` | `#d94f45` | `#ef7269` | 危险 / 驳回 |
| `--blue` | `#2c82b5` | `#67b6dc` | 信息 |
| `--violet` | `#7d6ad6` | `#a99bf0` | 辅助语义色 |
| `--scrim` | `rgba(6,24,26,.45)` | `rgba(2,10,14,.72)` | 遮罩 |

派生变量（在 `:root` 统一定义，随 `--teal`/`--amber`/`--danger` 联动）：`--teal-soft`（10%）、`--teal-line`（28%）、`--line-a06`（6%）、`--line-a075`（7.5%）、`--line-a3`（30%）、`--wash-02/03/035/06/08`、`--sidebar-active`（18%）；软色与线色同理派生。

### 3.3 Element Plus 唯一覆写通道

```css
html.light, html.dark {
  --el-color-primary: var(--teal);
  --el-color-primary-light-3: color-mix(in srgb, var(--teal) 70%, var(--bg-3));
  --el-color-primary-light-5: color-mix(in srgb, var(--teal) 50%, var(--bg-3));
  --el-color-primary-light-7: color-mix(in srgb, var(--teal) 30%, var(--bg-3));
  --el-color-primary-light-8: color-mix(in srgb, var(--teal) 20%, var(--bg-3));
  --el-color-primary-light-9: color-mix(in srgb, var(--teal) 10%, var(--bg-3));
  --el-color-primary-dark-2: color-mix(in srgb, var(--teal) 80%, #000000);
  --el-color-success: var(--teal); --el-color-warning: var(--amber);
  --el-color-danger: var(--danger); --el-color-error: var(--danger); --el-color-info: var(--text-3);
  --el-bg-color-page: var(--bg-0); --el-bg-color: var(--panel-solid);
  --el-bg-color-overlay: var(--bg-3); --el-mask-color: var(--scrim);
  --el-border-radius-base: 9px; --el-border-radius-small: 7px;
  --el-font-size-base: 12.5px; --el-font-size-small: 11.5px;
  --el-component-size: 36px; --el-component-size-small: 30px; --el-component-size-large: 42px;
}
html.compact { --el-component-size: 30px; --el-component-size-small: 26px; }
html.compact .el-table td.el-table__cell { padding: 5px 0 !important; }
html.compact .el-table th.el-table__cell { padding: 6px 0 !important; }
```

**关键约束**：`--el-color-primary-light-*` 的混色目标是 `var(--bg-3)`（随明暗自动切换），因此**不再需要 V1.0 的 `applyPrimary(color, dark)` 四处传 dark**；深色模式由 `html.dark` 与 `data-flow-theme` 提供变量组，EP 变量自动联动。自定义主题仅需覆写 `--teal` 一个变量即可完成全站换色。

### 3.4 几何与字体

```css
:root {
  --header-h: 54px; --aside-w: 224px; --tags-h: 34px;
  --radius: 9px; --radius-sm: 7px;
  --font-sans: 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei', sans-serif;
  --font-mono: 'JetBrains Mono', ui-monospace, Consolas, monospace;
}
body { font-size: 13.5px; line-height: 1.5; }
:focus-visible { outline: 2px solid var(--teal); outline-offset: 2px; }
```

| 层级 | 规格 | 应用 |
| --- | --- | --- |
| Body | 13.5px / 400 | 默认正文、表单控件 |
| EP Base | 12.5px（small 11.5px） | 按钮、输入、表格内容 |
| Heading | 15~16px / 600 | 区块标题、弹框标题 |
| Caption | 11~12px | 表头、hint、徽标、eyebrow（10px / letter-spacing 1.3px） |
| Mono | 12px | 编码、流程变量 JSON、临时密码（18px / 600） |

数字（KPI、数字列、计数徽标）一律 `tabular-nums`。

## 4 主题系统设计

### 4.1 主题模型

主题 = **预设皮肤（明暗 + 色板） + 紧凑密度 + 自定义主色** 四要素组合，运行时无刷新切换：

| 要素 | 实现 |
| --- | --- |
| 明暗模式 | `html.dark` / `html.light`（`color-scheme` 同步） |
| 皮肤 | `html[data-flow-theme='<id>']` 覆写 `--bg-*`/`--panel*`/`--line*`/`--text-*`/`--teal`/`--sidebar-*` |
| 紧凑密度 | `html.compact`（缩小 `--el-component-size` 与表格单元格 padding） |
| 自定义主色 | 覆写 `--teal` 即可；自建主题保存 `{ id, name, primary, dark, compact, base }` |

持久化键：`localStorage['snail-flow-theme']`。**V1.0 的 `snail_admin_theme_v1` / `snail_theme_id` 与 9 套预设作废**，迁移时不得保留双轨映射。

### 4.2 内置预设（6 套，3 浅 3 深）

| id | 名称 | mode | 主色 `--teal` | 说明 |
| --- | --- | --- | --- | --- |
| `mist-light` | 雾松青·默认 | light | `#0f9f82` | **全站默认**；浅色内容区 + 深青侧栏 `#0a302c` |
| `light` | 晨航青 | light | `#0da284` | 与 approval `index.html` 浅色基线一致 |
| `cb-light` | 海盐蓝 | light | `#2563c9` | 色盲友好，侧栏 `#0a2140` |
| `dark` | 夜航青 | dark | `#1ec9a5` | 完整深色控制台（approval 默认） |
| `obsidian-dark` | 曜石黑 | dark | `#35d6b5` | 墨绿深色，侧栏 `#08211e` |
| `cb-dark` | 深海蓝 | dark | `#7cb8ff` | 深色色盲友好，侧栏 `#081426` |

自建主题取色板：`#0f9f82 #13c2c2 #2f54eb #2563c9 #52c41a #722ed1 #eb2f96 #fa8c16`；支持名称、主色、深色模式、紧凑密度与侧栏风格，并可「恢复默认」回到 `mist-light`。

### 4.3 侧栏配色变量

`--sidebar-bg`、`--sidebar-text`（`#c9e4df`）、`--sidebar-muted`（`#7faaa3`）、`--sidebar-active`（`color-mix(in srgb, var(--teal) 18%, transparent)`）。各预设已覆写 `--sidebar-bg`/`--sidebar-text`，选中项左侧 2px `--teal` 强调条 + 浅色字 `#f2fffc`；**不再使用 V1.0 的右侧 3px 竖条与 `--snail-aside-*` 五变量内联覆写**，从机制上消除内联覆盖 `html.dark` 的优先级陷阱。

## 5 组件规格

> 实现载体为 `@snail/platform-shared` 的全局样式层与无业务依赖 SFC；页面零定制样式。

### 5.1 列表页双段骨架

`.page-stack`（纵向流）> 查询卡（`.filter-card` / `.panel`）与表格卡（`.panel`）：查询卡含筛选网格 + 查询/重置/展开；表格卡含标题栏、工具条、贴边发丝线表格、底部已选提示与分页。

### 5.2 表格（发丝线 + hover 强调条）

```css
.el-table tbody tr:hover > td.el-table__cell { background: var(--teal-soft) !important; }
.el-table tbody tr:hover > td.el-table__cell:first-child { box-shadow: inset 2px 0 0 var(--teal); }
```

- 仅横向发丝线，无竖线、无斑马纹；表头小字号次要色；单元格语义类 `.cell-link`（`--teal` / 500 / hover 下划线）、`.cell-strong`（600 主文字）、`.cell-muted`（`--text-3`）、`.mono`；
- 固定列（EP 2.14 约束不变）：**类名是 `.is-right` / `.is-left`**，需自行补 `position: sticky` + 不透明 `var(--panel-solid)` 底 + 滚动阴影，hover 同步 `var(--teal-soft)`；
- 分页：`pageSizes: [10, 20, 50]`，`layout: 'total, sizes, prev, pager, next, jumper'`，`sizes` 必须与 `:page-sizes` 成对出现。

### 5.3 状态胶囊 status-pill

`.status-pill`（height 22px / radius 11px / 12px / 500 / 色点 + 文案双通道），语义变体 `.is-teal`、`.is-amber`、`.is-danger`、`.is-blue`、`.is-violet`，色值与软底/线由 §3.2 语义色派生；状态呈现不得只靠颜色。

### 5.4 树 Tree

组织树使用文件夹图标 + 计数徽标（`.tree-node__icon` 取 `--teal`），过滤时保留父节点，支持展开/收起全部；权限树为三级 `模块:资源:权限点` 结构，EP 展开箭头与自定义图标不叠加。选中行 `--teal-soft` 底 + 左侧强调。

### 5.5 弹框 Dialog / 抽屉 Drawer / MessageBox

分区弹框：header（标题 + 副标题）、body（`--panel-solid` 底）、footer（发丝线分隔 + 右对齐操作）；遮罩 `--scrim`。破坏性操作（停用/冻结/解锁/重置密码/驳回）二次确认 MessageBox；一次性临时密码弹窗在关闭时清空内存密码并支持复制。

### 5.6 表单与按钮

- 查询区 `.filter-grid` 自适应网格；分组表单 `.section-title`（3px 竖条 + 标题）分区；必填红星 + 规则说明条；
- 主按钮 `.el-button--primary`：`--teal` 底 + `#041512` 深字 + `0 2px 12px color-mix(teal 22%)`；hover 提亮；非主按钮 hover 为 `--teal-soft` 底 + `--teal-line` 边 + `--teal` 字；
- 输入框聚焦 `box-shadow: 0 0 0 1px var(--teal) inset`；链接按钮 `.cell-link`；
- 每屏仅一个 primary CTA，操作列 link 按钮不换行。

### 5.7 其余基础件

tag、alert、descriptions、step、tabs、skeleton、progress、collapse 统一消费 §3 变量；tabs 激活项 `--teal` 文字 + 下边线。

## 6 页面骨架与功能清单（对齐 admin 源码）

> 本表同时是"保留 admin 页面功能、只改 UI"的验收清单，demo 已按真实源码逐项实现。

| 页面 | 结构与功能 |
| --- | --- |
| 登录 / SSO / 强改密 | 920px 双栏（品牌特性区 + 表单区，网格背景 + 光晕）；租户编码、账号密码、SSO 页签、记住用户名、语言切换、409 租户消歧、强改密策略校验（10 位四类字符 + 历史 5 次防复用） |
| 工作台 | 4 项 KPI 卡（右侧 3px 语义强调条 + 42px 图标块）、编制趋势面积图与组织人数分布环图（ECharts 随主题重绘）、常用入口、待我处理 |
| 组织管理 | 左树（文件夹图标 / 子节点数徽标 / 过滤保留父节点 / 展开收起全部）右详情（编码/组织类型/排序/上级/状态/version）+ 子组织表；新建根/子组织、编辑（类型禁用）、启停 |
| 员工管理 | 关键字 + 级联组织树选择 + 状态 + 截止日期查询；录入员工（组织联动岗位、入职日期、雇佣类型、试用期截止、备注、同日一次异动提示）、编辑姓名携带 `version`、人事异动 |
| 角色权限 | 单表格卡（编码/名称/数据权限/状态/版本）；新建/编辑角色；三级权限树弹框（搜索保留隐藏已选、展开/收起、「已选 N 个权限点 · 全量覆盖语义」） |
| 账号管理 | 状态四态（ACTIVE/LOCKED/DISABLED/PENDING_ACTIVATION）与按态操作按钮；启停/解锁二次确认；重置密码提交凭据行 `credentialVersion`；一次性临时密码弹窗（关闭清空 + 复制） |
| 审批待办 / 已办 | 多选 + 批量通过/驳回（意见弹框、驳回必填）；通过/驳回/转办/加签；单据显示 `businessType/businessKey`；实例详情抽屉与流程轨迹 |
| 我发起的 / 抄送 / 消息 | 发起审批（流程编码、业务类型、业务键、标题、幂等键、流程变量 JSON）、催办/撤回、只看未读、全部已读 |
| 流程模型 | 搜索 + 状态筛选、导入模型、新建流程、设计器 / 简单配置（线性节点增删）、发布、版本记录、导出、复制、启停用 |
| 审批管理（7 tab） | 流程定义（XML/启停）、运行实例、调度作业（定时器/死信/Outbox）、审计日志、租户配置、远程服务、流程模板 |
| 主题设置抽屉 | 6 套流程预设、自建主题（名称/主色/深色/紧凑/侧栏风格）、快速主色微调、恢复默认 |

## 7 布局框架

```
.flow-shell
├── .topbar                    ← 54px 深色顶栏：Logo · 业务域切换(平台总览/组织人事/身份权限/审批中心) · 菜单搜索 · 刷新 · 通知 · 主题抽屉 · 深浅 · 全屏 · 用户
├── .aside                     ← 224px 深色侧栏（可折叠）：分组标题 + 多级菜单项 + 计数徽标；选中态 --sidebar-active + 左侧 --teal 强调条
└── .main-pane
    ├── .tags-view             ← 34px；标签打开/关闭、首页不可关闭
    └── .page-content          ← 页面内容区，padding 16
```

- **混合导航理由**：approval 纯 TopNav 只能承载一级菜单，ERP 业务端菜单层级多，故采用"顶栏业务域 + 侧栏多级菜单"；主题外壳仍消费同一套 flow token。
- 头部功能全部保留：菜单折叠、刷新（viewKey 重挂载）、主题设置抽屉、深浅切换、语言切换、通知下拉与全部已读、全屏、用户下拉退出、菜单搜索弹窗（名称/路由过滤跳转）。

## 8 i18n 与无障碍门禁

**i18n**：菜单与公共文案走 vue-i18n（zh-CN / en-US），资源位于 `shared/src/locales/{zh-CN,en-US}.json`。**实现现状（2027-01-02）**：approval 正式工程当前中文硬编码、零 i18n，抽公共组件时须一并补齐；demo 为中文演示稿。

**P0 无障碍 / UX 门禁**（每页提交前自检）：

| 规则 | 要求 |
| --- | --- |
| 图标按钮 | 一律 `aria-label` |
| 状态呈现 | 色 + 文案 + 色点三通道，不只靠颜色 |
| 破坏性操作 | MessageBox 二次确认，danger 语义 |
| 必填标注 | 红星 + 文字规则说明 |
| 空状态 | el-empty + 引导文案 |
| 单一主 CTA | 每屏仅一个 primary 按钮 |
| 键盘 | 表单 Enter 提交、弹框 Esc 关闭、菜单项可 Tab 聚焦；`:focus-visible` 2px `--teal` 轮廓 |

## 9 统一落地路径与迁移映射

### 9.1 目标包结构

| 归属 | 内容 | 说明 |
| --- | --- | --- |
| `@snail/platform-shared`（现有，已更新） | i18n 语言包、`request()`（字符串信封 + `protectLargeIntegers`/`safeJsonParse` 雪花 ID 大整数 parse 前保护 + 401/403）、统一 auth 契约 | admin `api/http.ts` 已接入 `transformResponse: safeJsonParse`；approval 待收敛至此 |
| `@snail/platform-shared` 视觉层（**已建**，随 shared workspace 源码包，无独立构建，不另建 `platform-ui` 包） | `src/styles/tokens.css`（6 套主题 + EP 覆写 + `--snail-*` 兼容别名）、`src/styles/flow.css`（混合布局、组件视觉层）、`src/theme/index.ts`（6 套预设 + `applyFlowTheme`/`applyFlowPatch` + 持久化）；通用 SFC 待补；`/ui/kit` 总览页已在 admin 上线（`src/views/ui-kit/UiKitView.vue`） | 组件一律 props/emit，不 import 任何业务 store/API |
| 各业务前端 | 只保留页面视图与业务 API 适配 | 禁止复制样式与通用组件 |

### 9.2 分阶段迁移（避免一次性重写）

1. **阶段一：抽包 + Token 别名先行（已完成）**——在 `@snail/platform-shared` 内建视觉层（`src/theme`、`src/styles`），flow 样式收拢并加 `--snail-*` 兼容别名、`color-mix` 派生；统一主题入口（废 `applyPrimary`/`applyAsideVars` 双轨与 `snail_theme_id`）；approval 零改造。
2. **阶段二：admin 换肤（已完成）**——`styles/index.ts` 消费公共包，`config/themes.ts`/`stores/app.ts` 委托 `applyFlowTheme`，`AdminLayout.vue` 改为顶栏业务域 + 侧栏多级菜单，`ThemeDrawer.vue` 切 6 套流程主题，`HomeView.vue` 清除硬编码色值并随主题重绘 ECharts；同步修复账号类型枚举漂移（后端 `INTERNAL/EXTERNAL/SERVICE`）导致的 i18n 崩溃。`/ui/kit` 总览页已上线（静态路由 + 侧栏固定入口，令牌运行时读取、6 主题卡片切换、组件示例与登记表，语言包 `kit` 命名空间）。
3. **阶段三：文档与待建工程（进行中）**——修订技术文档中对 admin v7 的引用；12 个待建 Web 前端从统一脚手架起步，直接消费 `@snail/platform-shared`。
4. **阶段四：移动端（待启动）**——`erp-frontend-mobile` 仅把 `--snail-*` 色彩/字号/圆角映射到 wot-design-uni 主题变量，共用 i18n 语言包，不复用 Web CSS/SFC。

### 9.3 原型 → 工程映射

| 原型位置 | 正式工程位置 | 转换方式 |
| --- | --- | --- |
| `:root` / `html.light` / `html.dark` / `data-flow-theme` Tokens 段 | `@snail/platform-shared/styles/tokens.css` | 原样搬运并补 `--snail-*` 语义别名，收口静态透明度别名 |
| `.el-*` 覆写段 | `@snail/platform-shared/styles/el-theme.css` | 原样搬运；**禁止整份 flow 样式无作用域跨端引入前不做类名冲突排查** |
| 通用组件与布局外壳 | `@snail/platform-shared/components/*`、`layouts/*` | template-string → SFC，抽 props/emit，去业务 store/API 依赖 |
| 主题预设 + `localStorage['snail-flow-theme']` | `@snail/platform-shared/theme/index.ts` | TS 化，统一 6 套预设 + 自建主题 |
| 各页面 template + setup | `src/views/**/*.vue` | 业务功能代码保留，仅替换样式类与组件引用 |
| CDN 依赖 | `package.json` 锁定 §2 版本 | 删除 CDN script 引用 |

**工程硬约束**：页面禁止散落写死颜色 / 尺寸，一律引用 Tokens；公共样式禁止无前缀通用类名外泄（`.btn`、`.panel`、`.content`、`.page-head` 等须加作用域或迁为 SFC）。

## 10 已知坑位清单（实现必读）

| # | 坑位 | 后果 | 正确做法 |
| --- | --- | --- | --- |
| 1 | EP 2.14 固定列类名是 `.is-right`/`.is-left`，非 `el-table-fixed-column--right`；官方只给 text-align | 固定列被推出可视区、滚动穿透重叠 | 自行补 sticky + 不透明 `var(--panel-solid)` 底 + 滚动阴影（§5.2） |
| 2 | `el-pagination` layout 含 `sizes` 未传 `:page-sizes` | 分页整体不渲染（静默失败） | 常量强制成对出现（§5.2） |
| 3 | flex 容器裸文本节点不参与 flex 布局 | 待办行文字换行拥挤、`> span:last-child` 误命中药丸 | 文字显式包裹 span（§6 工作台） |
| 4 | `.el-table` 行 hover 强调条只加在首列 `td:first-child` | 有固定列或首列隐藏时强调条错位 | 与固定列 sticky 一并回归验证 |
| 5 | `flow-ui.css`(5923 行) / `flow-el-theme.css`(1657 行) 含约 370 个无前缀通用类与全局 `body/button/input` 重置 | 与 admin `components.scss` 类名重叠、互相覆盖；`html.dark` 下约 256 条 `.el-*` 覆写使统一 token 失效 | 抽包时加作用域或重写为 SFC，删除重复 `.el-*` 覆写，禁止整份文件直接跨工程并存 |
| 6 | V1.0 `applyPrimary` 按明暗切混色目标的坑位已由本版机制消解 | 若迁移期两套主题并存，仍会复现暗色 hover 发灰 | 不在新包保留 `applyPrimary` 双轨；彻底清理 `snail_theme_id` / `snail_admin_theme_v1` |
| 7 | 雪花 ID（19 位 Long）经 JSON number 解析精度截断 | 模型/实例/任务详情页 404、审批 `/tasks/undefined/approve` | **已收敛到 shared**：`protectLargeIntegers`/`safeJsonParse`，admin `http.ts` 已接入；approval 待切换 |
| 8 | approval 无 i18n、中文硬编码；`request.ts` 为独立实现 | 与 shared 契约漂移、多语言缺失 | 文案抽至 shared 语言包，请求层合一（待办） |
| 10 | vue-i18n 11 对空/undefined key 抛 `Invalid arguments`，可致整个路由视图渲染树损坏 | 枚举漂移（如后端 `INTERNAL/EXTERNAL/SERVICE` 对前端 `LOCAL/EXTERNAL`）导致页面显示上一个路由的内容 | 未知枚举走 `te(key)` 判断后回退原值；已修复 `AccountView` 与 `api/types.ts` |
| 9 | 根组件模板引用 setup 未 return 的变量 | 白屏（无报错） | SFC + `<script setup>` 由 `vue-tsc` 兜底 |

## 11 验收标准

1. **Token 唯一性**：`@snail/platform-shared` 视觉层之外无十六进制色值 / 尺寸字面量；软色与线色由 `color-mix` 派生，无静态透明度别名枚举；
2. **主题回归**：6 套预设 + 自建主题 × 深浅 × 紧凑 × 侧栏风格全组合切换无刷新、无样式残留；`html.dark` / `html.light` / `data-flow-theme` / `html.compact` 组合正确；
3. **组件规格符合 §5**：发丝线表格 + hover 左侧强调条；固定列 sticky 正常；status-pill 色 + 文案 + 色点；分区弹框；
4. **页面功能零回退**：§6 清单逐页逐项核对，admin 原有字段、查询条件、弹窗、二次确认与接口契约全部可用；
5. **布局符合 §7**：顶栏业务域切换 + 侧栏多级菜单 + tags-view 与头部功能齐全；
6. **P0 门禁全过**（§8 表）；
7. **校验工具**：demo 阶段 `ui-demo-flow/tools/verify-full.js`（系统 Edge 无头逐页走查 + 收集 console error，通过标志 `ERRORS: none`）用于视觉回归；正式工程以 `npm run admin:typecheck` / `npm run admin:build` / `npm run approval:typecheck` / `npm run approval:build` 通过为准。admin 迁移后新增真机联调脚本 `output/admin_ui_check.js`（登录 → mist-light/dark/cb-light 主题切换 → 4 业务域与组织/角色/审批页面 → 恢复默认），实测 `ERRORS: none`，截图在 `output/itest-admin-ui/`。

## 12 与既有设计的衔接

| 既有文档 | 衔接点 |
| --- | --- |
| 《技术选型清单》§四 | 前端依赖版本锁定；本版为全站 UI 基线 |
| IAM 详细设计 §13.6.5 / §12 | 动态菜单 `GET /menus/my` 与登录状态机/错误码文案（当前仍未接入 `/menus/my`） |
| 《系统划分与服务建设方案》 | 本设计系统对全部 12 个前端项目生效；shared 语言资源为跨项目唯一文案来源 |
| `snail-platform-frontends/README.md` | 工程清单、approval 来源与适配、demo 位置与校验方式 |
