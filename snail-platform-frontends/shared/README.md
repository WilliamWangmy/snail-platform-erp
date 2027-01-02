# @snail/platform-shared

前端共享 SDK：统一响应契约、请求封装、i18n 与语言资源，并收纳全站 UI 视觉层（主题、Design Tokens、Flow 样式）。以源码方式被各前端工程引用（workspace + Vite alias，无独立构建）。

- `src/types.ts`：`ApiResponse` / `PageResult` / `PageQuery`（对齐 framework-core 契约）
- `src/i18n/index.ts`：Locale 解析、语言切换与持久化骨架
- `src/request/index.ts`：统一请求封装（Accept-Language 透传、信封解包、`ApiError`）
- `src/request/bigint.ts`：`protectLargeIntegers` / `safeJsonParse`，parse 前保护 16+ 位雪花 ID 精度；各工程 axios `transformResponse` 统一接入
- `src/locales/{zh-CN,en-US}.json`：全站语言资源（`common/menu/home/theme/login/changePwd/hrm/iam/sysStatus/error/kit` 命名空间）
- `src/styles/tokens.css`：Flow Design Tokens（6 套主题 + Element Plus 覆写 + `--snail-*` 兼容别名）
- `src/styles/flow.css`：Flow 视觉层（顶栏业务域 + 侧栏多级菜单混合布局、通用组件样式）
- `src/theme/index.ts`：主题预设（`FLOW_THEMES` / `PRESET_COLORS`）、`applyFlowTheme` / `applyFlowPatch` 与 `localStorage` 持久化

视觉层约定：各前端通过 `@snail/shared/styles/*`、`@snail/shared/theme` 引入，页面不硬编码色值与尺寸；不单独建 `platform-ui` 包。

约定：错误码为后端稳定码（如 `iam.login.tenant-selection-required`），前端按码分支处理，不按 message 文本匹配。
