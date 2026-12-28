# snail-platform-iam 身份与访问管理系统详细设计

| 项目 | 内容 |
| --- | --- |
| 文档名称 | snail-platform-iam 身份与访问管理系统详细设计 |
| 文档版本 | V0.3 |
| 文档状态 | 功能详细设计（P0 业务代码与 V1–V6 迁移已落地，真实环境验收待执行） |
| 适用模块 | `snail-platform-iam` |
| 目标数据库 | MySQL 8.4，Schema `snail_platform_iam` |
| 编写日期 | 2026-12-26 |
| 编制 | ERP 架构设计组 |

> 状态说明：本文基于已落地的 25 张表 DDL（`V1__create_iam_tables.sql`～`V6__menu_operation_log.sql`）与 `framework-security` 已实现的资源服务器内核编写。IAM P0 业务代码（账号/凭据/登录与令牌、登录限流与防枚举、租户登录策略、本地账号级令牌吊销、权限与数据权限、SSO 会话基础、菜单与操作日志、审计含平台范围）及账号密码登录/JWKS/租户策略/SSO/菜单相关迁移与装配已落地；Keycloak 配置即代码、真实 MySQL 8.4 全量迁移、真实 Keycloak/JWKS 端到端联调尚未执行。密码托管方案 A/B 已拍板方案 A 为基线（见 §10.4 R3)，P0 排期紧张时允许降级方案 B 并按已知限制处理。

## 修订记录

| 版本 | 日期 | 修订内容 | 状态 |
| --- | --- | --- | --- |
| V0.1 | 2026-12-26 | 形成 IAM 功能详细设计初稿：范围与边界、21 张表数据模型、账号/密码/登录/SSO/第三方/权限/审计各功能域规则、接口与权限码、事件契约、实施与验收 | 待评审 |
| V0.2 | 2026-12-26 | 评审修订（9 项）：① 摘要算法统一为 HMAC-SHA256 并预留国密档位；② 自助类操作改 authenticated-self 语义，移出权限码体系；③ 登录 PKCE 改服务端会话引用；④ 补令牌 TTL 与高危接口新鲜度约束；⑤ 组织事件订阅提入 P0；⑥ 权限超限错误补观测口径；⑦ `iam_audit_log` 平台级动作审计（tenant_id 放开 NULL，新增 V3 迁移）；⑧ R3 拍板方案 A 为基线；⑨ 同步修订记录与验收清单 | 评审修订稿 |
| V0.3 | 2026-12-28 | 按实现同步：状态与代码基线（P0 代码已落地、25 张表/V1–V6 迁移）、受限令牌 `force_password_change` 声明、本地账号级令牌吊销、登出仅本地+返回 URL、平台表白名单 8 张、审计 `scope` 参数 | 实现同步稿 |

## 1 概述

### 1.1 编制目的

`framework-security` 已实现无状态 JWT 资源服务器并冻结 §8.4 声明契约，`snail-platform-hrm` 已实现组织/岗位/员工主数据与 Outbox 事件，`snail-platform-iam` 已实现 P0 业务代码（账号/凭据/登录与令牌、权限与数据权限、SSO 会话基础、菜单与操作日志、审计等）及 `V1`～`V6` 迁移脚本，真实 MySQL 8.4 与真实 Keycloak/JWKS 验收待执行。本文回答四个问题：

1. IAM 第一阶段建设什么、不建设什么，与 Keycloak、framework-security、HRM 的职责如何切分；
2. 已落地的 25 张表如何承载账号、凭据、强制改密、SSO 与第三方登录、功能权限、数据权限、会话与审计；
3. 每个功能域的校验规则、状态流转、时序、接口、权限码、错误码和事件契约是什么；
4. 如何分期实施与验收，哪些事项需编码前拍板。

### 1.2 设计依据

| 编号 | 依据 | 本文使用的内容 |
| --- | --- | --- |
| S1 | `docs/项目建设/系统划分与服务建设方案.md` | 第一批底座 `hrm → iam → mdm → ipaas → gateway`；5 个装配组合均含 IAM |
| S2 | `docs/项目建设/技术选型清单.md` | Keycloak 26.8.4（OIDC/SSO，需核验镜像内置 JDK 安全补丁）、Spring Security、Nimbus JOSE 10.11.1、Bouncy Castle 1.87、Vault 1.20.2、MySQL 8.4 + Flyway 12.4.0 + MyBatis-Plus 3.5.19、Redis/Caffeine、RabbitMQ/Outbox、Vue 3 + Pinia + vue-i18n |
| S3 | `docs/项目建设/模块详细设计/snail-platform-framework-详细设计.md` §8.4 | 冻结的 JWT 声明契约、权限码精确匹配、无隐式超管、无通配码、租户边界 |
| S4 | `docs/项目建设/模块详细设计/snail-platform-hrm-详细设计.md` | HRM 表规范、组织/岗位/员工事件、HRM 不建账号不调 IAM 的边界 |
| S5 | `snail-platform-framework-security/README.md` 及源码 | 已实现的 `SecurityAutoConfiguration`、`MultiIssuerJwtDecoder`、`SnailJwtClaimContractValidator`、`PlatformPrincipal`、`@RequiresPermission`、`DataPermissionProvider`、`ResourceInstancePermissionChecker` |
| S6 | `snail-platform-iam-starter/src/main/resources/db/migration/snail_platform_iam/V1__create_iam_tables.sql` ～ `V6__menu_operation_log.sql` | 25 张表的字段、主键、索引、CHECK 与外键约束（V1–V6） |
| S7 | `snail-platform-assembly/snail-platform-app/src/main/resources/application.yml` | 本地 `snail.security.enabled: true`、`issuers.primary/platform`、8 张平台表白名单、模块列表、`outbox-local`、i18n 配置 |
| S8 | 开源 IAM 调研（2026-12-26) | Keycloak Organizations GA、26.8.x SCIM 2.0 supported、Casdoor/MaxKey 治理能力参考、Casbin/OpenFGA 演进选项 |

### 1.3 范围与边界

**P0 建设范围：**

- 身份与账号：账号主档、`employee_id ↔ account_id` 映射、租户/法人归属、凭据与锁定、首次激活、密码强制修改与历史防复用。
- 登录与令牌：Keycloak 单 Realm + Organizations 配置即代码、Authorization Code + PKCE、Protocol Mapper 按 §8.4 产出全部声明、登录回调与审计、多发行方信任目录。
- 权限基座：全域权限码注册中心、角色与角色授权、权限码组装、功能权限拦截器接线、结构化数据权限规则与 `DataPermissionProvider` 实现。
- SSO 基础：本平台作为 IdP 的客户端注册（`iam_client`）、会话与单点登出追踪（`iam_sso_session`）。
- 审计与集成：`iam_audit_log`、Outbox 事件、`iam-api` 契约、稳定错误码与 `zh-CN/en-US` 文案。

**P1 建设范围：**

- HRM Outbox 事件订阅：入职开户、调动改法人/组织、离职冻结与权限回收闭环。
- 第三方登录与企业 IdP 联邦：`iam_sso_provider`、`iam_tenant_sso_binding`、`iam_account_identity`，Keycloak Identity Broker 接 OIDC/SAML/企微/钉钉/飞书，SCIM 2.0 同步。
- 资源实例级权限：实现 `ResourceInstancePermissionChecker`。
- 统一审批门户的身份/权限类待办聚合入口、定期权限复核、职责分离 SoD、特权账号借用。
- 受控跨租户授权 `authorized_tenant_ids`、MFA 分级与多端会话管理、管理端基础页面。

**P2 建设范围：** 供应商门户/客户/AI Agent `client` 主体的独立发行方接入、Casbin/OpenFGA 数据权限演进、审计哈希链与 SIEM 对接、分级管理与权限套餐模板。

**明确不在 IAM：** 不自研 IdP、不自存明文密码、不重复实现 JWT 校验链、不建审批工作流引擎、不做业务单据审批、P0 不做组织级数据范围与单据级实例权限、不跨 Schema 直连 HRM 表。

### 1.4 与相邻系统的边界

| 对象 | IAM 的职责 | 相邻系统的职责 | 交互约束 |
| --- | --- | --- | --- |
| Keycloak | 提供认证、会话、MFA、令牌签发、Identity Broker、Required Action；IAM 管理其 realm/client/mapper 配置即代码与联邦元数据 | 执行 OIDC/OAuth2 协议与凭据存储 | 生产必须 HTTPS；`iss` 与 `jwk_set_uri` 只来自 `snail.security.issuers.*` 配置，不由令牌拼接 |
| `framework-security` | 作为 §8.4 声明契约的可信签发方与权限规则源，提供 `DataPermissionProvider` 实现 | 已实现无状态安全链、多发行方 JWT 解码与声明校验、`PlatformPrincipal`、`@RequiresPermission` 拦截、默认拒绝组合器 | IAM **不重写** JWT 校验与登录过滤器；**不向 JWT 增加** §8.4 契约外声明；账号密码登录受限令牌按契约条件携带 `force_password_change`（仅 `must_change_password=1`），`sid`、`must_change_password` 不写入 JWT |
| `framework-data` | 按平台表白名单与租户表规范落库，配合租户行过滤 | 数据源、Flyway 按模块接管、租户拦截器、审计主体适配 | 8 张平台表（`iam_tenant`、`iam_idp_issuer`、`iam_client`、`iam_permission`、`iam_sso_provider`、`iam_audit_log`、`iam_token_key`、`iam_menu`）须加入 `snail.data.tenant.platform-tables`；`iam_audit_log` 的 `tenant_id` 可空（平台级事件记 NULL），租户表统一带 `tenant_id` |
| HRM | 订阅 HRM Outbox 组织/员工事件，维护 `iam_org_snapshot`、`iam_account` 映射与法人归属 | 提供组织、岗位、员工、雇佣与任职主数据，发布事件 | HRM **不创建账号、不保存密码、不调用 IAM**；跨 Schema 只做逻辑引用，不建外键；员工离职不等于账号立即删除，由 IAM 按策略冻结/回收 |
| `snail-erp-approval` | 身份/权限类审批的定义、待办聚合入口与结果执行 | 业务单据审批工作流引擎 | IAM 不长出流程引擎；由 `erp-frontend-portal`/BFF 聚合待办 |
| BFF 与前端 | 提供管理 API、登录配置发现与权限码目录 | 页面交互、登录跳转、按 locale 展示、按权限码控制入口 | 前端不直连 IAM 数据库；业务接口鉴权以资源服务器校验结果为准 |

