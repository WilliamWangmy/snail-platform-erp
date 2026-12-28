# platform-frontend-admin UI 设计系统详细设计

| 版本 | 日期 | 修订说明 | 作者 |
| --- | --- | --- | --- |
| V1.0 | 2026-12-27 | 首版：以 `ui-demo/index-v7.html`（已评审通过）为唯一基线，固化 Design Tokens、主题系统、组件规格、页面骨架与转正式工程映射 | 平台组 |

> **实现现状说明（2026-12-28）**：本文档是 UI 设计基线与目标规格。正式工程 `platform-frontend-admin` 已实现登录/强改密、工作台、组织、员工、角色权限、账号等页面；规格中尚未实现或与实现存在差异的主要部分已在对应章节以「实现现状」标注，功能现状以 `snail-platform-frontends/platform-frontend-admin` 源码与实际页面为准。

## 1 建设目标与设计基线

**目标**：将 v7 原型中评审通过的组件设计体系（表单 / 表格 / 树 / 弹框等）固化为可执行的工程设计文档，作为 `platform-frontend-admin` 正式工程 UI 实现的唯一依据。正式工程的所有页面、组件、样式必须引用本文档定义的 Tokens 与组件规格，禁止散落写死颜色 / 尺寸。

**设计基线**：`snail-platform-frontends/platform-frontend-admin/ui-demo/index-v7.html`（147KB 单文件原型，浏览器直开、hash 路由、CDN 依赖）。该版本继承 v6 的多主题配置中心与登录页（对齐 IAM `/auth` 契约），重做了全套基础组件。**现状（2026-12-28）**：仓库中已无 `platform-frontend-admin/ui-demo/` 目录，该原型未随仓库提供；本文档保留为设计与规格基线，正式工程以源码为准。

**参考来源**（视觉范式，非代码依赖）：

| 来源 | 借鉴点 |
| --- | --- |
| Ant Design Pro | 查询卡 + 表格卡双段式列表页、ProTable 工具条 |
| Arco Design Vue | 发丝线横向表格（无竖线、无斑马纹） |
| vben-admin | 行 hover 左侧强调条、卡片化列表页 |
| soybean-admin | 工具栏与表头的信息层级 |
| shadcn/ui | 焦点环、发丝边、极淡阴影（非重投影） |
| vue-element-admin | tags-view 多标签页 |

**规则来源**（ui-ux-pro-max 引擎）：UX-029 层级、UX-040 soft/hover/active 变体、UX-015 明确交互态、UX-031 8px 栅格、UX-036 数字 tabular-nums、UX-041 破坏性操作确认、UX-046 必填标注。

**不建设**（本版不含）：审批流程页面（bpmn-js 延后引入，见项目决策）；其余 11 个前端项目的页面实现（本文档的 Tokens 与组件规格对它们同样生效，属共享设计系统）。

## 2 技术栈与工程约束

与《技术选型清单》锁定版本一致，原型即按此验证：

| 依赖 | 版本 | 用途 |
| --- | --- | --- |
| Vue | 3.5.47 | 框架（Composition API + `<script setup>`） |
| Vite | 8 | 构建 |
| TypeScript | 5.9 | 类型 |
| Element Plus | 2.14.9 | 组件库（含 Icons 2.3.2） |
| Pinia | 4.1.0 | 状态 |
| Vue Router | 4.6.4 | 路由（`createWebHistory`） |
| vue-i18n | 11.1.12 | 国际化（zh-CN / en-US） |
| ECharts | 6.1.0 | 图表（仅工作台/报表页） |

接口规划经 `snail-erp-bff-admin` 聚合；登录支持账号密码与 Keycloak OIDC SSO；菜单树规划消费 IAM `GET /api/v1/iam/menus/my`（见《菜单管理与操作日志-详细设计》§6.5）。**实现现状（2026-12-28）**：`snail-erp-bff-admin` 尚未建设，前端经 Vite 代理（开发期）或 nginx（生产）直连 `snail-platform-app` 的 `/api/v1/iam`、`/api/v1/hrm`；`GET /menus/my` 仅封装未接入，菜单由静态路由 + `meta.permission` 过滤生成（无动态路由、无 `visible=0` 处理）；SSO 已接入（`/auth/login-url` 生成授权 URL 与 PKCE 会话，回调 `/login?code=&state=` 调用 `/auth/callback`）。

## 3 Design Tokens 规范

### 3.1 色彩：品牌色与色阶

