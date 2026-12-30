# snail-platform-iam 身份与访问管理系统详细设计

| 项目 | 内容 |
| --- | --- |
| 文档名称 | snail-platform-iam 身份与访问管理系统详细设计 |
| 文档版本 | V0.4 |
| 文档状态 | 功能详细设计（P0 业务代码与 V1–V6 迁移已落地；账号密码登录、菜单与通用操作日志设计已并入；真实环境验收待执行） |
| 适用模块 | `snail-platform-iam` |
| 目标数据库 | MySQL 8.4，Schema `snail_platform_iam` |
| 编写日期 | 2026-12-26 |
| 编制 | ERP 架构设计组 |

> 状态说明：本文基于已落地的 25 张表 DDL（`V1__create_iam_tables.sql`～`V6__menu_operation_log.sql`）与 `framework-security` 已实现的资源服务器内核编写。IAM P0 业务代码（账号/凭据/登录与令牌、登录限流与防枚举、租户登录策略、本地账号级令牌吊销、权限与数据权限、SSO 会话基础、菜单与操作日志、审计含平台范围）及账号密码登录/JWKS/租户策略/SSO/菜单相关迁移与装配已落地；Keycloak 配置即代码、真实 MySQL 8.4 全量迁移、真实 Keycloak/JWKS 端到端联调尚未执行。密码托管方案 A/B 已拍板方案 A 为基线（见 §10.4 R3），P0 排期紧张时允许降级方案 B 并按已知限制处理。§12 账号密码登录与 §13 菜单管理/通用操作日志为对应能力的完整设计；与前述章节如存在口径差异，以 §12–§13 及已落地代码为准。

## 修订记录

| 版本 | 日期 | 修订内容 | 状态 |
| --- | --- | --- | --- |
| V0.1 | 2026-12-26 | 形成 IAM 功能详细设计初稿：范围与边界、21 张表数据模型、账号/密码/登录/SSO/第三方/权限/审计各功能域规则、接口与权限码、事件契约、实施与验收 | 待评审 |
| V0.2 | 2026-12-26 | 评审修订（9 项）：① 摘要算法统一为 HMAC-SHA256 并预留国密档位；② 自助类操作改 authenticated-self 语义，移出权限码体系；③ 登录 PKCE 改服务端会话引用；④ 补令牌 TTL 与高危接口新鲜度约束；⑤ 组织事件订阅提入 P0；⑥ 权限超限错误补观测口径；⑦ `iam_audit_log` 平台级动作审计（tenant_id 放开 NULL，新增 V3 迁移）；⑧ R3 拍板方案 A 为基线；⑨ 同步修订记录与验收清单 | 评审修订稿 |
| V0.3 | 2026-12-28 | 按实现同步：状态与代码基线（P0 代码已落地、25 张表/V1–V6 迁移）、受限令牌 `force_password_change` 声明、本地账号级令牌吊销、登出仅本地+返回 URL、平台表白名单 8 张、审计 `scope` 参数 | 实现同步稿 |
| V0.4 | 2026-12-28 | 整合账号密码登录、菜单管理、通用操作日志：新增 §12 账号密码登录、§13 菜单管理与通用操作日志，原 §11 顺延为 §14；同步配置、数据模型、权限码、接口、错误码、验收与缺口 | 设计整合稿 |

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
- 登录与令牌：Keycloak 单 Realm + Organizations 配置即代码、Authorization Code + PKCE、Protocol Mapper 按 §8.4 产出全部声明、登录回调与审计、多发行方信任目录；账号密码本地登录（租户策略、防枚举状态机、限流、自签 RS256/JWKS、账号级令牌吊销），见 §12。
- 权限基座：全域权限码注册中心、角色与角色授权、权限码组装、功能权限拦截器接线、结构化数据权限规则与 `DataPermissionProvider` 实现；平台级菜单主档、菜单树与角色-菜单授权，见 §13。
- SSO 基础：本平台作为 IdP 的客户端注册（`iam_client`）、会话与单点登出追踪（`iam_sso_session`）。
- 审计与集成：`iam_audit_log`、Outbox 事件、`iam-api` 契约、稳定错误码与 `zh-CN/en-US` 文案；`framework-web` 通用 `@OperationLog` 切面与 IAM Sink（落 `iam_audit_log(event_type=OPERATION)`），见 §13。

**P1 建设范围：**

- HRM Outbox 事件订阅：入职开户、调动改法人/组织、离职冻结与权限回收闭环。
- 第三方登录与企业 IdP 联邦：`iam_sso_provider`、`iam_tenant_sso_binding`、`iam_account_identity`，Keycloak Identity Broker 接 OIDC/SAML/企微/钉钉/飞书，SCIM 2.0 同步。
- 资源实例级权限：实现 `ResourceInstancePermissionChecker`。
- 统一审批门户的身份/权限类待办聚合入口、定期权限复核、职责分离 SoD、特权账号借用。
- 受控跨租户授权 `authorized_tenant_ids`、MFA 分级与多端会话管理、管理端基础页面。

**P2 建设范围：** 供应商门户/客户/AI Agent `client` 主体的独立发行方接入、Casbin/OpenFGA 数据权限演进、审计哈希链与 SIEM 对接、分级管理与权限套餐模板。

**明确不在 IAM：** 对外不自研 Keycloak 式通用 IdP（本地密码登录由本模块校验凭据并自签有限范围令牌）、不自存明文密码、不重复实现 JWT 校验链、不建审批工作流引擎、不做业务单据审批、不做单据级实例权限、不跨 Schema 直连 HRM 表。

### 1.4 与相邻系统的边界

| 对象 | IAM 的职责 | 相邻系统的职责 | 交互约束 |
| --- | --- | --- | --- |
| Keycloak | OIDC/SSO 通道提供认证、会话、令牌签发、Identity Broker、Required Action；IAM 管理其配置即代码与联邦元数据 | 执行 OIDC/OAuth2 协议与凭据存储 | OIDC 生产必须 HTTPS；本地账号密码登录不依赖 Keycloak，由 IAM 校验凭据并经 `PlatformTokenIssuer` 自签 RS256 JWT；`iss`/`jwk_set_uri` 只来自 `snail.security.issuers.*` |
| `framework-security` | 作为 §8.4 声明契约的可信签发方与权限规则源，提供 `DataPermissionProvider` 实现 | 已实现无状态安全链、多发行方 JWT 解码与声明校验、`PlatformPrincipal`、`@RequiresPermission` 拦截、默认拒绝组合器 | IAM **不重写** JWT 校验与登录过滤器；**不向 JWT 增加** §8.4 契约外声明；账号密码登录受限令牌按契约条件携带 `force_password_change`（仅 `must_change_password=1`），`sid`、`must_change_password` 不写入 JWT |
| `framework-web` | 提供 `@OperationLog` 注解、AOP 切面、脱敏/截断与 `OperationLogSink` SPI；IAM 提供默认 Sink 落库 | 只负责切面与 SPI，不建表、不写库 | 业务模块在写方法标注 `@OperationLog`；日志失败仅告警降级，不影响业务 |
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
| 当前缺口 | 真实 MySQL 8.4 全量迁移与约束/并发验证、真实 Keycloak/JWKS 端到端验收、Keycloak 配置即代码、HTTPS 与生产密钥注入尚未完成；菜单配置/角色菜单授权/审计查询/登录策略页面未落地（前端现有登录、改密、账号、角色、组织、员工页面）。登录限流当前为单实例内存计数，多实例前须改为共享存储；`iam-api`/`iam-core`、V5/V6 迁移、i18n 与权限码注册已完成 |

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
| D10 | OIDC 由 Keycloak 签发；本地账号密码由 IAM 校验后自签 RS256 JWT 并经 `/.well-known/jwks` 发布公钥 | 保留 Keycloak 的 SSO/MFA/联邦能力，同时满足本地直登、租户级登录模式与统一 §8.4 声明契约；见 §12 |
| D11 | 菜单主档 `iam_menu` 为平台级、角色-菜单授权 `iam_role_menu` 为租户级 | 菜单结构统一维护，租户可独立组合授权；`MENU_CHANGE` 落平台审计、`ROLE_MENU_CHANGE` 落租户审计；见 §13 |
| D12 | 操作日志采用 `framework-web` AOP + Sink SPI，IAM 默认 Sink 写 `iam_audit_log(event_type=OPERATION)` | 业务模块声明式接入，日志失败不阻断业务；记录结果、耗时、脱敏参数与 traceId；见 §13 |

## 2 建设内容与阶段范围

### 2.1 P0 功能清单