### 1.5 代码基线

| 项目 | 现状 |
| --- | --- |
| 父工程与依赖管理 | `snail-platform-iam` 已纳入 BOM 和业务模块聚合；有 `api`、`core`、`starter` 三个子模块；`iam-core` 已接入 `framework-core/data/web/security/i18n/event` 与 validation 等框架能力 |
| `iam-api` | 已提供认证、账号、租户登录策略、角色/权限、菜单、数据权限、SSO 等 DTO、`IamErrorCode`、事件载荷与 Facade 契约 |
| `iam-core` | 已实现 application/config/domain/infrastructure 业务逻辑：账号、凭据、账号密码登录（含限流与防枚举）、租户登录策略、平台令牌签发/JWKS、账号级令牌吊销、SSO 会话、角色权限、菜单、操作日志、审计（含平台范围）与数据权限 |
| `iam-starter` | `IamAutoConfiguration` 已装配模块 Bean，`IamProperties` 含 `auth`/`token`/`password` 等配置组；`META-INF/snail-module.yml` 声明 `id: snail-platform-iam`、provides `authentication/authorization/sso/permission`、Schema `snail_platform_iam`、迁移 `classpath:db/migration/snail_platform_iam` |
| 数据库迁移 | `V1__create_iam_tables.sql` 共 19 张业务表（平台级 5 + 租户级 14)；`V2__init_iam_outbox.sql` 共 2 张 Outbox 表；`V3__iam_audit_log_platform_scope.sql` 放开审计表 `tenant_id` 并补平台级索引；`V4__init_iam_inbox.sql` 增 `event_inbox`；`V5__platform_login.sql` 增 `iam_token_key` 与 `iam_tenant.local_login_enabled`；`V6__menu_operation_log.sql` 增 `iam_menu`、`iam_role_menu`；合计 25 张表，静态校验通过 |
| 装配入口 | `snail-platform-app` 已在 `snail.deployment.modules` 中包含 `snail-platform-iam`；本地 `snail.security.enabled: true`、`snail.security.issuers.primary/platform` 与 `snail.data.tenant.platform-tables`（8 张 IAM 平台表）已配置 |
| 当前缺口 | 真实 MySQL 8.4 全量迁移验证、真实 Keycloak/JWKS 端到端验收、Keycloak 配置即代码、管理端基础页面尚未落地；`iam-api`/`iam-core`、i18n 文案与种子脚本中的权限码注册已完成 |

### 1.6 关键设计决策

| 编号 | 决策 | 理由 |
| --- | --- | --- |
| D1 | IAM 定位为「Keycloak 认证底座 + IAM 治理与权限中心 + framework-security 资源服务器」三层中的中间层 | 避免自研 IdP，又补齐框架预留的签发方与规则源 |
| D2 | 平台级表不带 `tenant_id`，走 `snail.data.tenant.platform-tables` 白名单；租户表带 `tenant_id` + `(tenant_id, id)` 复合外键；`iam_audit_log` 保留可空 `tenant_id` 并入白名单，平台级动作记 NULL(V0.2) | 与 `SnailTenantLineInnerInterceptor` 的注入/防跨租户写入语义一致，避免 `tenant_id=0` 脏数据；解决平台表变更无租户上下文导致的审计缺口 |
| D3 | 功能权限码全域注册、令牌内嵌 `permissions`、精确匹配，无隐式超管、无通配码 | 与 §8.4 契约和 `PrincipalPermissionChecker` 完全一致，零在线权限查询跳数 |
| D4 | 权限变更通过重签/刷新令牌生效，约定权限码上限与失效窗口 | `framework-security` 本期不做在线权限查询；必须明确失效策略避免权限滞留 |
| D5 | 强制改密以 Keycloak Required Action 为阻断主手段，IAM 表为策略与审计权威 | 仅靠前端或登录回调拦截无法阻止绕过前端直连 Keycloak 获取可用令牌 |
| D6 | 第三方登录默认不按邮箱自动关联账号，须显式开关 + 邮箱已验证 + 租户内唯一 | 防止外部未验证邮箱造成的账号劫持 |
| D7 | SSO 会话与 SLO 依赖 Keycloak 会话 ID 与 `iam_sso_session`；除账号密码登录受限令牌的 `force_password_change` 条件声明外，不修改 §8.4 JWT 契约 | 契约已冻结，不向令牌添加 `sid`、`must_change_password`；`must_change_password=1` 的受限令牌按契约携带 `force_password_change=true`（`permissions=[]`、短 TTL） |
| D8 | `DataPermissionProvider` 只输出结构化 `DataPermissionScope`，未命中/冲突/异常一律默认拒绝 | 与框架"禁止 SQL 片段、失败关闭"契约一致；与 `framework-data` 租户行过滤叠加而非替代 |
| D9 | P0 不引入 Casbin/OpenFGA；待出现组织树继承、单据级共享、`ListObjects` 反查时再演进 | 本期 `DataPermissionProvider` + 规则表已满足基础范围，零额外网络跳数 |

## 2 建设内容与阶段范围

### 2.1 P0 功能清单