默认品牌色 `#4475a7`（Calm Triadic 调色板，引擎推导 + 人工校正，规避默认 Element 蓝）。全站只允许引用变量，禁止十六进制字面量（status-pill 语义色与侧边栏深色调色板两处白名单除外）。**实现现状（2026-12-28）**：正式工程尚未完全达标，`HomeView.vue` 的统计卡/图表仍存在硬编码十六进制色值，部分页面有 scoped 样式与内联尺寸，属待整改项。

```css
:root {
  --snail-primary: #4475a7;        /* 品牌色，唯一真实来源 */
  --snail-primary-dark: #33598a;   /* dark-2：浅色模式向黑混 20% */
  --snail-primary-light-3: #7197bf;  /* 以下 N 级：浅色模式向白混 N0% */
  --snail-primary-light-5: #a1b9d3;
  --snail-primary-light-7: #c8d7e7;
  --snail-primary-light-8: #dbe4ef;
  --snail-primary-light-9: #edf2f7;
}
```

**色阶派生算法（关键约束）**：`applyPrimary(color, dark)` 必须按当前明暗模式切换混色目标——

- 浅色模式：`light-N` 向 `#ffffff` 混 N0%（Element 默认语义）；
- 深色模式：`light-N` 向 `#141414` 混 N0%（对齐 Element `dark/css-vars` 语义）；`dark-2` 改为向 `#ffffff` 混 20%；
- 派生结果同时写入 `--snail-primary-*` 与 `--el-color-primary*` 两组变量，一次计算全站联动；
- **所有调用点必须传当前 dark 状态**（主题应用 / 深浅切换 / 换色 / watcher 四处，漏传即复现"暗色下 hover 发灰发白"缺陷）。

主题感知软色用 `color-mix()` 派生，不落静态值：

```css
--snail-focus-ring: 0 0 0 3px color-mix(in srgb, var(--snail-primary) 20%, transparent);
--snail-row-hover:  color-mix(in srgb, var(--snail-primary) 6%,  transparent);
--snail-soft:       color-mix(in srgb, var(--snail-primary) 10%, transparent);
```

Element Plus 覆写（唯一换肤通道，不改组件库内部）：

```css
--el-color-primary: var(--snail-primary);
--el-color-primary-dark-2: var(--snail-primary-dark);
--el-color-primary-light-{3,5,7,8,9}: var(--snail-primary-light-{3,5,7,8,9});
--el-border-radius-base: 8px;
--el-font-size-base: 14px;
--el-switch-on-color: var(--snail-primary);
```

### 3.2 色彩：表面与文字（明暗双套）

| Token | 浅色 | 深色（`html.dark`） | 用途 |
| --- | --- | --- | --- |
| `--snail-surface` | `#ffffff` | `#1d2026` | 卡片 / 表格 / 弹框表面 |
| `--snail-surface-2` | `#f6f7f9` | `#121418` | 页面背景、footer、badge 底 |
| `--snail-border` | `#d7e0ea` | `#2c313a` | 发丝边 / 分隔线 |
| `--snail-text-secondary` | `#6b7280` | `#8d93a0` | 次要文字、表头、hint |

深色模式只切换表面变量，品牌色不变；文字主色沿用 EP `--el-text-color-*`（`dark/css-vars.css` 接管）。

### 3.3 状态语义色（status-pill 专用，深浅两套）

| 语义 | 浅色 文字 / 底 | 深色 文字 / 底 |
| --- | --- | --- |
| success | `#237804` / `#f0fbe8` | `#a3d134` / `rgba(103,194,58,.14)` |
| warning | `#a15c00` / `#fff5e0` | `#f0b429` / `rgba(230,162,60,.14)` |
| danger | `#b42318` / `#fdeceb` | `#f97066` / `rgba(245,34,54,.14)` |
| info | `#475467` / `#f0f1f3` | `#98a2b3` / `rgba(152,162,179,.14)` |
| primary | 品牌色 / `--snail-soft` | 同左（`color-mix` 自适应） |

### 3.4 几何：圆角 / 阴影 / 布局尺寸

```css
:root {
  --snail-radius-sm: 6px;   /* tag、link 按钮、树节点、分页页码 */
  --snail-radius:    8px;   /* 输入框、按钮、菜单项（= --el-border-radius-base） */
  --snail-radius-lg: 12px;  /* 卡片 / 弹框 / 抽屉 / KPI 卡 */
  --snail-shadow-xs: 0 1px 2px rgba(16,24,40,.04);                          /* 卡片静置 */
  --snail-shadow-sm: 0 1px 3px rgba(16,24,40,.06), 0 1px 2px rgba(16,24,40,.04);
  --snail-shadow-md: 0 6px 16px -4px rgba(16,24,40,.10), 0 2px 6px -2px rgba(16,24,40,.06); /* hover 抬升 */
  --snail-shadow-lg: 0 24px 48px -12px rgba(16,24,40,.22);                  /* 弹框 */
  --snail-aside-width: 232px;   /* 侧边栏；折叠态 64px */
  --snail-header-height: 60px;  /* 页头 */
  --snail-tags-height: 36px;    /* tags-view */
}
```

