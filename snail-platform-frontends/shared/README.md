# @snail/platform-shared

前端共享 SDK：统一响应契约、请求封装、i18n 与语言资源。以源码方式被各前端工程引用（workspace + Vite alias，无独立构建）。

- `src/types.ts`：`ApiResponse` / `PageResult` / `PageQuery`（对齐 framework-core 契约）
- `src/i18n/index.ts`：Locale 解析、语言切换与持久化骨架
- `src/request/index.ts`：统一请求封装（Accept-Language 透传、信封解包、`ApiError`）
- `src/request/bigint.ts`：`protectLargeIntegers` / `safeJsonParse`，parse 前保护 16+ 位雪花 ID 精度；各工程 axios `transformResponse` 统一接入
- `src/locales/{zh-CN,en-US}.json`：全站语言资源（`common/menu/home/theme/login/changePwd/hrm/iam/sysStatus/error` 命名空间）

约定：错误码为后端稳定码（如 `iam.login.tenant-selection-required`），前端按码分支处理，不按 message 文本匹配。