| 能力域 | P0 必须交付 | 验收关注点 |
| --- | --- | --- |
| 账号与租户归属 | 账号主档 CRUD/查询、`employee_id` 映射、租户/法人归属、组织快照维护、账号冻结/解锁 | `username`/`keycloak_sub`/`employee_id` 租户内唯一；`display_name` 1–64 字符；主法人唯一性由服务层保证 |
| 凭据与密码策略 | 凭据信封加解密、失败次数与锁定、首次激活、管理员重置、密码强制修改、历史防复用 | 明文密码禁止落库；`must_change_password` 与 `forced_change_reason` 严格成对；未改密无法获取可用业务令牌 |
| 登录与令牌 | Keycloak Realm/Client/Organizations/Protocol Mapper 配置即代码、登录 URL 与回调、§8.4 声明组装、`/auth/me`、审计 | 真实 Keycloak 签发令牌通过 `SnailJwtClaimContractValidator`；缺声明/错 aud/过期/冒充 client 全部拒绝 |
| 权限码与角色 | 权限码注册与启动校验、角色与角色授权、账号角色授权、令牌 `permissions` 组装 | 权限码匹配 `<domain>:<resource>:<action>`；去重后不超过配置上限；无通配码、无隐式超管 |
| 数据权限 | `iam_data_permission_rule` 规则维护、`IamDataPermissionProvider` 实现 | 输出 6 种结构化范围；集合类范围 ID 非空去重正整数；未命中/多规则冲突/异常默认拒绝 |
| 组织快照（P0 收窄版） | 订阅 HRM `organization.created.v1` / `organization.updated.v1` 事件，维护 `iam_org_snapshot` 与 `materialized_path` | 部门类数据范围（`DEPARTMENT`/`DEPARTMENT_WITH_CHILDREN`）在 P0 即可配置；事件订阅幂等、可重放；员工类事件仍列 P1 |
| SSO 基础 | 客户端注册 (`iam_client`）、发行方目录 (`iam_idp_issuer`）、会话与单点登出追踪 (`iam_sso_session`) | `redirect_uris` 精确白名单；`pkce_required=1`；`post_logout_redirect_uri` 在白名单内 |
| 审计与事件 | `iam_audit_log`、Outbox 事件、`iam-api` 契约、错误码与 i18n | 业务写入与 Outbox 同事务；审计不含令牌/密码/敏感载荷；错误码与 `zh-CN/en-US` 同步 |

### 2.2 P0 不交付及原因

| 不交付项 | 原因/后续安排 |
| --- | --- |
| HRM 员工类事件订阅与离职自动回收闭环 | 依赖 HRM Outbox 中继真实环境验收；员工类事件（入职/调动/离职/资料变更）P1 落地，P0 先支持管理端手动开户/冻结。组织类事件（`organization.created/updated.v1`）已提入 P0（见 §2.1），否则部门类数据范围在 P0 无法配置 |
| 企业 IdP 联邦与国内第三方登录 | `iam_sso_provider`/`iam_tenant_sso_binding`/`iam_account_identity` 表已预留，需先确定首批身份源与 Keycloak Identity Provider SPI，列 P1 |
| 资源实例级权限 | 需先有业务单据归属模型，P1 实现 `ResourceInstancePermissionChecker` |
| 审批门户、权限复核、SoD、特权借用 | 属身份治理，依赖流程引擎与基础权限闭环，列 P1 |
| 组织级数据范围与组织子树计算 | ~~P0 不建设~~ 已随组织事件订阅提入 P0 收窄版：仅支持 `organization.*` 事件驱动的快照维护与 `DEPARTMENT`/`DEPARTMENT_WITH_CHILDREN` 范围判定；组织树更复杂规则（跨法人继承等）待业务确认，列 P1 |
| MFA、多端会话管理、跨租户授权 | 基础登录和权限稳定后再引入；`authorized_tenant_ids` 字段已在表与框架契约中预留 |
| 前端管理页面与 BFF 编排 | 由前端与 BFF 模块承担，IAM 只提供 REST 契约与能力发现 |

### 2.3 涉及模块与依赖

| 层次 | 模块 | 目标依赖/说明 |
| --- | --- | --- |
| 契约 | `snail-platform-iam-api` | DTO、枚举、错误码、事件载荷、Facade 契约；保持纯契约，不依赖 Spring Web 或持久化 |
| 实现 | `snail-platform-iam-core` | 依赖 `iam-api`，按需接入 `framework-core/data/security/web/i18n/event`、Keycloak Admin Client、Vault 加密适配；实现应用服务、领域策略、PO/Mapper、Controller |
| 装配 | `snail-platform-iam-starter` | 聚合 core、自动装配、`IamProperties`、模块元数据、Flyway 迁移、i18n 消息资源与 Mapper 注册；不写业务规则 |
| 上游框架 | `framework-core/data/security/web/i18n/event` | 契约与错误、数据源/迁移/租户、JWT 资源服务器、Web 错误出口、国际化、Outbox |
| 外部系统 | Keycloak、Vault | 认证与令牌签发、密钥托管；通过配置与受控 HTTP 客户端访问，不直连其数据库 |

约束：

1. 业务模块之间只能依赖对方 `api` 或通过 Outbox 事件协作；禁止 `iam-core` 被 HRM 或其他业务模块依赖。
2. IAM 的 Mapper 只能访问 `snail_platform_iam`；跨 Schema(HRM 组织/员工）仅逻辑引用，不建外键、不联表。
3. `IamAutoConfiguration` 排在 `DataAutoConfiguration`、`SnailMybatisAutoConfiguration`、`SecurityAutoConfiguration`、`I18nAutoConfiguration`、`SnailEventAutoConfiguration` 之后，声明 `ModuleMapperDefinition`。

## 3 总体设计

### 3.1 逻辑架构

```
前端 / BFF
   │  Authorization: Bearer <JWT> + Idempotency-Key
   ▼
framework-security(已实现):SecurityFilterChain → MultiIssuerJwtDecoder
   ├─ TrustedIssuerRegistry(snail.security.issuers.*)
   ├─ SnailJwtClaimContractValidator(§8.4 契约)
   ├─ PlatformPrincipalConverter → PlatformPrincipal
   └─ SnailPermissionInterceptor(@RequiresPermission 精确匹配)
   │
   ▼
snail-platform-iam(本设计)
   ├─ 认证协同层:Keycloak 配置即代码 / Protocol Mapper / Admin API / 回调对账
   ├─ 应用服务层:账号、凭据与密码、登录、SSO 与联邦、权限组装、数据权限、审计
   ├─ 领域策略层:密码策略、账号关联策略、权限码格式、数据范围冲突裁决
   └─ 基础设施层:Mapper/PO、加解密信封、Outbox 发布器、Keycloak 客户端
   │
   ▼
MySQL 8.4 / snail_platform_iam(25 张表)+ Outbox → RabbitMQ/中继
```

Keycloak 承担认证与令牌签发，其 Protocol Mapper 的 claims 数据由 IAM 在登录/令牌刷新前提供（账号身份、租户/法人归属、权限码、跨租户授权、语言与时区偏好）；`framework-security` 只做验签与判定，三方职责不重叠。

### 3.2 分层与包设计

| 包 | 职责 |
| --- | --- |
| `com.snail.platform.iam.api.dto` | 请求/响应 DTO、查询结果、稳定枚举 |
| `com.snail.platform.iam.api.event` | 事件载荷（`AccountSnapshot`、`PasswordChangedPayload`、`PermissionChangedPayload` 等）与 `IamEventTypes` |
| `com.snail.platform.iam.api.error` | `IamErrorCode`，与 `zh-CN/en-US` 消息资源同步 |
| `com.snail.platform.iam.api.facade` | 跨模块只读契约（权限码目录、账号摘要查询） |
| `com.snail.platform.iam.application.account` | `AccountApplicationService`、`CredentialApplicationService`、`PasswordApplicationService` |
| `com.snail.platform.iam.application.auth` | `AuthApplicationService`（登录 URL/回调/登出/me）、`SsoApplicationService`、`IdentityLinkApplicationService` |
| `com.snail.platform.iam.application.permission` | `PermissionApplicationService`、`RoleApplicationService`、`IamPermissionAssembler`、`DataPermissionRuleApplicationService` |
| `com.snail.platform.iam.domain` | `PasswordPolicy`、`AccountLinkPolicy`、`PermissionCodePolicy`、`DataScopeResolver` |
| `com.snail.platform.iam.infrastructure.persistence` | `AuditablePo`、各表 PO/Mapper/XML、事务封装 |
| `com.snail.platform.iam.infrastructure.integration` | `KeycloakAdminClient`、`KeycloakConfigCodeGenerator`、`VaultCryptoService`、`IamEventPublisher` |
| `com.snail.platform.iam.infrastructure.web` | Controller，统一前缀 `/api/v1/iam`，`@RequiresPermission` 声明 |
| `com.snail.platform.iam.config` | `IamModule`、`IamProperties`、`IamAuditContext`、`IamTransactions` |
| `com.snail.platform.iam.starter` | `IamAutoConfiguration`、模块元数据、i18n 资源 |

### 3.3 部署与配置设计

`application.yml` 须补齐：

```yaml
snail:
  security:
    enabled: true                       # 生产必须开启;本地开发可显式 false
    permit-paths:                       # 精确路径,禁止通配符
      - /api/v1/iam/auth/login-url
      - /api/v1/iam/auth/callback
      - /api/v1/iam/auth/logout
    issuers:
      primary:
        issuer-uri: https://idp.example.com/realms/snail
        jwk-set-uri: https://idp.example.com/realms/snail/protocol/openid-connect/certs
        audiences: [snail-platform]
        algorithms: [RS256]
  data:
    tenant:
      enabled: true
      platform-tables:                  # 平台表必须加入,否则租户拦截器会注入 tenant_id
        - iam_tenant
        - iam_idp_issuer
        - iam_client
        - iam_permission
        - iam_sso_provider
        - iam_audit_log                 # V0.2:审计表含平台级动作(tenant_id 可空),退出租户拦截器,tenant_id 由服务层显式写入
  i18n:
    message-basename: classpath:i18n/messages,classpath:i18n/hrm/messages,classpath:i18n/iam/messages
  iam:
    password:
      min-length: 12
      history-count: 5
      expiry-days: 90
      max-failed-attempts: 5
      lock-minutes: 15
      force-change-on-first-login: true
    permission:
      max-permissions-per-token: 200
      claim-refresh-window-seconds: 300
    auth:
      pkce-session-ttl-seconds: 600      # 登录 PKCE 服务端会话(state/nonce/verifier)有效期
```

`permit-paths` 仅放认证入口必需的精确路径；登录回调与登出须配合 state/nonce 与 `post_logout_redirect_uri` 白名单防护，不得扩大业务白名单。

补充配置口径：

- **PKCE 服务端会话**：`login-url` 生成 `state/nonce/PKCE verifier` 存 Redis（键为一次性不透明 `sessionRef`，TTL `pkce-session-ttl-seconds`，绑定 `clientId + redirectUri`），接口只返回 `sessionRef`，**不向 permit-path 调用方外发 verifier**；`callback` 凭 `sessionRef + state + clientId` 精确匹配、单次使用后立即销毁，防止回调被持 code 截获者冒用。
- **令牌 TTL 约束**：Keycloak access token lifespan 配置即代码时须设为 **≤ 15 分钟**，作为权限滞留的兜底；`claim-refresh-window-seconds: 300` 的语义为"前端收到权限变更提示后 300 秒内完成静默刷新"(Vue axios 拦截器与 uni-app 各自实现），APISIX 网关只做验签不承担刷新。

### 3.4 领域模型总览

| 分组 | 表 | 粒度 | 核心标识 |
| --- | --- | --- | --- |
| 平台与发行方 | `iam_tenant`、`iam_idp_issuer`、`iam_client`、`iam_permission`、`iam_sso_provider` | 全局 | `code` / `client_id` |
| 身份与账号 | `iam_account`、`iam_account_credential`、`iam_password_history`、`iam_account_tenant`、`iam_org_snapshot` | 租户 | `id`、`employee_id`、`keycloak_sub` |
| 权限基座 | `iam_role`、`iam_role_permission`、`iam_account_role`、`iam_data_permission_rule`、`iam_i18n_name` | 租户 | `code`、`permission_code` |
| SSO 与联邦 | `iam_tenant_sso_binding`、`iam_account_identity`、`iam_sso_session` | 租户 | `(provider_code, external_sub)`、`sid` |
| 审计与事件 | `iam_audit_log`、`outbox_event`、`outbox_delivery` | 审计为平台表（tenant_id 可空）/ 模块 Schema | `event_id` |

## 4 领域规则与数据语义

### 4.1 账号 `iam_account`

- `account_type`：`INTERNAL`（内部员工）、`EXTERNAL`（供应商/客户协同）、`SERVICE`（服务账号）。
- `status`：`PENDING_ACTIVATION`（待激活）、`ACTIVE`、`DISABLED`、`LOCKED`。`DISABLED`/`LOCKED` 不得签发新令牌；已有令牌由账号级令牌吊销（`AccountTokenRevocationStore`：以 Redis 记录 `tenantId+accountId` 的 `revokedBefore`，无 Redis 时降级本机内存；状态变更为非 `ACTIVE` 即吊销）、令牌有效期与 Keycloak 会话撤销共同收敛。
- `employee_id` 与 `employee_no` 为 HRM 逻辑引用/快照，不建跨 Schema 外键；同一租户内 `employee_id` 唯一，再次入职复用同一员工 ID 时账号按策略重新启用而非另建。
- `display_name` 与 §8.4 的 `display_name` 声明同源，去首尾空白 1–64 字符；HRM 员工改名事件到达后更新快照并触发声明重签。
- `locale`、`time_zone` 为展示偏好，供 IAM 组装进令牌或由 `/auth/me` 返回给前端；不参与授权判定。

### 4.2 凭据与强制改密 `iam_account_credential` / `iam_password_history`

- `credential_type`：`PASSWORD` 必须有 `secret_cipher`；`TOTP`/`EXTERNAL` 可为空。`secret_cipher` 为 Vault 密钥的密文信封（含 `key_version` 与随机 IV），`secret_hash` 为 **HMAC-SHA256** 十六进制摘要（HMAC 密钥由 Vault 1.20 托管、按 `key_version` 轮换，不落配置文件；V0.1 所写"HMAC-HMG617"为笔误（HMG 系列是商用密码检测规范编号而非算法名），DDL 注释按 HMAC-SHA256 落地，本文以此为准），二者必须成对出现或同时为空。明文密码禁止落库、禁止写日志、禁止进入 Outbox 与审计。
- **算法档位预留（信创）**：选型清单将 Bouncy Castle 1.87 用于国密 SM2/SM3/SM4 与密码存储（已替换受 CVE-2026-5598 影响的 1.80），且存在达梦 DM8 信创环境。本期主线统一 HMAC-SHA256(DDL `CHAR(64) ascii` 已按此实现，不改表）；后续信创环境若要求商用密码算法，切换为 SM3-HMAC（摘要同为 64 位十六进制，列宽兼容），届时通过新增迁移脚本为凭据表补充摘要算法标识列（或采用摘要前缀编码），保证 `iam_password_history` 跨算法可验证。在算法标识落地前，服务层校验摘要必须按当前配置档位执行，禁止混用两档算法。
- 强制改密置位规则：

| 触发场景 | `must_change_password` | `forced_change_reason` | `password_set_source` |
| --- | --- | --- | --- |
| 首次激活 / 入职开户 | 1 | `FIRST_LOGIN` | `INITIAL` |
| 管理员重置 | 1 | `ADMIN_RESET` | `ADMIN_RESET` |
| 登录时 `now > password_expires_at` | 1 | `POLICY_EXPIRED` | 保持原值 |
| 疑似泄露 / 安全事件 | 1 | `COMPROMISED` | 保持原值 |
| 用户自行改密成功 | 0 | NULL | `USER` |

- 数据库 CHECK 保证 `must_change_password` 与 `forced_change_reason` 严格成对；理由枚举由 `chk_credential_forced_reason_enum` 约束。
- 改密成功后：`password_changed_at=now`、`password_expires_at=now + expiry-days`、`failed_attempts=0`、`locked_until=NULL`，追加一条 `iam_password_history`（仅存 HMAC 摘要与 `key_version`），校验近 `history-count` 次不重复。
- 失败锁定：连续失败达 `max-failed-attempts` 置 `locked_until=now + lock-minutes`；锁定期内拒绝认证，到期后清零失败计数。管理员解锁须写审计。
- 阻断位置：IAM 置 `must_change_password=1` 时同步在 Keycloak 设置 `UPDATE_PASSWORD` Required Action（或自定义 Required Action 跳转 IAM 改密页），未改密不发可用业务令牌；登录回调仅做对账与前端引导，不作为唯一防线。

### 4.3 SSO 提供方与租户绑定 `iam_sso_provider` / `iam_tenant_sso_binding`

- `iam_sso_provider` 为平台级目录，对应 Keycloak Identity Broker 的 Identity Provider 配置；`provider_type` 支持 `OIDC/SAML/LDAP/CAS/WECHAT_WORK/DINGTALK/FEISHU/WECHAT_OPEN`。
- `client_secret_cipher` 使用与 HRM 敏感资料一致的密文信封风格，密钥由 Vault 托管；`issuer_code` 关联 `iam_idp_issuer.code`，用于联邦代理签发时的发行方追溯。
- `attribute_mapping` 为外部声明到内部字段的映射（`sub/email/name/tenant/legal_entity`）；租户级可用 `attribute_mapping_override` 覆盖。
- 租户绑定默认 `enabled=1`、`auto_link_by_verified_email=0`、`allow_registration=0`：即启用登录但**不自动关联、不自动开户**，必须显式授权；`allowed_org_ids` 可限制外部组织范围。

### 4.4 账号与外部身份绑定 `iam_account_identity`

- 唯一键 `(tenant_id, provider_code, external_sub)` 是第三方登录的第一匹配键；`external_sub` 为提供方稳定 ID（如 OIDC `sub`、企微 `userid`），禁止用邮箱或显示名作为主键。
- `link_source`：`MANUAL`（用户自行绑定）、`ADMIN_LINK`（管理员绑定）、`AUTO_FIRST_LOGIN`（按已验证邮箱自动关联）、`SCIM`（目录同步）。
- `status=REVOKED` 必须带 `revoked_at`；解绑时禁止移除账号最后一个有效登录凭据（防止账号锁死）；解绑后原 `external_sub` 可被重新绑定。

### 4.5 SSO 会话 `iam_sso_session`

- `sid` 来自 Keycloak 会话，仅用于 SLO 对账，**不写入 JWT 契约**；`id_token_hash` 仅存 HMAC 摘要，禁止保存原始 `id_token`、`access_token` 或 `refresh_token`。
- `status=ACTIVE` 时 `logout_at`、`logout_reason` 必须为空；非 ACTIVE 时二者必须非空，由 CHECK 约束保证。
- `logout_reason`：`USER_LOGOUT`、`SSO_LOGOUT`、`ADMIN_FORCE`、`EXPIRED`。

### 4.6 权限码、角色与数据权限

- 权限码格式 `<domain>:<resource>:<action>`，由 `chk_permission_code_format` 做基础校验，服务层按 `PermissionCodePolicy` 做严格正则、长度与全域唯一校验；每段以小写字母开头，允许小写字母、数字及段内连字符（连字符不得位于段首或段尾），禁止 `*`、通配前缀与角色名代替权限码。
- 角色 `data_scope_default` 与 `iam_data_permission_rule.scope_type` 取值一致：`ALL/SELF/DEPARTMENT/DEPARTMENT_WITH_CHILDREN/ORGANIZATIONS/CUSTOMERS`，与 `DataPermissionScope` 的 6 种记录一一对应。
- 规则主体 `principal_type=ACCOUNT|ROLE`，按 `(tenant_id, principal_type, principal_id, domain, resource_type, status, priority)` 命中；`priority` 数值越小越优先；集合类范围 `ORGANIZATIONS/CUSTOMERS` 的 `scope_ids` 必填且由服务层校验为正整数、去重、非空数组。
- 多条同优先级规则冲突、无命中规则、规则执行异常一律返回拒绝；数据权限与 `framework-data` 的 `tenant_id` 行过滤**叠加而非替代**。

### 4.7 审计 `iam_audit_log`

- 记录登录/登出/SSO/绑定/改密/授权变更/越权/跨租户等关键事件；`detail` 只写受控摘要，禁止记录令牌、密码、密文、证件号与完整请求体。
- **平台级动作审计（V0.2)**：`iam_client`、`iam_permission`、`iam_idp_issuer`、`iam_sso_provider` 等平台表的管理变更没有租户上下文，此类动作 `tenant_id` 记 NULL(V3 迁移已放开非空约束），并要求 `detail` 记录变更摘要与操作者标识；平台级审计查询走 `event_type + occurred_at`（`idx_audit_platform_time`）。租户级动作 `tenant_id` 必填，由服务层显式写入；审计表已加入 `platform-tables` 白名单退出租户拦截器，**租户级读取必须由服务层显式追加 `tenant_id` 谓词**，禁止无谓词全表导出。
- `occurred_at` 为业务发生时刻，`created_at` 为落库时刻，均 UTC；`trace_id` 仅用于观测，不参与判定。

## 5 数据模型与存储设计

### 5.1 数据库与字段约定

- MySQL 8.4 / InnoDB / `utf8mb4_0900_ai_ci`；业务主键 `BIGINT AUTO_INCREMENT`，审计与 Outbox 时间 UTC。
- 租户表统一包含 `tenant_id NOT NULL`、`uk_<table>_tenant_id (tenant_id, id)`、`creator_id/creator_name/create_time/updater_id/update_time/deleted/version`；同 Schema 外键采用 `(tenant_id, 引用列)` 复合形式。
- 平台表（`iam_tenant`、`iam_idp_issuer`、`iam_client`、`iam_permission`、`iam_sso_provider`）不带 `tenant_id`，须加入 `snail.data.tenant.platform-tables` 白名单；`iam_audit_log` 保留可空 `tenant_id` 列并同样加入白名单（V0.2），平台级动作记 NULL、租户级动作由服务层写入。
- 日志类表（`iam_audit_log`、`iam_sso_session`、`iam_password_history`）只追加，无 `deleted/version`。

### 5.2 表清单与关系

完整可执行 DDL 见 `snail-platform-iam-starter/src/main/resources/db/migration/snail_platform_iam/V1__create_iam_tables.sql` 与 `V2__init_iam_outbox.sql`，本文不重复粘贴以避免版本漂移。

| 表 | 主要外键/引用 | 关系说明 |
| --- | --- | --- |
| `iam_tenant` | `default_issuer_code → iam_idp_issuer.code`（逻辑） | 租户主档 |
| `iam_idp_issuer` | — | 可信发行方目录，与 `snail.security.issuers.*` 对应 |
| `iam_client` | `issuer_code → iam_idp_issuer.code` | 客户端注册与精确回调白名单 |
| `iam_permission` | — | 全域权限码注册中心 |
| `iam_sso_provider` | `issuer_code → iam_idp_issuer.code` | 外部身份提供方目录 |
| `iam_account` | `employee_id → HRM`（跨 Schema 逻辑） | 账号主档 |
| `iam_account_credential` | `(tenant_id, account_id) → iam_account` | 凭据与强制改密策略 |
| `iam_password_history` | `(tenant_id, account_id/credential_id) → iam_account/iam_account_credential` | 密码历史摘要 |
| `iam_account_tenant` | `(tenant_id, account_id) → iam_account` | 账号法人归属 |
| `iam_org_snapshot` | `org_id → HRM`（跨 Schema 逻辑） | 组织映射与物化路径 |
| `iam_role` | — | 角色主档 |
| `iam_role_permission` | `(tenant_id, role_id) → iam_role`；`permission_code → iam_permission(code)` | 角色授权 |
| `iam_account_role` | `(tenant_id, account_id/role_id) → iam_account/iam_role` | 账号角色授权 |
| `iam_data_permission_rule` | `principal_id` 多态逻辑引用 | 结构化数据范围规则 |
| `iam_i18n_name` | `resource_code` 多态引用 | 角色与权限码多语言名称 |
| `iam_tenant_sso_binding` | `provider_code → iam_sso_provider.code` | 租户级登录策略 |
| `iam_account_identity` | `(tenant_id, account_id) → iam_account`；`provider_code → iam_sso_provider.code` | 外部身份绑定 |
| `iam_sso_session` | `account_id → iam_account`；`issuer_code → iam_idp_issuer.code`；`provider_code → iam_sso_provider.code` | 会话与 SLO |
| `iam_audit_log` | — | 审计日志；`tenant_id` 可空（V3 迁移），NULL 表示平台级动作 |
| `outbox_event` / `outbox_delivery` | 框架 Outbox 规范 | 与 HRM V2 逐字一致 |

### 5.3 索引与查询模式

| 场景 | 索引 | 说明 |
| --- | --- | --- |
| 登录名/外部 sub/员工 ID 定位账号 | `uk_account_username`、`uk_account_sub`、`uk_account_employee` | 均含 `tenant_id` 前缀，命中租户过滤条件 |
| 授权组装（账号→角色→权限码） | `uk_account_role_grant`、`idx_account_role_account`、`uk_role_permission_grant` | 只查 `status=ACTIVE` 且有效期覆盖当前时刻的授权 |
| 数据权限规则匹配 | `idx_data_rule_lookup` | 按主体+业务域+资源类型+状态+优先级有序读取 |
| 第三方登录身份定位 | `uk_account_identity_external` | `(tenant_id, provider_code, external_sub)` 精确命中 |
| 会话与 SLO 对账 | `idx_sso_session_sid`、`idx_sso_session_account`、`idx_sso_session_expiry` | 支持按 sid、账号、到期时间清理 |
| 审计检索 | `idx_audit_tenant_time`、`idx_audit_account`、`idx_audit_event`、`idx_audit_platform_time`（V3) | 租户级按时间/账号/事件类型检索；平台级（tenant_id IS NULL）按事件类型+时间检索，不做全文模糊 |

### 5.4 数据库无法单独保证、必须由服务层保证的不变量

1. `iam_account_tenant.is_primary`：同一 `(tenant_id, account_id)` 下最多一条主法人，MySQL 无部分唯一索引，由服务层在事务内校验并加锁。
2. `iam_data_permission_rule.scope_ids`：JSON 数组元素为正整数、去重、非空，CHECK 无法约束数组成员。
3. `iam_audit_log.detail` 与 `outbox_event.payload`：字段最小化与脱敏，禁止令牌/密码/密文，由服务层序列化前校验。
4. `iam_sso_provider.client_secret_cipher` 与 `iam_account_credential.secret_cipher`：密文信封格式、密钥版本与 Vault 一致性由加密服务保证。
5. `iam_account_identity` 解绑：不能移除账号最后一个有效登录凭据（密码或外部身份至少留其一）。
6. 密码强度与历史防复用、租户级自动关联开关与邮箱验证状态，均在服务层执行。

### 5.5 事务、并发与幂等控制

- 写操作统一在 `IamTransactions` 事务模板内执行；业务表、审计日志与 `outbox_event` 同库同事务，事务回滚不得留下可投递事件。
- 可写更新必填 `version`，乐观锁冲突返回 409；创建不传版本。
- 所有创建类写接口带 `Idempotency-Key`（1–64 ASCII 可见字符）；成功首次返回 201，幂等重放返回 200 且 `data.replayed=true`。
- 锁顺序固定为 `iam_account → iam_account_credential → iam_account_role → iam_role_permission → outbox_event`，避免并发授权与改密互相死锁。
- 权限变更写入与权限码目录变更应触发令牌刷新/失效窗口；并发下的权限组装以事务快照为准，避免同一令牌混合新旧权限。

### 5.6 Flyway 迁移与发布

- 迁移位置 `classpath:db/migration/snail_platform_iam`，由 `framework-data` 按 `snail-platform-iam` 模块统一接管；`spring.flyway.enabled=false` 保持全局关闭。
- `V1` 建 19 张业务表，`V2` 建 2 张 Outbox 表，`V3`（V0.2 新增）放开 `iam_audit_log.tenant_id` 非空约束并补平台级审计索引；新增功能只追加后续脚本，禁止修改已发布脚本。
- 表结构变更必须同步更新本文 §5.2 与 `snail-module.yml`；本地须以真实 MySQL 8.4 跑一次全量迁移与约束测试后方可进入功能联调。

## 6 关键用例与实现时序

### 6.1 首次激活与强制改密

1. 管理员或 HRM 事件消费创建 `iam_account(status=PENDING_ACTIVATION)`、`iam_account_tenant`、`iam_account_credential(credential_type=PASSWORD, must_change_password=1, forced_change_reason=FIRST_LOGIN, password_set_source=INITIAL)`，写入 `iam_password_history` 初始摘要，发布 `snail.iam.account.created.v1`；经 Keycloak Admin API 创建用户并置 `UPDATE_PASSWORD` Required Action。
2. 用户经 `/auth/login-url` 跳转 Keycloak 登录；Keycloak 检测到 Required Action，要求先改密，未改密不签发可用业务令牌。
3. 改密成功后 IAM 校验密码强度与历史防复用，轮换密文与摘要、清除 `must_change_password` 与原因、置 `password_changed_at/password_expires_at`、写历史与 `PASSWORD_CHANGE` 审计、清除 Keycloak Required Action，账号转 `ACTIVE`。
4. 重新登录，Protocol Mapper 按 §8.4 组装声明，签发令牌；`/auth/callback` 写 `iam_sso_session` 与 `LOGIN_SUCCESS` 审计。

### 6.2 管理员重置与密码过期

- 管理员重置：不直接设定最终密码，生成一次性激活链接或临时密码；置 `must_change_password=1`、`forced_change_reason=ADMIN_RESET`、`password_set_source=ADMIN_RESET`、`failed_attempts=0`、`locked_until=NULL`，同步 Keycloak Required Action，写 `PASSWORD_RESET` 审计。
- 密码过期：登录时若 `now > password_expires_at`，置凭据 `status=EXPIRED`、`must_change_password=1`、`forced_change_reason=POLICY_EXPIRED`，同步 Keycloak 要求改密；不得以过期密码继续获取业务令牌。

### 6.3 标准 SSO 登录（本平台作为 IdP）

1. 业务系统经已注册的 `iam_client` 发起 Authorization Code + PKCE 授权请求；Keycloak 校验 `redirect_uris` 精确匹配与 PKCE challenge。
2. 用户登录后，Keycloak 通过 Protocol Mapper 从 IAM 获取 `uid/display_name/tenant_id/legal_entity_id/permissions/authorized_tenant_ids/locale/time_zone` 等声明，连同标准 `iss/sub/aud/exp/nbf/iat/client_id/principal_type` 签发 JWT。
3. 业务系统的 `framework-security` 用 `snail.security.issuers.primary` 验签并校验 §8.4 契约；`client_id` 必须在 `iam_client` 中注册，`aud` 命中配置白名单。
4. `iam_sso_session` 记录 `sid`、发行方、客户端、设备标签与有效期，供后续单点登出对账。

### 6.4 第三方联邦登录与账号关联

1. 用户选择第三方登录，IAM 校验 `iam_tenant_sso_binding.enabled=1` 且 `status=ENABLED`；生成 `state` 与 `nonce` 并写入 Redis PKCE 会话（绑定 `clientId+redirectUri`，仅返回 `sessionRef`），跳转 Keycloak Identity Broker → 外部 IdP。
2. 回调后按 `sessionRef` 校验 `state/nonce` 与 `allowed_org_ids`，按 `attribute_mapping` 归一化为 `external_sub/external_email/external_email_verified/external_display_name`；失败写 `SSO_LOGIN_FAILURE` 审计。
3. 账号关联按 §4.4 四级决策执行：精确绑定命中 → 已验证邮箱自动关联（仅当开关开启且租户内唯一）→ 已登录账号主动绑定 → 拒绝或按 `allow_registration` 自动开户（授予 `default_role_code`）。
4. 命中后校验 `iam_account.status` 与密码强制改密状态；通过则写 `iam_account_identity.last_login_at`、`iam_sso_session`、`SSO_LOGIN_SUCCESS` 审计，由 Keycloak 签发标准 §8.4 令牌。

### 6.5 单点登出与强制下线

- 用户登出：IAM 在本地事务内将 `iam_sso_session` 置 `LOGGED_OUT(USER_LOGOUT)`、写 `SSO_LOGOUT` 审计、发布 `SESSION_REVOKED` 事件；事务提交后吊销该账号既有访问令牌（`AccountTokenRevocationStore`）→ IAM 返回 Keycloak `end_session_endpoint` URL（由 `authorizationUri` 推导，仅拼 `post_logout_redirect_uri`，须在 `iam_client.post_logout_redirect_uris` 白名单内；不携带 `id_token_hint`，不由 IAM 直接调用 Keycloak）→ 前端/浏览器跳转该 URL，由 Keycloak 广播 SLO 到参与会话的客户端。
- 管理员强制下线：按 `account_id` 查询 ACTIVE 会话 → 事务内置 `ADMIN_FORCE`、写 `SESSION_FORCE_OFFLINE` 审计并发布 `SESSION_REVOKED` 事件 → 吊销该账号既有访问令牌（`AccountTokenRevocationStore`，立即失效）→ 调用 Keycloak Admin API 删除会话（Keycloak 未启用或失败不影响本地吊销）。

### 6.6 权限码组装与令牌刷新

1. `IamPermissionAssembler` 按 `(tenant_id, account_id)` 查询 `iam_account_role`（`status=ACTIVE`、有效期覆盖当前时刻、授权范围匹配）→ 关联 `iam_role`（`status=ENABLED`)→ 关联 `iam_role_permission` → `iam_permission(code, status=ENABLED)`。
2. 去重、按字符串排序、校验不超过 `max-permissions-per-token`（默认 200）；超限拒绝签发并告警，不静默截断。
3. 角色/权限/账号角色变更写 `PERMISSION_CHANGE` 审计并发布 `snail.iam.permission.changed.v1`，同时立即吊销受影响账号既有访问令牌（`AccountTokenRevocationStore.revokeAccountTokens`，旧 access token 校验失败，需重新登录或刷新令牌获取新权限）；前端按 `claim-refresh-window-seconds`（300 秒）内完成静默刷新或要求重新登录作为提示窗口，令牌 TTL（Keycloak access token lifespan ≤ 15 分钟）作为权限滞留兜底（见 §3.3）。

### 6.7 数据权限判定

1. 业务调用 `DataPermissionService.evaluate(request)`，由框架遍历已注册的 `DataPermissionProvider`。
2. `IamDataPermissionProvider.supports` 仅按 `domain + resourceType` 稳定判定是否受理。
3. `decide` 按 `principal`（账号/角色）与 `tenant_id` 查询 `iam_data_permission_rule`，按 `priority` 取最高优先级有效规则；结合 `iam_org_snapshot.materialized_path` 计算部门子树范围，转换为 `DataPermissionScope` 的 6 种记录之一。
4. 未命中、多规则同优先级冲突、集合为空或异常一律返回拒绝，不抛异常给调用方；`framework-data` 的 `tenant_id` 行过滤独立叠加。

### 6.8 HRM 事件消费（组织类 P0 / 员工类 P1）

订阅 `snail.hrm.organization.created.v1` / `organization.updated.v1` 维护 `iam_org_snapshot` 与 `materialized_path`，**列入 P0**（否则部门类数据范围无法配置）；订阅 `snail.hrm.employee.onboarded.v1` / `rehired.v1` / `transferred.v1` / `offboarded.v1` / `employee.updated.v1`，按 `employeeId`、`organizationId` 维护 `iam_account`、`iam_account_tenant` 与 `display_name`，**列 P1**。离职事件触发冻结账号、撤销角色与同步 Keycloak 禁用用户，写审计与 Outbox；不物理删除账号。所有事件消费幂等（按事件 ID 去重）、可重放。

## 7 接口设计

### 7.1 约定

- 内部 REST 契约统一前缀 `/api/v1/iam`，对外经 BFF 路由；JSON UTF-8，时间 ISO-8601 UTC；认证 `Authorization: Bearer <JWT>` 由框架安全过滤器校验，无状态。
- 所有请求在可信安全上下文取得 `tenantId` 与操作主体；请求体多传 `tenantId/operator` 不参与归属与审计。分页沿用框架 `PageQuery`，响应用 `ApiResponse<T>` / `ApiResponse<PageResult<T>>`。
- 可写主数据更新必填 `version`；创建类写接口带 `Idempotency-Key`；成功首次 201、重放 200 且 `data.replayed=true`。
- 认证入口 `login-url`、`callback`、`logout` 位于 `snail.security.permit-paths`，不声明 `@RequiresPermission`；其余接口分为两类：**授权类接口**声明权限码并经 `@RequiresPermission` 精确匹配；**自助类接口**（本人改密、本人外部身份绑定/解绑）不声明权限码，改用 authenticated-self 校验（令牌 `uid` 必须等于目标账号 ID，且账号状态有效）作为业务访问控制，与框架"未声明权限校验的接口仍须独立满足认证和业务访问控制要求"一致。

### 7.2 权限码清单

| 权限码 | 覆盖动作 | 备注 |
| --- | --- | --- |
| `iam:account:view` | 账号列表、详情、归属与绑定查询 | 不含凭据 |
| `iam:account:create` | 手工开户、首次激活发起 | 高权 |
| `iam:account:update` | 显示名、语言时区、启停用、锁定/解锁 | 不含密码 |
| `iam:credential:reset` | 管理员重置密码 | 高权，须审计 |
| （自助，无权限码） | 本人改密 `POST /account/password/change` | authenticated-self 语义：认证主体 `uid` 即目标账号，校验 `oldPassword`；不进入角色授权体系，避免"未配角色改不了自己的密码"；强改密流程随 R3 方案 A 由改密页直接调用（permissions 空集令牌合法） |
| `iam:role:view` | 角色列表、详情 | |
| `iam:role:create` / `iam:role:update` | 角色维护 | |
| `iam:permission:view` | 权限码目录、i18n 名称查询 | 可向 BFF/前端暴露 |
| `iam:permission:register` | 权限码注册与启停 | 高权，启动种子与版本化维护 |
| `iam:grant:view` | 账号角色与角色权限查询 | |
| `iam:grant:manage` | 角色授权、账号授权与撤销 | 高权，权限/账号角色变更后立即吊销受影响账号既有访问令牌 |
| `iam:data-rule:view` | 数据权限规则查询 | |
| `iam:data-rule:manage` | 数据权限规则增删改 | 高权 |
| `iam:sso:view` | 客户端、发行方、提供方与会话查询 | |
| `iam:sso:manage` | 客户端注册、发行方与提供方配置、租户绑定 | 高权，密钥不回显 |
| （自助，无权限码） | 本人外部身份绑定与解绑 | authenticated-self 语义；管理员代绑定/解绑另设 `iam:identity:admin-link`（高权，须审计） |
| `iam:session:revoke` | 强制下线会话 | 高权，须审计 |
| `iam:audit:view` | 审计日志查询 | 高权，脱敏展示 |

### 7.3 认证与 SSO 接口

| 方法 | 路径 | 权限 | 请求/行为 |
| --- | --- | --- | --- |
| GET | `/api/v1/iam/auth/login-url` | permit | 参数 `clientId`、`redirectUri`（须精确匹配白名单）、`providerCode?`；服务端生成 `state/nonce/PKCE verifier` 存 Redis 并绑定 `clientId+redirectUri`，返回 Keycloak 授权 URL 与一次性 `sessionRef`（不外发 verifier) |
| POST | `/api/v1/iam/auth/callback` | permit | `sessionRef`、`code`、`state`、`clientId`；校验 `sessionRef` 命中且未过期未使用、`state` 与绑定关系一致、Code+PKCE，对账账号状态与 `must_change_password`、创建会话、写登录审计，随后销毁 `sessionRef`；返回 `accessToken` 摘要、`forcePasswordChange`、`expiresIn` |
| POST | `/api/v1/iam/auth/logout` | permit | `sid`/`idTokenHint`、`postLogoutRedirectUri`；校验白名单，标记会话 `LOGGED_OUT`，返回 Keycloak `end_session_endpoint` URL |
| GET | `/api/v1/iam/auth/me` | 认证即可 | 返回当前主体、账号摘要、租户/法人、偏好、能力清单与 `permissions` 目录版本；不返回凭据 |
| POST | `/api/v1/iam/account/password/change` | 认证即可（authenticated-self) | `oldPassword`、`newPassword`；校验令牌 `uid` 与目标账号一致；执行强度与历史校验、轮换凭据、清除强制改密标记、写审计与 Outbox；R3 方案 A 下强改密页携 permissions 空集的短时令牌调用本接口 |
| POST | `/api/v1/iam/admin/accounts/{id}/password/reset` | `iam:credential:reset` | 生成一次性激活/临时凭据，置 `must_change_password=1` 并同步 Keycloak；不返回最终密码 |

### 7.4 账号、权限与 SSO 管理接口

| 方法 | 路径 | 权限 | 请求/行为 |
| --- | --- | --- | --- |
| GET / POST | `/api/v1/iam/accounts` | `iam:account:view` / `create` | 账号分页查询；创建账号并可选建 `PASSWORD` 凭据与法人归属 |
| GET / PATCH | `/api/v1/iam/accounts/{id}` | `iam:account:view` / `update` | 详情；改 `displayName/locale/timeZone`；启停用须独立动作 |
| POST | `/api/v1/iam/accounts/{id}/enable` `/disable` `/unlock` | `iam:account:update` | 版本校验，同步 Keycloak 用户启用/禁用，写审计 |
| GET / POST / PATCH | `/api/v1/iam/roles` `/{id}` | `iam:role:view` / `create` / `update` | 角色维护，含 `dataScopeDefault` 与多语言名称 |
| GET / PUT | `/api/v1/iam/roles/{id}/permissions` | `iam:grant:view` / `iam:grant:manage` | 查询角色当前权限码；全量覆盖角色权限码，写入 `iam_role_permission` 与 Outbox |
| PUT | `/api/v1/iam/accounts/{id}/roles` | `iam:grant:manage` | 全量覆盖账号角色，校验有效期与授权范围 |
| GET / POST | `/api/v1/iam/permissions` | `iam:permission:view` / `register` | 权限码目录查询与注册；权限码创建后不可改 |
| GET / POST / PATCH | `/api/v1/iam/data-rules` `/{id}` | `iam:data-rule:view` / `manage` | 数据权限规则维护，校验 `scope_ids` 与优先级 |
| GET / POST / PATCH | `/api/v1/iam/sso/providers` `/{code}` | `iam:sso:view` / `manage` | 第三方提供方配置；密钥只写不回显 |
| PUT | `/api/v1/iam/sso/tenant-bindings/{providerCode}` | `iam:sso:manage` | 调整租户启用、自动关联、自动开户与映射覆盖 |
| GET / POST / DELETE | `/api/v1/iam/sso/identities` | 认证即可（本人自助）/ `iam:identity:admin-link` | 外部身份绑定查询（本人仅可查自身）、主动绑定与解绑（authenticated-self）；管理员代操作须 `iam:identity:admin-link`；解绑仍受"最后一个登录凭据不可移除"约束 |
| POST | `/api/v1/iam/sso/sessions/{id}/revoke` | `iam:session:revoke` | 强制下线单会话 |
| GET | `/api/v1/iam/audit-logs` | `iam:audit:view` | 按事件类型、账号、时间范围、`subjectKeyword`（按 `subject` 模糊匹配）与 `scope`（`tenant`/`platform`，默认 `tenant`；`platform` 须指定 `eventType` 且查询 `tenant_id IS NULL` 的平台级事件）查询脱敏审计 |

### 7.5 错误码与异常映射

`IamErrorCode` 与 `i18n/iam/messages*.properties` 同步维护，至少覆盖：

| 错误码 | 场景 | HTTP |
| --- | --- | --- |
| `IAM_ACCOUNT_NOT_FOUND` | 账号不存在或跨租户不可见 | 404 |
| `IAM_ACCOUNT_DUPLICATE` | 登录名/sub/员工映射重复 | 409 |
| `IAM_ACCOUNT_DISABLED` / `IAM_ACCOUNT_LOCKED` | 账号停用或锁定 | 403 |
| `IAM_PASSWORD_WEAK` | 不满足长度/复杂度/租户字典 | 400 |
| `IAM_PASSWORD_REUSED` | 命中历史摘要 | 400 |
| `IAM_PASSWORD_CHANGE_REQUIRED` | 强改密未完成，拒绝业务访问 | 403 |
| `IAM_CREDENTIAL_INVALID` | 旧密码错误或凭据失效 | 401 |
| `IAM_PERMISSION_CODE_DUPLICATE` / `INVALID` | 权限码重复或格式非法 | 400 / 409 |
| `IAM_PERMISSION_BUDGET_EXCEEDED` | 权限码超出令牌上限 | 500（签发侧系统错误，不对客户端承诺可恢复性；必须触发 Prometheus 告警并经 Alertmanager 路由，运维手册含"排查权限码总量与角色授权配置"条目） |
| `IAM_DATA_RULE_CONFLICT` | 同优先级规则冲突 | 409 |
| `IAM_SSO_PROVIDER_DISABLED` | 租户未启用该登录方式 | 403 |
| `IAM_SSO_INVALID_STATE` | state/nonce 校验失败 | 401 |
| `IAM_IDENTITY_ALREADY_LINKED` | 外部身份已绑定其他账号 | 409 |
| `IAM_IDENTITY_LAST_CREDENTIAL` | 尝试解绑最后一个登录凭据 | 409 |
| `IAM_SESSION_NOT_FOUND` | 会话不存在或已结束 | 404 |
| `IAM_VERSION_CONFLICT` | 乐观锁冲突 | 409 |
| `IAM_IDEMPOTENCY_REPLAY_MISMATCH` | 幂等键复用但请求体不一致 | 409 |

## 8 领域事件与集成契约

### 8.1 事件原则

- IAM 通过 `EventPublisherFactory.forModule("snail-platform-iam")` 在业务写事务内发布事件，与 `outbox_event` 同库同事务；事件类型遵循 `snail.iam.<aggregate>.<event>.v<major>`。
- 事件载荷属于 `iam-api` 稳定契约，仅含 ID、状态码、时间戳与必要摘要，禁止密码、密文、令牌、密钥与敏感资料；长整型 ID 按框架 Long 序列化约定处理。
- 消费者必须按稳定 ID 关联，不依赖姓名或展示名。

### 8.2 事件目录

| 事件类型 | 触发时机 | 载荷 | 主要订阅方/用途 |
| --- | --- | --- | --- |
| `snail.iam.account.created.v1` | 账号创建成功 | `AccountSnapshot`（accountId、tenantId、status、accountType、employeeId) | 审计、BFF 通知 |
| `snail.iam.account.status-changed.v1` | 启停用/锁定/解锁状态变化 | `AccountSnapshot` 最新状态 | 下游系统冻结业务授权 |
| `snail.iam.password.changed.v1` | 用户改密或管理员重置成功 | `PasswordChangedPayload`（accountId、reason、changedAt；不含密码） | 安全审计、强制下线通知 |
| `snail.iam.permission.changed.v1` | 角色权限、账号角色或权限码注册变化 | `PermissionChangedPayload`（tenantId、affectedAccountIds、version、changedAt) | 网关/BFF 触发令牌刷新提示 |
| `snail.iam.data-rule.changed.v1` | 数据权限规则变更 | `DataRuleChangedPayload`（tenantId、domain、resourceType、ruleId、version) | 业务服务本地缓存失效 |
| `snail.iam.session.revoked.v1` | 管理员强制下线或 SSO 登出 | `SessionRevokedPayload`（accountId、sid、reason、occurredAt) | 前端通知、会话观测 |
| `snail.iam.identity.linked.v1` | 外部身份绑定或解绑 | `IdentityLinkPayload`（accountId、providerCode、linked/revoked、occurredAt) | 安全审计、治理复核 |