> **决策**：以 v7 CSS 变量为准（232 / 60 / 36）。原型 `UI_CONFIG.layout` 中的旧值（220 / 56 / 34）来自 v1，转正式工程时作废，`ui-config.ts` 直接采用本表数值。

### 3.5 字体与字号层级

字体栈：`'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Hiragino Sans GB', 'Microsoft YaHei', sans-serif`（Inter 加载失败回退系统栈）。

| 层级 | 规格 | 应用 |
| --- | --- | --- |
| Display | 26px / 700 / -0.5px 字距 / `tabular-nums` | KPI 数值（`.kpi-num`） |
| Heading | 16px / 600 | 区块大标题 |
| Panel Title | 15px / 600 | 卡片标题、弹框标题（`.panel__title`、`.el-dialog__title`） |
| Body | 14px / 400 | 默认正文、表单控件 |
| Table | 13px / 400 | 表格（`.el-table` font-size）、树、待办行 |
| Label | 13px / 500 | 表单 label、link 按钮 |
| Caption | 12px / 400~500 | 表头（600 / .04em 字距）、hint、badge、tags-view |

**数字一律 `tabular-nums`**（UX-036）：KPI 数值、数字列（`.cell-num`）、计数徽标。

## 4 主题系统设计

### 4.1 主题模型

主题 = **品牌色 + 深浅模式 + 紧凑密度 + 侧边栏风格** 四要素组合，运行时换肤无刷新：

| 要素 | 实现 |
| --- | --- |
| 品牌色 | `applyPrimary(color, dark)` 派生色阶并覆写 EP 变量（§3.1） |
| 深浅模式 | `html.dark` 类切换表面变量组（§3.2）+ EP `dark/css-vars.css` |
| 紧凑密度 | `el-config-provider :size="compact ? 'small' : 'default'"` 全站联动 |
| 侧边栏风格 | `--snail-aside-*` 五变量组覆写（§4.3） |

持久化：`localStorage`（主题 ID + 自建主题列表），刷新恢复；手动微调（快速换色 / 深浅切换）与预设解耦——微调后不再命中任何预设卡片。

### 4.2 内置预设（9 套）

| id | 名称 | 品牌色 | dark | compact | aside |
| --- | --- | --- | --- | --- | --- |
| bento | 云山蓝·极简（默认） | `#4475a7` | 否 | 否 | light |
| classic | 品牌蓝·经典 | `#2f54eb` | 否 | 否 | dark |
| classic-dark | 品牌蓝·暗色 | `#2f54eb` | 是 | 否 | dark |
| teal | 青碧·紧凑 | `#13c2c2` | 否 | 是 | light |
| green | 翠绿·极简 | `#52c41a` | 否 | 否 | light |
| violet | 紫罗兰·极简 | `#722ed1` | 否 | 否 | light |
| pink | 玫红·极简 | `#eb2f96` | 否 | 否 | light |
| navy-dark | 暗夜蓝·运维 | `#409eff` | 是 | 否 | dark |
| darkops | 玫瑰暗夜·HUD | `#c77575` | 是 | 是 | dark |

预置取色板（自建主题用）：`#4475a7 #337fcc #2f54eb #3e8e9e #5e8c61 #bb588a #cda884 #8a6fa8`。

### 4.3 侧边栏变量组

```css
/* 浅色侧边栏（默认，随 html.dark 自动反转） */
--snail-aside-bg: #ffffff;          --snail-aside-bg-active: #edf2f7;
--snail-aside-fg-muted: #5a6472;    --snail-aside-divider: #d7e0ea;
--snail-aside-active-ring: #4475a7; /* 选中项右缘 3px 竖条 */

/* 深色侧边栏（aside=dark 时的内联覆写组） */
--snail-aside-bg: #1d2535;          --snail-aside-bg-active: #262f44;
--snail-aside-fg-muted: rgba(255,255,255,.72);
--snail-aside-divider: rgba(255,255,255,.08);
--snail-aside-active-ring: #ffffff;
```

**优先级陷阱**：`html.dark` 的 CSS 变量会被内联 style 覆盖（内联优先级高）。切到深色模式时必须 `removeProperty` 清理侧边栏五变量的内联覆写，交还给 `html.dark` 接管；否则深色侧边栏配色失效。