| 能力域 | P0 必须交付 | 验收关注点 |
| --- | --- | --- |
| 账号与租户归属 | 账号主档 CRUD/查询、`employee_id` 映射、租户/法人归属、组织快照维护、账号冻结/解锁 | `username`/`keycloak_sub`/`employee_id` 租户内唯一；`display_name` 1–64 字符；主法人唯一性由服务层保证 |
| 凭据与密码策略 | 凭据信封加解密、失败次数与锁定、首次激活、管理员重置、密码强制修改、历史防复用 | 明文密码禁止落库；`must_change_password` 与 `forced_change_reason` 严格成对；未改密无法获取可用业务令牌 |
| 登录与令牌 | Keycloak Realm/Client/Organizations/Protocol Mapper 配置即代码、登录 URL 与回调、§8.4 声明组装、`/auth/me`、审计 | 真实 Keycloak 签发令牌通过 `SnailJwtClaimContractValidator`；缺声明/错 aud/过期/冒充 client 全部拒绝 |
| 登录与令牌（本地直登） | 账号密码登录、租户登录策略、登录限流与防枚举、自签 RS256 JWT 与 JWKS、账号级令牌吊销 | 见 §12；停用/锁定/待激活/无凭据/密码错误统一 401 防枚举；多租户重名先消歧 |
| 权限码与角色 | 权限码注册与启动校验、角色与角色授权、账号角色授权、令牌 `permissions` 组装 | 权限码匹配 `<domain>:<resource>:<action>`；去重后不超过配置上限；无通配码、无隐式超管 |
| 菜单与角色菜单 | 平台级菜单主档 CRUD（目录/页面/按钮）、管理端全量树、当前用户菜单树、角色-菜单全量授权 | 见 §13；类型-字段联动、环校验、删除守卫、code 不可变、授权全量替换与版本校验 |
| 数据权限 | `iam_data_permission_rule` 规则维护、`IamDataPermissionProvider` 实现 | 输出 6 种结构化范围；集合类范围 ID 非空去重正整数；未命中/多规则冲突/异常默认拒绝 |
| 组织快照（P0 收窄版） | 订阅 HRM `organization.created.v1` / `organization.updated.v1` 事件，维护 `iam_org_snapshot` 与 `materialized_path` | 部门类数据范围（`DEPARTMENT`/`DEPARTMENT_WITH_CHILDREN`）在 P0 即可配置；事件订阅幂等、可重放；员工类事件仍列 P1 |
| SSO 基础 | 客户端注册 (`iam_client`）、发行方目录 (`iam_idp_issuer`）、会话与单点登出追踪 (`iam_sso_session`) | `redirect_uris` 精确白名单；`pkce_required=1`；`post_logout_redirect_uri` 在白名单内 |
| 审计与事件 | `iam_audit_log`、Outbox 事件、`iam-api` 契约、错误码与 i18n | 业务写入与 Outbox 同事务；审计不含令牌/密码/敏感载荷；错误码与 `zh-CN/en-US` 同步 |
| 通用操作日志 | `framework-web` `@OperationLog` 切面与 Sink SPI；IAM 默认 Sink；查询复用 `GET /audit-logs?eventType=OPERATION` | 见 §13；写方法声明式接入，成功/失败均留痕，参数脱敏、截断、Sink 异常降级；HRM 当前尚未标注 |

### 2.2 P0 不交付及原因

| 不交付项 | 原因/后续安排 |
| --- | --- |
| HRM 员工类事件订阅与离职自动回收闭环 | 依赖 HRM Outbox 中继真实环境验收；员工类事件（入职/调动/离职/资料变更）P1 落地，P0 先支持管理端手动开户/冻结。组织类事件（`organization.created/updated.v1`）已提入 P0（见 §2.1），否则部门类数据范围在 P0 无法配置 |
| 企业 IdP 联邦与国内第三方登录 | `iam_sso_provider`/`iam_tenant_sso_binding`/`iam_account_identity` 表已预留，需先确定首批身份源与 Keycloak Identity Provider SPI，列 P1 |
| 资源实例级权限 | 需先有业务单据归属模型，P1 实现 `ResourceInstancePermissionChecker` |
| 审批门户、权限复核、SoD、特权借用 | 属身份治理，依赖流程引擎与基础权限闭环，列 P1 |
| 组织级数据范围与组织子树计算 | ~~P0 不建设~~ 已随组织事件订阅提入 P0 收窄版：仅支持 `organization.*` 事件驱动的快照维护与 `DEPARTMENT`/`DEPARTMENT_WITH_CHILDREN` 范围判定；组织树更复杂规则（跨法人继承等）待业务确认，列 P1 |
| MFA、多端会话管理、跨租户授权 | 基础登录和权限稳定后再引入；`authorized_tenant_ids` 字段已在表与框架契约中预留 |
| 前端管理页面与 BFF 编排 | IAM 提供 REST 契约与能力发现；当前管理端仅有登录、改密、账号、角色、组织、员工等基础页面，菜单配置/角色菜单授权/审计查询/登录策略页面由前端后续排期 |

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
   ├─ 认证协同层:Keycloak OIDC/SSO 配置即代码 / Protocol Mapper / Admin API / 回调对账
   │            / 账号密码登录（PasswordLoginService、LoginRateLimiter）
   ├─ 令牌发行层:PlatformTokenIssuer（RS256 自签）/ TokenKeyStore / JwksController
   ├─ 应用服务层:账号、凭据与密码、登录、SSO 与联邦、权限组装、数据权限、菜单、操作日志 Sink、审计
   ├─ 通用切面层:framework-web OperationLogAspect（@OperationLog → OperationLogSink）
   ├─ 领域策略层:密码策略、账号关联策略、权限码格式、数据范围冲突裁决
   └─ 基础设施层:Mapper/PO、加解密信封、Outbox 发布器、Keycloak 客户端
   │
   ▼
MySQL 8.4 / snail_platform_iam(25 张表)+ Outbox → RabbitMQ/中继
```

OIDC/SSO 通道由 Keycloak 承担认证与令牌签发，其 Protocol Mapper 的 claims 数据由 IAM 提供；账号密码通道由 IAM 校验凭据并自签 RS256 令牌，密钥与 JWKS 由 IAM 管理。两条通道均以 `snail.security.issuers.*` 配置发行方，由 `framework-security` 统一验签/判定。

### 3.2 分层与包设计

| 包 | 职责 |
| --- | --- |
| `com.snail.platform.iam.api.dto` | 请求/响应 DTO、查询结果、稳定枚举 |
| `com.snail.platform.iam.api.event` | 事件载荷（`AccountSnapshot`、`PasswordChangedPayload`、`PermissionChangedPayload` 等）与 `IamEventTypes` |
| `com.snail.platform.iam.api.error` | `IamErrorCode`，与 `zh-CN/en-US` 消息资源同步 |
| `com.snail.platform.iam.api.facade` | 跨模块只读契约（权限码目录、账号摘要查询） |
| `com.snail.platform.iam.application.account` | `AccountApplicationService`、`CredentialApplicationService`、`PasswordApplicationService` |
| `com.snail.platform.iam.application.auth` | `AuthApplicationService`、`PasswordLoginService`、`SsoApplicationService`、`IdentityLinkApplicationService` |
| `com.snail.platform.iam.application.tenant` | `TenantLoginPolicyService`：租户登录策略查询、模式发现与 CAS 更新 |
| `com.snail.platform.iam.application.menu` | `MenuApplicationService`：菜单 CRUD、菜单树、角色-菜单全量授权 |
| `com.snail.platform.iam.application.audit` | `IamAuditWriter`、`IamOperationLogSink` |
| `com.snail.platform.iam.application.permission` | `PermissionApplicationService`、`RoleApplicationService`、`IamPermissionAssembler`、`DataPermissionRuleApplicationService` |
| `com.snail.platform.iam.domain` | `PasswordPolicy`、`AccountLinkPolicy`、`PermissionCodePolicy`、`DataScopeResolver` |
| `com.snail.platform.iam.infrastructure.persistence` | `AuditablePo`、各表 PO/Mapper/XML、事务封装 |
| `com.snail.platform.iam.infrastructure.auth` | `PlatformTokenIssuer`、`TokenKeyStore`、`LoginRateLimiter` |
| `com.snail.platform.iam.infrastructure.integration` | `KeycloakAdminClient`、`KeycloakConfigCodeGenerator`、`VaultCryptoService`、`IamEventPublisher` |
| `com.snail.platform.iam.infrastructure.web` | Controller，统一前缀 `/api/v1/iam`，`@RequiresPermission` 声明 |
| `com.snail.platform.iam.config` | `IamModule`、`IamProperties`、`IamAuditContext`、`IamTransactions` |
| `com.snail.platform.iam.starter` | `IamAutoConfiguration`、模块元数据、i18n 资源 |

### 3.3 部署与配置设计

`application.yml` 关键配置（生产通过环境变量/Profile 覆盖）：

```yaml
snail:
  security:
    enabled: true
    permit-paths:
      - /api/v1/iam/auth/login-url
      - /api/v1/iam/auth/callback
      - /api/v1/iam/auth/logout
      - /api/v1/iam/auth/login
      - /api/v1/iam/auth/login-methods
      - /.well-known/jwks
    issuers:
      primary:
        issuer-uri: https://idp.example.com/realms/snail
        jwk-set-uri: https://idp.example.com/realms/snail/protocol/openid-connect/certs
        audiences: [snail-platform]
        algorithms: [RS256]
      platform:
        issuer-uri: https://iam.example.com
        jwk-set-uri: https://iam.example.com/.well-known/jwks
        audiences: [snail-platform]
        algorithms: [RS256]
  data:
    tenant:
      enabled: true
      platform-tables:
        - iam_tenant
        - iam_idp_issuer
        - iam_client
        - iam_permission
        - iam_sso_provider
        - iam_audit_log
        - iam_token_key
        - iam_menu
  i18n:
    message-basename: classpath:i18n/messages,classpath:i18n/hrm/messages,classpath:i18n/iam/messages
  operation-log:
    enabled: true
    max-detail-length: 2000
  iam:
    auth:
      authorization-uri: https://idp.example.com/realms/snail/protocol/openid-connect/auth
      token-uri: https://idp.example.com/realms/snail/protocol/openid-connect/token
      issuer-uri: https://idp.example.com/realms/snail
      jwk-set-uri: https://idp.example.com/realms/snail/protocol/openid-connect/certs
    token:
      enabled: true
      issuer-uri: https://iam.example.com
      audience: snail-platform
      access-ttl-seconds: 900
      restricted-access-ttl-seconds: 300
      private-key: ${SNAIL_IAM_TOKEN_PRIVATE_KEY:}
      key-rotation-grace-seconds: 86400
    password:
      min-length: 12
      history-count: 5
      expiry-days: 90
      max-failed-attempts: 5
      lock-minutes: 15
      force-change-on-first-login: true
      hmac-key: ${SNAIL_IAM_PASSWORD_HMAC_KEY:}
    permission:
      max-permissions-per-token: 200
      claim-refresh-window-seconds: 300
```

- `permit-paths` 仅放认证入口必需的 6 条精确路径，禁止通配符；回调/登出须配合 state/nonce 与 `post_logout_redirect_uri` 白名单。
- `snail.iam.token.enabled=false` 时登录接口返回 `iam.login.disabled`（404）；`issuers.platform` 与 `iam.token.issuer-uri/audience` 必须一致；生产必须 HTTPS，`private-key` 经环境变量注入，为空则自动生成并信封加密落库。
- `iam.password.hmac-key` 生产必须注入独立密钥；开发默认值仅用于本地。
- 8 张 IAM 平台表必须加入 `platform-tables`；`iam_role_menu` 及账号/角色/租户等租户表不得加入。
- `operation-log.enabled` 为总开关（关闭时切面不装配，matchIfMissing=true）；`max-detail-length` 默认 2000。
- **PKCE 服务端会话**：`login-url` 生成 state/nonce/PKCE verifier 存 Redis（不透明 `sessionRef`，TTL `pkce-session-ttl-seconds` 默认 600，绑定 `clientId + redirectUri`），不外发 verifier；`callback` 凭 `sessionRef + state + clientId` 匹配、单次使用即销毁。
- **令牌 TTL 约束**：Keycloak access token lifespan 配置即代码时须 ≤ 15 分钟；本地自签 access token 默认 900 秒，强改密受限令牌 300 秒。

### 3.4 领域模型总览

| 分组 | 表 | 粒度 | 核心标识 |
| --- | --- | --- | --- |
| 平台与发行方 | `iam_tenant`、`iam_idp_issuer`、`iam_client`、`iam_permission`、`iam_sso_provider`、`iam_token_key`、`iam_menu` | 全局 | `code` / `client_id` / `kid` / `menu.id` |
| 身份与账号 | `iam_account`、`iam_account_credential`、`iam_password_history`、`iam_account_tenant`、`iam_org_snapshot` | 租户 | `id`、`employee_id`、`keycloak_sub` |
| 权限基座 | `iam_role`、`iam_role_permission`、`iam_account_role`、`iam_data_permission_rule`、`iam_i18n_name`、`iam_role_menu` | 租户（菜单主档平台级） | `code`、`permission_code`、`role_id + menu_id` |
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
- 平台表（`iam_tenant`、`iam_idp_issuer`、`iam_client`、`iam_permission`、`iam_sso_provider`、`iam_token_key`、`iam_menu`）不带 `tenant_id`，须加入 `snail.data.tenant.platform-tables` 白名单；`iam_audit_log` 保留可空 `tenant_id` 列并加入白名单。`iam_role_menu` 带 `tenant_id`，为租户表。
- 日志类表（`iam_audit_log`、`iam_sso_session`、`iam_password_history`）只追加，无 `deleted/version`。

### 5.2 表清单与关系

完整可执行 DDL 见 `snail-platform-iam-starter/src/main/resources/db/migration/snail_platform_iam/` 下 V1–V6；V5/V6 关键 DDL 分别见 §12.3.1、§13.3.1。

| 表 | 主要外键/引用 | 关系说明 |
| --- | --- | --- |
| `iam_tenant` | `default_issuer_code → iam_idp_issuer.code`（逻辑） | 租户主档 |
| `iam_idp_issuer` | — | 可信发行方目录，与 `snail.security.issuers.*` 对应 |
| `iam_client` | `issuer_code → iam_idp_issuer.code` | 客户端注册与精确回调白名单 |
| `iam_permission` | — | 全域权限码注册中心 |
| `iam_sso_provider` | `issuer_code → iam_idp_issuer.code` | 外部身份提供方目录 |
| `iam_token_key` | — | 平台自签令牌密钥（V5，平台级） |
| `iam_menu` | `parent_id → iam_menu.id`（逻辑树） | 平台级菜单主档（V6） |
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
| `iam_role_menu` | `(tenant_id, role_id) → iam_role`；`menu_id → iam_menu.id`（逻辑） | 角色-菜单授权（V6，租户级） |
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
| 审计检索 | `idx_audit_tenant_time`、`idx_audit_account`、`idx_audit_event`、`idx_audit_platform_time`（V3) | 租户级按时间/账号/事件类型检索；平台级按事件类型+时间检索；`subjectKeyword` 对 `subject` 做 LIKE（无独立模块/动作索引） |
| 令牌密钥与菜单 | `uk_token_key_kid`、`uk_token_key_version`、`idx_token_key_status_activated`；`uk_menu_code`、`idx_menu_parent_sort`、`idx_menu_permission`；`uk_role_menu`、`idx_role_menu_menu` | 密钥/公钥查询；菜单排序与权限过滤；角色授权引用检查与唯一授权 |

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
- `V1` 建 19 张业务表，`V2` 建 2 张 Outbox 表，`V3` 放开 `iam_audit_log.tenant_id` 非空并补平台级审计索引，`V4` 建 `event_inbox`，`V5` 增 `iam_token_key` 与 `iam_tenant.local_login_enabled`，`V6` 增 `iam_menu` 与 `iam_role_menu`；合计 25 张表。已发布后只追加脚本，禁止修改已发布脚本。
- 表结构变更必须同步更新本文 §5.2 与 `snail-module.yml`；本地须以真实 MySQL 8.4 跑一次全量迁移与约束测试后方可进入功能联调。

## 6 关键用例与实现时序

### 6.1 首次激活与强制改密

1. 管理员或 HRM 事件消费创建 `iam_account(status=PENDING_ACTIVATION)`、`iam_account_tenant`、`iam_account_credential(must_change_password=1, forced_change_reason=FIRST_LOGIN, password_set_source=INITIAL)`，写入初始摘要，发布 `snail.iam.account.created.v1`；OIDC 通道经 Keycloak Admin API 创建用户并置 `UPDATE_PASSWORD` Required Action。
   - 本地密码通道：按 §12.4.2 状态机处理；`PENDING_ACTIVATION`/`DISABLED`/`LOCKED` 等统一返回 `iam.credential.invalid` 防枚举；ACTIVE 且 `must_change_password=1` 时仅签发 300 秒、`permissions=[]`、`force_password_change=true` 的受限令牌，改密后重新登录获取全量令牌。
2. 用户经 `/auth/login-url` 跳转 Keycloak 登录；Keycloak 检测到 Required Action，要求先改密，未改密不签发可用业务令牌。
3. 改密成功后 IAM 校验密码强度与历史防复用，轮换密文与摘要、清除 `must_change_password` 与原因、置 `password_changed_at/password_expires_at`、写历史与 `PASSWORD_CHANGE` 审计、清除 Keycloak Required Action，账号转 `ACTIVE`。
4. 重新登录，Protocol Mapper 按 §8.4 组装声明，签发令牌；`/auth/callback` 写 `iam_sso_session` 与 `LOGIN_SUCCESS` 审计。

### 6.2 管理员重置与密码过期

- 管理员重置：生成并返回一次性临时密码（`POST /api/v1/iam/admin/accounts/{id}/password/reset`，`iam:credential:reset`），置 `must_change_password=1`、`forced_change_reason=ADMIN_RESET`、`password_set_source=ADMIN_RESET`、`failed_attempts=0`、`locked_until=NULL`，同步 Keycloak Required Action，写 `PASSWORD_RESET` 审计。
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
- 认证入口 `login-url`、`callback`、`logout`、`login`、`login-methods` 与 `/.well-known/jwks` 位于 `snail.security.permit-paths`，不声明 `@RequiresPermission`；其余接口分为两类：**授权类接口**声明权限码并经 `@RequiresPermission` 精确匹配；**自助类接口**（本人改密、本人外部身份绑定/解绑）不声明权限码，改用 authenticated-self 校验（令牌 `uid` 必须等于目标账号 ID，且账号状态有效）作为业务访问控制，与框架"未声明权限校验的接口仍须独立满足认证和业务访问控制要求"一致。

### 7.2 权限码清单

| 权限码 | 覆盖动作 | 备注 |
| --- | --- | --- |
| `iam:account:view` | 账号列表、详情、归属与绑定查询 | 不含凭据 |
| `iam:account:create` | 手工开户、首次激活发起 | 高权 |
| `iam:menu:view` | 菜单管理端全量树查询 | 含停用节点 |
| `iam:menu:create` | 创建目录/页面/按钮菜单 | 类型/字段与权限码注册校验 |
| `iam:menu:update` | 修改菜单名称/父级/路径/组件/权限/排序/可见/状态 | code/menuType 不可变，防环、乐观锁 |
| `iam:menu:delete` | 逻辑删除菜单 | 子节点或角色引用存在时拒绝 |
| `iam:account:update` | 显示名、语言时区、启停用、锁定/解锁 | 不含密码 |
| `iam:credential:reset` | 管理员重置密码（生成并返回一次性临时密码） | 高权，须审计 |
| （自助，无权限码） | 本人改密 `POST /api/v1/iam/account/{accountId}/password/change` | authenticated-self 语义：认证主体 `uid` 即目标账号，校验 `oldPassword`；不进入角色授权体系，避免"未配角色改不了自己的密码"；强改密流程随 R3 方案 A 由改密页直接调用（permissions 空集令牌合法） |
| `iam:role:view` | 角色列表、详情 | |
| `iam:role:create` / `iam:role:update` | 角色维护 | |
| `iam:permission:view` | 权限码目录、i18n 名称查询 | 可向 BFF/前端暴露 |
| `iam:permission:register` | 权限码注册与启停 | 高权，启动种子与版本化维护 |
| `iam:grant:view` | 账号角色与角色权限查询 | |
| `iam:grant:manage` | 角色权限授权、角色菜单授权、账号授权与撤销 | 高权；权限/账号角色变更后吊销既有令牌 |
| `iam:data-rule:view` | 数据权限规则查询 | |
| `iam:data-rule:manage` | 数据权限规则增删改 | 高权 |
| `iam:sso:view` | 客户端、发行方、提供方与会话查询 | |
| `iam:sso:manage` | 客户端注册、发行方与提供方配置、租户绑定、租户登录策略 | 高权；登录策略见 §12.6.3 |
| （自助，无权限码） | 本人外部身份绑定与解绑 | authenticated-self 语义；管理员代绑定/解绑另设 `iam:identity:admin-link`（高权，须审计） |
| `iam:session:revoke` | 强制下线会话 | 高权，须审计 |
| `iam:audit:view` | 审计日志查询（含 `OPERATION` 操作日志） | 高权，脱敏展示；默认租户范围 |

### 7.3 认证与 SSO 接口

| 方法 | 路径 | 权限 | 请求/行为 |
| --- | --- | --- | --- |
| GET | `/api/v1/iam/auth/login-url` | permit | 参数 `clientId`、`redirectUri`（须精确匹配白名单）、`providerCode?`；服务端生成 `state/nonce/PKCE verifier` 存 Redis 并绑定 `clientId+redirectUri`，返回 Keycloak 授权 URL 与一次性 `sessionRef`（不外发 verifier) |
| POST | `/api/v1/iam/auth/callback` | permit | `sessionRef`、`code`、`state`、`clientId`；校验 `sessionRef` 命中且未过期未使用、`state` 与绑定关系一致、Code+PKCE，对账账号状态与 `must_change_password`、创建会话、写登录审计，随后销毁 `sessionRef`；返回 `accessToken` 摘要、`forcePasswordChange`、`expiresIn` |
| POST | `/api/v1/iam/auth/logout` | permit | `sid`/`idTokenHint`、`postLogoutRedirectUri`；校验白名单，标记 `LOGGED_OUT` 并吊销账号令牌，返回 `end_session_endpoint` URL |
| POST | `/api/v1/iam/auth/login` | permit | 账号密码登录（消歧、限流、状态机、自签 JWT）；完整契约见 §12.6.1 |
| GET | `/api/v1/iam/auth/login-methods` | permit | 返回 OIDC/PASSWORD 模式，见 §12.6.2 |
| PATCH / GET | `/api/v1/iam/tenants/{id}/login-policy` | `iam:sso:manage` | 调整/查询 `localLoginEnabled`，CAS 版本、写 `LOGIN_POLICY_CHANGE` 平台审计，仅当前认证租户；见 §12.6.3 |
| GET | `/.well-known/jwks` | permit | 平台自签公钥集；当前未显式设置 Cache-Control，见 §12.6.4 |
| GET | `/api/v1/iam/auth/me` | 认证即可 | 返回当前主体、账号摘要、租户/法人、偏好、能力清单与 `permissions` 目录版本；不返回凭据 |
| POST | `/api/v1/iam/account/{accountId}/password/change` | 认证即可（authenticated-self） | `oldPassword`、`newPassword`；校验令牌 `uid` 与目标账号一致；执行强度/历史校验、轮换凭据、清除强改密标记；强改密页用 `permissions=[]` 的短时令牌调用 |
| POST | `/api/v1/iam/admin/accounts/{id}/password/reset` | `iam:credential:reset` | 生成并返回一次性临时密码（仅本次响应），置 `must_change_password=1`，同步 Keycloak Required Action，写 `PASSWORD_RESET` 审计 |

### 7.4 账号、权限与 SSO 管理接口

| 方法 | 路径 | 权限 | 请求/行为 |
| --- | --- | --- | --- |
| GET / POST | `/api/v1/iam/accounts` | `iam:account:view` / `create` | 账号分页查询；创建账号并可选建 `PASSWORD` 凭据与法人归属 |
| GET / PATCH | `/api/v1/iam/accounts/{id}` | `iam:account:view` / `update` | 详情；改 `displayName/locale/timeZone`；启停用须独立动作 |
| POST | `/api/v1/iam/accounts/{id}/enable` `/disable` `/unlock` | `iam:account:update` | 版本校验，同步 Keycloak 用户启用/禁用，写审计 |
| GET / POST / PATCH | `/api/v1/iam/roles` `/{id}` | `iam:role:view` / `create` / `update` | 角色维护，含 `dataScopeDefault` 与多语言名称 |
| GET | `/api/v1/iam/menus/tree` | `iam:menu:view` | 管理端全量树（含 DISABLED），按 `sortOrder` 排序 |
| POST / PATCH / DELETE | `/api/v1/iam/menus` `/{id}` | `iam:menu:create` / `update` / `delete` | 菜单维护；校验见 §13.3.2、§13.6.1 |
| GET | `/api/v1/iam/menus/my` | 认证即可（authenticated-self） | 当前主体 ENABLED 菜单树，按权限码过滤并保留祖先主干 |
| PUT | `/api/v1/iam/roles/{id}/menus` | `iam:grant:manage` | 角色菜单全量替换，`version` 乐观锁、全部菜单须存在且 ENABLED、写 `ROLE_MENU_CHANGE` 审计 |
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

`IamErrorCode` 与 `i18n/iam/messages*.properties` 同步维护；响应 `code` 为小写点分格式。登录与菜单相关错误码在 §12.6.6、§13.6.4 给出完整请求/触发说明，下表汇总主要错误码：

| 错误码 | 场景 | HTTP |
| --- | --- | --- |
| `iam.request.invalid` | 参数格式、长度、必填或枚举非法 | 400 |
| `iam.account.not-found` / `iam.role.not-found` | 账号/角色不存在或跨租户不可见 | 404 |
| `iam.account.duplicate` | 登录名、Keycloak sub 或员工映射租户内重复 | 409 |
| `iam.account.disabled` / `iam.account.locked` / `iam.account.pending-activation` | 管理性拒绝：停用、锁定或待激活 | 403 |
| `iam.login.disabled` | 账号密码登录总开关关闭 | 404 |
| `iam.login.method-disabled` | 目标租户未启用本地登录 | 403 |
| `iam.login.tenant-selection-required` | 登录名跨租户重名，须携租户编码消歧 | 409 |
| `iam.menu.not-found` / `iam.menu.code-duplicate` / `iam.menu.has-children` / `iam.menu.cyclic-parent` | 菜单不存在；编码重复；存在子节点或角色引用；变更父级成环 | 404 / 409 |
| `iam.password.weak` / `iam.password.reused` | 新密码弱或命中历史摘要 | 400 |
| `iam.password.change-required` | 强制改密未完成，拒绝业务访问 | 403 |
| `iam.credential.invalid` | 旧密码错误、账号密码登录账号不存在/状态不可用/密码错误等统一防枚举失败 | 401 |
| `iam.crypto.unavailable` | 凭据/摘要计算组件不可用 | 503 |
| `iam.permission.code-duplicate` / `iam.permission.code-invalid` / `iam.permission.budget-exceeded` | 权限码重复；格式非法或未注册；超出令牌上限（签发侧系统错误须告警） | 409 / 400 / 500 |
| `iam.data-rule.conflict` / `iam.data-rule.invalid` / `iam.data-rule.not-found` | 数据权限同优先级冲突；范围/IDs 非法；规则不存在 | 409 / 400 / 404 |
| `iam.sso.provider-disabled` / `iam.sso.provider-not-found` / `iam.sso.invalid-state` | 未启用绑定或方式；提供方不存在；state/nonce/PKCE 校验失败 | 403 / 404 / 401 |
| `iam.sso.token-exchange-failed` / `iam.sso.id-token-invalid` / `iam.sso.account-ambiguous` | 授权码交换失败；ID Token 校验失败；外部身份匹配到多租户账号 | 502 / 401 / 409 |
| `iam.identity.already-linked` / `iam.identity.last-credential` | 外部身份已绑定其他账号；不能解绑最后一个登录凭据 | 409 |
| `iam.session.not-found` / `iam.client.not-registered` | 会话不存在；客户端或回调地址不在精确白名单 | 404 / 400 |
| `iam.token.issue-failed` | 平台自签令牌不可用 | 500 |
| `iam.version.conflict` / `iam.idempotency.replay-mismatch` | 乐观锁冲突；幂等键被复用于不同请求 | 409 |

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

- 生产 `snail.security.enabled=true`，至少配置一个 HTTPS issuer；`permit-paths` 仅含认证入口精确路径（当前 6 条），禁止通配符；平台自签 issuer 与 OIDC issuer 均通过可信发行方配置，禁止由令牌内容拼接 `jwk_set_uri`。
- 授权类业务接口必须声明 `@RequiresPermission`，权限码精确匹配；无隐式超管、无通配码；自助类接口按 §7.1 的 authenticated-self 语义校验 `uid` 归属；`SYSTEM` 主体只由 `SystemIdentityManager` 按配置构造，任何令牌中的 `system` 一律拒绝。
- **账号密码登录安全**：所有登录失败统一返回 `iam.credential.invalid`，不泄露账号状态；多租户重名返回 `iam.login.tenant-selection-required` 但不回候选列表；登录限流当前为单实例内存固定窗口（60 秒：IP+用户名 20、IP 100），多实例前改为共享存储；令牌为无状态 RS256，不返回 refresh token，吊销采用账号级 `revokedBefore` 与令牌 `iat` 比较（详见 §12）。
- **操作日志与脱敏**：`@OperationLog` 只记录受控摘要，默认掩码 password/oldPassword/newPassword/secret/token/credential/privateCipher 等字段（支持注解 `mask` 增量），`targetSpEL` 求值失败置空、参数截断；Sink 异常只告警不回滚业务；审计查询脱敏展示（详见 §13）。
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
  6. 单点登出与强制下线使会话失效；
  7. 菜单管理/我的菜单/角色菜单授权：类型字段校验、环校验、删除守卫、code 唯一、版本冲突、审计与权限隔离符合 §13.9.2；
  8. 通用操作日志：成功/失败记录、参数脱敏与截断、Sink 降级、总开关关闭不装配、`eventType=OPERATION` 与 `scope` 查询正确。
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

## 12 账号密码登录详细设计

> 本节为原《账号密码登录-详细设计》V0.5 的并入稿，已按当前实现修正错误码、JWKS 响应头等口径；与 §1–§10 不一致处以本节及代码为准。

### 12.1 建设目标与代码基线

**目标**：新增"账号密码直接登录"能力——IAM 校验凭据后自签 RS256 JWT，经自身 JWKS 端点暴露公钥，`framework-security` 既有验签链直接消费；支持租户级登录模式管控与登录免选租户。

**代码基线**（本能力涉及的新建/修改文件）：

| 分层 | 位置 | 动作 | 内容 |
| --- | --- | --- | --- |
| api | `iam-api` `api/dto/auth/LoginRequest.java` | 新建 | 登录请求 DTO |
| api | `iam-api` `api/dto/auth/LoginResponse.java` | 新建 | 登录响应 DTO |
| api | `iam-api` `api/dto/auth/LoginMethodsResponse.java` | 新建 | 登录模式清单 DTO |
| api | `iam-api` `api/dto/auth/TenantLoginPolicyUpdateRequest.java` | 新建 | 租户登录策略更新 DTO |
| api | `iam-api` `api/error/IamErrorCode.java` | 修改 | 新增 5 个错误码（§12.6.6） |
| core | `iam-core` `application/auth/PasswordLoginService.java` | 新建 | 登录用例编排 |
| core | `iam-core` `application/tenant/TenantLoginPolicyService.java` | 新建 | 租户登录策略查询与变更 |
| core | `iam-core` `infrastructure/auth/PlatformTokenIssuer.java` | 新建 | JWT 签发、密钥管理、JWK 序列化 |
| core | `iam-core` `infrastructure/auth/TokenKeyStore.java` | 新建 | `iam_token_key` 表访问（经 `IamPersistence`） |
| core | `iam-core` `infrastructure/persistence/po/token/TokenKeyPo.java` + Mapper + XML | 新建 | 密钥持久化 |
| core | `iam-core` 租户 PO/Mapper | 修改 | `local_login_enabled` 列映射 |
| core | `iam-core` `infrastructure/web/auth/AuthController.java` | 修改 | 新增 `/login`、`/login-methods` 端点 |
| core | `iam-core` `infrastructure/web/auth/JwksController.java` | 新建 | JWKS 端点 |
| core | `iam-core` `infrastructure/web/tenant/TenantLoginPolicyController.java` | 新建 | 租户登录策略变更/查询端点 |
| core | `iam-core` `config/IamAutoConfiguration.java` | 修改 | 装配新 Bean |
| core | `iam-core` `config/IamProperties.java` | 修改 | 新增 `token` 配置组 |
| starter | `iam-starter` `db/migration/snail_platform_iam/V5__platform_login.sql` | 新建 | 迁移脚本（§12.3） |
| starter | `iam-starter` `i18n/iam/messages*.properties` | 修改 | 新错误码三语文案 |
| app | `snail-platform-app` `application.yml` | 修改 | `snail.iam.token.*`、`issuers.platform`、`permit-paths`（§12.8） |

依赖新增：`spring-security-oauth2-jose`（nimbus-jose-jwt，BOM 随 Spring Boot 管理，无版本新增）。

### 12.2 建设内容清单

| 编号 | 内容 | 完成标志 |
| --- | --- | --- |
| F1 | 登录端点 `POST /api/v1/iam/auth/login`（免选租户 + 状态机 + 签发） | §12.9.2 验收 1~4、6 通过 |
| F2 | 登录模式发现端点 `GET /api/v1/iam/auth/login-methods` | §12.9.2 验收 5 通过 |
| F3 | 租户登录策略端点 `PATCH /api/v1/iam/tenants/{id}/login-policy` + 查询 | 开关变更即时生效且写审计 |
| F4 | JWKS 端点 `GET /.well-known/jwks` | ACTIVE + 宽限期公钥输出正确 |
| F5 | `PlatformTokenIssuer`（RS256 签发、kid 轮换、密钥自动生成/PEM 注入） | 单测覆盖生成/轮换/宽限期 |
| F6 | V5 迁移：`iam_token_key` 表 + `iam_tenant.local_login_enabled` 列 + 平台表白名单 | 真实 MySQL 8.4 迁移通过 |
| F7 | 登录审计（复用既有 `LOGIN_SUCCESS`/`LOGIN_FAILURE`）与策略变更审计 | 审计落库字段正确 |
| F8 | 错误码与三语 i18n | `zh-CN`/`en-US` 文案齐备 |
| F9 | 配置接入（issuers.platform、permit-paths、`snail.iam.token.*`） | 本地端到端全通 |

### 12.3 数据模型设计（V5 迁移）

#### 12.3.1 DDL

```sql
-- V5__platform_login.sql
CREATE TABLE iam_token_key (
    id                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    kid                VARCHAR(64)     NOT NULL COMMENT '密钥 ID，platform-{key_version}',
    key_version        INT UNSIGNED    NOT NULL COMMENT '密钥版本，单调递增',
    algorithm          VARCHAR(16)     NOT NULL DEFAULT 'RS256' COMMENT '签名算法',
    key_bits           INT UNSIGNED    NOT NULL DEFAULT 2048 COMMENT '密钥位数',
    private_cipher     VARBINARY(4096) NULL COMMENT '信封加密私钥；source=CONFIG 时为 NULL',
    private_key_version INT UNSIGNED   NULL COMMENT '信封密钥版本；CONFIG 时 NULL',
    public_jwk         JSON            NOT NULL COMMENT '公钥 JWK（kty/n/e/kid）',
    source             VARCHAR(16)     NOT NULL COMMENT 'AUTO_GENERATED/CONFIG',
    status             VARCHAR(16)     NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/RETIRED',
    activated_at       TIMESTAMP(3)    NOT NULL COMMENT '启用时刻',
    retired_at         TIMESTAMP(3)    NULL COMMENT '退役时刻，宽限期计算基准',
    creator_id         BIGINT          NOT NULL DEFAULT 0 COMMENT '创建人 ID',
    creator_name       VARCHAR(64)     NOT NULL DEFAULT '' COMMENT '创建人',
    create_time        TIMESTAMP(3)    NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    updater_id         BIGINT          NOT NULL DEFAULT 0 COMMENT '更新人 ID',
    update_time        TIMESTAMP(3)    NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_token_key_kid (kid),
    UNIQUE KEY uk_token_key_version (key_version),
    KEY idx_token_key_status_activated (status, activated_at),
    CONSTRAINT chk_token_key_status CHECK (status IN ('ACTIVE', 'RETIRED')),
    CONSTRAINT chk_token_key_source CHECK (source IN ('AUTO_GENERATED', 'CONFIG'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '平台登录令牌签发密钥（平台级）';

ALTER TABLE iam_tenant
    ADD COLUMN local_login_enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否允许账号密码本地登录' AFTER status;
```

同步动作：`iam_token_key` 加入 `snail.data.tenant.platform-tables` 白名单（平台级表，无租户列）。列定义与既有 V1 迁移风格核对后允许微调（审计列名以既有实体基类为准）。

#### 12.3.2 服务层不变量（数据库无法单独保证）

1. 任一时刻至多一行 `status=ACTIVE`：轮换事务内"先 UPDATE 旧行 RETIRED → 再 INSERT 新行"，以 `uk_token_key_version` 兜底并发；
2. JWKS 输出集 = `ACTIVE` ∪（`RETIRED` 且 `retired_at + key-rotation-grace-seconds > now`）；
3. 私钥明文只存在于 `PlatformTokenIssuer` 内存；`private_cipher` 信封加密（复用 `IamCryptoService`），禁止明文列、日志、审计、事件。

### 12.4 登录流程设计

#### 12.4.1 租户消歧（默认不选租户）

`uk_account_username` 为 `(tenant_id, username)` 复合唯一，跨租户可重名。`LoginRequest.tenantCode` 可选：

- **未携带**：按 `username`（`deleted=0`）查全部候选——0 个 → 伪校验后统一 `iam.credential.invalid`；1 个 → 以其租户为目标直接进入状态机（主路径，用户无感）；>1 个 → 返回 `iam.login.tenant-selection-required`（不回候选列表，防租户枚举），前端携 `tenantCode` 重试；
- **已携带**：直接锁定目标租户，不做消歧；租户不存在按 0 候选处理；
- 消歧只做身份定位，**不遍历候选试密码**；产出唯一目标后才执行状态机；
- 令牌租户 = 登录时确定的主租户；多租户账号的上下文切换不在本能力建设范围。

#### 12.4.2 登录状态机（按序判定，任一失败即终止）

| 步 | 判定 | 失败动作 |
| --- | --- | --- |
| 0 | 功能开关 `snail.iam.token.enabled = true` | 404 `iam.login.disabled`（前置于一切查询） |
| 1 | 登录限流（60 秒固定窗口）：同一客户端 IP + 用户名尝试次数 ≤ 20，且同一客户端 IP 尝试次数 ≤ 100 | 401 `iam.credential.invalid`（不暴露限流细节；当前为单实例内存计数，多实例需替换为 Redis） |
| 2 | 账号消歧得到唯一目标账号与租户 | 0 候选 → 伪校验后 401 `iam.credential.invalid`；多候选且未带 `tenantCode` → 409 `iam.login.tenant-selection-required`；显式 `tenantCode` 不存在 → 401 `iam.credential.invalid` |
| 3 | 目标租户 `local_login_enabled = 1` 且租户状态 `ENABLED` | 403 `iam.login.method-disabled` |
| 4 | 账号状态：`ACTIVE` | `DISABLED`、`PENDING_ACTIVATION` 均返回 401 `iam.credential.invalid`（防枚举；审计 detail 分别记 `DISABLED`、`PENDING_ACTIVATION`） |
| 5 | `locked_until` 已过期或为空 | 401 `iam.credential.invalid`（防枚举；审计 detail 记 `LOCKED`；校验前置于密码校验，锁定期不消耗解密比较） |
| 6 | PASSWORD 凭据存在且 `status=ACTIVE` | 401 `iam.credential.invalid`（防枚举；审计 detail 记 `NO_CREDENTIAL`） |
| 7 | 密码校验：信封解密 + `MessageDigestEquals` 常量时间比较 | `recordFailure`（FOR UPDATE 计数 +1，达 `max-failed-attempts` 置 `locked_until`）+ `LOGIN_FAILURE` 审计（detail `INVALID`）+ 401 `iam.credential.invalid`；账号不存在分支执行等价耗时伪校验 |
| 8 | 密码未过期（`now ≤ password_expires_at`） | `markExpiredIfNeeded`（置 `EXPIRED` + `POLICY_EXPIRED` 强改密）后进入受限签发 |
| 9 | 签发：先清零 `failed_attempts`、解除 `locked_until`；`must_change_password=1` → 受限令牌（`permissions=[]`、TTL 300s、`force_password_change=true`），响应 `mustChangePassword=true`；否则组装全量权限（`IamPermissionAssembler`，≤200 码）签发正常令牌；写 `LOGIN_SUCCESS` 审计；成功后清除 IP+用户名限流计数（IP 总计数保留） | — |

#### 12.4.3 密钥加载与轮换

- 启动/首次使用时经 `TokenKeyStore` 加载 ACTIVE 密钥入内存；库中无密钥且未配置 PEM → 自动生成 RSA 2048，信封加密落库（`source=AUTO_GENERATED`）；配置了 PEM → 直接使用，不落库（`source=CONFIG`）；
- 签发恒用 `key_version` 最大的 ACTIVE 密钥，`kid = platform-{key_version}`；
- 轮换：新版本 ACTIVE + 旧行 RETIRED 同一事务；宽限期 `key-rotation-grace-seconds`（默认 86400 秒，即 24 小时）内旧公钥仍在 JWKS 输出，过期移除；
- 多实例约束：库中同时存在多行 ACTIVE 时以 `key_version` 最大者为签发密钥并告警；生产多实例必须注入同一 PEM 或共享同一库行，启动检测到多版本 ACTIVE 输出 WARN 日志。

### 12.5 类设计

| 类 | 关键方法 | 说明 |
| --- | --- | --- |
| `PasswordLoginService` | `LoginResponse login(LoginRequest req, String clientIp)`；`LoginResponse issueToken(AccountPo account, TenantPo tenant, String auditClientId, String mode)` | 用例编排：功能开关 → 限流 → 消歧 → 状态机 → 委托签发 → 审计。依赖：账号/凭据 Persistence 门面、`CredentialApplicationService`、`IamPermissionAssembler`、`AuditApplicationService`、`TenantLoginPolicyService`、`LoginRateLimiter`、`PlatformTokenIssuer` |
| `LoginRateLimiter` | `void checkAndRecord(String clientIp, String username)`；`void reset(String clientIp, String username)` | 60 秒固定窗口内存计数：IP+用户名 20 次、IP 100 次；超限抛 401 `CREDENTIAL_INVALID`；成功仅清 IP+用户名计数 |
| `TenantLoginPolicyService` | `void requireLocalLoginEnabled(TenantPo tenant)`；`LoginMethodsResponse loginMethods(String tenantCode)`；`LoginPolicyView view(long tenantId)`；`int updatePolicy(long tenantId, boolean localLoginEnabled, Long operatorId, String operatorName)` | 单行读无缓存；更新以租户当前 `version` 做 CAS 乐观锁（冲突抛 `VERSION_CONFLICT`），写 `LOGIN_POLICY_CHANGE` 审计（detail：`tenantId`、`localLoginEnabled`、`previousVersion`），返回新版本号 |
| `PlatformTokenIssuer` | `String issue(TokenSubject s)`；`List<JWK> publishableKeys()`；`void rotate()` | 唯一持有私钥的组件；`TokenSubject` 含 accountId/displayName/tenantId/legalEntityId/permissions/ttl/forceChange |
| `TokenKeyStore` | `Optional<TokenKeyPo> loadActive()`；`TokenKeyPo insertGenerated(...)`；`int retire(long id)` | 经 `IamPersistence` 门面；轮换事务在此收口 |
| `AuthController`（扩展） | `POST /login`；`GET /login-methods` | permit，无 `@RequiresPermission` |
| `JwksController` | `GET /.well-known/jwks` | permit；返回 ACTIVE 与宽限期内 RETIRED 公钥；当前实现未显式设置 `Cache-Control` 响应头 |
| `TenantLoginPolicyController` | `PATCH /tenants/{id}/login-policy`；`GET /tenants/{id}/login-policy` | 变更与查询均须 `iam:sso:manage`，且仅允许当前认证租户 |

### 12.6 接口设计

#### 12.6.1 `POST /api/v1/iam/auth/login`（permit）

请求体：

| 字段 | 类型 | 必填 | 校验 |
| --- | --- | --- | --- |
| `username` | string | 是 | `@NotBlank`，≤128 |
| `password` | string | 是 | `@NotBlank`，≤128 |
| `tenantCode` | string | 否 | ≤64；消歧规则见 §12.4.1 |

响应 `LoginResponse`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `accessToken` | string | RS256 JWT |
| `tokenType` | string | 固定 `Bearer` |
| `expiresIn` | int | 秒（受限令牌 300，正常令牌 = `access-ttl-seconds`） |
| `mustChangePassword` | boolean | true 时前端跳改密页 |
| `account.id` / `username` / `displayName` | — | 账号摘要，不含凭据与权限码 |

不返回 refresh token；权限码清单经既有 `/auth/me` 获取。

#### 12.6.2 `GET /api/v1/iam/auth/login-methods`（permit）

参数：`tenantCode`（可选，≤64）。响应：

```json
{ "tenantCode": "DEMO",
  "methods": [
    { "mode": "PASSWORD", "enabled": true },
    { "mode": "OIDC", "enabled": true, "authorizationEndpoint": "/api/v1/iam/auth/login-url" }
  ] }
```

`PASSWORD.enabled` 取租户 `local_login_enabled=1` 且租户 `ENABLED`；`OIDC.enabled` 取 `snail.iam.auth.authorization-uri` 是否已配置（非空即可，不按 issuer 是否非 platform 判定）；未知租户返回 `tenantCode=null`、`methods` 为空（不泄露租户存在性）。

#### 12.6.3 `PATCH /api/v1/iam/tenants/{id}/login-policy`（`iam:sso:manage`）与查询

权限 `iam:sso:manage`，仅允许当前认证租户。请求 `{ "localLoginEnabled": false }`（请求体不含 `version`）；服务端读取租户当前 `version` 作为 expectedVersion 执行 CAS 更新，冲突抛 `VERSION_CONFLICT`；变更写 `LOGIN_POLICY_CHANGE` 审计（`platform_event`：accountId=操作者 ID、subject=操作者名称，detail：`tenantId`、`localLoginEnabled`、`previousVersion`）；即时生效（无缓存）。`GET` 返回 `{ tenantId, localLoginEnabled, version }`。

#### 12.6.4 `GET /.well-known/jwks`（permit）

`{ "keys": [ { "kty": "RSA", "kid": "platform-1", "n": "...", "e": "AQAB", "use": "sig", "alg": "RS256" } ] }`

#### 12.6.5 permit-paths 增量

`/api/v1/iam/auth/login`、`/api/v1/iam/auth/login-methods`、`/.well-known/jwks`（精确路径，无通配符）。

#### 12.6.6 错误码与 i18n（三语同步）

| 错误码枚举 | code | HTTP | i18n key 前缀 |
| --- | --- | --- | --- |
| `LOGIN_DISABLED` | `iam.login.disabled` | 404 | `iam.login.disabled` |
| `LOGIN_METHOD_DISABLED` | `iam.login.method-disabled` | 403 | `iam.login.method-disabled` |
| `TENANT_SELECTION_REQUIRED` | `iam.login.tenant-selection-required` | 409 | `iam.login.tenant-selection-required` |
| `ACCOUNT_PENDING_ACTIVATION` | `iam.account.pending-activation` | 403 | `iam.account.pending-activation` |
| `TOKEN_ISSUE_FAILED` | `iam.token.issue-failed` | 500 | `iam.token.issue-failed` |

登录接口复用既有 `CREDENTIAL_INVALID`（401）：账号停用/待激活/锁定/无 PASSWORD 凭据/密码错误全部统一返回该错误码（防枚举）。`ACCOUNT_DISABLED`、`ACCOUNT_LOCKED`、`ACCOUNT_PENDING_ACTIVATION` 不再由账号密码登录接口返回，保留给其他流程使用。

#### 12.6.7 审计事件类型

| 事件类型 | 触发 | 落库 |
| --- | --- | --- |
| `LOGIN_SUCCESS`（既有复用） | 签发成功 | tenant_event：accountId、username、IP 摘要、trace_id |
| `LOGIN_FAILURE`（既有复用） | 密码错误/锁定命中/状态拒绝/凭据缺失 | 同上 + detail（`DISABLED`/`PENDING_ACTIVATION`/`NO_CREDENTIAL`/`LOCKED`/`INVALID`） |
| `LOGIN_POLICY_CHANGE`（新增） | 租户登录策略变更 | platform_event：accountId=操作者 ID、subject=操作者名称，detail（`tenantId`、`localLoginEnabled`、`previousVersion`） |

均不落密码、令牌与候选租户列表。

### 12.7 令牌契约（claims）

| 声明 | 值 | 必填 |
| --- | --- | --- |
| `iss` | `snail.iam.token.issuer-uri` | 是 |
| `sub` | 账号 ID（字符串） | 是 |
| `aud` | `snail.iam.token.audience` | 是 |
| `principal_type` | `user` | 是 |
| `uid` | 账号 ID | 是 |
| `display_name` | 账号显示名 | 是 |
| `tenant_id` / `legal_entity_id` | 主租户 / 默认法人 | 是 |
| `authorized_tenant_ids` | 多租户账号清单（无则省略） | 否 |
| `permissions` | 组装权限码数组；受限令牌为 `[]` | 是 |
| `force_password_change` | `true` 仅受限令牌携带 | 否 |
| `iat`/`nbf`/`exp` | 正常令牌 `exp = iat + access-ttl-seconds`（默认 900 秒/≤15m）；受限令牌 300s | 是 |
| `jti` | UUID（本版仅溯源用，无黑名单语义） | 是 |
| header `kid` | `platform-{key_version}` | 是 |

契约与 `PlatformPrincipalConverter`/`SnailJwtClaimContractValidator` 严格对齐，业务接口零适配。

`legal_entity_id` 必须为正整数：全新环境由 HRM 启动种子创建默认法人组织（`LEGAL_ENTITY`），
IAM 启动种子将其写入 `iam_tenant.default_legal_entity_id`（`snail.iam.bootstrap.default-legal-entity-id`，默认 1），
确保开箱超管登录后签发的令牌可通过声明契约校验；均缺失时登录拒绝签发，不允许退化签发 0 值。

**启动期系统自带主档初始化**（`snail.iam.bootstrap.*`，默认开启，全部按编码幂等补缺、不覆盖既有数据）：

1. `HrmBootstrapSeeder`（`HIGHEST_PRECEDENCE + 90`）：补默认法人组织（`snail.hrm.bootstrap.*`）。
2. `IamBootstrapSeeder`（`HIGHEST_PRECEDENCE + 100`）：补默认租户 `default`、超级管理员角色 `PLATFORM_ADMIN`、
   `admin` 账号与真实信封加密的初始密码凭据、账号-角色绑定，并把全部已注册启用权限码差集补授给超管角色；
   初始密码由 `snail.iam.bootstrap.admin-password` 配置（本地 yml 与代码兜底一致，生产必须经环境变量覆盖），
   首登受 `snail.iam.password.force-change-on-first-login` 控制强制改密。
3. `IamMenuBootstrapSeeder`（`HIGHEST_PRECEDENCE + 110`）：扫描 classpath 上所有已部署模块的
   `menu/menu-manifest.yml`，先注册清单引用的权限码，再按 code 创建/比对更新菜单树，
   最后把清单菜单按并集授权给 `PLATFORM_ADMIN`；菜单清单随模块插拔，
   可用 `snail.iam.bootstrap.menu-modules` 限定生效模块，`menu-enabled` / `menu-grant-admin-role` 控制开关。

以上写入均在 `SystemIdentityManager` 打开的受控系统主体作用域内执行；未配置系统主体时跳过并告警。
种子失败直接抛出，阻止应用以不可登录/无菜单状态静默启动。

令牌吊销不以 `jti` 黑名单实现：IAM 以 `(tenantId, accountId)` 记录 `revokedBefore`（`AccountTokenRevocationStore`，优先 Redis，无 Redis 时降级本机内存），校验时签发时间 `iat` 不晚于该时刻的令牌视为已吊销。账号停用/锁定/待激活、角色或权限变更、登出及强制下线均会写入该吊销标记。

### 12.8 配置设计（`application.yml` 增量）

```yaml
snail:
  iam:
    token:
      enabled: true
      issuer-uri: http://127.0.0.1:8080     # 生产为 HTTPS 对外地址，沿用 requireHttps 校验
      audience: snail-platform
      access-ttl-seconds: 900
      restricted-access-ttl-seconds: 300     # 强改密受限令牌
      private-key: ""                        # 可选 PEM；空则自动生成落库
      key-rotation-grace-seconds: 86400
  security:
    issuers:
      platform:                              # 新增自签 issuer
        issuer-uri: http://127.0.0.1:8080
        jwk-set-uri: http://127.0.0.1:8080/.well-known/jwks
        audiences: [snail-platform]
        algorithms: [RS256]
    permit-paths:
      - /api/v1/iam/auth/login
      - /api/v1/iam/auth/login-methods
      - /.well-known/jwks
```

工程约束：生产多实例必须注入同一 PEM 或共享同一库行；`private-key` 经环境变量注入不落配置文件；启动检测多行 ACTIVE 输出 WARN。

### 12.9 实施步骤与验收

#### 12.9.1 实施步骤

| 步 | 内容 | 完成标志 |
| --- | --- | --- |
| 1 | V5 迁移 + `TokenKeyPo`/Mapper + 租户列映射 + 白名单 | 真实 MySQL 8.4 迁移通过 |
| 2 | `PlatformTokenIssuer` + `TokenKeyStore` + `JwksController` | 密钥生成/轮换/宽限期单测通过 |
| 3 | `PasswordLoginService`（消歧 + 状态机）+ `/login` + `/login-methods` | 状态机全分支单测通过 |
| 4 | `TenantLoginPolicyController` + 策略服务 + 审计 | 开关变更生效并落审计 |
| 5 | 错误码/i18n、`IamProperties.token`、`application.yml` 接入 | 双 issuer 装配启动成功 |
| 6 | 端到端验收 + 文档回写（演示数据说明、README 启动顺序） | §12.9.2 全项通过 |

#### 12.9.2 验收清单（真实 MySQL 8.4 + 本地端到端）

1. `admin` 账密登录 → 令牌通过契约校验 → `/auth/me` 返回主体与权限目录；
2. 令牌访问 HRM/IAM 业务接口，`@RequiresPermission` 与数据权限行为正确；
3. 错误密码连续 5 次触发锁定 → 锁定期返回 401 `iam.credential.invalid`（防枚举，停用/待激活/锁定/无凭据响应一致）→ 管理员解锁恢复；
4. 强改密账号获受限令牌 → 改密接口可用 → 重新登录获全量令牌；
5. `local_login_enabled=0`：`/login` 403、`login-methods` 不含 `PASSWORD`；重新开启恢复；
6. 租户消歧：单候选直登；跨租户重名返回 409 后携 `tenantCode` 重试成功；
7. 密钥轮换：旧令牌宽限期内可验签，新令牌携新 kid；
8. JWT 异常：过期/篡改签名/未知 kid/错误 aud 全部 401；
9. 回归：既有 OIDC 链路（`login-url` → `callback`）不受 issuers 配置变更影响；
10. 安全：日志/审计/JWKS 响应不含私钥与密码；登录失败响应不区分账号是否存在。
11. 登录限流：同一 IP+用户名 60 秒内超过 20 次、或同一 IP 超过 100 次返回 401 `iam.credential.invalid`；成功登录后清除 IP+用户名计数（IP 总计数保留）。

#### 12.9.3 单元与集成测试范围

- 单测：状态机全分支（含伪校验耗时等价）、消歧三态、限流窗口与重置、权限组装上限、密钥生成/轮换/宽限期输出、受限令牌 TTL、乐观锁冲突；
- 集成：V5 迁移、并发登录失败计数一致性（FOR UPDATE）、双 ACTIVE 收敛、信封加密私钥落库可解密、租户开关变更即时生效。

## 13 菜单管理与通用操作日志详细设计

> 本节为原《菜单管理与操作日志-详细设计》V0.2 的并入稿，已按当前实现修正菜单校验、Sink 写入范围、方法名与前端现状；与 §1–§10 不一致处以本节及代码为准。

### 13.1 建设目标与代码基线

**目标**：补齐两项缺失能力——

1. **菜单管理**：菜单树配置（目录/页面/按钮三级）、角色-菜单授权、当前用户菜单树下发，支撑前端动态路由与按权限渲染菜单；
2. **通用操作日志**：框架级 `@OperationLog` 注解 + AOP 切面，各模块写接口声明即自动留痕（操作人、动作、目标、参数掩码摘要、结果、耗时），统一写入 `iam_audit_log`（`event_type=OPERATION`），查询复用既有审计接口。

**不在本设计内**：登录日志由 §12 与既有 OIDC 审计负责（`LOGIN_SUCCESS`/`LOGIN_FAILURE` 落 `iam_audit_log`）；菜单配置、角色菜单授权与审计查询页面当前尚未落地，前端已有登录/改密/账号/角色/组织/员工等基础页，本设计只定义消费约定 §13.6.5。

**代码基线**（本次全部新建/修改的文件）：

| 分层 | 位置 | 动作 | 内容 |
| --- | --- | --- | --- |
| framework | `framework-web` `web/operationlog/OperationLog.java` | 新建 | 操作日志注解 |
| framework | `framework-web` `web/operationlog/OperationLogAspect.java` | 新建 | AOP 环绕切面 |
| framework | `framework-web` `web/operationlog/OperationLogRecord.java` | 新建 | 日志记录载体 |
| framework | `framework-web` `web/operationlog/OperationLogSink.java` | 新建 | 落库 SPI 接口 |
| framework | `framework-web` `web/operationlog/OperationLogProperties.java` | 新建 | `snail.operation-log.*` 配置 |
| framework | `framework-web` `web/operationlog/WebOperationLogAutoConfiguration.java` | 新建 | 装配（`@ConditionalOnProperty`） |
| framework | `framework-web` `META-INF/spring/...AutoConfiguration.imports` | 修改 | 注册自动装配 |
| api | `iam-api` `api/dto/menu/MenuCreateRequest.java` | 新建 | 菜单创建 DTO |
| api | `iam-api` `api/dto/menu/MenuUpdateRequest.java` | 新建 | 菜单更新 DTO |
| api | `iam-api` `api/dto/menu/MenuView.java` | 新建 | 菜单视图 DTO |
| api | `iam-api` `api/dto/menu/MenuTreeNode.java` | 新建 | 菜单树节点 DTO |
| api | `iam-api` `api/dto/menu/RoleMenusRequest.java` | 新建 | 角色-菜单授权 DTO |
| api | `iam-api` `api/error/IamErrorCode.java` | 修改 | 新增 4 个菜单错误码（§13.6.4） |
| core | `iam-core` `application/menu/MenuApplicationService.java` | 新建 | 菜单用例编排（CRUD/组树/授权） |
| core | `iam-core` `infrastructure/persistence/po/menu/MenuPo.java` + `MenuRolePo.java` + Mapper + XML | 新建 | 菜单与角色-菜单持久化 |
| core | `iam-core` `infrastructure/web/menu/MenuController.java` | 新建 | 菜单管理/我的菜单端点 |
| core | `iam-core` `infrastructure/web/permission/RoleController.java` | 修改 | 新增 `PUT /roles/{id}/menus` |
| core | `iam-core` `application/audit/IamOperationLogSink.java` | 新建 | 操作日志默认 Sink，写 `iam_audit_log` |
| core | `iam-core` `infrastructure/web/audit/AuditController.java` | 修改 | list 增 `subjectKeyword` 可选参数 |
| starter | `iam-starter` `db/migration/snail_platform_iam/V6__menu_operation_log.sql` | 新建 | `iam_menu` + `iam_role_menu`（§13.3） |
| starter | `iam-starter` `i18n/iam/messages*.properties` | 修改 | 新错误码三语文案 |
| app | `snail-platform-app` `application.yml` | 修改 | `snail.operation-log.*`、platform-tables 白名单增 `iam_menu`（§13.8） |
| scripts | `seed_demo_data.py` | 修改 | 增 4 个菜单权限码注册授权 + 演示菜单树 |

依赖新增：无（AOP 依赖 `spring-context`（aspectjweaver 由 `spring-boot-starter-aops` 既有依赖链提供，随 BOM 管理，无版本新增））。

### 13.2 建设内容清单

| 编号 | 内容 | 完成标志 |
| --- | --- | --- |
| M1 | V6 迁移：`iam_menu`（平台级）+ `iam_role_menu`（租户级） | 真实 MySQL 8.4 迁移通过 |
| M2 | 菜单管理端点：树查询/创建/更新/删除（软删，子节点守卫，环校验） | §13.9.2 验收 1~5 通过 |
| M3 | 角色-菜单授权 `PUT /roles/{id}/menus`（全量替换 + 乐观锁） | 授权即时影响 `/menus/my` |
| M4 | 我的菜单树 `GET /api/v1/iam/menus/my`（权限过滤 + 主干上溯） | 无权限菜单不下发 |
| M5 | 菜单写操作审计 `MENU_CHANGE` / `ROLE_MENU_CHANGE` | 审计落库字段正确 |
| M6 | 种子增量：4 权限码 + 演示菜单树（4 目录 + 页面/按钮节点） | 种子脚本幂等重跑通过 |
| O1 | `@OperationLog` 注解 + AOP 切面（参数掩码、异常透传、失败降级） | 单测覆盖成功/异常/掩码/降级 |
| O2 | `OperationLogSink` SPI + IAM 默认实现写 `iam_audit_log`（`OPERATION`） | 落库字段正确 |
| O3 | 操作日志查询：既有 `GET /api/v1/iam/audit-logs?eventType=OPERATION` + `subjectKeyword` | 查询命中 |
| O4 | 配置 `snail.operation-log.*` 与三语 i18n | 配置开关生效、文案齐备 |

### 13.3 数据模型设计（V6 迁移）

#### 13.3.1 DDL

```sql
-- 菜单主档：平台级配置，全租户共享，退出租户拦截器（进 platform-tables 白名单）
CREATE TABLE iam_menu (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    code VARCHAR(64) NOT NULL COMMENT '菜单编码，平台内唯一，创建后不可变',
    parent_id BIGINT NULL COMMENT '父菜单 ID；根节点为 NULL',
    name VARCHAR(128) NOT NULL COMMENT '菜单显示名',
    menu_type VARCHAR(16) NOT NULL COMMENT '类型：DIRECTORY 目录/MENU 页面/BUTTON 按钮',
    path VARCHAR(255) NULL COMMENT '前端路由路径；DIRECTORY/MENU 必填，BUTTON 为空',
    component VARCHAR(255) NULL COMMENT '前端组件标识；MENU 必填，其余为空',
    icon VARCHAR(64) NULL COMMENT '图标标识，可空',
    permission_code VARCHAR(128) NULL COMMENT '绑定的权限码；DIRECTORY 为空，MENU/BUTTON 必填',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '同级排序号，升序',
    visible TINYINT NOT NULL DEFAULT 1 COMMENT '是否在菜单栏可见：1 是/0 隐藏路由',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    creator_id BIGINT NOT NULL COMMENT '创建人账号 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人账号 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_menu_code (code),
    KEY idx_menu_parent (parent_id, sort_order),
    CONSTRAINT chk_menu_type CHECK (menu_type IN ('DIRECTORY', 'MENU', 'BUTTON')),
    CONSTRAINT chk_menu_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_menu_visible CHECK (visible IN (0, 1)),
    CONSTRAINT chk_menu_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_menu_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 菜单主档（平台级）';

-- 角色-菜单授权：租户级，随角色存在
CREATE TABLE iam_role_menu (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    role_id BIGINT NOT NULL COMMENT '角色 ID（iam_role）',
    menu_id BIGINT NOT NULL COMMENT '菜单 ID（iam_menu）',
    granter_id BIGINT NOT NULL COMMENT '授权人账号 ID',
    grant_time DATETIME(3) NOT NULL COMMENT '授权时间，UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_menu (tenant_id, role_id, menu_id),
    KEY idx_role_menu_menu (tenant_id, menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 角色-菜单授权';
```

#### 13.3.2 服务层不变量（数据库无法单独保证）

1. **环校验**：变更 `parent_id` 时沿新祖先链上溯校验不含自身，`iam_menu` 不做外键但应用层保证无环；
2. **删除守卫**：存在未删除子节点或被任何 `iam_role_menu` 引用时拒绝逻辑删除；
3. **类型-字段联动**：`DIRECTORY` 必有 `path` 且无 `permission_code`/`component`；`MENU` 必有 `path`/`component`/`permission_code`；`BUTTON` 必有 `permission_code` 且无 `path`/`component`；`MENU`/`BUTTON` 的 `permission_code` 均须已在 `iam_permission` 注册；
4. **code 不可变**：更新接口不接受 `code` 变更；
5. **授权全量替换**：`PUT /roles/{id}/menus` 与既有角色-权限授权同模式——校验角色存在且 ENABLED、menu_id 全部存在且 ENABLED、乐观锁版本一致后事务内全删全插。

### 13.4 流程设计

#### 13.4.1 菜单树组装（管理端 `GET /menus/tree`）

全量拉取未删除菜单 → 按 `parent_id` 组树 → 同级按 `sort_order` 升序 → 返回完整树（含 DISABLED，管理端可见全貌）。

#### 13.4.2 我的菜单树组装（`GET /menus/my`，authenticated-self）

1. 取当前主体 `permissions`（`IamPermissionAssembler` 既有产物，≤200 码）；
2. 拉取 `status=ENABLED` 的未删除菜单全集；
3. **叶子过滤**：`MENU`/`BUTTON` 仅保留 `permission_code ∈ permissions` 的节点；`DIRECTORY` 不独立判定；
4. **主干上溯**：保留节点的祖先链一并保留；仅允许目录或权限已授予的主体节点进入主干，未授权 `MENU`/`BUTTON` 祖先不进入结果，目录仅在存在可见子孙时出现；
5. **组树排序**：按 `sort_order` 组树；`visible=0` 的节点保留下发（前端注册路由但不渲染菜单项）；
6. 无任何可见叶子时返回空数组，不报错。

#### 13.4.3 操作日志切面执行流程（`OperationLogAspect`）

```
@Around("@annotation(operationLog)")
1. 前置采集：操作人（SecurityContextFacade，缺失记 "unknown"）、租户（TenantContext，平台级动作为空）、
   traceId（MDC 既有 trace 键）、起始时间
2. proceed → 捕获返回值或异常（异常透传不吞，业务行为不受切面影响）
3. 组装 OperationLogRecord：
   module/action/targetType ← 注解属性；targetId ← 注解 targetSpEL（求值失败置空）；
   args ← 参数 JSON 序列化，掩码规则：默认掩码字段名集合（password/secret/token/credential/oldPassword/newPassword）
   + 注解 mask 增量；detail 截断至 snail.operation-log.max-detail-length（默认 2000）
4. sink.publish(record)：try-catch 包裹，失败仅 WARN 日志降级，不阻断业务响应
5. 正常返回业务结果
```

**Sink SPI 契约**：framework 只定义 `OperationLogSink` 接口与切面，不建表不写库；IAM 提供 `IamOperationLogSink`（`@Component`），存在 IAM 租户上下文时经 `IamAuditWriter.writeTenantEvent`、否则经 `writePlatformEvent` 写 `event_type=OPERATION`，`result=SUCCESS/FAILURE`，`detail={module,action,targetType,targetId,args,elapsedMs,failureHint,traceId}`（失败时 `failureHint` 为异常简单类名，不记录异常消息/堆栈）。其他模块零改动即被覆盖——切面扫全工程 Bean，只有标注了 `@OperationLog` 的方法才记录。

### 13.5 类设计

| 类 | 关键方法 | 说明 |
| --- | --- | --- |
| `OperationLog` | 注解属性：`module`、`action`、`targetType`、`targetSpEL`、`mask[]` | 方法级注解，`@Target(METHOD)` |
| `OperationLogAspect` | `Object around(ProceedingJoinPoint, OperationLog)` | 环绕通知；`@ConditionalOnProperty(snail.operation-log.enabled)` |
| `OperationLogRecord` | record：module/action/targetType/targetId/args/operatorAccountId/operatorName/tenantId/result/elapsedMs/traceId | 不可变载体 |
| `OperationLogSink` | `void publish(OperationLogRecord record)` | SPI；无实现时切面跳过落库仅 DEBUG |
| `WebOperationLogAutoConfiguration` | 装配切面 Bean | `@ConditionalOnProperty(snail.operation-log.enabled, havingValue=true, matchIfMissing=true)` |
| `MenuApplicationService` | `tree()` / `myTree(permissions)` / `create(req)` / `update(id, req)` / `delete(id, version)` / `grantRoleMenus(roleId, req)` | 菜单用例编排；环校验/守卫/审计在此层 |
| `IamOperationLogSink` | `publish(record)` | 经 `IamAuditWriter` 落 `iam_audit_log` |

### 13.6 接口设计

#### 13.6.1 菜单管理端点（`iam:menu:*`）

| 端点 | 权限 | 说明 |
| --- | --- | --- |
| `GET /api/v1/iam/menus/tree` | `iam:menu:view` | 管理端全量树（含 DISABLED） |
| `POST /api/v1/iam/menus` | `iam:menu:create` | 创建；body：`{code, parentId?, name, menuType, path?, component?, icon?, permissionCode?, sortOrder, visible}` |
| `PATCH /api/v1/iam/menus/{id}` | `iam:menu:update` | 更新；body：`{name?, parentId?, path?, component?, icon?, permissionCode?, sortOrder?, visible?, status?, version}`（code 不可变） |
| `DELETE /api/v1/iam/menus/{id}?version=` | `iam:menu:delete` | 逻辑删除；有子节点/被授权引用返回 `iam.menu.has-children` |
| `GET /api/v1/iam/menus/my` | authenticated-self | 当前用户菜单树（§13.4.2），无权限码要求 |
| `PUT /api/v1/iam/roles/{id}/menus` | `iam:grant:manage` | 角色菜单全量替换；body：`{version, menuIds[]}`（复用 `RolePermissionsRequest` 同构模式） |

**MenuTreeNode 字段**：`{id, code, parentId, name, menuType, path, component, icon, permissionCode, sortOrder, visible, status, version, children[]}`。

#### 13.6.2 操作日志查询（复用既有端点）

`GET /api/v1/iam/audit-logs`（`iam:audit:view`）查询参数：`eventType`、`accountId`、`from`、`to`、`subjectKeyword`、`scope`（`tenant`/`platform`，默认 `tenant`）、`page`、`size`。实现语义：

- `subjectKeyword`：对 `iam_audit_log.subject` 做 `LIKE` 模糊匹配。`OPERATION` 事件的 `subject` 为操作人姓名（`operatorName`），`module`/`action` 只记录在 `detail` JSON 中，不能按模块名或动作关键字匹配；如需按模块/动作过滤，应新增查询参数或调整落库字段；
- `scope=platform`：查询 `tenant_id IS NULL` 的平台级事件，必须显式指定 `eventType`（缺失或非法返回参数错误）；`scope=tenant`：查询当前租户事件（`tenant_id = 当前租户`）；
- 菜单事件范围：`MENU_CHANGE` 为平台级事件（`tenant_id IS NULL`），需 `scope=platform&eventType=MENU_CHANGE` 查询；`ROLE_MENU_CHANGE` 为租户级事件，默认 `scope=tenant` 即可查询。

#### 13.6.3 业务模块接入方式（零框架改动）

```java
// 示例：HRM 当前尚无 @OperationLog 标注，下述为后续接入写法
@OperationLog(module = "hrm", action = "org:create", targetType = "Organization")
@RequiresPermission("hrm:org:create")
@PostMapping
public ApiResponse<OrgView> create(@Valid @RequestBody OrgCreateRequest request) { ... }
```

#### 13.6.4 错误码与 i18n（三语同步）

| 枚举 | code | HTTP | i18n key |
| --- | --- | --- | --- |
| `MENU_NOT_FOUND` | `iam.menu.not-found` | 404 | `iam.menu.not-found` |
| `MENU_CODE_DUPLICATE` | `iam.menu.code-duplicate` | 409 | `iam.menu.code-duplicate` |
| `MENU_HAS_CHILDREN` | `iam.menu.has-children` | 409 | `iam.menu.has-children` |
| `MENU_CYCLIC_PARENT` | `iam.menu.cyclic-parent` | 409 | `iam.menu.cyclic-parent` |

#### 13.6.5 前端消费契约（前端工程就绪后对接）

1. 登录成功 → `GET /api/v1/iam/menus/my` → 按 `menuType=MENU` 的 `path`/`component` 动态注册路由，`DIRECTORY` 生成导航分组，`visible=0` 只注册路由不渲染菜单项；
2. 管理端页面（菜单树 CRUD、角色授权）在 `platform-frontend-admin` 身份权限域内排期，本设计不含页面实现。

#### 13.6.6 审计事件类型

| 事件 | 写入点 | detail 摘要 |
| --- | --- | --- |
| `MENU_CHANGE` | 菜单创建/更新/删除 | `{op, menuId, code, menuType}` |
| `ROLE_MENU_CHANGE` | 角色-菜单授权替换 | `{roleId, grantedCount, revokedCount}` |
| `OPERATION` | `@OperationLog` 切面 | `{module, action, targetType, targetId, args, elapsedMs, failureHint, traceId}`；成功/失败均写入 |

### 13.7 配置设计（`application.yml` 增量）

```yaml
snail:
  operation-log:
    enabled: true                # 总开关，关闭时切面不装配
    max-detail-length: 2000      # args/detail 序列化截断上限
  data:
    tenant:
      platform-tables:           # 增量：菜单主档为平台级表
        - iam_menu               # （iam_role_menu 为租户级，不入白名单）
```

### 13.8 种子数据增量

1. 权限码注册并授予 `PLATFORM_ADMIN`：`iam:menu:view` / `iam:menu:create` / `iam:menu:update` / `iam:menu:delete`（均符合三段正则，无连字符）；
2. 演示菜单树（幂等 upsert）：
   - `workbench` 工作台（DIRECTORY）→ `workbench.home` 首页（MENU，`/home`）；
   - `hrm` 组织人事（DIRECTORY）→ `hrm.org` 组织管理（MENU，绑定 `hrm:org:view`）→ `hrm.org.create` 新增组织按钮（BUTTON，绑定 `hrm:org:create`）；`hrm.employee` 员工管理、`hrm.change` 异动管理（MENU）；
   - `iam` 身份权限（DIRECTORY）→ `iam.account` 账号管理、`iam.role` 角色管理、`iam.audit` 审计日志（MENU，绑定既有权限码）；
   - `system` 系统管理（DIRECTORY）→ `system.menu` 菜单管理（MENU，绑定 `iam:menu:view`）；
3. `PLATFORM_ADMIN` 角色全量绑定演示菜单，`HR_MANAGER` 绑定组织人事子树——演示账号登录前端即可见差异菜单。

### 13.9 实施步骤与验收

#### 13.9.1 实施步骤

1. V6 迁移 + PO/Mapper + platform-tables 白名单；
2. `MenuApplicationService`（树组装/环校验/守卫/审计）+ 菜单端点 + 角色菜单授权端点；
3. framework-web `operationlog` 包（注解/切面/SPI/配置/装配）+ IAM 默认 Sink；
4. `AuditController` 增 `subjectKeyword`；i18n 三语；错误码；
5. 种子脚本增量（权限码 + 演示菜单树）；IAM 写接口补 `@OperationLog` 作为首个接入示范；
6. 真实 MySQL 8.4 端到端验收。

#### 13.9.2 验收清单（真实 MySQL 8.4 + 本地端到端）

1. V6 迁移在空库与既有库（V5 基线）均执行成功；
2. 创建目录→页面→按钮三级菜单，`GET /menus/tree` 结构与排序正确；
3. `code` 重复创建返回 `iam.menu.code-duplicate`；父节点改成自己的子孙返回 `iam.menu.cyclic-parent`；删除有子节点菜单返回 `iam.menu.has-children`；
4. admin 调 `PUT /roles/4/menus` 只授组织人事子树，`EMP1001`（HR_MANAGER）登录 `GET /menus/my` 仅见组织人事子树，且不持有身份权限域节点；
5. 未注册权限码的 BUTTON 创建被拒；绑定已注册权限码成功；
6. 菜单创建/更新/删除与角色授权均落 `MENU_CHANGE`/`ROLE_MENU_CHANGE` 审计；
7. 以已标注的 `PasswordController.change` 为例改密，`audit-logs?eventType=OPERATION` 可查到记录，`args` 中新旧密码均为掩码（`***`）；
8. `snail.operation-log.enabled=false` 重启后切面不装配，业务接口正常；
9. Sink 人为抛异常时业务接口仍正常返回（降级验证）；
10. 种子脚本重复执行幂等，`PLATFORM_ADMIN`/`HR_MANAGER` 菜单绑定符合 §13.8 预期。

#### 13.9.3 单元与集成测试范围

- `MenuApplicationService`：环校验、类型-字段联动校验、主干上溯组树、授权全量替换；
- `OperationLogAspect`：成功/异常透传、参数掩码、SpEL 求值失败容错、Sink 异常降级、配置开关；
- 集成：真实 MySQL 上 V6 迁移 + `/menus/my` 权限过滤端到端。

## 14 结论与评审入口

### 14.1 设计结论

IAM 以 25 张表为数据基座，补齐 `framework-security` 冻结契约的可信签发方与权限规则源：P0 覆盖账号、凭据与强制改密、登录与令牌（PKCE 服务端会话、账号密码登录与 JWKS、登录限流与防枚举、账号级令牌吊销）、功能权限与数据权限（含组织快照与部门类数据范围）、SSO 基础、菜单与操作日志及审计（含平台级动作审计）；P1 覆盖 HRM 员工类事件联动、第三方联邦登录、实例级权限与身份治理；P2 覆盖外部生态与授权引擎演进。表结构、字段约束、功能时序、接口权限语义（授权类/自助类）、事件目录与验收基线均已明确，密码托管已拍板方案 A。真实环境验收的前置条件：完成 V1–V6 真实 MySQL 8.4 全量迁移与约束验证，并确认 R1（版本基线）与 R4/R5（上限与登录入口形态）。

### 14.2 文档状态与下一步

文档状态为 V0.4 设计整合稿（P0 业务代码与 V1–V6 迁移已落地，账号密码登录、菜单管理、通用操作日志详细设计已分别并入 §12、§13；真实环境验收待执行）。下一步：① 在真实 MySQL 8.4 上完成 `V1–V6` 全量迁移、约束与并发验收；② 完成真实 Keycloak/JWKS 端到端验收（OIDC 登录/回调/声明契约、SLO、账号密码登录与令牌吊销）；③ 落地 Keycloak 配置即代码与管理端基础页面；④ 按 §10.3 验收清单逐项执行真实环境验收并回写结论。