不发布事件的动作：读取/查询、失败请求、幂等重放、无状态变化的重复启停用、密码失败尝试（仅写 `iam_audit_log`）。

### 8.3 投递语义与顺序

- 同一 `aggregate_id`（如 `accountId`）在同一消费者内保序，由框架 Outbox `outbox_delivery` 保证；订阅为最终一致。
- 事件发布失败必须使业务事务回滚；业务提交不等于订阅方已消费。
- 事件版本随主版本升级，破坏性变更需新增 `.v2` 并保留旧版本载荷说明。

## 9 安全、可靠性与工程约束

### 9.1 身份、授权与租户安全

- 生产 `snail.security.enabled=true`，至少配置一个 HTTPS issuer；`permit-paths` 仅含认证入口精确路径，禁止通配符。
- 授权类业务接口必须声明 `@RequiresPermission`，权限码精确匹配；无隐式超管、无通配码；自助类接口按 §7.1 的 authenticated-self 语义校验 `uid` 归属；`SYSTEM` 主体只由 `SystemIdentityManager` 按配置构造，任何令牌中的 `system` 一律拒绝。
- **高危写接口新鲜度检查**：`iam:permission:register`、`iam:grant:manage`、`iam:data-rule:manage`、`iam:sso:manage`、`iam:credential:reset`、`iam:identity:admin-link` 对应接口须校验令牌 `iat`（签发时间距今 ≤ `claim-refresh-window-seconds`），超期要求重新登录后操作，收敛"角色被撤后旧令牌仍可授权"的窗口；该检查基于既有声明，不改变 §8.4 契约。
- 租户隔离依赖 `framework-data` 行过滤与 `SecurityTenantProvider`；跨租户访问仅允许 `authorized_tenant_ids` 且写全量审计；`client` 主体不得携带 `uid`。
- 密钥、客户端密钥与凭据密文均通过 Vault 托管，支持按 `key_version` 轮换；禁止明文落库、日志与事件。