### 4.4 菜单项交互规格

- 菜单项 / 分组标题：文字 `--snail-aside-fg-muted`，hover 底 `--snail-aside-bg-active`；
- 选中项：底 `bg-active` + 品牌色文字 600 加粗 + **右缘 3px `--snail-aside-active-ring` 竖条**；
- Logo 区：28px 品牌色圆角标（radius 6）+ 产品名 16/700，底部 aside-divider 发丝线。

## 5 组件规格

> 以下每条均为转正式工程后的硬约束；实现载体为一个全局组件精修样式层（§9 映射到 `src/styles/components.scss`），业务页面零定制样式。

### 5.1 面板 Panel（列表页 / 区块骨架）

结构：`.page-stack`（纵向流，gap 16px）> `.panel`（surface 底、发丝边、radius-lg、shadow-xs、overflow hidden）> 三段式：

| 段 | 类名 | 规格 |
| --- | --- | --- |
| 头 | `.panel__head` | padding 14/20，底边发丝线；标题 15/600 + 品牌色图标；计数徽标 `.panel__count`（12px 胶囊，surface-2 底）；右侧操作区 `.panel__extra`（margin-left auto） |
| 体 | `.panel__body` | padding 20；**表格贴边用 `.panel__body--flush`（padding 0）** |
| 脚 | `.panel__foot` | padding 12/20，顶边发丝线，surface-2 底；左侧已选提示 `.panel__hint`（12px 次要色），分页靠右 |

### 5.2 表格（全套重做，去 border/stripe）

```css
.el-table {
  --el-table-border-color: var(--snail-border);
  --el-table-header-bg-color: transparent;
  --el-table-header-text-color: var(--snail-text-secondary);
  --el-table-row-hover-bg-color: var(--snail-row-hover);
  --el-table-current-row-bg-color: var(--snail-soft);
  --el-table-bg-color / --el-table-tr-bg-color: var(--snail-surface);
  font-size: 13px;
}
.el-table th.el-table__cell { height: 44px; font-size: 12px; font-weight: 600; letter-spacing: .04em; background: transparent; border-bottom: 发丝线; }
.el-table td.el-table__cell { padding: 11px 0; border-bottom: 发丝线; }
.el-table .cell { padding: 0 16px; line-height: 1.5; }
```

- **仅横向发丝线，无竖线、无斑马纹**；末行底边透明；
- **行 hover 强调条**：hover 行首列 `box-shadow: inset 3px 0 0 var(--snail-primary)`（vben 标志交互）；
- **语义化单元格**：`.cell-num`（右对齐 + tabular-nums）、`.cell-strong`（600 主色文字）、`.cell-link`（品牌色 500，hover 下划线）、`.cell-muted`（次要色）；
- 排序激活箭头着品牌色；空状态 el-empty + 调整筛选提示（padding 40px 0）；
- 工具条 `.table-toolbar`：12/20 内边距 + 底边发丝线（筛选卡与表格卡合一页时使用）。

**固定列（EP 2.14 关键实现约束）**：

- EP 2.14 表格（v2 结构）用 **`.is-right` / `.is-left`** 标记固定列——**不是** `.el-table-fixed-column--right`；官方 CSS 只给 `text-align`，sticky 与遮罩必须自行实现：
  ```css
  .el-table .el-table__cell.is-right {
    position: sticky; right: 0; z-index: 3;
    background-color: var(--snail-surface);          /* 不透明，否则底层内容穿透 */
    box-shadow: -6px 0 8px -6px rgba(16,24,40,.12);  /* 滚动方向阴影 */
  }
  /* .is-left 对称：left: 0 + 6px 0 8px -6px */
  ```
- hover 行的固定列底色同步 `--snail-row-hover`；表头固定列保持 surface 底；
- 缺失此实现的现象：列宽总和超出容器时右列被推出可视区、滚动时操作列与数据列重叠。

### 5.3 状态标签 status-pill（取代 el-tag 默认形态）

```css
.status-pill { display: inline-flex; align-items: center; gap: 6px; height: 22px;
               padding: 0 10px; border-radius: 11px; font-size: 12px; font-weight: 500;
               white-space: nowrap; }
.status-pill .dot { width: 6px; height: 6px; border-radius: 50%; background: currentColor; }
```

五种语义变体取色见 §3.3；状态呈现遵循「色点 + 文案」双通道（P0 门禁：不只靠颜色）。

### 5.4 树 Tree

```css
.el-tree { --el-tree-node-hover-bg-color: var(--snail-row-hover);
           --el-tree-node-content-height: 34px; background: transparent; font-size: 13px; }
.el-tree-node__content { border-radius: var(--snail-radius-sm); margin: 1px 0; transition: background-color .14s; }
.el-tree-node__content.is-current { background: var(--snail-soft); color: var(--snail-primary);
                                    font-weight: 600; box-shadow: inset 2px 0 0 var(--snail-primary); }
```

- 自定义节点 `.tree-node`（flex / gap 8 / min-width 0）：图标 15px 次要色（选中转品牌色）+ label（溢出省略）+ 计数徽标 `.tree-node__badge`（11px，surface-2 底，margin-left auto）；
- 组织树用 Folder/FolderOpened，权限树不加图标（EP 展开箭头已存在，避免双重图标）；**实现现状**：组织树已用 Folder/FolderOpened；权限配置弹框分组节点当前渲染了 `Key` 图标，尚未按本条去除（待整改）；
- 展开箭头 12px 次要色，hover 品牌色；checkbox 圆角 4px、右距 8px。

### 5.5 弹框 Dialog / 抽屉 Drawer / MessageBox

```css
.el-overlay { background-color: rgba(16,24,40,.45); backdrop-filter: blur(2px); }
.el-dialog { --el-dialog-padding-primary: 0px; border-radius: var(--snail-radius-lg);
             overflow: hidden; box-shadow: var(--snail-shadow-lg); }
.el-dialog__header { padding: 18px 22px 16px; border-bottom: 发丝线; }   /* 标题 15/600 */
.el-dialog__body   { padding: 20px 22px; }
.el-dialog__footer { padding: 14px 22px; border-top: 发丝线; background: var(--snail-surface-2);
                     display: flex; justify-content: flex-end; gap: 10px; }
```

- 关闭按钮 32×32，hover surface-2 底 + radius-sm；
- 自定义 header 支持图标 + 主副标题（如权限弹框「角色：xxx」）；
- 抽屉同步：header 16/20 发丝线下边、body 20、footer 12/20 发丝线上边；
- MessageBox 同步（radius-lg、header 18/22/4、content 8/22/20、btns 发丝线 + surface-2）。

### 5.6 表单

**查询区**（列表页筛选卡）：

```css
.filter-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 0 20px; }
.filter-grid .el-form-item { margin-bottom: 16px; }
.filter-grid .el-form-item__label { color: var(--snail-text-secondary); font-weight: 500; }
.filter-actions { display: flex; gap: 10px; padding-top: 4px; }  /* 查询(主) + 重置 */
```

**输入控件**（全局）：

```css
.el-input__wrapper, .el-select__wrapper, .el-textarea__inner { border-radius: var(--snail-radius); }
:hover  { box-shadow: 0 0 0 1px var(--snail-primary-light-5) inset; }
:focus  { box-shadow: 0 0 0 1px var(--snail-primary) inset,
                       0 0 0 3px color-mix(in srgb, var(--snail-primary) 18%, transparent); }
```

- label 13/500 主文字色；错误文案 12px；placeholder 次要色；
- **弹框表单分组**：`.form-section-title`（13/600 + 品牌色图标 + 底边发丝线，margin 4/16、padding-bottom 10），多字段分组必备；分组内 `el-row :gutter` + label-position="top"；
- 规则说明条 `.form-hint`（12px 次要色 1.7 行高）；
- 必填标注（UX-046）：红星（danger 色）+ 底部规则文案（如「10 位 + 四类字符 + 不与最近 5 次重复」）。

### 5.7 按钮

| 变体 | 规格 |
| --- | --- |
| primary | 静置 `0 1px 2px rgba(16,24,40,.08)`；hover `translateY(-1px)` + 品牌色柔光投影 `0 4px 12px -2px color-mix(primary 45%)`；active 回落 |
| link | radius-sm、padding 2px 4px、**margin-left 6px（首列 0）**；hover `--snail-soft` 底；danger link hover danger-light-9 底 |
| text | hover surface-2 底 |
| 全部 | font-weight 500、radius 8、transition .16s；button-group overflow hidden |

操作列规格：link 按钮横排不换行（列宽 ≥ 230px 容三按钮）；破坏性操作（删除 / 冻结 / 停用）必须二次确认 MessageBox（UX-041），danger link 呈现。

### 5.8 分页

```css
.el-pagination .el-pager li { min-width: 28px; height: 28px; line-height: 28px;
                              border-radius: var(--snail-radius-sm); margin: 0 2px; font-weight: 500; }
li:hover    { background: var(--snail-soft); color: var(--snail-primary); }
li.is-active { background: var(--snail-primary); color: #fff; font-weight: 600; }
```