### 9.2 国际化与文案

- 静态错误码、枚举与提示使用 `i18n/iam/messages.properties`、`messages_zh_CN.properties`、`messages_en_US.properties`；默认 `zh-CN`，支持 `en-US`，缺失回退默认语言。
- 角色与权限码动态显示名存 `iam_i18n_name`，按 `locale` 查询；`locale` 规范化为 BCP 47 标签。

### 9.3 可观测性与运维接口

- 审计与关键失败（认证失败、强改密拦截、越权、跨租户、Outbox 死信）输出受控摘要与 `trace_id`，不输出令牌、密码与敏感载荷。
- 提供只读健康与能力发现接口（`/auth/me` 返回权限码目录版本、能力开关），供 BFF 与前端对齐；运维指标与链路追踪接入既有可观测体系。

### 9.4 一致性、性能与兼容性约束

- 权限组装与数据权限判定在请求关键路径上，须保持快速返回且不阻塞；缓存策略（Caffeine/Redis）与失效窗口与 `claim-refresh-window-seconds` 一致，缓存不可用时回退数据库且仍默认拒绝。
- 令牌 `permissions` 数组上限 200，避免 JWT 过大；超限拒绝签发并告警，不静默截断。access token lifespan ≤ 15 分钟与高危接口 `iat` 新鲜度检查共同构成权限滞留的三层兜底（刷新窗口 → TTL → 新鲜度）。
- 25 张表均可由 Flyway 从空库创建；`V1–V6` 已发布后只允许追加迁移脚本。