规格常量：`pageSizes: [10, 20, 50]`、`layout: 'total, sizes, prev, pager, next, jumper'`。

> **坑**：`layout` 含 `sizes` 时**必须**同时传 `:page-sizes`，否则 EP 分页整体不渲染（静默失败）。

### 5.9 其余基础件统一化

tag（radius-sm / 500 / light 变体透明边框）、alert（radius 8）、descriptions（label 底 surface-2 / label 500）、step 标题 13px、tabs item 14/500、skeleton 渐变用 surface-2/border、radio-button 组首尾 radius-sm、progress 外轨 surface-2、collapse 边框色对齐发丝线。

## 6 页面骨架规范

### 6.1 列表页（查询卡 + 表格卡双段式）

```
.page-stack
├── .panel                        ← 查询卡
│   ├── .panel__body
│   │   ├── .filter-grid          ← 筛选字段网格
│   │   └── .filter-actions       ← 查询 / 重置
└── .panel                        ← 表格卡
    ├── .panel__head              ← 标题+图标 · 计数徽标 · 导出/新增按钮
    ├── .panel__body--flush
    │   ├── [.table-toolbar]      ← 可选批量操作条
    │   └── el-table              ← 贴边无内边距
    └── .panel__foot              ← 已选提示 · 分页
```

页面级特例：

- **组织管理**：左树右表（6 / 18 栅格）；树卡带过滤输入与「展开全部」；表格列精简（上级组织、成本中心并入名称列 tooltip），避免横向滚动触发固定列。**实现现状**：左侧组织树含过滤输入与展开/收起全部；右侧为选中组织 `el-descriptions`（含上级组织）+ 子组织表格（编码/名称/组织类型/排序/状态/操作），表格未显示上级组织与成本中心，也无名称列 tooltip；成本中心当前页面未展示；
- **角色权限**：权限配置弹框 = 左权限树（搜索过滤 + 展开/收起）+ 右 Descriptions 权限点说明双栏，footer「已选 N 个权限点」+ 取消 / 保存。**实现现状（规划/未实现）**：当前为单栏搜索 + `el-tree`，无右侧 Descriptions 双栏、无展开/收起按钮；「已选 N 个权限点」显示在树下方 `.form-hint`（含权限提示），footer 仅取消/保存；分组节点带 `Key` 图标（与 §5.4 不一致）；
- 表格空状态：el-empty + 「调整筛选条件」提示。

### 6.2 工作台（Bento Grid）

KPI 卡 1×4（图标块 46px + 数值 Display + 环比箭头 + 88×30 Sparkline）→ 趋势 Area（3fr）+ Donut（2fr，中心总量标签）→ 常用入口（虚线框 hover 品牌色）+ 设计规范卡 + 待我处理卡。

**实现现状（2026-12-28）**：已实现 KPI 卡 1×4（仅图标块 + 数值 + 标签，无环比箭头与 Sparkline）、图表区（`org-headcount` 按组织展示人数，非时间趋势；Donut 按组织分布）与底部「常用入口 + 待办」；待办为 1 条静态数据；「设计规范卡」与 KPI 环比/Sparkline 属规划未实现。

`.todo-row` 规格：flex / gap 10 / padding 10 0 / 底边发丝线，status-pill `flex-shrink: 0`，文字**必须**显式包 `<span class="todo-row__text">`（flex:1 / min-width:0 / line-height 1.5）——**flex 容器内裸文本节点不参与 flex 布局**，且 `> span:last-child` 类选择器会误命中药丸。

### 6.3 登录页（对齐 IAM /auth 契约，继承 v6 不再重做）

920px 双栏卡（品牌区 46% 品牌色渐变 + 点阵纹理 + 圆环装饰 / 表单区 54%）；双 Tab（PASSWORD / OIDC 动态发现）、租户消歧（409 TENANT_SELECTION_REQUIRED → 补 tenantCode 重试）、账号状态错误文案对齐 IamErrorCode、记住用户名持久化。

**实现现状（2026-12-28）**：强改密为独立页面 `/change-password`（不是弹窗），`GET /auth/me` 返回的 `forcePasswordChange` 触发全局路由守卫统一重定向（登录/SSO 响应中的 `mustChangePassword`、`forcePasswordChange` 字段当前未直接被组件读取，以 `/auth/me` 为准）；密码复杂度 10 位四类字符 + 历史 5 次防复用由后端校验；「演示账号 chips」为规划未实现（登录页当前无该元素）。

## 7 布局框架