## 10 实施、测试与验收设计

### 10.1 实现原则与阶段边界

- 严格三段式 `api/core/starter`；先冻结契约与 DDL，再实现代码；先 P0 最小闭环，再 P1 联邦与治理。
- 所有代码遵循项目门禁：ArchUnit 分层校验、一服务一 Schema、只依赖其他服务 `api`、错误码与 `zh-CN/en-US` 同步、真实 MySQL 8.4 与 Keycloak 集成测试。

### 10.2 建议实施步骤与完成标志

| 步骤 | 内容 | 完成标志 |
| --- | --- | --- |
| 1 | 契约冻结：统一 Spring Security 版本基线、确认 Keycloak 版本与镜像 JDK 修复、补齐 `snail.data.tenant.platform-tables` | 文档与 BOM/选型清单一致 |
| 2 | `iam-api`：DTO、枚举、`IamErrorCode`、事件载荷与 Facade | 独立编译通过，无 Web/持久化依赖 |
| 3 | `V1–V6` 真实 MySQL 8.4 迁移验证 | 25 张表、约束、外键、索引全部创建成功；`iam_audit_log.tenant_id` 可空与平台级索引生效 |
| 4 | `iam-core` 基础设施：PO/Mapper/XML、加密信封、事务、审计、Outbox | 单元测试通过 |
| 5 | 账号/凭据/密码强制改密服务 | 首次登录、管理员重置、过期、历史防复用与锁定测试通过 |
| 6 | Keycloak 配置即代码 + 登录/回调/声明组装 | 真实 Keycloak 令牌通过 `SnailJwtClaimContractValidator` |
| 7 | 权限码注册、角色授权、权限组装与 `IamDataPermissionProvider` | 功能权限与 6 种数据范围、默认拒绝测试通过 |
| 8 | `iam-starter`：自动装配、`ModuleMapperDefinition`、`IamProperties`、i18n | 三套装配启动成功 |
| 9 | P1：HRM 事件订阅、SSO 联邦、实例级权限、治理与前端 | 按 P1 验收清单执行 |