```
.layout（flex，100% 高）
├── .layout-aside        ← 232px / 折叠 64px（transition width .25s）
│   ├── .layout-logo     ← 60px，底边 aside-divider
│   └── el-menu          ← transparent，§4.4 交互规格
└── .layout-main-pane
    ├── .layout-header   ← 60px surface 底 + 底边发丝线；折叠/刷新/设置/深浅/语言/通知/全屏/用户
    │                       header-action 36×36 radius 6，hover fill-light + 品牌色
    ├── .tags-view       ← 36px；tag-item 24px 高 surface-2 底，active 实心品牌色白字，首页不可关闭
    └── .layout-content  ← padding 16，overflow auto
```

头部功能清单（全部保留）：菜单折叠、刷新当前页（viewKey 重挂载）、主题设置抽屉、深浅切换、语言切换（zh-CN/en-US）、通知（铃铛角标 + 下拉 + 全部已读）、全屏、用户下拉（退出登录）；菜单搜索弹窗（名称 / 路由过滤跳转）。

**实现现状（2026-12-28）**：菜单折叠、刷新、主题抽屉、深浅切换、语言切换、全屏、用户下拉退出、菜单搜索弹窗均已实现；退出登录为 `POST /auth/logout`（best-effort，失败不阻塞）后清本地会话回 `/login`。**通知为未实现项**：铃铛下拉仅显示空态占位 `common.notifyEmpty`，无角标、通知列表与「全部已读」。

## 8 i18n 与无障碍门禁

**i18n**：菜单与公共文案全部走 vue-i18n（zh-CN / en-US），命名空间 `common.*`、`menu.*`、`home.*`、`theme.*`、`login.*`、`changePwd.*`；业务演示数据暂中文；正式工程语言资源在 `shared/src/locales/{zh-CN,en-US}.json`。

**P0 无障碍 / UX 门禁**（每页提交前自检）：

| 规则 | 要求 |
| --- | --- |
| 图标按钮 | 一律 `aria-label` |
| 状态呈现 | 色 + 文案 + 色点三通道，不只靠颜色 |
| 破坏性操作 | MessageBox 二次确认，danger 语义呈现 |
| 必填标注 | 红星 + 文字规则说明 |
| 空状态 | el-empty + 引导文案 |
| 单一主 CTA | 每屏仅一个 primary 按钮 |
| 键盘 | 表单 Enter 提交、弹框 Esc 关闭、菜单项可 Tab 聚焦 |

## 9 转正式工程映射

原型 → 工程的迁移对照（迁移时代码逻辑不改写，仅载体转换）：

| 原型位置 | 正式工程位置 | 转换方式 |
| --- | --- | --- |
| `:root` / `html.dark` Tokens 段 | `src/styles/tokens.scss` | 原样搬运（§3 全部变量） |
| 组件精修层 CSS（§5 全部） | `src/styles/components.scss` | 原样搬运，全局引入 |
| 布局框架 CSS（§7） | `src/styles/layout.scss` | 原样搬运 |
| `UI_CONFIG` | `src/config/ui-config.ts` | TS 化；layout 值改用 §3.4 v7 数值 |
| `BUILTIN_THEMES` + `applyPrimary` + `applyAsideVars` + 自建主题 | `src/config/themes.ts` + `src/stores/app.ts`（主题应用与持久化，`syncDom`） | TS 化，类型定义 `ThemePreset { id; primary; dark; compact; aside }`；实际工程未建 `src/composables/`，主题应用与持久化在 `stores/app.ts` + `config/themes.ts` |
| 各页面 template + setup | `src/views/{login,error,home,hrm,iam}/**/*.vue` | template-string → SFC，样式引用全局层 |
| `/ui/kit` 组件总览页 | `src/views/ui-kit/`（**未实现**：无该路由与目录） | 组件清单页，新增组件先在此登记（`components.scss` 注释保留该约定，但页面待建） |
| i18n messages 对象 | `shared/src/locales/{zh-CN,en-US}.json` | 抽平命名空间 |
| CDN 依赖 | `package.json` 锁定 §2 版本 | 删除 CDN script 引用 |
| Pinia app store | `src/stores/app.ts` | 持久化主题 / 语言 / 折叠态 |

**工程硬约束**：页面禁止散落写死颜色 / 尺寸，一律引用 Tokens 或 UI_CONFIG；Mapper 式的「每页一堆 scoped 覆写」视为违例。

**实现现状（2026-12-28）**：该硬约束尚未完全达标（待整改）：`HomeView.vue` 存在硬编码十六进制色值；`AdminLayout.vue`、`ThemeDrawer.vue`、`ForbiddenView.vue`、`NotFoundView.vue`、`ChangePasswordView.vue`、`AccountView.vue` 含 scoped 样式；页面模板另有内联尺寸。详见 `platform-frontend-admin/README.md`「与设计文档的实现差异」。

## 10 已知坑位清单（实现必读）

| # | 坑位 | 后果 | 正确做法 |
| --- | --- | --- | --- |
| 1 | EP 2.14 固定列类名 `.is-right`/`.is-left`，非 `el-table-fixed-column--right`；官方只给 text-align | 固定列被推出可视区、滚动穿透重叠 | 自行补 sticky + 不透明 surface 底 + 滚动阴影（§5.2） |
| 2 | `applyPrimary` 不按明暗模式切混色目标 | 暗色下 `light-9` 近白，hover/选中底发灰发白 | 混色目标随 dark 切换（§3.1），四处调用点全传 dark |
| 3 | `el-pagination` layout 含 `sizes` 未传 `:page-sizes` | 分页整体不渲染（静默失败） | 常量强制成对出现（§5.8） |
| 4 | flex 容器裸文本节点不参与 flex 布局 | 文字换行拥挤、`> span:last-child` 误命中药丸将其拉伸 | 文字显式包裹 span（§6.2） |
| 5 | `html.dark` 变量被内联 style 覆盖 | 深色侧边栏配色失效 | 切深色时 removeProperty 清内联覆写（§4.3） |
| 6 | 操作列 link 按钮默认外距过大 | 三按钮换行 | margin-left 6px / 首列 0 + 列宽 ≥230（§5.7） |
| 7 | 权限树叠加自定义图标 | 双重图标 | 权限树不加图标，仅组织树加（§5.4） |
| 8 | 根组件模板引用 setup 未 return 的变量 | 白屏（无报错） | SFC 下由 vue-tsc 兜底；`<script setup>` 强制 |

## 11 验收标准

正式工程 UI 实现按以下口径验收：

1. **Token 唯一性**：`src/styles/*.scss` 之外无十六进制色值 / 尺寸字面量（status-pill 语义色与侧边栏深色调色板两处白名单除外）。**实现现状（2026-12-28）**：未达标——`HomeView.vue` 统计卡/图表存在硬编码十六进制色值，`src/views`、`src/layouts` 部分页面有 scoped 样式与内联尺寸；
2. **主题回归**：9 套预设 + 自建主题 × 深浅 × 紧凑 × 侧边栏风格全组合切换无刷新、无样式残留；深色模式下表格 hover、树选中、按钮 soft 底均为品牌色深色变体（不得发灰发白）；
3. **组件规格符合 §5**：表格无竖线无斑马纹 + hover 强调条；固定列 sticky 正常（窄容器下滚动不穿透）；弹框三段分区；状态一律 status-pill；
4. **页面骨架符合 §6**：列表页双段式；工作台 Bento；`/ui/kit` 页作为组件登记清单与视觉回归基准（**实现现状**：`/ui/kit` 未实现，无该路由与 `src/views/ui-kit/`；工作台未含设计规范卡/环比/Sparkline，见 §6.2）；
5. **P0 门禁全过**（§8 表）；
6. **原型校验工具随行**：`ui-demo/tools/check-static.py`（模板配平 / JS 语法 / setup 变量）与 `ui-demo/tools/shoot.js`（系统 Edge 无头截图 + 收集 console error，通过标志 `ERRORS: none`）继续用于原型迭代；正式工程另以 `vue-tsc` + 构建通过为准。**实现现状（2026-12-28）**：`ui-demo/tools/check-static.py` 与 `ui-demo/tools/shoot.js` 未随仓库提供（无 `ui-demo/` 目录），该条为原型阶段历史约定；正式工程当前以 `npm run admin:typecheck`（vue-tsc）与 `npm run admin:build` 通过为准。

## 12 与既有设计的衔接

| 既有文档 | 衔接点 |
| --- | --- |
| 《菜单管理与操作日志-详细设计》§6.5 | **规划**：前端动态路由与菜单渲染消费 `GET /menus/my` 树；菜单可见性 `visible=0` 走隐藏路由；按钮级权限点映射 `iam:xx:xx` 码。**实现现状（2026-12-28）**：未接入 `/menus/my`，无 `router.addRoute` 动态路由与 `visible=0` 处理；菜单由静态路由按 `meta.permission` 过滤生成 |
| 《账号密码登录-详细设计》 | 登录页状态机与错误码文案（§6.3） |
| 《技术选型清单》 | §2 版本锁定 |
| 《系统划分与服务建设方案》 | 本设计系统对全部 12 个前端项目生效；shared 语言资源为跨项目唯一文案来源 |