### 10.3 测试策略与验收清单

- **单元测试**：密码策略、强制改密状态机、权限码格式与去重、账号关联四级决策、数据范围冲突裁决、状态 CHECK 成对约束。
- **集成测试（真实 MySQL 8.4)**：Flyway 全量迁移、复合外键与唯一键冲突、乐观锁与幂等重放、事务回滚不留 Outbox、锁顺序并发。
- **端到端（真实 Keycloak/JWKS)**：
  1. 合法 OIDC 登录 → 令牌含 §8.4 全部声明 → 资源服务器验签通过；
  2. 缺声明 / `aud` 不匹配 / 过期 / `nbf` 超前 / `client` 携带 `uid` / 未知 `iss` / 未知 `kid` 全部拒绝；
  3. 未改密（Required Action 未完成）无法获取可用业务令牌；改密成功后放行；
  4. `@RequiresPermission` 命中放行、缺失 403；authenticated-self 端点在 `uid` 不匹配时拒绝；`DataPermissionScope` 6 种范围与默认拒绝生效；
  5. 权限变更后的刷新窗口行为符合约定；`PKCE sessionRef` 单次有效、过期或重放拒绝；高危写接口 `iat` 超期被拒；
  6. 单点登出与强制下线使会话失效。
- **安全测试**：越权、跨租户、明文密码落库扫描、日志与事件脱敏、JWKS 超时与限频。

### 10.4 风险、待确认事项与对策

| 编号 | 事项 | 影响 | 建议与对策 |
| --- | --- | --- | --- |
| R1 | Spring Security 版本基线不一致（README 7.1.3 vs 技术选型清单 6.5.3，BOM 随 Spring Boot 4.1.3) | 契约联调与依赖冲突 | 编码前统一 BOM、README 与选型清单 |
| R2 | Keycloak 技术基线已更新为 26.8.4，但真实 Keycloak 镜像尚未在仓库环境验收；Java4Shell 取决于镜像内置 JDK 补丁状态 | 镜像内置 JRE 可能未修复，SCIM 2.0 支持度与补丁镜像存在差异 | 部署前逐个核验 Keycloak 镜像内置 JDK 版本与安全补丁；仅在确有需要时按官方建议评估 `-XX:-UseBASE64Intrinsics` 临时缓解。项目 `dev-jwks` 仅用于本地开发模拟，不能替代真实 Keycloak 验收 |
| R3 | 密码实际写入与校验放 Keycloak 还是 IAM（方案 A/B) | 决定 `secret_cipher/secret_hash/iam_password_history` 是否真正生效 | **已拍板（V0.2）：方案 A 为基线**——IAM 托管密码策略与凭据，Keycloak 自定义 Required Action 跳转 IAM 改密页，SPI 范围收敛到"一个跳转 Action"，不触碰 Keycloak 密码校验流程本身；死线为编码启动前评审会复核确认。P0 排期压不住时允许降级方案 B(Keycloak 内置 `UPDATE_PASSWORD` + 内置 password policy），降级必须同步记录已知限制：`iam_password_history` 仅覆盖 IAM 侧改密（管理员重置），Keycloak 改密路径历史断代，且 §6.1 时序中"改密成功后 IAM 校验强度与历史"降级为回调对账 |
| R4 | `permissions` 上限与令牌失效窗口 | JWT 过大或权限滞留 | 默认 200 码上限、300 秒刷新窗口，需业务确认 |
| R5 | 登录入口形态：前端直连 Keycloak 还是经 IAM/BFF 回调 | 影响 `/auth/callback` 与会话记录位置 | 推荐经 IAM/BFF 回调以完成对账与审计 |
| R6 | 首批第三方登录身份源 | 决定 Keycloak Identity Provider SPI 与 `provider_type` 落地范围 | 编码 P1 前确认企微/钉钉/飞书/标准 OIDC 优先级 |
| R7 | 真实 Keycloak/JWKS 与 MySQL 8.4 端到端验收尚未执行 | 框架详细设计明确标注为未完成项 | 不得用纯 Mock 替代，按 §10.3 清单逐项验收 |

## 11 结论与评审入口

### 11.1 设计结论

IAM 以 25 张表为数据基座，补齐 `framework-security` 冻结契约的可信签发方与权限规则源：P0 覆盖账号、凭据与强制改密、登录与令牌（PKCE 服务端会话、账号密码登录与 JWKS、登录限流与防枚举、账号级令牌吊销）、功能权限与数据权限（含组织快照与部门类数据范围）、SSO 基础、菜单与操作日志及审计（含平台级动作审计）；P1 覆盖 HRM 员工类事件联动、第三方联邦登录、实例级权限与身份治理；P2 覆盖外部生态与授权引擎演进。表结构、字段约束、功能时序、接口权限语义（授权类/自助类）、事件目录与验收基线均已明确，密码托管已拍板方案 A。真实环境验收的前置条件：完成 V1–V6 真实 MySQL 8.4 全量迁移与约束验证，并确认 R1（版本基线）与 R4/R5（上限与登录入口形态）。

### 11.2 文档状态与下一步

文档状态为 V0.3 实现同步稿（P0 业务代码与 V1–V6 迁移已落地，真实环境验收待执行）。下一步：① 在真实 MySQL 8.4 上完成 `V1–V6` 全量迁移、约束与并发验收；② 完成真实 Keycloak/JWKS 端到端验收（OIDC 登录/回调/声明契约、SLO、账号密码登录与令牌吊销）；③ 落地 Keycloak 配置即代码与管理端基础页面；④ 按 §10.3 验收清单逐项执行真实环境验收并回写结论。
