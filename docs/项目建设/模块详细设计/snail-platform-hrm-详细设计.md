# snail-platform-hrm 组织人事系统详细设计

| 项目 | 内容 |
| --- | --- |
| 文档名称 | snail-platform-hrm 组织人事系统详细设计 |
| 文档版本 | V0.3 |
| 文档状态 | 详细设计（P0 代码已落地，真实环境验收待执行） |
| 适用模块 | `snail-platform-hrm` |
| 目标数据库 | MySQL 8.4，Schema `snail_platform_hrm` |
| 编写日期 | 2026-12-25 |
| 编制 | ERP 架构设计组 |

> 状态说明：本文是 HRM P0 的设计与实现基线。当前仓库已完成 P0 业务代码、DTO/事件/错误码契约、V1/V2 迁移脚本、`snail-hrm-app`/`snail-full-app`/`snail-platform-app` 装配配置及 H2/MockMvc 自动化测试；真实 MySQL 8.4、真实 Keycloak/JWKS、MQ 中继、并发压测与 BFF/前端验收尚未执行，相关结论仍以真实环境验证为准。

## 修订记录

| 版本 | 日期 | 修订内容 | 状态 |
| --- | --- | --- | --- |
| V0.1 | 2026-12-25 | 形成 HRM P0 详细设计初稿：范围、总体架构、领域模型、数据模型与完整 DDL、核心流程、API、事件、安全、实施与验收 | 待评审 |
| V0.2 | 2026-12-25 | 对照实际代码同步实现基线：方案 A 名称落库、组织类型不可改、下属接口权限、三套装配配置与迁移状态、密钥轮换现状及待验收项 | 已同步实现 |
| V0.3 | 2026-12-28 | 整合通用操作日志接入设计（§7.8）：明确 `@OperationLog` + IAM Sink 留痕、脱敏/降级/权限边界与当前未标注现状；同步 §1.3、§9.1、§9.4 | 设计整合稿 |

## 1 概述

### 1.1 编制目的

`snail-platform-framework` 已提供基础建设，`snail-platform-hrm` 的 P0 业务代码、迁移与自动化测试已落地。本文回答四个问题：

1. HRM 第一阶段到底建设什么、不建设什么；
2. 组织、岗位、员工、雇佣、任职和人事异动如何建模，表如何落库；
3. 对外提供哪些接口、权限和事件，如何与 IAM、BFF、前端及其他业务系统划清边界；
4. 如何验证设计，以及哪些业务事项仍需在编码前确认。

### 1.2 设计依据

| 编号 | 依据 | 本文使用的内容 |
| --- | --- | --- |
| S1 | `docs/项目建设/系统划分与服务建设方案.docx` | HRM 业务定位、建设顺序、多语言名称要求、组织变更事件供 IAM 及其他系统订阅 |
| S2 | `docs/项目建设/项目结构与模块设计方案.docx` | 模块划分、Maven 结构、装配方式与依赖方向 |
| S3 | `docs/项目建设/模块详细设计/snail-platform-framework-详细设计.docx` | 框架详细设计的文档结构、质量约束与术语 |
| S4 | 仓库根 `README.md` | 模块状态、路线图、模块间边界、文档先行的工程约束 |
| S5 | 框架 `data`、`security`、`event`、`i18n`、`core`、`web` 模块 README 及源码 | 数据源、迁移、租户、审计、权限、Outbox、国际化、错误码等已实现约束 |
| S6 | HRM 模块现状源码 | 已落地的 `api`、`core`、`starter` 代码、迁移、配置与测试 |
| S7 | 开源 HRM 产品公开源码（2026-12-25 查阅） | 有效期版本、员工与工作信息分离、异动留痕等设计参考，不作为可直接复制代码的依据 |

开源参考及取舍：

| 项目 | 已核实的做法 | 本设计的取舍 |
| --- | --- | --- |
| [Odoo HR](https://github.com/odoo/odoo/blob/20.0/addons/hr/models/hr_version.py) | `hr.version` 按生效日期保存员工个人、工作和合同信息；`hr.employee` 表示员工主体；部门使用 `parent_path` 辅助子树查询；岗位与部门分离，并校验同公司同部门岗位名称唯一性 | 采用“员工主体与带有效期的任职分开”、任职按半开区间保存；不照搬员工对象继承和员工内嵌汇报经理；Odoo 的有效期模型可作为 P1 组织版本、未来生效调动的参考 |
| [Frappe HR](https://github.com/frappe/hrms) | 调动、晋升、离职为带审批状态的事务单据，明细按字段记录变更前后值，提交后更新员工主档 | 采用“独立异动流水 + 变更前后结果”的留痕思想；P0 仅即时生效，不引入审批；不采用用字符串承载任意字段的通用 EAV 明细，以免失去类型和约束 |
| [Horilla HR](https://github.com/Horilla/Horilla) | `Employee` 存个人基本信息，`EmployeeWorkInformation` 一对一保存部门、岗位、汇报经理、公司、入职日期等工作信息，并借助历史模型留痕 | 采用自然人主数据与工作关系分离；不采用“保存员工时自动建登录账号并同步账号状态”的做法，账号归 IAM；不采用只记录“何时被编辑”的历史代替“何时生效”的异动 |
| [OrangeHRM](https://github.com/orangehrm/orangehrm) | 成熟的 PHP/MySQL 一体化 HR 套件，包含员工、岗位、汇报关系等模块，历史库表命名兼容旧版本 | 只作为业务流程覆盖面的参照；其语言栈、单体现有表结构不作为本项目建表模板 |

> 开源产品仅用于设计调研。参考其数据建模思路不等于可以复制其源码；若后续需要引用代码片段，必须先做许可证兼容性审查。以上项目版本持续演进，实际实现时应以对应提交的源码和官方文档复核。

### 1.3 范围与边界

**P0 建设范围：**

- 组织主数据：集团、法人、公司、工厂、部门的树形维护、启停用和查询。
- 岗位主数据：岗位归属组织、启停用和查询。
- 员工档案：自然人员工主数据、敏感资料（受权限控制）、工号管理和档案查询。
- 雇佣与任职：按法人建立雇佣关系；建立有有效期的主任职、组织、岗位、直接汇报经理；查询今日在岗和历史某日组织/任职。
- 人事异动：入职、转正、调动（同法人/跨法人）、离职、再次入职；成功异动写入不可篡改的流水。
- 对外契约：REST 管理接口、权限点、稳定错误码、领域事件、静态文案国际化。
- 质量保障：MySQL 8.4 真实迁移与约束测试、事务/幂等/并发测试、敏感数据保护验证。
- 审计留痕：异动流水与主数据审计列；写操作按 §7.8 接入 `framework-web` 通用 `@OperationLog`（框架与 IAM Sink 已具备，HRM 标注待补），操作日志集中落 IAM `iam_audit_log`，不新建 HRM 日志表。

**P1 及以后：**

- 异动审批、未来生效日、定时生效、撤销/冲正、批量导入与批量调动；
- 组织与岗位的历史生效版本、组织更名追溯、组织架构图；
- 兼任/多主任职的开放、试用期延长、合同续签、返聘、借调等更多异动类型；
- 成本中心、利润中心、编制、人力预算；报表中心、导出、数据看板；
- 与薪酬、考勤、招聘、培训、绩效等专业系统的集成。

**明确不在 HRM P0：** 薪酬核算、考勤排班、招聘、培训、绩效、福利、报销、劳动合同电子签等专业业务；账号、密码、登录、SSO、令牌签发、角色与数据权限配置；审批流程引擎；前端页面与 BFF 编排实现；跨进程消息中间件适配和高可用部署方案。上述内容由对应模块或部署架构承担。

### 1.4 与相邻系统的边界

| 对象 | HRM 的职责 | 相邻系统的职责 | 交互约束 |
| --- | --- | --- | --- |
| IAM | 提供组织、岗位、员工的业务身份与雇佣状态，发布组织/员工事件 | 维护账号、凭据、OIDC/SAML、令牌、角色、权限、数据范围；决定是否为员工开通账号 | HRM **不创建账号、不保存密码、不调用 IAM 登录/授权接口**；P0 模块元数据 `requires: []`。IAM 消费事件或通过管理操作建立“账号—员工”关系，员工离职不自动等于账号立刻删除，由 IAM 处置 |
| 平台 BFF（`snail-erp-bff-admin`） | 提供 HRM 领域 REST API/DTO | 聚合跨域数据、裁剪前端响应、鉴权透传、协议适配 | 前端不直连 HRM 内部实现；BFF 不直连 HRM 数据库 |
| MDM | 不维护物料、客户、供应商等主数据；组织人事编码由 HRM 负责 | 主数据编码、分发与治理 | P0 无直接依赖；员工/组织进入业务单据时以稳定 ID/编码引用，不复制全量档案 |
| 考勤、薪酬等未来模块 | 提供员工、雇佣、任职历史事实 | 承接排班、算薪、合同等专业规则 | 通过契约/事件集成，不跨 Schema 联表，不将薪酬字段塞入 HRM |
| 前端 | 提供管理 API | 负责页面交互、列表、表单、提示、按 locale 展示 | P0 以管理端组织人事工作台为落点；员工自助端不在首期范围 |

### 1.5 代码基线

| 项目 | 现状（已同步实现） |
| --- | --- |
| 父工程、依赖管理 | `snail-platform-hrm` 已纳入 BOM 和业务模块聚合；有 `api`、`core`、`starter` 三个子模块 |
| `hrm-api` | 已提供 DTO、枚举、错误码、事件载荷与 `facade` 包占位；保持纯契约，不依赖 Spring Web 或持久化 |
| `hrm-core` | 已实现应用服务、领域策略、PO/Mapper/XML、加解密、事件发布适配与 Controller；POM 已接入 `framework-data/web/security/i18n/event` 与 validation，含 H2 单元/集成测试 |
| `hrm-starter` | `HrmAutoConfiguration` 已完成组件扫描、配置绑定与 Mapper 定义；保留 `META-INF/snail-module.yml`（`id: snail-platform-hrm`、Schema `snail_platform_hrm`、迁移位置 `classpath:db/migration/snail_platform_hrm`） |
| 数据库迁移 | `V1__create_hrm_tables.sql` 建立 7 张业务表与方案 A 的 `hrm_i18n_name`；`V2__init_hrm_outbox.sql` 建立 `outbox_event`/`outbox_delivery` |
| 装配入口 | `snail-hrm-app`、`snail-full-app`、`snail-platform-app` 的 POM 已引入 `snail-platform-hrm-starter`；三者应用配置均已包含 HRM 的租户过滤、事件模块、国际化 basename 与 `snail.hrm.*`；`snail-hrm-app` 本地默认端口 8082，事件为 `outbox-local` |
| 当前缺口 | 真实 MySQL 8.4 迁移/约束/锁与并发验收、真实 Keycloak/JWKS 认证、MQ 中继、BFF/前端页面尚未完成；加密密钥多版本轮换未实现（单密钥版本，不匹配失败关闭）；通用操作日志切面与 IAM Sink 已落地，HRM 写接口尚未标注 `@OperationLog`（接入约定见 §7.8） |
| 框架能力边界 | 框架提供数据源/迁移/租户/审计、JWT 资源服务器、Outbox、消息文件、Web/异常、观测等内核；真实 MySQL 8.4 与 Keycloak/JWKS 端到端验证、MQ 适配等仍有未完成项，不得在 HRM 设计或验收中假定其已完成 |

### 1.6 关键设计决策

| 编号 | 决策 | 理由 |
| --- | --- | --- |
| D1 | 采用“员工自然人 → 雇佣关系（法人） → 任职（组织/岗位/汇报）”三层模型；任职以半开有效期保存 | 员工可以再次入职、跨法人调动；组织、岗位、汇报关系都会随时间变化，不能只存员工表上的当前值 |
| D2 | 组织、岗位的官方名称支持按语言保存；员工姓名、编码、备注不做多语言翻译 | 静态界面词使用框架消息资源；用户录入的动态名称需要按 Locale 查询；一个人的法定姓名不应翻译成多份“语言姓名” |
| D3 | P0 异动即时生效，不建审批、草稿、定时任务 | 先把主数据、任职和可追溯异动闭环做正确；未来生效、审批和撤销涉及时间轴重排与流程引擎，列入 P1 |
| D4 | 已生效记录不原地覆盖关键历史：调动关闭旧任职并新增任职；离职写结束日期；异动流水只追加 | 历史组织、历史汇报关系可回放；审计可解释“何时由谁生效了什么” |
| D5 | 主数据不做物理删除；业务停用通过状态控制；已停用编码不复用 | 历史任职、异动、外部引用不能悬空；稳定编码避免歧义 |
| D6 | 日期区间统一左闭右开 `[from, to)`；时间戳使用 UTC | 同一日期可无重叠地衔接“旧记录结束、新记录开始”，避免一天内同时属于两段 |
| D7 | 跨模块只通过 API 契约、OpenFeign 同步调用（按需）和 Outbox 事件协作；不自研 Facade/RPC 框架，不跨 Schema、不共享会话事务 | 符合框架模块边界，保证业务数据与事件同库事务，支持日后拆分部署 |
| D8 | P0 默认“一名员工任一日期只有一个有效雇佣、一条主任职”；表结构保留 `is_primary` 和非主任职形态，但公共接口先不开放兼任 | 控制身份、汇报、薪酬口径的复杂度；兼任需要业务先确认人数、汇报和权限规则 |

## 2 建设内容与阶段范围

### 2.1 P0 功能清单

| 能力域 | P0 必须交付 | 验收关注点 |
| --- | --- | --- |
| 组织管理 | 树形新增、详情、修改父级/排序/类型、启停用、按条件查整树或子树 | 编码租户内唯一且创建后不变；不能形成环；存在启用下级、启用岗位或当前任职时不能停用；事件可重放当前快照 |
| 岗位管理 | 新增、详情、分页/按组织列表、修改名称/排序、启停用 | 岗位必须归属启用组织；编码租户内唯一；被有效任职引用时不能停用 |
| 员工档案 | 入职建档、基本资料查询、规范姓名维护、敏感资料查询/维护、工号唯一 | 列表不返回证件号和联系方式等敏感信息；查/改敏感资料需独立权限；再次入职复用原员工 ID 与工号 |
| 雇佣与任职 | 建立、查询和按日期回放雇佣与主任职；维护直接汇报关系 | 同员工有效雇佣不重叠；任职组织必须与岗位归属一致；不能自汇报或形成汇报环；有在岗下属时不能直接关闭其任职 |
| 异动管理 | 入职、转正、同法人调动、跨法人调动、离职、再次入职；异动记录查询 | 业务表、异动流水、Outbox 同事务；幂等；同一员工 P0 同日只允许一次成功异动；旧记录保留 |
| 查询能力 | 某日花名册、某日组织在职人数/人员、员工任职经历、异动历史、试用期到期人员 | 一律用业务日期区间判断历史状态，不用“当前状态”列回放历史 |
| 国际化 | 静态错误/枚举/通知文案资源；组织、岗位可选多语言名称 | 默认 `zh-CN`、支持 `en-US`；动态名称缺译文按默认语言回退；不翻译员工姓名和备注 |
| 契约与集成 | REST API、权限码、错误码、稳定事件 | 权限来自 JWT 且不写死角色名；事件仅承载最少必要字段，不携带证件号、联系方式 |

### 2.2 P0 不交付及原因

| 不交付项 | 原因/后续安排 |
| --- | --- |
| 异动审批、批量生效、撤销、倒签 | P0 只接受即时生效；审批引入审批流与状态机，倒签/撤销会改写期间事实，需专门的需求与技术设计，列 P1 |
| 组织历史版本、组织更名历史 | P0 只对员工任职和雇佣做有效期；组织/岗位主数据的当前名称更新直接生效。需要“某日组织名称/组织类型”时再增加有效期或审计投影 |
| 试用期延长、违纪解除、复职、借调、兼任接口 | 试用期只支持按时或提前转正；离职后再次入职另起雇佣；更多异动类型/兼任由业务排期确认 |
| 工资、社保、公积金、个税、合同签署 | 属薪酬/合同域，不应进入组织人事核心表 |
| 登录账号开通/停用 | 属 IAM；HRM 仅发布员工状态事件，由 IAM 决定账号动作 |
| 批量导入导出、自定义字段、复杂报表 | P0 先保证主流程和审计；Excel 导出/导入与报表后续按场景设计 |

### 2.3 涉及模块与依赖

| 层次 | 模块 | 目标依赖/说明 |
| --- | --- | --- |
| 契约 | `snail-platform-hrm-api` | `dto` 请求/响应、`event` 事件载荷、必要的 OpenFeign 同步调用契约；保持轻，只放纯数据契约和枚举，不放 Entity/Mapper/Controller |
| 实现 | `snail-platform-hrm-core` | 依赖 `hrm-api` 及所需框架能力模块；实现领域、应用服务、持久化、Controller、校验、加解密适配、事件发布；不得依赖 IAM 的 core |
| 装配 | `snail-platform-hrm-starter` | 聚合 core、自动装配、模块配置 `HrmProperties`、模块元数据、迁移 SQL、静态消息资源和 Mapper 注册；不写业务规则 |
| 上游框架 | `framework-core/data/security/web/event/i18n` | 分别提供契约与错误、数据源迁移审计、JWT 资源服务器、Web/异常/分页、Outbox、消息源；`observability`、`cache` 仅在确有需要时接入 |
| 下游装配 | `snail-hrm-app` 等 | `snail-hrm-app` 当前包含 IAM、HRM、BFF；也可按 `full-app` 模块化单体部署。HRM 不因为这些模块同进程就调用 IAM 内部类 |

约束：

1. 业务模块之间只能依赖对方 `api` 或通过框架事件协作，禁止依赖 IAM 的 `core`/Mapper/表。
2. 禁止 `hrm-core` 引用 `iam-core`；禁止出现 `iam_account.password`、`iam_role` 等表名或对应实体。
3. HRM 自己的 Mapper 只能访问 `snail_platform_hrm`；框架 Outbox/Inbox 表按框架规范也在该模块逻辑库内。
4. `hrm-api` 事件载荷只使用 Java 基础类型/记录和稳定枚举编码，不携带 Entity、数据库字段命名或敏感数据。

## 3 总体设计

### 3.1 逻辑架构

```mermaid
flowchart TB
    U["管理端前端"] --> BFF["BFF: snail-erp-bff-admin"]
    BFF --> WEB["HRM 接入层: REST Controller / DTO 校验"]
    WEB --> APP["HRM 应用层: 用例编排 / 事务边界 / 幂等"]
    APP --> DOMAIN["HRM 领域层: 组织、岗位、员工、雇佣、任职、异动规则"]
    DOMAIN --> PERSIST["HRM 基础设施: Mapper / 加解密 / 事件发布 / 文案"]
    PERSIST --> DB[("snail_platform_hrm")]
    PERSIST --> OUTBOX[("Outbox / 业务事件")]
    OUTBOX -. "框架本地事务投递" .-> SUB["订阅方（当前可同进程）"]
    IAM["IAM: 账号、角色、权限"] -. "JWT 声明 / 管理操作" .-> BFF
    HRM["HRM 不签发令牌、不写账号表"] -. "组织与员工事件（经 Outbox）" .-> IAM
```

HRM 是组织人事事实的权威来源；IAM 是身份与权限的权威来源。两者同进程也只做逻辑边界隔离，不做跨域直接 Mapper 调用。

### 3.2 分层与包设计

在现有包占位基础上落位，不新增第二套体系：

| 位置 | 计划内容 | 约束 |
| --- | --- | --- |
| `hrm-api/.../api/dto` | 请求、响应 DTO；命令/查询参数；作为 HTTP 与 OpenFeign 同步调用的稳定契约 | 不引用 Spring、MyBatis、数据库类型；DTO 不直接当 Entity |
| `hrm-api/.../api/event` | 事件载荷记录，如 `OrganizationEventPayload`、`EmployeeLifecycleEventPayload` | 只含最少必要、可序列化字段；不放明文敏感资料 |
| `hrm-api/.../api/facade` | 预留对外同步调用契约；后续如有需求，以 Spring Cloud OpenFeign 客户端接口提供 | 不自研 Facade/RPC 框架；无事务控制、无持久化对象泄露 |
| `hrm-core/.../core/domain` | `Organization`、`Position`、`Employee`、`EmployeeProfile`、`Employment`、`Assignment`、`EmployeeChange`；策略 `OrganizationTreePolicy`、`AssignmentPolicy`、`EmploymentPolicy` 等 | 领域规则集中在此；日期区间、状态流转、汇报环等不依赖 HTTP 或 Mapper 做判断 |
| `hrm-core/.../core/application` | `OrganizationApplicationService`、`PositionApplicationService`、`EmployeeApplicationService`、`EmployeeChangeApplicationService`、`ReportApplicationService`、`HrmNameAssembler` | 每个用例一个事务；先加载聚合、校验、变更、写库、写 Outbox；不直接用 `IService` 堆逻辑 |
| `hrm-core/.../core/infrastructure` | `web`（Controller、请求校验）、`persistence`（MyBatis Mapper/DO/Converter）、`crypto`（敏感值加解密/HMAC）、`event`（载荷组装/发布适配）、`i18n`（名称回退适配） | Mapper/DO 不进入领域签名；不写跨 Schema SQL |
| `hrm-core/.../core/config` | 模块 Bean 装配、`@MapperScan` 等 | 不承载业务规则 |
| `hrm-starter` | `HrmAutoConfiguration`、`HrmProperties`、模块元数据、`db/migration/snail_platform_hrm`、`i18n/hrm/messages*.properties` | 自动装配默认条件化、可关闭；迁移和消息资源只放在 starter 资源路径 |

命名和依赖方向：Controller → Application → Domain；Infrastructure 实现 Domain/Application 所需端口并处理技术细节。禁止 Controller 直接调 Mapper，禁止把 MyBatis 注解/DO 直接返回给前端。`HrmAutoConfiguration` 已作为真实装配入口，并保持 `snail-module.yml` 的模块标识和迁移位置稳定。

### 3.3 部署与配置设计

现状：`snail-hrm-app`、`snail-full-app`、`snail-platform-app` 均已配置以下 HRM 运行项。目标配置如下：

| 配置 | 目标值/要求 | 说明 |
| --- | --- | --- |
| `snail.data.flyway-enabled` | `true`（生产迁移按发布策略可关闭自动执行但须独立运行并验证） | HRM 表由框架 Flyway 从 starter 的迁移目录加载 |
| `snail.data.tenant.enabled` | 承载租户数据的部署必须显式 `true` | 默认关闭；HRM 是租户表，不允许在关闭租户过滤的状态下服务多租户请求 |
| `snail.data.tenant.platform-tables` | 不加入任何 `hrm_*` 业务表 | 仅允许真正的全局平台表；Outbox 由框架处理 |
| `snail.event.mode` | `outbox-local` | 当前框架可用模式；不直接假定已有外部 MQ 中继 |
| `snail.event.modules` | 包含 `snail-platform-hrm` | 声明事件发布模块；按框架要求同时正确注册数据访问 |
| `snail.i18n.message-basename` | `classpath:i18n/messages,classpath:i18n/hrm/messages`（含已有项） | 三套装配均已追加 `classpath:i18n/hrm/messages`，保留平台原有 `classpath:i18n/messages`，不覆盖其他模块 |
| `snail.i18n.default-locale` / `supported-locales` / `fallback-locale` | `zh-CN` / `zh-CN,en-US` / `zh-CN` | 与平台一致；名称合法值由 I18n 校验 |
| `snail.hrm.business-zone` | 默认 `Asia/Shanghai` | HRM 计算“服务端当前业务日期”和试用期/异动日期边界；租户多时区不在 P0。由 `HrmProperties` 绑定，不信任客户端“今天” |
| `snail.hrm.default-locale` | 默认 `zh-CN` | 动态名称回退语言，必须属于框架 `supported-locales` |
| `snail.hrm.crypto.*` | 由部署环境变量注入，无默认明文 | `encryption-key`（AES-GCM Base64）、`hmac-key`（独立 HMAC Base64）、`key-version`（默认 1）；缺失或非法时敏感资料接口失败关闭 |

补充说明：

- 多租户共享库时沿用平台主数据源与 HRM 逻辑 Schema；若部署规模需要，通过 `snail.data.modules.snail-platform-hrm.datasource.*` 配置独立数据源，业务代码不得自行创建连接池或事务管理器。独立数据源凭据只能来自环境变量/密钥注入。
- HRM 公开 HTTP 端口/前缀由应用与 BFF/网关约定；`snail-hrm-app` 默认端口 8082 只是本地装配事实，不是对外网关地址。
- 同进程含 IAM 与 BFF 并不改变数据边界；未来拆分时，HRM 的 REST/事件契约保持不变，跨进程事件投递需另接框架 MQ/中继。

### 3.4 领域模型总览

```mermaid
erDiagram
    HRM_ORGANIZATION ||--o{ HRM_ORGANIZATION : "parent_id 形成树"
    HRM_ORGANIZATION ||--o{ HRM_POSITION : "归属岗位"
    HRM_EMPLOYEE ||--o| HRM_EMPLOYEE_PROFILE : "敏感资料"
    HRM_EMPLOYEE ||--o{ HRM_EMPLOYMENT : "先后雇佣"
    HRM_ORGANIZATION ||--o{ HRM_EMPLOYMENT : "法人"
    HRM_EMPLOYEE ||--o{ HRM_EMPLOYEE_ASSIGNMENT : "历任任职"
    HRM_EMPLOYMENT ||--o{ HRM_EMPLOYEE_ASSIGNMENT : "包含任职"
    HRM_ORGANIZATION ||--o{ HRM_EMPLOYEE_ASSIGNMENT : "任职组织"
    HRM_POSITION ||--o{ HRM_EMPLOYEE_ASSIGNMENT : "任职岗位"
    HRM_EMPLOYEE_ASSIGNMENT ||--o{ HRM_EMPLOYEE_ASSIGNMENT : "report_to_assignment_id"
    HRM_EMPLOYEE ||--o{ HRM_EMPLOYEE_CHANGE : "异动流水"
```

`hrm_i18n_name` 是按 `resource_type + resource_id` 关联组织或岗位名称的翻译表，不使用数据库外键（原因见 5.7）。所有业务表都有独立主键 `id`，而不是把员工号、证件号、编码当主键；租户隔离通过每一张表的 `tenant_id` 和框架租户拦截器实现。

### 3.5 核心业务对象

| 对象 | 代表什么 | 不代表什么 | 关键生命周期 |
| --- | --- | --- | --- |
| `hrm_organization` | 组织树中的一个组织节点，节点类型区分集团、法人、公司、工厂、部门 | 不直接代表账号组织权限，也不自动是考勤/成本中心 | 创建 → 修改/移动 → 启用/停用；不删除 |
| `hrm_position` | 某个组织下的岗位目录 | 不是员工任职记录；不是职级/薪酬带宽 | 创建 → 改名/排序 → 启用/停用；组织与编码创建后不变 |
| `hrm_employee` | 同一自然人在本租户的稳定员工主档 | 不存当前部门、岗位、汇报经理、在职状态 | 入职创建（或再次入职复用）；姓名可维护；无“员工级删除” |
| `hrm_employee_profile` | 员工的敏感个人资料，和员工一对一 | 不存雇佣/任职信息；不是登录凭据 | 随入职可选建档，后续可在权限下维护 |
| `hrm_employment` | 员工与某法人之间的一段雇佣关系 | 不等于岗位；不等于一份合同；不存工资 | 入职/再次入职产生；转正改状态；跨法人调动/离职结束 |
| `hrm_employee_assignment` | 员工在某雇佣下、某段时间担任的组织岗位及汇报经理 | 不是岗位定义；不是账号角色 | 入职产生；调动关闭旧行并新增主行；离职关闭；只读查询历史 |
| `hrm_employee_change` | 一条已经生效的异动事实、操作人、时间、前后结果和幂等键 | 不是审批任务；P0 不是可编辑草稿 | 只追加；成功异动与业务变更同事务写入 |
| `hrm_i18n_name` | 某组织/岗位在某语言的官方名称 | 不是界面词资源，不是员工姓名翻译 | 随组织/岗位维护；缺失语言回退 |

## 4 领域规则与数据语义

### 4.1 组织 `Organization`

1. **类型与层级解耦**：`org_type` 取 `GROUP/LEGAL_ENTITY/COMPANY/FACTORY/DEPARTMENT`。类型用于业务语义和校验（如雇佣的法人必须是 `LEGAL_ENTITY`），不把“集团只能有法人下级”这样的层级矩阵写死在 DDL 或通用代码中；真实层级关系由 `parent_id` 表达，父子类型策略如业务需要收紧应经需求确认后放到 `OrganizationTreePolicy`。
2. **根节点**：`parent_id IS NULL` 表示根。可以存在多个根在数据结构上可行；业务上是否只允许一个集团根、根类型是否必须 `GROUP`，属于待确认项（见第 10 章）。上级组织必须是同租户存在、未删除的节点；新建/移动时禁止自引用和任意长度环（不仅检查直接父节点）。
3. **编码**：`code` 必填、去首尾空白后保存、建议统一大写 ASCII；租户内唯一，**创建后不可修改**。禁用或以后逻辑删除也占用原编码，不得复用；再次启用业务使用同一 ID/编码。
4. **状态**：`ENABLED/DISABLED`。停用组织前必须没有启用子节点、没有启用岗位、没有当前有效的任职引用，且没有以该组织作为有效雇佣的法人记录；否则拒绝并提示先处理引用。启用子节点要求父节点启用（根无此要求）。状态更新为受控动作，不做物理删除。
5. **修改**：允许在合法前提下改上级、排序；修改父级重新校验环和启用链；P0 不开放 `orgType` 修改（请求 DTO 不包含该字段）。修改名称只改该语言官方名称，不影响历史引用。
6. **名称与 i18n**：主表不存单一 `name`；本项目采用方案 A，名称存 `hrm_i18n_name`。查询某 Locale 取精确语言，缺失回退应用默认语言 `zh-CN`，再缺失按同语言其他地区变体回退，仍缺则显示编码而非拼造名称。5.10 方案 B 未采用。
7. **删除**：P0 不提供删除 API；`deleted` 列是框架约定，业务行保持 0，逻辑删除服务于未来受控治理而不是日常停用。

### 4.2 岗位 `Position`

1. 每个岗位必须归属一个组织（`org_id`）；岗位所属组织在创建后不可修改，需要变更时新建岗位。岗位名称、排序可维护，停用后不可再被新的有效任职引用。
2. `code` 必填、租户内唯一且创建后不可变，停用后不复用。岗位编码是业务目录编码，不把职务名称当编码；同名岗位可在不同组织存在，名称唯一性不设全局硬约束。
3. 岗位启用要求所属组织启用；组织存在启用岗位时不得停用。岗位被当前有效任职引用时不得停用；历史上已结束的任职仍指向该岗位，所以岗位不物理删除。
4. 岗位是岗位目录，不是主任职记录；员工担任哪个岗位、在哪个组织、向谁汇报，由任职行表示，不能仅凭岗位的 `org_id` 反推所有员工。

### 4.3 员工与敏感资料 `Employee` / `EmployeeProfile`

1. **员工主档**只保存相对稳定的自然人标识：主键、租户、工号、规范姓名和框架审计字段。员工是否在职、在哪个部门、什么岗位一律查询雇佣/任职，不冗余 `department_id`、`position_id`、`manager_id`、`status` 等会随异动变化的当前快照。
2. `employee_no` 必填、租户内唯一、创建后不可变；再次入职**复用同一员工 ID 和工号**。`name` 为规范姓名，只存一份，不做多语言拆分；可受控维护，保留框架更新审计。
3. 员工档案不保存证件号明文。`hrm_employee_profile` 与员工一对一（`tenant_id + employee_id` 唯一），可不存在；包含性别编码、出生日期、手机号、邮箱、证件类型、证件号密文和 HMAC 摘要。
4. 证件号字段成对：`id_no_cipher` 与 `id_no_hash` 同时为空或同时非空；提供任一证件信息时 `id_type` 也应填写。`id_no_hash` 只用于**同一加密口径下的等值检索**，不保证唯一（同人不重复建档由业务控制和工号唯一约束保证，不靠密文唯一键）。
5. 数据库不启用透明明文加解密；密文/摘要由应用在进入持久化前生成，查询列表不带出。手机号、邮箱按一般个人信息保护，只有详情接口/有权限用户可见；证件号仅在专门敏感资料接口按权限解密。
6. 员工无独立“离职/停用”状态列；是否存在有效雇佣由雇佣表日期和状态决定。员工主档不删除；员工数据主体删除请求属于合规流程，需脱敏/匿名化专门设计，不能用普通 DELETE。

### 4.4 雇佣关系 `Employment`

1. 一条雇佣把一名员工与一个法人（`hrm_organization.org_type = LEGAL_ENTITY`）关联起来；跨法人调动必须结束旧雇佣并新建新雇佣，不能把原雇佣行的 `legal_entity_id` 原地改写。
2. `employment_status`：`PROBATION`（试用）、`ACTIVE`（在职）、`LEFT`（离职）。正常员工状态下存在唯一的当前有效雇佣；`LEFT` 必须伴随结束日期。`employment_type` 固定取值 `FULL_TIME/PART_TIME/INTERN/LABOR_DISPATCH`，显示名称由静态 i18n 资源解析，不在表里存中文。若企业需要自定义用工类型字典，属于后续主数据扩展，P0 不建通用字典表。
3. **有效期** `[start_date, end_date)`：`start_date` 含当日，`end_date` 不含当日，NULL 表示尚未结束。最后工作日的次日为 `end_date`。日期为 `DATE` 业务日期，不用 `DATETIME` 存“日”，避免时区/时分秒歧义。请假、下班等不影响此日期语义。
4. `probation_end_date` 是**计划**试用期结束日期（可空，且不得早于 `start_date`），不是实际转正日期；实际转正日以 `hrm_employee_change` 的 `effective_date` 为准。提前转正时不改写原计划日期，以保留“计划—实际”差异。
5. P0 公共行为：入职时若提供 `probation_end_date` 则为 `PROBATION`，否则为 `ACTIVE`；`REGULARIZE` 仅允许 `PROBATION → ACTIVE` 且只发生一次；转正仅支持按时/提前，不支持延长试用期。结束日期非空且状态 `LEFT` 的行不可重新激活，再雇佣必须新建雇佣。
6. 同一员工同一日期最多一个有效雇佣；P0 公共接口只允许同一时刻一个未结束雇佣，跨法人调动先结束旧行再开新行，同一生效日首尾相接（旧 `[S1,E)`，新 `[E,NULL)`），不存在重叠。DDL 不提供区间排斥约束，必须在应用事务中加锁检查（5.7）。
7. 生效条件：新建雇佣的法人必须存在、启用且类型为 `LEGAL_ENTITY`；开始日不早于该法人启用（本表不记录组织启停历史，因此只校验当前状态）。非法人节点不能成为雇佣主体。

### 4.5 有效期任职 `Assignment`

1. 任职行把员工、雇佣、组织、岗位和汇报经理连起来，有 `[valid_from, valid_to)` 有效期；`valid_to IS NULL` 表示当前未关闭。它属于一名员工的一段雇佣；`employee_id`、`employment_id` 必须一致，`org_id` 与 `position_id` 必须属于同租户且岗位归属组织等于任职组织。
2. `is_primary=1` 表示主任职。P0 所有由公共 API 创建的行均为 1；非主任职（0）结构与历史索引可承载，但公共 API 暂不开放，待业务确认兼任规则后启用。数据层保留 `is_primary TINYINT` 和相应索引，不建“任职类型字典表”。
3. **组织与岗位同源**：一个任职行只能写一个 `org_id` 和一个 `position_id`；岗位的 `org_id` 必须等于任职 `org_id`。调动到另一组织/岗位时，关闭旧主任职（`valid_to=生效日`）并插入新主任职（`valid_from=生效日`），不覆盖旧行的 `org_id/position_id`。
4. **直接汇报经理**通过 `report_to_assignment_id` 指向一条任职行，而不是直接指向员工 ID。经理不是自然人本身，而是“某人在某段任职中担任的经理角色”：同一个人换组织/岗位后，旧的下属不应继续挂到旧任职指针上。`report_to_assignment_id` 可为空（无上级/根负责人）。必须同租户、该经理任职在新生效日有效且未关闭；不能指向自己；不能形成任何长度的汇报环（沿 `report_to_assignment_id` 回溯）。数据库 CHECK 只排除直接指向自身，完整规则由应用校验。
5. **一致性规则**：在任员工（状态为 `PROBATION` 或 `ACTIVE` 且雇佣未结束）同一天必须有且只有一条有效主任职（P0 公共 API 保证）；关闭任职时 `valid_to` 必填且晚于 `valid_from`。P0 同一员工同一天只允许一次成功异动，避免零长度区间和同日多次重排。非主任职若未来开放，允许与主职并行，但同一员工同一日期最多一条主任职、主职之间不得重叠。
6. **下属保护**：调动/离职关闭一条任职前，必须检查是否仍有未关闭的下属任职的 `report_to_assignment_id` 指向它；若有则拒绝，必须先通过其他异动把下属汇报关系迁走或明确解除。不能留下指向已过期经理的悬挂有效汇报关系。这条规则也适用于关闭旧任职后新任职仍为同一个人：下属不会自动跟人走，必须显式变更其汇报任职。
7. **生效**：新建/关闭行只做受控业务服务方法，不提供通用 PUT 改 `valid_from/valid_to/org_id/position_id/is_primary/report_to_assignment_id` 的接口。P0 开始日/生效日为服务端当前业务日，历史查询用日期区间过滤。

### 4.6 异动流水 `EmployeeChange`

1. 只追加：不提供修改、删除、撤销 API；没有 `updater_id`、`update_time`、`deleted`、`version`。任何更正不得改写既有流水，P0 也不提供冲正 API（列 P1）。
2. `change_type`：`ONBOARD`（首次入职/再次入职均记此类型，再次入职通过请求接口和事件标记区分）、`REGULARIZE`、`TRANSFER`、`OFFBOARD`。每种异动一条流水，记录员工、生效日、幂等键 `request_id`、异动前后雇佣/主任职 ID、前后状态、原因编码、原始备注、操作人 ID/姓名快照、记录时间。
3. 字段语义约定：

| 异动 | `effective_date` | `from_employment_id → to_employment_id` | `from_primary_assignment_id → to_primary_assignment_id` | `from_status → to_status` |
| --- | --- | --- | --- | --- |
| 入职（含再入职） | 入职当日 | NULL → 新雇佣 | NULL → 新主任职 | NULL → 新雇佣状态 |
| 转正 | 实际转正当日 | 同一雇佣 ID → 同一 ID | 当前主任职 → 同一 ID | `PROBATION → ACTIVE` |
| 同法人调动 | 新任职生效当日 | 同一雇佣 ID → 同一 ID | 旧主任职 → 新主任职 | `ACTIVE → ACTIVE` |
| 跨法人调动 | 新雇佣开始当日 | 旧雇佣 → 新雇佣 | 旧主任职 → 新主任职 | `ACTIVE → ACTIVE`；旧雇佣实际同时转为 `LEFT` 并写结束日 |
| 离职 | 最后工作日次日（雇佣结束日，不含当日） | 同一雇佣 ID → 同一 ID | 旧主任职 → NULL | 旧状态（`PROBATION` 或 `ACTIVE`）→ `LEFT` |

> 跨法人调动同时改变两段雇佣，`from_status/to_status` 分别表示旧雇佣异动前状态和新雇佣异动后状态；旧雇佣的 `LEFT` 是已落库的旧行结果，可通过旧行 `employment_status/end_date` 与本次流水一起追溯。`REGULARIZE` 的 `from_status` 必须是 `PROBATION`，`to_status` 必须是 `ACTIVE`。
4. `request_id` 是接口幂等键（推荐客户端传 UUID，也允许 ≤64 字符的不透明字符串），租户内唯一；服务端不能从业务字段猜幂等键。同键重复请求返回第一次结果，不重复写数据、不重复发事件；同键被复用于不同员工/不同异动意图时拒绝。
5. 异动流水的操作人快照取自可信平台身份（`creator_id` 对应平台主体 ID），不取请求体中的任意姓名。备注是操作人原文，不做翻译、不参与名称回退，最长 500 字符。
6. 流水是业务事实的一部分，不是审批单；审批/草稿与已生效流水分表属于 P1。为可追溯，`hrm_employee_change` 的外键引用员工、雇佣和任职行，均 `RESTRICT`，历史对象不得被物理删除。

### 4.7 名称国际化 `I18nName`

1. 组织、岗位的官方名称是**动态业务数据**，不同语言各存一行：`resource_type`（`ORGANIZATION/POSITION`）、`resource_id`、`locale`、`name`。同一租户同一资源同一 locale 唯一；locale 规范化为 BCP 47（如 `zh-CN`、`en-US`），不接受 `und`/`root`；是否支持由 `snail.i18n.supported-locales` 决定，P0 为 `zh-CN`、`en-US`。
2. 修改名称更新对应 locale 行或新增；不物理删除语言历史。若业务需要未来支持某语言名称历史，另做版本化设计，不在 P0。
3. 读取某 Locale：精确匹配 → 应用默认 Locale → 同语言其他地区变体 → 编码兜底。回退只发生在“显示名称”读取上，**不得**把回退得到的中文名称写回英文行，也不得自动机器翻译。前端切换语言后接口按 `Accept-Language`/显式 `locale` 查询；事件载荷可带名称快照映射，但不以翻译结果做身份判断。
4. 不翻译：组织/岗位/员工编码、ID、日期、员工规范姓名、原始备注、自由文本；界面菜单、按钮、校验错误、枚举展示名通过 `i18n/hrm/messages*.properties` 静态消息资源。状态/类型库内只存稳定英文编码，禁止存中文显示值作为业务值。
5. 本项目已采用方案 A：`hrm_i18n_name` 已由 V1 迁移建立，组织/岗位主表不设 `name` 列。5.10 的方案 B 仅作为备选记录，不再落地。

## 5 数据模型与存储设计

### 5.1 数据库与字段约定

| 约定 | 设计 |
| --- | --- |
| 数据库/引擎/字符集 | MySQL 8.4，InnoDB，`utf8mb4`，排序规则 `utf8mb4_0900_ai_ci`；逻辑 Schema `snail_platform_hrm`；不使用跨 Schema 查询、跨 Schema 外键或数据库级联删除业务数据 |
| 主键 | 每表独立 `id BIGINT NOT NULL AUTO_INCREMENT`，与框架默认 `IdType.AUTO` 一致；HTTP JSON 边界按框架约定把长整型主键序列化为字符串，内部 Java 使用 `Long`；业务编码不作为主键 |
| 租户 | 每张表 `tenant_id BIGINT NOT NULL`，来自可信租户上下文，客户端不能凭请求体覆盖；所有唯一键、索引、外键均带 `tenant_id` 前缀；不使用平台表白名单绕过租户过滤 |
| 审计五列 | `creator_id BIGINT NOT NULL`、`creator_name VARCHAR(64) NOT NULL`、`create_time DATETIME(3) NOT NULL`、`updater_id BIGINT NOT NULL`、`update_time DATETIME(3) NOT NULL`；创建时填充，更新只刷新更新人/更新时间，创建人不可变；由框架审计能力从平台主体自动填充并建索引可选；业务 SQL 不得绕过自动填充手写匿名审计值 |
| 逻辑删除与乐观锁 | 主数据表按框架保留 `deleted TINYINT NOT NULL DEFAULT 0`、`version INT NOT NULL DEFAULT 0`；HRM 业务只做启停用，不调用删除；若未来逻辑删除，必须同时处理唯一键冲突（下节）；更新时带版本条件，冲突返回 409 |
| 只追加异动表 | `hrm_employee_change` 不设 `updater_id/update_time/deleted/version`，只有 `creator_id/creator_name/create_time` 三列审计；不提供 UPDATE/DELETE 的 Mapper 方法 |
| 业务日期 | `DATE`：雇佣/任职/异动/试用期起止；Java `LocalDate`；与瞬时时间严格区分 |
| 瞬时时间 | `DATETIME(3)` 存 UTC；由 `SnailClock` 取 `Instant`，应用统一以 UTC 写入/读取；只用于创建、更新、异动记录时间等审计时刻，不用于判断员工某日是否在岗 |
| 枚举 | 状态、类型、异动类型用稳定英文大写编码加 `CHECK`/应用枚举双重校验；中文/英文展示名由消息资源解析；数据库不存显示文本 |
| 外键 | 同租户复合外键 `(tenant_id, 引用列)` → 父表 `(tenant_id, id)`，父表有对应唯一键；`ON UPDATE/DELETE RESTRICT`；禁止物理删除历史引用对象 |
| 不建外键的引用 | `hrm_i18n_name.resource_id` 为多态引用（组织或岗位），不能建单一外键，由应用校验资源存在、类型匹配和租户一致；这也是该表的风险点，写入必须经受控服务 |
| 唯一编码 | 租户内唯一；`utf8mb4_0900_ai_ci` 大小写不区分，因此服务统一去空白并转大写 ASCII 后保存，避免 `A/a` 双写；不通过新增 `deleted=0` 部分唯一索引绕过逻辑删除，因为 P0 不做业务删除 |
| 外键/CHECK 的能力边界 | FK 保证引用行存在和租户一致；CHECK 只做简单列值/单行约束；**不能**用 CHECK 阻止跨行日期重叠、汇报环、父级循环、状态与日期组合，这些必须在应用写事务内校验 |

### 5.2 表清单与关系

| 顺序 | 表名 | 定位 | 关键唯一/索引 | 预计写入频率 |
| --- | --- | --- | --- | --- |
| 1 | `hrm_organization` | 组织主数据、树与启停用 | `UK(tenant_id,code)`；树查询索引 `(tenant_id,parent_id,sort_order)` | 低 |
| 2 | `hrm_position` | 岗位目录 | `UK(tenant_id,code)`；`(tenant_id,org_id,status,sort_order)` | 低 |
| 3 | `hrm_employee` | 员工自然人主档 | `UK(tenant_id,employee_no)` | 中 |
| 4 | `hrm_employee_profile` | 敏感个人资料，一对一 | `UK(tenant_id,employee_id)`；证件摘要检索 `(tenant_id,id_type,id_no_hash)` | 低-中 |
| 5 | `hrm_employment` | 每法人的有效期雇佣 | 查询 `(tenant_id,employee_id,start_date)`、`(tenant_id,legal_entity_id,employment_status)` | 中 |
| 6 | `hrm_employee_assignment` | 有效期任职与汇报经理 | 员工/组织/晋升经理/雇佣/岗位索引；无“当前主任职”唯一索引，重叠由事务校验 | 中 |
| 7 | `hrm_employee_change` | 已生效异动流水，只追加 | `UK(tenant_id,request_id)`；员工时间线 `(tenant_id,employee_id,effective_date,id)`；前后引用索引 | 中 |
| 8 | `hrm_i18n_name` | 组织/岗位多语言名称（方案 A，已采用） | `UK(tenant_id,resource_type,resource_id,locale)` | 低 |

**为什么用有效期行而不是状态列：** 某天在职 = 雇佣开始日 ≤ 查询日且（结束日为空或结束日 > 查询日）。某天担任某经理 = 下级任职覆盖查询日且其 `report_to_assignment_id` 指向的经理任职也覆盖查询日。这样无需每日任务生成“当前表”，也不把“历史被谁编辑”误当“从何时生效”。

**为什么不设 `hrm_employee.department_id/manager_id`：** 这些当前快照会随调动、组织调整变化，若与任职表并存必然出现双写不一致。列表默认查有效任职取得当前部门/岗位；需要历史时按日期查询。确需性能优化时用可重建的读模型/索引，而不是再建一个业务真相。

**唯一键与逻辑删除：** HRM 的 `deleted` 仅满足框架通用约定，业务不删除；因此不出现“删除后相同编码再次插入”的问题。假如未来允许逻辑删除且编码可复用，必须新增生成列只对未删除行做唯一约束，或在删除时把原编码改名归档，不能假设 `UNIQUE(tenant_id,code)` 自动忽略 `deleted=1`。

### 5.3 索引与查询模式

| 查询 | 主要过滤/连接 | 依赖索引 | 说明 |
| --- | --- | --- | --- |
| 组织整树/子树 | `tenant_id`、`parent_id`、`sort_order` | `idx_org_parent(tenant_id,parent_id,sort_order)` | 应用按树构建；P0 不引入闭包表/物化路径，组织量增大后可另建读优化 |
| 岗位按组织 | `tenant_id,org_id,status` + 排序 | `idx_position_org` | 分页上限由框架控制 |
| 某员工雇佣/任职历史 | `tenant_id,employee_id` + 日期 | `idx_employment_employee`、`idx_assignment_employee` | 先取索引范围后在内存裁剪半开区间 |
| 某日组织人员 | `tenant_id,org_id` + 任职有效期 + `is_primary`；员工/雇佣 | `idx_assignment_org`、`idx_assignment_employment` | 跨组织子树先查组织树得到范围；数据量增大再考虑闭包/读模型 |
| 某经理当前下属 | `tenant_id,report_to_assignment_id` + `valid_to` | `idx_assignment_report_to` | 用于下属保护和离职交接校验 |
| 某员工有效异动记录 | `tenant_id,employee_id,effective_date,id` | `idx_change_employee` | 时间线正向排序；按 ID 幂等查询由 `uk_change_request` |
| 试用期到期列表 | `tenant_id,employment_status='PROBATION'`，`probation_end_date` 范围 | 当前只有前导 `tenant_id` 的雇佣索引，无专用日期索引 | P0 数据量可用；上线后按真实执行计划评估是否补 `(tenant_id,employment_status,probation_end_date)` 索引，不先堆叠低效索引 |
| 组织/岗位名称 | `tenant_id,resource_type,resource_id,locale` | `uk_i18n_name_resource_locale` | 精确查；缺语言由应用回退 |

索引使用注意：所有 SQL 必须带 `tenant_id`（由框架租户拦截器兜底但代码仍应可读）；禁止 N+1 查询经理或翻译逐条回表，列表应按员工集合批量取有效任职/姓名再装配；分页统一用框架 `PageQuery/PageResult` 和 `PageAssembler`，不直接暴露 MyBatis `IPage`，`pageSize` 受框架上限约束。

### 5.4 HRM P0 完整 DDL（MySQL 8.4）

以下 DDL 已落地为 `snail-platform-hrm-starter/src/main/resources/db/migration/snail_platform_hrm/V1__create_hrm_tables.sql`，采用方案 A（含 `hrm_i18n_name`）；Outbox 表由 `V2__init_hrm_outbox.sql` 创建。脚本仍需在真实 MySQL 8.4 空库执行验证。

```sql
-- ============================================================
-- snail-platform-hrm P0 目标表结构（MySQL 8.4 / InnoDB）
-- Schema: snail_platform_hrm
-- 约定：业务日期 DATE 用 [开始,结束) 半开区间；审计时间 DATETIME(3) 为 UTC。
-- 注意：跨行日期重叠、组织环、汇报环、状态组合由应用写事务保证。
-- ============================================================

-- 1. 组织主数据
CREATE TABLE hrm_organization (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    parent_id BIGINT NULL COMMENT '上级组织 ID；根节点为空',
    org_type VARCHAR(32) NOT NULL COMMENT '组织类型：GROUP=集团，LEGAL_ENTITY=法人，COMPANY=公司，FACTORY=工厂，DEPARTMENT=部门',
    code VARCHAR(64) NOT NULL COMMENT '组织编码，租户内唯一，创建后不可变，禁用后不复用',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED=启用，DISABLED=停用',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '同级排序号，越小越靠前',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '框架逻辑删除标记：0=未删除，1=已删除；HRM 业务不删除',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_org_tenant_id (tenant_id, id),
    UNIQUE KEY uk_org_code (tenant_id, code),
    KEY idx_org_parent (tenant_id, parent_id, sort_order),
    CONSTRAINT fk_org_parent FOREIGN KEY (tenant_id, parent_id)
        REFERENCES hrm_organization (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_org_type CHECK (
        org_type IN ('GROUP', 'LEGAL_ENTITY', 'COMPANY', 'FACTORY', 'DEPARTMENT')
    ),
    CONSTRAINT chk_org_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_org_sort_order CHECK (sort_order >= 0),
    CONSTRAINT chk_org_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_org_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='HRM 组织主数据';

-- 2. 岗位主数据
CREATE TABLE hrm_position (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    org_id BIGINT NOT NULL COMMENT '岗位归属组织 ID，创建后不可变',
    code VARCHAR(64) NOT NULL COMMENT '岗位编码，租户内唯一，创建后不可变，停用后不复用',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED=启用，DISABLED=停用',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '组织内排序号，越小越靠前',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '框架逻辑删除标记：0=未删除，1=已删除；HRM 业务不删除',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_position_tenant_id (tenant_id, id),
    UNIQUE KEY uk_position_code (tenant_id, code),
    KEY idx_position_org (tenant_id, org_id, status, sort_order),
    CONSTRAINT fk_position_org FOREIGN KEY (tenant_id, org_id)
        REFERENCES hrm_organization (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_position_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_position_sort_order CHECK (sort_order >= 0),
    CONSTRAINT chk_position_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_position_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='HRM 岗位主数据';

-- 3. 员工自然人主档
CREATE TABLE hrm_employee (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    employee_no VARCHAR(64) NOT NULL COMMENT '工号，租户内唯一，创建后不可变，再次入职复用',
    name VARCHAR(128) NOT NULL COMMENT '规范姓名，只存一份，不做多语言拆分',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '框架逻辑删除标记：0=未删除，1=已删除；HRM 业务不删除',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_employee_tenant_id (tenant_id, id),
    UNIQUE KEY uk_employee_no (tenant_id, employee_no),
    CONSTRAINT chk_employee_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_employee_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='HRM 员工自然人主数据';

-- 4. 员工敏感资料（可选：入职时可不建档；与员工一对一）
CREATE TABLE hrm_employee_profile (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    employee_id BIGINT NOT NULL COMMENT '员工 ID，与员工一对一',
    gender_code VARCHAR(16) NULL COMMENT '性别编码，稳定编码，显示名由现有 i18n 解析',
    birth_date DATE NULL COMMENT '出生日期',
    mobile VARCHAR(32) NULL COMMENT '手机号（个人信息，受权限保护）',
    email VARCHAR(254) NULL COMMENT '电子邮箱（个人信息，受权限保护）',
    id_type VARCHAR(32) NULL COMMENT '证件类型编码，如 ID_CARD、PASSPORT 等',
    id_no_cipher VARBINARY(512) NULL COMMENT '证件号密文，禁止存储明文；密文信封包含密钥版本和随机 IV',
    id_no_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '证件号 HMAC-SHA256 十六进制摘要，仅用于等值检索',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '框架逻辑删除标记：0=未删除，1=已删除；HRM 业务不删除',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_profile_tenant_id (tenant_id, id),
    UNIQUE KEY uk_profile_employee (tenant_id, employee_id),
    KEY idx_profile_id_no (tenant_id, id_type, id_no_hash),
    CONSTRAINT fk_profile_employee FOREIGN KEY (tenant_id, employee_id)
        REFERENCES hrm_employee (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_profile_id_pair CHECK (
        (id_no_cipher IS NULL AND id_no_hash IS NULL)
        OR (id_no_cipher IS NOT NULL AND id_no_hash IS NOT NULL)
    ),
    CONSTRAINT chk_profile_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_profile_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='HRM 员工敏感资料';

-- 5. 雇佣关系（员工与法人之间的有效期关系）
CREATE TABLE hrm_employment (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    employee_id BIGINT NOT NULL COMMENT '员工 ID',
    legal_entity_id BIGINT NOT NULL COMMENT '雇佣法人组织 ID，必须为 LEGAL_ENTITY 类型',
    employment_type VARCHAR(32) NOT NULL COMMENT '雇佣类型：FULL_TIME=全职，PART_TIME=兼职，INTERN=实习，LABOR_DISPATCH=劳务派遣',
    employment_status VARCHAR(16) NOT NULL COMMENT '雇佣状态：PROBATION=试用，ACTIVE=在职，LEFT=离职',
    probation_end_date DATE NULL COMMENT '计划试用期结束日期；实际转正日取异动流水 effective_date',
    start_date DATE NOT NULL COMMENT '雇佣开始日期，含当日',
    end_date DATE NULL COMMENT '雇佣结束日期，不含当日；最后工作日次日；NULL 表示尚未结束',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '框架逻辑删除标记：0=未删除，1=已删除；HRM 业务不删除',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_employment_tenant_id (tenant_id, id),
    KEY idx_employment_employee (tenant_id, employee_id, start_date),
    KEY idx_employment_legal_entity (tenant_id, legal_entity_id, employment_status),
    CONSTRAINT fk_employment_employee FOREIGN KEY (tenant_id, employee_id)
        REFERENCES hrm_employee (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_employment_legal_entity FOREIGN KEY (tenant_id, legal_entity_id)
        REFERENCES hrm_organization (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_employment_type CHECK (
        employment_type IN ('FULL_TIME', 'PART_TIME', 'INTERN', 'LABOR_DISPATCH')
    ),
    CONSTRAINT chk_employment_status CHECK (
        employment_status IN ('PROBATION', 'ACTIVE', 'LEFT')
    ),
    CONSTRAINT chk_employment_period CHECK (
        end_date IS NULL OR end_date > start_date
    ),
    CONSTRAINT chk_employment_probation CHECK (
        probation_end_date IS NULL OR probation_end_date >= start_date
    ),
    CONSTRAINT chk_employment_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_employment_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='HRM 雇佣关系';

-- 6. 有效期任职（组织、岗位、直接汇报经理）
CREATE TABLE hrm_employee_assignment (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    employee_id BIGINT NOT NULL COMMENT '员工 ID',
    employment_id BIGINT NOT NULL COMMENT '雇佣关系 ID，必须属于同一员工',
    org_id BIGINT NOT NULL COMMENT '任职组织 ID',
    position_id BIGINT NOT NULL COMMENT '岗位 ID，岗位归属组织必须等于 org_id',
    is_primary TINYINT NOT NULL DEFAULT 1 COMMENT '是否主任职：1=是，0=否；同一员工同一日期最多一条主任职；P0 公共接口只写 1',
    report_to_assignment_id BIGINT NULL COMMENT '直接汇报经理的任职行 ID，不是员工 ID；不能自指或成环',
    valid_from DATE NOT NULL COMMENT '任职生效日期，含当日',
    valid_to DATE NULL COMMENT '任职终止日期，不含当日；NULL 表示尚未关闭',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '框架逻辑删除标记：0=未删除，1=已删除；HRM 业务不删除',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_assignment_tenant_id (tenant_id, id),
    KEY idx_assignment_employee (tenant_id, employee_id, valid_from, valid_to),
    KEY idx_assignment_org (tenant_id, org_id, valid_from, valid_to),
    KEY idx_assignment_report_to (tenant_id, report_to_assignment_id, valid_to),
    KEY idx_assignment_employment (tenant_id, employment_id),
    KEY idx_assignment_position (tenant_id, position_id, valid_from, valid_to),
    CONSTRAINT fk_assignment_employee FOREIGN KEY (tenant_id, employee_id)
        REFERENCES hrm_employee (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_assignment_employment FOREIGN KEY (tenant_id, employment_id)
        REFERENCES hrm_employment (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_assignment_org FOREIGN KEY (tenant_id, org_id)
        REFERENCES hrm_organization (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_assignment_position FOREIGN KEY (tenant_id, position_id)
        REFERENCES hrm_position (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_assignment_report_to FOREIGN KEY (tenant_id, report_to_assignment_id)
        REFERENCES hrm_employee_assignment (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_assignment_primary CHECK (is_primary IN (0, 1)),
    CONSTRAINT chk_assignment_period CHECK (
        valid_to IS NULL OR valid_to > valid_from
    ),
    CONSTRAINT chk_assignment_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_assignment_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='HRM 有效期任职';

-- 7. 已生效人事异动流水（只追加，不更新、不删除）
CREATE TABLE hrm_employee_change (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    employee_id BIGINT NOT NULL COMMENT '员工 ID',
    change_type VARCHAR(32) NOT NULL COMMENT '异动类型：ONBOARD=入职/再次入职，REGULARIZE=转正，TRANSFER=调动，OFFBOARD=离职',
    effective_date DATE NOT NULL COMMENT '异动生效日期；离职时为雇佣结束日（不含当日）',
    request_id VARCHAR(64) NOT NULL COMMENT '接口幂等键，租户内唯一，客户端不得复用为不同意图',
    from_employment_id BIGINT NULL COMMENT '异动前雇佣关系 ID；入职为空',
    to_employment_id BIGINT NULL COMMENT '异动后雇佣关系 ID；离职指向同一雇佣行（已结束）',
    from_primary_assignment_id BIGINT NULL COMMENT '异动前主任职 ID；入职为空',
    to_primary_assignment_id BIGINT NULL COMMENT '异动后主任职 ID；离职为空',
    from_status VARCHAR(16) NULL COMMENT '异动前雇佣状态（from 雇佣）：PROBATION/ACTIVE/LEFT；入职为空',
    to_status VARCHAR(16) NULL COMMENT '异动后雇佣状态（to 雇佣）：PROBATION/ACTIVE/LEFT；跨法人调动指新雇佣的 ACTIVE',
    reason_code VARCHAR(64) NULL COMMENT '异动原因编码，显示名由现有 i18n 解析',
    remark VARCHAR(500) NULL COMMENT '操作人填写的原始备注，不参与翻译',
    creator_id BIGINT NOT NULL COMMENT '创建人/操作人 ID；只追加记录时即操作人',
    creator_name VARCHAR(64) NOT NULL COMMENT '操作人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '异动记录创建时间，UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_change_tenant_id (tenant_id, id),
    UNIQUE KEY uk_change_request (tenant_id, request_id),
    KEY idx_change_employee (tenant_id, employee_id, effective_date, id),
    KEY idx_change_from_employment (tenant_id, from_employment_id),
    KEY idx_change_to_employment (tenant_id, to_employment_id),
    KEY idx_change_from_assignment (tenant_id, from_primary_assignment_id),
    KEY idx_change_to_assignment (tenant_id, to_primary_assignment_id),
    CONSTRAINT fk_change_employee FOREIGN KEY (tenant_id, employee_id)
        REFERENCES hrm_employee (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_change_from_employment FOREIGN KEY (tenant_id, from_employment_id)
        REFERENCES hrm_employment (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_change_to_employment FOREIGN KEY (tenant_id, to_employment_id)
        REFERENCES hrm_employment (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_change_from_assignment FOREIGN KEY (tenant_id, from_primary_assignment_id)
        REFERENCES hrm_employee_assignment (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_change_to_assignment FOREIGN KEY (tenant_id, to_primary_assignment_id)
        REFERENCES hrm_employee_assignment (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_change_type CHECK (
        change_type IN ('ONBOARD', 'REGULARIZE', 'TRANSFER', 'OFFBOARD')
    ),
    CONSTRAINT chk_change_from_status CHECK (
        from_status IS NULL OR from_status IN ('PROBATION', 'ACTIVE', 'LEFT')
    ),
    CONSTRAINT chk_change_to_status CHECK (
        to_status IS NULL OR to_status IN ('PROBATION', 'ACTIVE', 'LEFT')
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='HRM 已生效人事异动流水';

-- 8. 方案 A（已采用）：组织、岗位多语言名称表
--    方案 B（5.10）未采用。
CREATE TABLE hrm_i18n_name (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    resource_type VARCHAR(32) NOT NULL COMMENT '资源类型：ORGANIZATION=组织，POSITION=岗位',
    resource_id BIGINT NOT NULL COMMENT '对应组织或岗位的主键 ID；多态引用，应用保证存在且同租户',
    locale VARCHAR(35) NOT NULL COMMENT '规范化 BCP 47 语言标签，如 zh-CN、en-US',
    name VARCHAR(255) NOT NULL COMMENT '该语言下的资源名称',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '框架逻辑删除标记：0=未删除，1=已删除；HRM 业务不删除',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_i18n_name_tenant_id (tenant_id, id),
    UNIQUE KEY uk_i18n_name_resource_locale (
        tenant_id, resource_type, resource_id, locale
    ),
    CONSTRAINT chk_i18n_name_resource_type CHECK (
        resource_type IN ('ORGANIZATION', 'POSITION')
    ),
    CONSTRAINT chk_i18n_name_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_i18n_name_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='HRM 组织、岗位多语言名称';
```

> DDL 自检说明：相较初步草稿，落地稿把每表主键明确为 `AUTO_INCREMENT`，并将审计人字段设为 `NOT NULL`，与框架默认主键策略和自动审计填充契约一致；`hrm_employee_change` 仍只有创建审计三列。`idx_profile_id_no` 不唯一；`hrm_organization` 的自引用和所有外键均为 `RESTRICT`；`hrm_i18n_name` 无外键。完整语法与约束行为仍需真实 MySQL 8.4 验证，不能用 H2 通过代替。

### 5.5 外键与删除/更新行为

- 所有父子引用都带 `tenant_id`，因此跨租户引用被数据库拒绝；外键列和父键列同名同类型。
- 业务对象不物理删除，`ON DELETE RESTRICT` 防止误删有历史的组织、岗位、员工、雇佣、任职或异动；不建 `ON DELETE CASCADE`。历史解除修改应通过关闭有效期，而非删行。
- `hrm_organization.parent_id` 为自引用：根节点 NULL 时外键不检查；移动父节点只能改 `parent_id`，不允许改 `id/tenant_id`。移动后仍需应用校验环、启用状态与引用约束。
- `hrm_i18n_name.resource_id` 无外键是已知取舍；所有写入通过应用校验资源存活和类型；未来如需更严格可考虑按资源拆分名称表或增加约束，不采用数据库多态外键的变通写法。

### 5.6 数据库无法单独保证、必须由服务层保证的不变量

| 编号 | 不变量 | 校验时机/方式 | 违反时 |
| --- | --- | --- | --- |
| I1 | 组织树无自环/任意长度环，父节点同租户存在 | 新建、移动；从目标父沿 `parent_id` 上溯；事务内对组织树写操作加锁避免并发成环 | 409/业务冲突，不写入 |
| I2 | 停用组织无启用子组织、启用岗位、有效任职、有效雇佣法人引用 | 停用同一事务内查询引用；新引用也须先锁组织并确认启用 | 409 |
| I3 | 停用岗位无当前有效任职引用；岗位组织创建后不变 | 停用/更新服务；禁止通用字段更新 | 409/400 |
| I4 | 员工同一日期雇佣区间不重叠且至多一个有效雇佣；P0 至多一个未结束雇佣 | 写异动前锁员工互斥；查询该员工全部雇佣区间比较 `[start,end)`；保证调动的旧结束日 = 新生效日 | 409 |
| I5 | 在任员工每个生效日恰有一条有效主任职；任职与雇佣同员工；岗位归属组织 = 任职组织；日期期段合法 | 写任职的应用服务检查雇佣状态/员工一致/组织岗位启用与归属；异动成功后验算有效主职数量 | 409/400，事务回滚 |
| I6 | 经理任职有效且未关闭、不同人/不自指、无汇报环；有效下属不能指向将被关闭的主职；经理有效期覆盖下属有效期 | 新建/调动/离职事务内沿经理指针查环并检查下属；关闭任职前查 `report_to_assignment_id` 引用 | 409 |
| I7 | 同一员工同一日 P0 至多一次成功异动；异动后状态、结束日、前后 ID 与流水表语义一致 | 锁员工后查该员工 `effective_date` 是否已有流水；禁止同日重复；服务统一写入避免多处手工拼装 | 409 |
| I8 | `employment_status=LEFT` ⟺ 已办理结束且 `end_date` 非空；非 LEFT 行 `end_date` 为空；转正只能由 PROBATION 到 ACTIVE | 只通过受控服务更新状态；读取状态时以日期区间解释历史 | 409；如需更强一致性可后续加 CHECK，但 P0 行为以服务为准 |
| I9 | 姓名翻译的 locale 合法、同资源同语言唯一、不能孤立指向不存在资源；员工姓名/备注不翻译 | 写入前校验 locale（框架 I18n 支持列表）和资源；调用命名服务而非直接操作 i18n 表 | 400/404/409 |
| I10 | 异动流水只追加；证件号同时密文/摘要成对存在；HMAC 仅等值索引不唯一 | 服务方法不暴露更新删除；加密组件同时生成密文和摘要；持久化前校验成对 | 代码审查/测试；CHECK 兜底成对 |

### 5.7 事务、并发与幂等控制

**事务边界：**

- 每个写用例（组织/岗位/员工资料/异动）为一个 HRM 模块数据源上的读写事务；`@Transactional` 必须绑定 HRM 使用的事务管理器（共享库时为框架模块事务管理器），禁止在一个事务里混合 IAM/其他业务数据源。
- 同一事务内顺序：加锁并重新加载 → 校验状态与业务规则 → 持久化业务行 → 追加异动流水（若为异动）→ 通过 `EventPublisherFactory.forModule("snail-platform-hrm")` 发布 Outbox 事件 → 提交。任一失败全部回滚；禁止先提交业务再单独发事件。
- 失败异常由应用服务转换为 `SnailException(HrmErrorCode, args)`，避免把数据库外键/唯一键原名泄漏给调用方；唯一键/死锁等按约定归类为稳定冲突错误（可重试错误返回明确提示，不伪报成功）。

**并发控制：**

1. 异动类写操作先对 `hrm_employee` 主行 `SELECT ... FOR UPDATE`（带租户条件）作为员工级写互斥；同员工并发调动/转正/离职/再入职串行化。组织层次、岗位停用等与任职创建并发时，对受影响的组织/岗位行加锁或同事务校验，避免“一边停用、一边新建有效任职”。
2. 日期区间不能靠数据库排斥约束；服务在持有员工锁后读取该员工全部雇佣/任职区间，用半开区间比较检测重叠。MySQL 默认重复读下仅 `SELECT` 无锁不能防止两个并发事务同时看到空结果并插入，因此锁是必需的。
3. 组织移动/新父节点变化要防并发成环。P0 写组织树时对同租户组织树写路径加互斥（例如在事务中锁定该租户组织范围/根记录并重新检查从目标父到根的路径；实现可采用对相关组织行 `FOR UPDATE`），不能只用无锁缓存判断。
4. 普通资料更新用 `version` 乐观锁：`UPDATE ... WHERE id=? AND tenant_id=? AND version=?`，影响 0 行则重新加载并返回冲突，不悄悄覆盖他人更新。异动更新也带版本校验；异动流水本身不更新。
5. 高并发下可能发生死锁/锁等待超时；应用不吞掉，事务回滚后按框架约定映射为可重试冲突，由调用方以同一 `request_id` 重试，不产生半成品。连接池、隔离级别保持框架 MySQL 配置，不在 HRM 另设。

**幂等语义：**

- 幂等键仅 `request_id`（请求头 `Idempotency-Key`），租户内唯一；相同键的首次成功结果持久化在 `hrm_employee_change`，后续重复请求查出原异动并返回相同业务结果（含相同异动 ID、雇佣/任职 ID、生效日、状态），不比较也不重新执行请求体。
- 若相同键被不同员工/不同异动类型/不同生效日/明显不同业务意图复用，返回 `hrm.change.idempotency-conflict`，不返回他人结果；并发同键依靠唯一键 `uk_change_request` 兜底，捕获冲突后在新事务读回首次成功结果，首次尚未提交则等待/重试，绝不重复写业务行。
- 同员工同一天第二次不同请求异动返回 `hrm.change.same-day-conflict`；不要为“重试”生成新 `request_id`，否则会变成新的业务请求。组织/岗位等非异动写接口不承诺业务幂等，使用乐观锁/唯一性校验防止重复创建（编码已存在返回冲突）。
- 事件消费幂等由框架 Inbox 按 eventId 保证；HRM P0 不实现外部业务消费。

### 5.8 已生效记录、更正与历史回放

- 异动不删除旧任职，不覆盖旧雇佣法人：同法人调动 = 关闭旧 `valid_to=E` + 新增 `valid_from=E`；跨法人调动 = 关闭旧任职/旧雇佣（旧雇佣 `end_date=E, LEFT`）+ 建立新雇佣（`start_date=E, ACTIVE`）和新主任职；离职 = 关闭全部当前任职，结束雇佣状态 `LEFT`。
- 业务日期回放统一按半开区间：查询日 D 的有效行满足 `from <= D AND (to IS NULL OR to > D)`。D=E 时旧行已结束、新行已开始；D=E-1 时旧行仍在、新行尚未生效。`employment_status` 用于当前办理状态/筛选，不可单独用来回放过去（例如历史某日员工当时可能是 ACTIVE，现在已是 LEFT）。
- P0 不支持倒签、撤回、销毁或重置历史。若操作人录入错误，本版只能由受控运维/数据更正流程在评审后处理（记录原因、备份、校验）；产品化的冲正/更正异动（新增反向流水、修正生效日、不物理改旧行）列 P1。不得通过更新 `hrm_employee_change` 或删除任职行“修复”。

### 5.9 Flyway 迁移与发布

建议迁移文件（名称在实现时按团队约定微调，版本号一经发布不复用、不改内容）：

| 迁移 | 内容 | 说明 |
| --- | --- | --- |
| `V1__create_hrm_tables.sql` | 7 张必需表 + 方案 A 的 `hrm_i18n_name`（已落地） | 从空库一次建好 P0 基线；发布前可合并整理，发布后不可重写已执行 SQL |
| `V2__init_hrm_outbox.sql` | 框架 Outbox 建表脚本（已落地为显式 `outbox_event`/`outbox_delivery` 表） | 使 Outbox 表与 HRM 表在同一 Schema；若 HRM 后续有本地订阅，再增加框架 `inbox-mysql.sql`；P0 HRM 只发布事件、不消费，不预先建无用 Inbox |

要求：

1. 迁移脚本位于 starter 迁移目录，由框架 Flyway 按 `snail-module.yml` 的 `migrations` 位置加载；不另建 Flyway/Liquibase 实例。应用当前全局 `spring.flyway.enabled=false` 是框架托管预期，不能误解为“不迁移”。
2. 每个脚本在真实 MySQL 8.4 上从空库、重复启动、幂等校验三种场景验证；H2 MySQL 兼容模式只能辅助，不能替代字符集/排序规则、外键、`CHECK`、锁、DDL 隐式提交的真实验证。
3. MySQL DDL 可能隐式提交，失败后不一定事务回滚；发布流程按“先备份/快照、先测试库、记录迁移版本、回退用向前修复脚本或恢复备份”为主，不在应用层假称能自动回滚 DDL。迁移失败要阻止应用启动/发布并保留日志。
4. 若已上线版本要加列/改约束，必须新写 `V<n>__<desc>.sql` 并评估锁表/回填；不得修改已经执行过的迁移文件内容或跳过版本。P0 的 D8/I1–I10 规则如未来调整，应同步评审并补迁移/测试，不在生产直接手改表。
5. 迁移权限与应用运行权限应分离（建议由发布账号执行迁移，运行账号最小 DML 权限；具体运维由部署方案确定），异动流水最好只授予 INSERT/SELECT 给运行账号（若不支持则依靠代码和审计），以减少误改历史风险。

### 5.10 名称方案 B（备选，未采用）

本项目已采用方案 A；以下仅保留方案 B 的备选说明，不用于当前实现：**不创建 `hrm_i18n_name`**，在组织、岗位主表各加一个规范中文名称列：

```sql
ALTER TABLE hrm_organization
    ADD COLUMN name VARCHAR(255) NOT NULL COMMENT '组织名称，默认中文规范名称' AFTER code;
ALTER TABLE hrm_position
    ADD COLUMN name VARCHAR(255) NOT NULL COMMENT '岗位名称，默认中文规范名称' AFTER code;
```

- 方案 B 下接口/事件的 `names` 映射可用单值 `name` 或 `zh-CN` 默认映射替代；枚举/错误文案仍必须通过消息资源国际化，不能因为主数据只有中文就不配置 `i18n/hrm/messages*.properties`。
- 采用方案 A 还是 B 必须在首次迁移前决定；不要同时建表和默认名称列造成两个事实源。若未来从 B 升级到 A，可新增迁移把 `name` 回填为 `zh-CN` 行，再停用旧列（需兼容窗口），不得直接删旧列破坏历史/接口。
- 两种方案都禁止用机器翻译自动填充正式名称；英文名必须由有权限的业务人员维护或按官方译名导入。

## 6 关键用例与实现时序

本章把第 4 章规则落到事务和代码编排上，下述类名与方法已按实际代码落位。

### 6.1 业务日与输入规范

- **业务日**：`HrmProperties.businessZone` 默认 `Asia/Shanghai`；`BusinessDateProvider.today()` 由框架 `SnailClock` 的 UTC 瞬时时间换算成业务时区日期，测试可注入固定 Clock。禁止直接使用 `LocalDate.now()`、`new Date()` 或机器默认时区，避免不同节点/时区得到不同“今天”。
- **P0 即时生效**：`ONBOARD/REGULARIZE/TRANSFER` 请求的 `effectiveDate` 必须等于服务端业务日；`OFFBOARD` 的 `lastWorkingDate` 必须等于业务日，其雇佣结束日/任职 `valid_to`/流水 `effective_date` 为次日。不相等返回 `hrm.change.invalid-date`；不得自动把未来/过去日期悄悄改成今天。
- **编码规范化**：组织/岗位 `code` 去除首尾空白并转大写，匹配 `^[A-Z][A-Z0-9_-]{0,63}$`；工号 `employeeNo` 去除首尾空白但保留业务大小写，匹配 `^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$`（如需中文工号，在需求评审调整，不在实现中私自放宽）；姓名去除首尾空白但不做翻译或音译；备注/原因编码限制长度并按 UTF-8 字符语义校验。
- **DTO 分层**：请求/响应为独立 Record 或不可变 DTO，不直接暴露 PO/Entity；所有 ID 在 API JSON 中按框架约定用字符串、服务端绑定为 `Long`；日期 `yyyy-MM-dd`，时间用 ISO-8601 UTC。只允许白名单字段写入，`tenantId/creatorId/creatorName/updaterId/version` 等审计与归属字段不接受请求体伪造（更新所需的 `version` 除外）。
- **输入校验**：Bean Validation 只做格式/长度/必填，业务状态、引用一致性、日期关系由应用/领域服务检查；不把“查库后才能判断”的规则伪装成注解。对 `profile.idNo` 等敏感字段的 DTO 覆写 `toString()` 脱敏，校验异常消息不得回显原值。

### 6.2 通用写事务与锁顺序

```mermaid
sequenceDiagram
    autonumber
    participant C as 调用方
    participant W as REST/Application Service
    participant TX as HRM 事务(读写)
    participant DB as MySQL snail_platform_hrm
    participant O as framework-event Outbox
    C->>W: 请求 + JWT + Idempotency-Key
    W->>W: 认证/权限/格式校验；从上下文取租户、操作人、业务日
    W->>TX: 开启模块事务
    TX->>DB: 按固定顺序加锁并重新读取当前状态
    TX->>TX: 检查幂等/状态/日期/环/引用/结束日
    TX->>DB: 写业务行（员工/雇佣/任职/流水/名称）
    TX->>O: 同事务写 Outbox（EventPublisherFactory.forModule）
    alt 全部成功
        TX-->>W: 提交
        W-->>C: 201/200 + 业务结果
    else 校验/持久化/发布失败
        TX-->>W: 回滚业务行与 Outbox
        W-->>C: 稳定错误码（不泄露 SQL）
    end
```

1. 进入应用服务前完成框架 JWT 认证及方法/接口权限校验；权限码只从可信平台主体权限集读取，不从请求头自定义角色名推导。
2. 事务内加锁顺序固定为：员工主行 → 该员工雇佣行（按 ID 升序）→ 该员工任职行（按 ID 升序）→ 目标组织/岗位行（按 ID 升序）。组织/岗位主数据写与引用它们的异动写都需对引用行做互斥/校验，按同一顺序取锁减少死锁。只读查询不加写锁。
3. 所有状态判断必须基于加锁后重新读取的值，不能用事务外查询得到的快照；乐观锁用于非异动类主数据更新，异动类以员工行锁串行化同员工写操作。
4. 事务通过框架模块事务管理器开启（`@Transactional` 绑定正确的 HRM/模块事务管理器）；Outbox 发布器必须在同一事务内取得。若应用事件监听器异步执行，视为事务外，不能在监听器内改写原事务结果。
5. 提交成功后返回；Outbox 投递由框架 Relay 异步完成，业务不等待订阅方。回滚时业务和 Outbox 均不应残留；若进程在提交后、Relay 前崩溃，由 Outbox 持久化保证最终重试（至少一次）。
6. 对已知唯一键/外键/锁超时/死锁做异常翻译：可在同一请求安全重试的锁冲突由调用方使用相同幂等键重试；业务规则违反返回明确 409，不把 SQLState/表名返回给前端。

### 6.3 组织与岗位用例

| 用例 | 事务内核心步骤 | 关键失败分支 |
| --- | --- | --- |
| 新建组织 | 规范化编码/名称 → 查唯一编码 → 若指定父则锁父并确认存在/启用 → 插入 `ENABLED` 节点与各 locale 名称（方案 A）→ 发布 `organization.created.v1` | 编码重复 409；父不存在/已停用 409；locale 不支持 400 |
| 修改组织基本信息 | 锁组织行→校验版本→允许字段：名称（对应 locale）、排序；`code/id/parent/orgType` 不走此接口；无实际变化返回当前详情且不增版本、不发事件；更新版本→发布 `organization.updated.v1` | 版本冲突 409；P0 不开放 `orgType` 修改 |
| 移动组织 | 锁租户组织树相关行（至少目标父与新父路径）→ 确认节点与目标父存在、目标父启用、目标父不是自身/后代（沿父指针上溯检测）→ 更新 `parent_id/sort` → 发布 `organization.updated.v1` | 任意长度环 409；目标父停用 409；并发成环靠互斥/锁防止 |
| 停用/启用组织 | 锁组织行→停用时检查无启用子节点、无启用岗位、无当前有效任职、无有效/未结束雇佣且该组织仍作为 `legal_entity` 被引用→置 `DISABLED`；启用时父必须启用→写事件 | 存在引用 409；已停用幂等返回当前状态或冲突按统一约定，建议重复动作返回 200 + 当前快照且不发事件，避免重复事件 |
| 岗位新建/修改/启停 | 按组织规则同样处理；新建/启用前锁所属组织并确认启用；岗位 `org_id` 不可变；停用前查当前有效任职引用；所有修改用版本乐观锁 | 组织停用/岗位不匹配/被有效任职引用 409 |

说明：`orgType` 的父子合法性策略暂不写死；若评审确定“仅某几类可挂在某类下”，在 `OrganizationTreePolicy` 中集中实现并配测试。组织/岗位名称（方案 A）与主体、事件在同一事务维护；读取时按 4.7 回退，不把回退值回写数据库。

### 6.4 入职与再次入职

**首次入职 `POST /employee-changes/onboard`（需要的权限见第 7 章）**

1. 校验 `effectiveDate == 业务日`；规范化 `employeeNo/name/code`；必填 `legalEntityId/orgId/positionId/employmentType`，可选 `probationEndDate/reportToAssignmentId/reasonCode/remark/profile`。`probationEndDate` 若提供必须晚于入职日（DB 的 `>=` 是兜底，业务不接受当天结束的试用期）；如业务允许当天转正，需先评审取消同员工同日仅一次异动限制。
2. 取得/重复检查幂等键（见 6.7）；在事务中锁目标组织/岗位并确认：法人存在/启用/类型 `LEGAL_ENTITY`；任职组织与岗位存在/启用且岗位属于该组织；如指定汇报经理，其任职有效、同租户、未关闭、属于启用员工，且经理本人当前有效雇佣/任职合法。
3. 首次入职：确认 `employeeNo` 不存在 → `INSERT hrm_employee`（version=0、deleted=0）→ 可选插入 profile（无敏感资料则不建行）。再次入职不得走此接口重复创建员工，必须走 `rehire`。
4. 确定入职状态：提供 `probationEndDate` 且晚于入职日 → `PROBATION`，否则 `ACTIVE`。插入 `hrm_employment`：`start_date=E`、`end_date=NULL`、`legal_entity_id=目标法人`。
5. 插入 `hrm_employee_assignment`：`employee_id`、`employment_id` 为新行，`org_id/position_id` 为目标值，`is_primary=1`，`report_to_assignment_id` 为校验通过的经理任职或 NULL，`valid_from=E`、`valid_to=NULL`。
6. 追加 `hrm_employee_change`：`change_type='ONBOARD'`、`effective_date=E`、`request_id`；from 雇佣/任职与 from_status 为 NULL；to 雇佣/任职为新 ID，to_status 为入职状态。`rehire=false`。同一事务发布 `snail.hrm.employee.onboarded.v1`（若是再入职接口则发布 `snail.hrm.employee.rehired.v1`）。
7. 提交后返回结果。首次 HTTP 201。

**再次入职 `POST /employee-changes/rehire`**

- 输入已存在 `employeeId`，其余雇佣/任职字段同首次入职，但不接受重复 `employeeNo/name` 覆盖；如需更正姓名先走员工基本信息维护。`effectiveDate` 同样必须等于业务日。
- 前置：员工存在且不是从未入职的脏数据；该员工所有雇佣均已结束（`end_date` 非空/状态 `LEFT`），没有未关闭任职，`employee_no` 不变。否则返回 `hrm.employee.not-rehirable` 或相应状态冲突。
- 同一事务新建雇佣与主任职、追加 `change_type='ONBOARD'` 流水（数据库枚举不新增 REHIRE，事件用 rehire 事件并携带 `rehire=true`），复用同一 `employee_id/employee_no`；历史行不修改。若该员工存在任何同日成功异动，按 6.7 同日规则拒绝。
- `profile` 未在再入职接口重复传入；原有敏感资料继续归属同一员工，修改走受控 profile 接口。

### 6.5 转正 `POST /employee-changes/regularize`

1. 输入 `employeeId`、`effectiveDate`、可选原因/备注；`E=effectiveDate` 必须等于业务日。加锁员工并做幂等识别。
2. 读该员工当前唯一未结束雇佣（`end_date IS NULL`）；状态必须为 `PROBATION`；若已是 `ACTIVE` 或 `LEFT` 拒绝，不能把离职重新激活。确认存在当前有效主任职（`valid_to IS NULL`、`valid_from <= E`）。
3. 检查该员工在 `effective_date=E` 尚无成功异动流水（包括入离职、调动、上次转正）。设置雇佣 `employment_status='ACTIVE'`，不改 `probation_end_date`、`start_date`、法人、入职日期；任职、汇报经理不变但不可顺手改写。
4. 追加流水：`REGULARIZE`，雇佣前后同一 ID，主任职前后同一 ID，状态 `PROBATION → ACTIVE`；发布 `snail.hrm.employee.regularized.v1`。`probation_end_date` 可晚于/等于/早于 E，分别表示按期/提前/（若原计划过期仍可转正，业务建议记录原因）；系统不新建定时任务、不自动转正。

### 6.6 调动 `POST /employee-changes/transfer`

**请求字段**：`employeeId`、`effectiveDate`（=业务日）、`targetLegalEntityId`、`targetOrgId`、`targetPositionId`、`reportToAssignmentId`（键必须显式提供，可为 null）、可选 `reasonCode/remark`。`targetLegalEntityId` 必须显式传，不能从岗位或目标组织随意猜；同法人传当前法人的 ID，跨法人传另一个启用 `LEGAL_ENTITY`。业务若要求“任职组织必须属于雇佣法人子树”，需在评审中确认树归属语义后在 `OrganizationTreePolicy` 校验；P0 至少保证目标法人、组织、岗位存在且启用、岗位归属目标组织。

1. 校验日期、幂等键；锁员工、当前雇佣与任职；状态必须 `ACTIVE`（P0 不允许试用期员工调动，也不支持降级为其他状态）；无同日成功异动。目标组织/岗位/法人校验并锁引用行；若目标与当前完全相同（包括经理相同）返回 `hrm.change.not-allowed`，不制造空异动。
2. 汇报经理校验：若 `reportToAssignmentId` 非空，必须同租户存在、未关闭、员工有效，其任职/雇佣在 E 日有效；不能指向将被关闭的旧任职自身/其下级，沿指针回溯不得出现重复任职；其有效期至少覆盖新任职的开始日，并按第 4.5 节下属保护规则禁止挂到即将关闭的任职。若为 NULL 表示新任职无上级，需调用者明确传入。
3. **同法人调动**（`targetLegalEntityId == 当前 employment.legal_entity_id`）：
   - 旧主任职设 `valid_to=E`（其 `valid_from < E` 必须成立）；插入新主任职 `valid_from=E, valid_to=NULL`，同 `employee_id/employment_id`，目标 `org/position/report_to`，`is_primary=1`。旧任职原 `org/position/report_to` 不改。
   - 雇佣 ID/状态不变；追加 `TRANSFER` 流水：from/to 雇佣同一 ID，from/to 任职为旧/新 ID，状态 `ACTIVE→ACTIVE`；发布 `snail.hrm.employee.transferred.v1`。
4. **跨法人调动**（目标法人与当前不同）：
   - 旧主任职设 `valid_to=E`；旧雇佣设 `employment_status='LEFT', end_date=E`；插入新雇佣 `employee_id` 同、`legal_entity_id=目标法人`、`employment_type` 沿用当前雇佣（P0 跨法人调动不换用工类型；如需改为兼职等另立异动规则）、`employment_status='ACTIVE'`、`start_date=E`、`end_date=NULL`、`probation_end_date=NULL`；插入新主任职指向新雇佣，`valid_from=E`。
   - 追加一条 `TRANSFER` 流水：from 雇佣/旧任职、to 雇佣/新任职；`from_status=ACTIVE`、`to_status=ACTIVE`；发布 `snail.hrm.employee.transferred.v1`，载荷包含 from/to 法人和任职信息。旧雇佣的 `LEFT/end_date` 变化可在旧行与流水中双向追溯。
5. 关闭旧任职前必须检查 `report_to_assignment_id` 的下属引用；有未关闭的有效下属任职时拒绝，先逐个调动/解除其汇报关系。即使新主任职仍由同一人担任，也不自动迁移旧下属指针。
6. 所有修改后的日期不变量：旧 `[from,E)` 的 `from < E`，新从 E 开始；旧雇佣同法人不被更新结束日；跨法人旧 `start_date < E`、新 `start_date=E`；流水/业务/事件同提交。

### 6.7 离职、幂等与同日约束

**离职 `POST /employee-changes/offboard`**

1. 输入 `employeeId`、`lastWorkingDate`（必须=业务日）、可选 `reasonCode/remark`；`E=lastWorkingDate+1`。加锁员工并检查幂等；当前必须有未结束雇佣，状态为 `PROBATION` 或 `ACTIVE`；无同日成功异动；`lastWorkingDate` 不能早于任何当前有效任职的 `valid_from`（否则会产生负/零长度闭合，P0 数据应天然满足）。
2. 检查该员工当前所有未关闭任职（P0 应只有一条主任职，但按列表全部校验）：若任一任职是其他未关闭任职的 `report_to_assignment_id`，则存在直接下属，必须拒绝并提示先处理下属汇报关系；不自动改下属、不自动选代理经理。
3. 关闭所有未关闭任职：`valid_to=E`；结束当前雇佣：`employment_status='LEFT', end_date=E`；不改 `probation_end_date`、`start_date`、法人、入职时间。流水：`OFFBOARD`，`effective_date=E`，雇佣前/后同一 ID，主任职旧 ID→NULL，`from_status` 为旧状态（PROBATION 或 ACTIVE），`to_status=LEFT`；发布 `snail.hrm.employee.offboarded.v1`。
4. 生效语义：`E` 是最后工作日次日，所以历史日期回放 `D < E` 时仍可查到旧在职与任职；`D >= E` 时不再有效。但雇佣行 `employment_status` 立即为 `LEFT`，它反映当前办理状态；读取历史/花名册必须结合 `[start_date,end_date)`，不能用状态列回放过去。P0 当日入职随后离职等会被同日规则拦截。
5. 离开后 P1 才考虑离职后账号处置：HRM 只发事件，由 IAM 决定冻结/回收，不直接写 IAM，也不自动删除历史档案和账号。

**幂等与并发的统一处理顺序（异动服务模板）：**

```
1. 规范化 Idempotency-Key 并校验长度；缺失 -> 400。
2. 开事务，按员工加锁；查询 (tenant_id, request_id) 是否已有成功流水：
   a. 有：比较该流水的 change_type/employee_id/effective_date/核心目标
      （to 雇佣与任职 ID、目标组织/法人等能从结果推导的意图）；
      一致 -> 返回原结果(replayed=true)；不一致 -> hrm.change.idempotency-conflict。
   b. 无：以当前业务日做业务校验（同日已有其他成功流水则 same-day-conflict）。
3. 执行业务写（同事务）；追加流水时由 uk_change_request 兜底。
4. 若插入遇到 request_id 唯一冲突（同键并发）：整个事务回滚，新事务查询首次成功结果；
   仍未读到则按有限次数短暂重试/返回可重试冲突，不在失败事务中继续写。
5. 其他并发写同员工由员工行锁串行化；不同幂等键同日只允许先提交者成功。
```

- 幂等比较以“业务意图”而非完整原始 JSON 做判断：同键同员工/同类型/同日/同目标但仅备注差异按重试返回首次结果，不覆盖首次备注；若想严格全量比对需新增请求摘要列，P1 考虑。任何同键但不同员工/类型/日期/目标的结果都拒绝，不返回他人数据。
- 重复请求不因数据库唯一键冲突变成 500；不重复发布事件，因为首次事务已提交一次且重放直接返回不进入发布。
- 重新入职接口也适用同样的流水幂等；不同请求意图但相同员工同日返回 `hrm.change.same-day-conflict`。

### 6.8 读取模型与日期回放

| 读用例 | 语义与实现要点 |
| --- | --- |
| 组织树 | 读取当前组织行（停用节点按参数排除；若包含停用，仍按父子树展示并标注状态），组装树；不按历史回放组织名称/层级，因 P0 无组织版本。名称按请求 locale 批量回退 |
| 当前员工列表 | 默认 `asOf=业务日`；先按关键字/组织页查询有效主任职与雇员，再批量装配组织/岗位名称/雇佣状态；只返回基本信息，不含 profile 敏感字段 |
| 某日花名册 | 输入 `asOf`，返回 `start_date <= asOf && (end_date IS NULL OR end_date > asOf)` 的雇佣及 `valid_from <= asOf && (valid_to IS NULL OR valid_to > asOf)` 的主任职；可按组织过滤（若含子树，先解析组织当前树；历史组织树不保证可回放，应在接口说明中标注限制） |
| 组织在职人数 | 在上述有效任职集合上按 `org_id` 聚合，仅计主任职与有效雇佣；是否包含试用、兼职按查询参数/业务口径，默认含 PROBATION+ACTIVE 的主任职员工；不按 `employment_status` 列过滤历史 |
| 员工任职经历/异动历史 | 按 `employeeId` 分页/时间线查雇佣、任职、流水；流水按 `effective_date,id` 排序；显示异动前后 ids、操作人姓名快照、原因文案、备注，不允许修改 |
| 试用期到期人员 | 查 `employment_status='PROBATION'` 且当前未结束雇佣、`probation_end_date` 在指定闭区间内的员工；这是“当前仍在试用期的计划到期”工作清单，历史回放不依赖它；转正后状态 ACTIVE 自动移出，计划日期保留但实际转正取流水 |
| 某经理下属 | 给定经理任职 ID + asOf，查 `report_to_assignment_id=?` 且有效任职/有效雇佣；返回下属员工与任职摘要，不返回敏感资料 |

只读查询在同一事务快照内完成多表批量装配，避免页内逐条查询（N+1）；列表响应中 ID 一律字符串，日期 ISO 格式，不在列表中返回证件号、手机号、邮箱、住址。

## 7 接口设计

### 7.1 约定

- 模块内部 REST 契约统一前缀 `/api/v1/hrm`；对外经 `snail-erp-bff-admin` 暴露的最终前缀由 BFF 路由决定，但请求/响应和错误语义沿用本契约。接口使用 JSON UTF-8，日期 `yyyy-MM-dd`，时间 ISO-8601 UTC；认证 `Authorization: Bearer <JWT>` 由框架安全过滤器校验，无状态、不在 HRM 建立会话。
- 所有请求在可信安全上下文取得 `tenantId`、操作主体和权限；请求体即使多传 `tenantId/operator` 也不参与归属/审计。分页参数沿用框架 `PageQuery`（`pageNum` 从 1 开始，`pageSize` 默认 20、上限 200，由框架校验）；响应为框架 `ApiResponse<PageResult<T>>` / `ApiResponse<T>`，不直接返回 Mapper/Entity/IPage。
- 可写主数据更新必填 `version`，提交时与数据库行版本比较；更新成功 `version+1`。创建不得传版本。冲突返回 409 并提示刷新，不覆盖。
- 所有异动创建端点必须带请求头 `Idempotency-Key`（1–64 个 ASCII 可见字符，建议 UUID v4）；同一键的重试必须复用同一键。成功首次返回 HTTP 201，已成功幂等重放返回 200，`data.replayed=false/true`，业务 ID/结果一致；失败默认不占用成功幂等结果，修正输入后可使用相同或新键重试。服务端响应附框架 traceId。
- 不提供通用异动更新/删除、异动撤销、审批动作、前端文件导出接口；不提供员工直接 POST 建档绕过入职或在职状态更新的接口。

### 7.2 权限码清单

权限码由 IAM 授予/写入 JWT，HRM 只消费权限码，不硬编码角色名，不调用 IAM 内部类或账号表。`@RequiresPermission` 标注在 Controller 方法（或统一入口校验）上，列表/详情读与写分别授权。

| 权限码 | 覆盖动作 | 备注 |
| --- | --- | --- |
| `hrm:org:view` | 组织树、详情 | 可读组织名称/状态 |
| `hrm:org:create` | 新建组织 | |
| `hrm:org:update` | 修改名称/排序/基本信息 | 不含移动、启停 |
| `hrm:org:move` | 改变上级 | |
| `hrm:org:change-status` | 启用/停用组织 | 关键操作 |
| `hrm:position:view` | 岗位列表、详情 | |
| `hrm:position:create` | 新建岗位 | |
| `hrm:position:update` | 修改名称/排序 | |
| `hrm:position:change-status` | 启停岗位 | |
| `hrm:employee:view` | 员工列表、基本详情、雇佣/任职历史 | 不含敏感资料与报表查询 |
| `hrm:employee:update-basic` | 维护员工规范姓名 | 变更也需版本 |
| `hrm:employee-profile:view` | 查看敏感资料（解密证件号等） | 单独授权；需审计访问，禁止写日志 |
| `hrm:employee-profile:update` | 新增/更新敏感资料 | 单独授权；证件字段加密 |
| `hrm:change:view` | 异动历史/详情 | |
| `hrm:change:create` | 入职、再入职、转正、调动、离职 | 高权；如再入职另需 profile 权限时才传 profile 输入 |
| `hrm:report:view` | 花名册/人数/到期/下属等报表与汇总查询 | 报表查询统一要求此权限；查看基础员工档案仍要求 `hrm:employee:view` |

对象级组织数据范围（如仅本部门/本子树可见）P0 尚未获得业务规则与 IAM 数据范围声明，不在 HRM 偷偷实现角色分支；所有查询强制租户隔离，敏感权限单独控制。上线前若业务需要“经理只能看本部门”，应新增需求与数据范围设计，并让查询始终在服务端过滤。

### 7.3 组织与岗位接口

| 方法 | 路径 | 权限 | 请求/行为 |
| --- | --- | --- | --- |
| GET | `/api/v1/hrm/organizations/tree` | `hrm:org:view` | 可选 `rootId`、`includeDisabled`（默认 false）、`locale`；返回树节点快照，根节点不存在返回 404；节点带 id、code、orgType、status、sortOrder、parentId、按 Locale 解析后的显示名称。`includeDisabled=false` 时返回的树只包含启用节点；`rootId` 指向停用节点且未允许停用时按不存在/不可见处理；不返回“启用父节点下挂被筛掉的停用中间层”的断枝 |
| POST | `/api/v1/hrm/organizations` | `hrm:org:create` | body: `code`、`names`（方案 A；方案 B 为 `name`）、`orgType`、`parentId?`、`sortOrder?`；返回 201 详情 |
| GET | `/api/v1/hrm/organizations/{id}` | `hrm:org:view` | 返回单节点和管理详情；不存在 404 |
| PATCH | `/api/v1/hrm/organizations/{id}` | `hrm:org:update` | body 带 `version` 和可写字段（`names`/`sortOrder`），不允许 code/id/parentId/status/orgType；成功返回新版本 |
| POST | `/api/v1/hrm/organizations/{id}/move` | `hrm:org:move` | body: `targetParentId`（可 null 表示移为根）、可选 `sortOrder`、`version`；返回移动后节点 |
| POST | `/api/v1/hrm/organizations/{id}/enable` `/disable` | `hrm:org:change-status` | body: `version`；符合规则时幂等返回当前状态；不允许借接口改其他字段 |
| GET | `/api/v1/hrm/positions` | `hrm:position:view` | 查询 `orgId?`、`status?`、`keyword?`、`pageNum/pageSize`；分页岗位摘要（orgId/orgName/id/code/status/sortOrder） |
| POST | `/api/v1/hrm/positions` | `hrm:position:create` | body: `orgId`、`code`、`names`（或 `name`）、`sortOrder?`；201 |
| GET | `/api/v1/hrm/positions/{id}` | `hrm:position:view` | 详情 |
| PATCH | `/api/v1/hrm/positions/{id}` | `hrm:position:update` | `version` + `names`/`sortOrder`；不能改 orgId/code/status |
| POST | `/api/v1/hrm/positions/{id}/enable` `/disable` | `hrm:position:change-status` | `version`；返回当前状态 |

`names` 为合规 locale→非空名称的 JSON 对象（至少可只传一个；更新时按 locale 增量更新，某 locale 删除名称需业务确认，不物理删历史）；本项目采用方案 A。

### 7.4 员工与敏感资料接口

| 方法 | 路径 | 权限 | 请求/行为 |
| --- | --- | --- | --- |
| GET | `/api/v1/hrm/employees` | `hrm:employee:view` | 查询 `keyword?`（匹配工号/姓名）、`orgId?`、`asOf?`（默认业务日）、`pageNum/pageSize`；默认仅当前有效员工；返回摘要：id、employeeNo、name、orgId/orgName、positionId/positionName、employmentId、employmentStatus（含按 asOf 判断是否有效）、validFrom；不含 profile |
| GET | `/api/v1/hrm/employees/{id}` | `hrm:employee:view` | 基本档案（id/employeeNo/name/创建更新审计摘要）；不内联证件/联系方式 |
| PATCH | `/api/v1/hrm/employees/{id}` | `hrm:employee:update-basic` | body: `version`、`name`（仅规范姓名可改）→ 返回新版本；发布 `employee.updated.v1`，不发送 profile 内容 |
| GET | `/api/v1/hrm/employees/{id}/profile` | `hrm:employee-profile:view` | 返回解密后的敏感资料视图 + version；无档案 404；调用记录审计日志（操作人/员工/时间/用途，不打印字段值）；解密失败 503/稳定错误，不返回密文或密钥信息 |
| PUT | `/api/v1/hrm/employees/{id}/profile` | `hrm:employee-profile:update` | upsert：档案不存在时可不带 `version`（或传 null），仅当不存在才创建；档案已存在时须带当前 `version`，版本缺失/过期返回 409。body: genderCode、birthDate、mobile、email、idType、idNo（明文仅传输/内存，转成密文与摘要）、version；校验 idType/idNo 成对；返回摘要，不回显完整 idNo（只回脱敏尾号） |
| GET | `/api/v1/hrm/employees/{id}/employments` | `hrm:employee:view` | 返回全部雇佣记录（法人、类型、状态、起止、试用计划），按开始日倒序；历史 LEFT 行标注原因由流水查询获得 |
| GET | `/api/v1/hrm/employees/{id}/assignments` | `hrm:employee:view` | 返回任职历史：org/position/reportTo、validFrom/validTo、employmentId、isPrimary；可按 `asOf?` 仅取该日有效主任职，默认返回全部历史；`asOf` 与历史参数互斥规则明确：默认全部，传 asOf 则按半开区间过滤 |
| GET | `/api/v1/hrm/employees/{id}/changes` | `hrm:change:view` | 分页异动流水 `pageNum/pageSize`，过滤 `changeType?`、`fromDate?`、`toDate?`；字段含 changeId、type、effectiveDate、reasonCode/reasonText、remark、操作人快照、前后 ids/status；按 effectiveDate、id 排序；不修改 |

**资料 upsert 的乐观锁约定**：首次创建 `PUT` 时请求体不带 `version` 或传 `null`，仅当档案不存在才创建；若已存在却未带当前版本，返回 409 提示先读取，避免覆盖。更新带 `version`，成功后递增。响应只回脱敏结果（如 `idNoMasked` 最后若干位，不返回明文），详情 GET 在专门权限下可解密显示；`PUT` 不返回完整证件号。敏感 DTO 不出现在日志、trace、事件中。

### 7.5 异动创建接口与请求示例

| 方法/路径 | 权限 | 请求字段（JSON） |
| --- | --- | --- |
| POST `/api/v1/hrm/employee-changes/onboard` | `hrm:change:create`（若含 `profile` 还需 `hrm:employee-profile:update`） | `effectiveDate`、`employeeNo`、`name`、`legalEntityId`、`orgId`、`positionId`、`employmentType`、`probationEndDate?`、`reportToAssignmentId?`、`reasonCode?`、`remark?`、`profile?`（同 profile upsert 的字段，不含 version） |
| POST `/api/v1/hrm/employee-changes/rehire` | `hrm:change:create` | `employeeId`、`effectiveDate`、`legalEntityId`、`orgId`、`positionId`、`employmentType`、`probationEndDate?`、`reportToAssignmentId?`、`reasonCode?`、`remark?` |
| POST `/api/v1/hrm/employee-changes/regularize` | `hrm:change:create` | `employeeId`、`effectiveDate`、`reasonCode?`、`remark?` |
| POST `/api/v1/hrm/employee-changes/transfer` | `hrm:change:create` | `employeeId`、`effectiveDate`、`targetLegalEntityId`、`targetOrgId`、`targetPositionId`、`reportToAssignmentId`（必须显式出现的 nullable 字段）、`reasonCode?`、`remark?` |
| POST `/api/v1/hrm/employee-changes/offboard` | `hrm:change:create` | `employeeId`、`lastWorkingDate`、`reasonCode?`、`remark?` |

**示例 1：入职（含可选敏感资料，字段值仅为演示）**

```json
{
  "effectiveDate": "2026-12-25",
  "employeeNo": "E20260001",
  "name": "张三",
  "legalEntityId": "1001",
  "orgId": "2001",
  "positionId": "3001",
  "employmentType": "FULL_TIME",
  "probationEndDate": "2027-03-25",
  "reportToAssignmentId": null,
  "reasonCode": "NEW_HIRE",
  "remark": "首次入职"
}
```

**示例 2：跨法人调动**

```json
{
  "employeeId": "5001",
  "effectiveDate": "2026-12-25",
  "targetLegalEntityId": "1002",
  "targetOrgId": "2011",
  "targetPositionId": "3011",
  "reportToAssignmentId": "9201",
  "reasonCode": "BUSINESS_TRANSFER",
  "remark": "业务需要跨法人调动"
}
```

**示例 3：离职（业务日 2026-12-25，结束日 E=2026-12-26）**

```json
{
  "employeeId": "5001",
  "lastWorkingDate": "2026-12-25",
  "reasonCode": "PERSONAL",
  "remark": "个人原因"
}
```

**成功响应 `data`（统一模型 `EmployeeChangeResult`，外层由 `ApiResponse` 包装）**

```json
{
  "changeId": "800001",
  "changeType": "TRANSFER",
  "rehire": false,
  "employeeId": "5001",
  "employeeNo": "E20260001",
  "effectiveDate": "2026-12-25",
  "fromEmploymentId": "6001",
  "toEmploymentId": "6002",
  "fromPrimaryAssignmentId": "7001",
  "toPrimaryAssignmentId": "7002",
  "fromStatus": "ACTIVE",
  "toStatus": "ACTIVE",
  "replayed": false
}
```

说明：`OFFBOARD` 的响应 `effectiveDate` 是雇佣结束日 `E=最后工作日次日`；`ONBOARD/REHIRE` 的 `effectiveDate` 是入职日。字段名 `rehire` 与流水 `change_type` 的 ONBOARD 不冲突：前者是接口/事件事实区分，后者是数据库契约枚举；不要把 ONBOARD 改成 REHIRE 导致 DDL CHECK 与历史口径不一致。

### 7.6 查询/报表接口

| 方法/路径 | 权限 | 查询参数与响应 |
| --- | --- | --- |
| GET `/api/v1/hrm/reports/roster` | `hrm:report:view` | `asOf`（必填或默认业务日）、`orgId?`、`employmentStatus?`（按 asOf 有效口径过滤时可选 `PROBATION/ACTIVE` 当前状态是否生效；建议不暴露原始状态过滤，改用 `includeProbation` 默认 true）、`pageNum/pageSize`；返回某日花名册行：employeeId/No/Name、employmentId、legalEntityId、orgId、positionId、reportToAssignmentId、入职日期、状态（as-of 解释），不含敏感资料。若 orgId 传根是否包含子树由参数 `includeSubtree` 明确，默认 false；子树按当前组织树解析并注明非历史树 |
| GET `/api/v1/hrm/reports/org-headcount` | `hrm:report:view` | `rootOrgId?`、`asOf?`、`includeProbation?` 默认 true；返回 `orgId, headcount` 列表（仅有效主任职员工，按 orgId 聚合；人员跨组织统计口径按任职组织） |
| GET `/api/v1/hrm/reports/probation-due` | `hrm:report:view` | `dueFrom`、`dueTo`（都必填，dueFrom<=dueTo，限制单次跨度由实现常量/框架约定上限）、`orgId?`、`pageNum/pageSize`；返回当前 PROBATION 且未结束雇佣员工的到期清单：employeeId/No/Name、orgId/positionId、employmentId、startDate、probationEndDate；结果不为自动转正任务 |
| GET `/api/v1/hrm/assignments/{id}/subordinates` | `hrm:report:view` | `asOf?` 默认业务日；返回直接下属的当前有效任职摘要（employeeId/No/Name、assignmentId、orgId/positionId、validFrom、reportToAssignmentId）；不是递归全部层级；不存在/已关闭是否返回空或 404 统一：不存在的任职 404，存在但无下属返回空页 |

说明：报表统计口径与数据范围在评审中需业务确认；本版不把“全集团”“按编制”等未定义规则写入实现。普通查询采用分页 `PageResult`，聚合 headcount 列表不分页但组织总量受控、若业务规模大可后续分页。

### 7.7 错误码与异常映射

错误码枚举放 HRM API/领域错误定义处（实现落 `HrmErrorCode`，遵循框架 ErrorCode 的 `code/messageKey/defaultHttpStatus`），消息键最终进入 `classpath:i18n/hrm/messages*.properties`。错误响应由框架统一处理 `SnailException`，`data` 可含字段错误列表（path/code/arguments），不回显敏感输入、堆栈或 SQL。

| 错误码（消息键） | HTTP | 典型触发 |
| --- | --- | --- |
| `hrm.request.invalid` | 400 | 参数格式/长度/必填/非法枚举值；Bean Validation 聚合 |
| `hrm.locale.unsupported` | 400 | 维护/查询的名称 locale 不在支持范围或非法 BCP 47 |
| `hrm.organization.parent-disabled` | 409 | 新建/移动/启用时父节点停用或不存在（不存在可 404；统一 409 更利前端处理，接口文档固定映射） |
| `hrm.organization.code-exists` | 409 | 租户内组织编码已存在 |
| `hrm.organization.not-found` | 404 | 组织 ID 不存在（含跨租户不可见） |
| `hrm.organization.cycle` | 409 | 移动到自身/后代形成环 |
| `hrm.organization.has-references` | 409 | 停用仍有启用子节点/启用岗位/有效任职/有效法人雇佣，或有引用不能改类型 |
| `hrm.position.not-found` | 404 | 岗位不存在 |
| `hrm.position.code-exists` | 409 | 岗位编码重复 |
| `hrm.position.has-references` | 409 | 岗位被当前有效任职引用仍要停用 |
| `hrm.position.org-mismatch` | 400 | 任职岗位归属组织 ≠ 任职组织；或岗位所属组织不合法 |
| `hrm.employee.not-found` | 404 | 员工不存在 |
| `hrm.employee.employee-no-exists` | 409 | 首次入职工号已存在 |
| `hrm.employee.not-rehirable` | 409 | 再入职时仍存在未结束雇佣/任职或员工从未入职成功等 |
| `hrm.employment.not-found` | 409 | 转正/离职/调动当前有效雇佣缺失（数据不一致或员工已离职） |
| `hrm.employment.invalid-state` | 409 | 如转正不是 PROBATION；调动不是 ACTIVE；离职已 LEFT |
| `hrm.assignment.not-found` | 404/409 | 指定任职/经理任职不存在（404）；当前主任职缺失（409 数据冲突） |
| `hrm.assignment.manager-invalid` | 409 | 汇报经理任职已关闭/过期/未启用/日期不覆盖 |
| `hrm.assignment.manager-cycle` | 409 | 自汇报或任意长度汇报环 |
| `hrm.assignment.has-reportees` | 409 | 调动/离职关闭任职时仍有未关闭下属引用 |
| `hrm.change.invalid-date` | 400 | P0 日期不等于业务日、试用结束日不合法、due 区间非法、lastWorkingDate 早于任职开始 |
| `hrm.change.not-allowed` | 409 | 无变化调动、状态/precondition不允许的异动；详见 `messageArgs` 给出具体原因 |
| `hrm.change.same-day-conflict` | 409 | 同员工同业务日已有其他成功异动 |
| `hrm.change.idempotency-conflict` | 409 | 相同幂等键被用于不同员工/类型/日期/目标 |
| `hrm.profile.id-type-required` | 400 | 提供证件号但缺少合法 idType，或成对字段不合法 |
| `hrm.profile.not-found` | 404 | GET profile 时无档案 |
| `hrm.persistence.concurrent-conflict` | 409 | 乐观锁版本不匹配、死锁/锁冲突等可重试并发冲突 |
| `hrm.crypto.unavailable` | 503 | 加解密组件或密钥不可用（不透露密钥细节） |

映射原则：SQL 唯一键冲突若为业务预期（编码/工号/request_id）翻译成对应 409；预期 FK `RESTRICT` 违背翻译成相应引用冲突 `has-references` 或 `not-found`，不得把底层错误名暴露；未知持久化异常按框架内部错误处理并只留在安全日志。HTTP 401/403 由框架安全过滤器与权限处理返回，不在 HRM 业务错误枚举重复定义。

### 7.8 通用操作日志接入设计

> 本节为《菜单管理与操作日志-详细设计》并入 HRM 的接入约定。通用操作日志的框架切面、IAM Sink、菜单管理与审计查询完整设计见 IAM 详细设计 §13。

1. **覆盖范围**：HRM 写操作（组织/岗位维护、员工入职/转正/调动/离职/再入职等异动、敏感资料维护）在后续补齐时统一通过 `framework-web` 的 `@OperationLog` 声明式留痕（现状见本节第 8 条）。操作日志是“谁在何时对哪个对象做了什么、成功与否”的审计记录，不替代 Outbox 领域事件、不参与业务状态机、不进入 HRM 业务表。
2. **落库路径**：HRM 只添加注解，不依赖 `iam-core`、不新增表、不直接写 IAM 表。`OperationLogAspect` 采集可信安全上下文（操作人、租户、traceId）、参数摘要、耗时与结果，调用 `OperationLogSink`。IAM 默认 `IamOperationLogSink` 在租户上下文经 `writeTenantEvent` 写 `iam_audit_log(tenant_id=当前租户, event_type=OPERATION)`，无租户上下文经 `writePlatformEvent` 写平台级事件（`tenant_id=NULL`）；`result=SUCCESS/FAILURE`，`detail` 含 `module/action/targetType/targetId/args/elapsedMs/failureHint/traceId`。
3. **标注规范（后续补齐时执行）**：
   - `module = "hrm"`；`action` 采用 `资源:动作`（如 `org:create`、`position:update`、`employee:onboard`、`employee:transfer`、`employee:offboard`）；
   - `targetType` 使用稳定聚合名（`Organization`、`Position`、`Employee`、`Profile` 等）；`targetSpEL` 指向方法入参中的目标 ID/请求对象字段（如 `#a0`、`#request.id`），不得把敏感值写入 `targetId`；
   - 仅标注写操作；查询/导出不默认记录。失败请求同样由切面记录 `FAILURE`（`failureHint` 为异常简单类名，不含异常消息/堆栈）。
4. **脱敏与截断**：切面默认掩码字段名 `password/oldPassword/newPassword/secret/token/credential/privateCipher`，并通过注解 `mask` 补充 HRM 独有字段（如 `idNo`、`idNoCipher`、`phone`、`email`、`bankAccount` 等，以实际 DTO 为准）；敏感值不得进入 `targetId`/`action`。参数序列化超过 `snail.operation-log.max-detail-length`（默认 2000）截断并标记。业务方法不得把 `@OperationLog` 当作脱敏的唯一手段，日志/异常堆栈/事件仍须按 §9.2 禁止输出敏感值。
5. **隔离与失败语义**：操作日志成功或失败记录均不改变业务事务结果；切面捕获 Sink 异常仅 WARN 日志降级，不吞业务异常、不因审计写入失败回滚已成功业务。审计范围由 IAM Sink 按可信 `IamTenantContext` 决定，HRM 不通过请求体指定租户；HRM 日志不得包含其他租户数据。
6. **配置与开关**：`snail.operation-log.enabled`（总开关，默认 true，关闭时切面不装配）与 `max-detail-length`（默认 2000）为全局配置，由装配应用统一提供；IAM 平台表 `iam_audit_log` 已在白名单中，HRM 无需调整表或白名单。
7. **查询与权限**：审计集中经 IAM `GET /api/v1/iam/audit-logs` 查询，需 `iam:audit:view`；HRM 不提供独立操作日志查询接口。当前按 `eventType=OPERATION` 查询，`subjectKeyword` 按 `subject` 模糊匹配（OPERATION 的 subject 为操作人姓名），`module/action` 仅在 detail 中，不能直接按模块用户名/动作过滤；`scope=platform` 须显式 `eventType`；默认 `scope=tenant`。
8. **当前实现状态与待办**：通用切面与默认 Sink 已实现，IAM `AccountController`/`PasswordController` 已标注示范；HRM 当前没有 `@OperationLog` 标注，因此 HRM 操作不会自动进入操作日志表。后续补齐时按本节规范覆盖上述写接口，并补充 MockMvc/集成测试，验证成功/失败记录、掩码、Sink 降级与租户隔离；补齐前 HRM 仍以业务审计列、异动流水与安全审计日志作为审计依据。
9. **与 IAM 登录/菜单能力的边界**：账号创建、密码/登录、菜单与角色-菜单授权归 IAM（见 IAM 详细设计 §12、§13）；HRM 不保存密码、不调用登录/授权接口。HRM 若需展示操作人姓名，只依赖可信主体显示名，不反查 IAM 表；操作日志中的操作人/租户由框架上下文提供，不能伪造。

## 8 领域事件与集成契约

### 8.1 事件原则

- HRM P0 **只发布、不订阅**业务事件，不依赖 IAM 回传结果。组织、岗位、员工变更通过框架 Outbox 发布；事件载荷属于 `hrm-api` 的稳定契约，不放 Entity、PO、Mapper 或敏感资料。
- 事件命名遵循框架建议 `snail.<service>.<aggregate>.<event>.v<major>`，使用小写 ASCII 和连字符/点分隔；以下名称须在实现时通过 `EventTypes` 规则校验。`.v1` 为 P0 契约，不预造未实现事件。
- 发布必须发生在业务写事务内：`EventPublisherFactory.forModule("snail-platform-hrm")` 取得发布器，在业务行插入/更新、流水追加之后调用 `publish(...)`；Outbox 使用 HRM 同一数据源、同一事务。事务回滚时不得留下可投递事件。业务提交不等于订阅方已消费；订阅最终一致。
- Envelope/信封字段（事件 ID、事件类型、租户、发生时间等）由框架 `EventEnvelope` 统一生成，不在业务载荷中重复自定义传输信封；载荷字段均为可 JSON 序列化的稳定基础类型/枚举/记录。长整型 ID 在 JSON 中按框架 Long 序列化约定用字符串。
- 事件仅用于通知“发生了什么、当前稳定标识是什么”，订阅方必须按 `employeeId`/`organizationId` 等 ID 落本地映射，不能把姓名作为主键；员工姓名/组织官方名称可作展示快照，但后续改名应以更新事件/回查为准。

### 8.2 P0 事件目录

| 事件类型 | 触发时机（与业务同事务写入 Outbox） | 载荷 | 主要订阅方/用途 |
| --- | --- | --- | --- |
| `snail.hrm.organization.created.v1` | 组织新建成功 | `OrganizationSnapshot`，含初始名称和 parentId | IAM 数据范围/各业务组织目录初始化 |
| `snail.hrm.organization.updated.v1` | 组织名称/排序/类型修改、移动、启停用成功；重复启停用无状态变化不发事件 | `OrganizationSnapshot` 最新快照；含 version | IAM/业务系统更新组织目录与状态；移动后由消费者按 parentId 重算路径 |
| `snail.hrm.position.created.v1` | 岗位新建成功 | `PositionSnapshot` | 业务/报表字典缓存可选 |
| `snail.hrm.position.updated.v1` | 岗位名称/排序修改或启停用成功 | `PositionSnapshot` 最新快照 | 同岗位目录消费者 |
| `snail.hrm.employee.updated.v1` | 员工规范姓名维护成功 | `EmployeeBasicSnapshot`（employeeId、employeeNo、name、version） | IAM 更新显示名等；不因 profile 修改发布 |
| `snail.hrm.employee.onboarded.v1` | 首次入职成功 | `EmployeeMovementPayload`，changeType=ONBOARD，rehire=false | IAM 可据员工与雇佣事实决定创建/关联账号；业务消费建档完成 |
| `snail.hrm.employee.rehired.v1` | 再次入职成功 | `EmployeeMovementPayload`，changeType=ONBOARD，rehire=true | IAM 据同一 employeeId 重新启用/关联；历史账号处置由 IAM 决定 |
| `snail.hrm.employee.regularized.v1` | 试用转正成功 | `EmployeeMovementPayload`，REGULARIZE | 薪酬/考勤等未来模块按生效日得知转正事实；IAM 可不动作 |
| `snail.hrm.employee.transferred.v1` | 同法人或跨法人调动成功 | `EmployeeMovementPayload`，TRANSFER，包含前后雇佣/任职、目标法人/组织/岗位/经理快照 | 各业务系统更新任职目录、数据范围；IAM 处理跨法人身份归属（规则由 IAM 定） |
| `snail.hrm.employee.offboarded.v1` | 离职成功 | `EmployeeMovementPayload`，OFFBOARD，toPrimaryAssignmentId=null | IAM 账号回收/冻结、下游回收权限、业务停止分配 |

不发布事件的动作：读取/查询、证件资料的新增/修改/解密、员工姓名以外无实际变化的更新、幂等重放、被拒绝的失败请求、无状态变化的重复启停用。若未来需要资料变更事件，必须重新评审隐私和字段最小化，不能直接发布 profile。

### 8.3 事件载荷字段

**组织快照 `OrganizationSnapshot`**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| organizationId | Long（JSON 字符串） | 组织主键；订阅方以此关联 |
| code | String | 稳定组织编码，创建后不变 |
| parentId | Long/null | 当前上级组织 ID；根为 null |
| orgType | enum | GROUP/LEGAL_ENTITY/COMPANY/FACTORY/DEPARTMENT |
| status | enum | ENABLED/DISABLED |
| sortOrder | int | 同级排序 |
| version | int | 对应组织行的乐观锁版本，快照每成功写入递增；用于消费者识别旧快照 |
| names | Map<String,String> | 方案 A 为已维护官方名称映射（locale→name）；方案 B 由适配器生成仅默认 locale 的映射，禁止机器翻译 |

**岗位快照 `PositionSnapshot`**：`positionId`、`orgId`、`code`、`status`、`sortOrder`、`version`、`names`（Map，同上）；不携带员工任职数据。`EmployeeBasicSnapshot`：`employeeId`、`employeeNo`、`name`、`version`。

**异动载荷 `EmployeeMovementPayload`**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| changeId | Long | 异动流水主键，事件溯源引用 |
| changeType | enum | ONBOARD/REGULARIZE/TRANSFER/OFFBOARD（与 `hrm_employee_change.change_type` 一致） |
| rehire | boolean | 仅 ONBOARD 有区分意义：首次 false，再入职事件 true；其他 false |
| employeeId / employeeNo / employeeName | Long / String / String | 员工稳定身份与名称快照；消费主键为 employeeId，employeeNo 创建后不变 |
| effectiveDate | LocalDate（JSON yyyy-MM-dd） | 异动生效日；离职为雇佣结束日（最后工作日次日） |
| employmentType | enum | 本异动关联雇佣的类型；OFFBOARD 为被结束雇佣的类型 |
| legalEntityId | Long | 异动后关联/继续有效的雇佣法人；OFFBOARD 为被结束雇佣的法人 ID |
| fromEmploymentId / toEmploymentId | Long/null | 异动前/后雇佣 ID，按 4.6 表：转正/同法人调动/离职同一 ID，入职 null→新，跨法人调动旧→新 |
| fromPrimaryAssignmentId / toPrimaryAssignmentId | Long/null | 异动前/后主任职 ID，按 4.6；转正同一 ID，离职旧→null |
| fromStatus / toStatus | enum/null | 与流水一致；ONBOARD from=null；跨法人调动 to=ACTIVE，旧雇佣结束状态由 ID 指向的旧行及本事件 fact 推导；OFFBOARD to=LEFT |
| orgId / positionId / reportToAssignmentId | Long/null | 异动后（生效日 E 后）有效主任职的当前快照；ONBOARD/REHIRE/TRANSFER/REGULARIZE 有值；OFFBOARD 全部 null。转正时与异动前相同 |
| occurredAt | Instant（ISO-8601 UTC） | 异动流水创建瞬时；业务日期仍以 effectiveDate 为准，两者不能混用 |

说明：`orgId/positionId/reportToAssignmentId` 等“异动后快照”与 from/to ID 有信息重叠，但便于消费者无需同步回查就能更新本地组织关系；所有 ID 必须与 HRM 业务同事务的数据一致。载荷**绝不包含**证件类型/证件号、手机号、邮箱、住址、工资、密码/令牌、审批意见或原始备注。员工姓名属于内部最小展示字段，消费者不得外泄或用于身份凭证。若将来需要载荷更多字段，只能在 `.v1` 内增加兼容的可选字段并评审隐私；改变已有字段语义/必填/类型需发布 `.v2`，不得静默修改 `.v1`。

**`snail.hrm.employee.transferred.v1` 示例载荷（只展示 data，外层信封由框架包装）**

```json
{
  "changeId": "800002",
  "changeType": "TRANSFER",
  "rehire": false,
  "employeeId": "5001",
  "employeeNo": "E20260001",
  "employeeName": "张三",
  "effectiveDate": "2026-12-25",
  "employmentType": "FULL_TIME",
  "legalEntityId": "1002",
  "fromEmploymentId": "6001",
  "toEmploymentId": "6002",
  "fromPrimaryAssignmentId": "7001",
  "toPrimaryAssignmentId": "7002",
  "fromStatus": "ACTIVE",
  "toStatus": "ACTIVE",
  "orgId": "2011",
  "positionId": "3011",
  "reportToAssignmentId": "9201",
  "occurredAt": "2026-12-25T09:01:02.345Z"
}
```

### 8.4 投递语义、顺序与版本

- **至少一次投递**：Outbox Relay 可能在进程重启、网络抖动或消费者确认丢失时重投；订阅方必须用框架 Inbox 或自身 `eventId` 唯一表去重，并以事件载荷 ID 做幂等 upsert。HRM 只保证“业务提交成功 ⇒ 最终至少投递一次”，不承诺 exactly-once，也不保证跨不同聚合的全局顺序。
- **同一员工顺序**：P0 写事务通过员工行锁串行化同员工异动；同员工的前后事件原则上按提交顺序进入 Outbox。订阅方仍不得依赖跨员工/跨聚合顺序；对同一员工若收到旧事件，可按 `changeId`/`effectiveDate` 和其本地处理记录判断，必要时回查 HRM 当前状态。不能只凭到达顺序回退状态。
- **重复/失败**：重复的幂等 API 请求不重复写 Outbox；Outbox 重试造成的事件重复由消费者去重。若 Relay 长时间失败，应依据框架观测告警，不在业务接口内同步补发或直接改 Outbox 状态；人工处置遵循框架运维规范。
- **版本**：所有 P0 事件后缀 `.v1`；发布后不改名、不删字段、不改语义。新增可选字段须向后兼容并更新契约测试；破坏性变化另建 `.v2` 并在一段时间内并行发布，消费者按事件类型+版本处理。事件类型常量集中定义在 `hrm-api`，测试固定字符串，不能散落魔法字符串。
- **HRM 自身不消费 HRM 事件做写操作**：Outbox 是向外事实通知，不是 HRM 内部工作流。所有 HRM 状态在一笔同步事务中写完，避免“先提交后发事件被当作命令”导致回环/重复写。

## 9 安全、可靠性与工程约束

### 9.1 身份、授权与租户安全

1. **认证**：HRM 作为 OAuth2/JWT 资源服务器，各 REST 接口受框架安全过滤链保护；无独立登录接口、无 HTTP Session、不签发令牌、不读取/存储密码。无效/过期令牌 401，缺少权限码 403，由框架处理并统一响应结构。
2. **授权**：服务端逐接口校验 7.2 权限码，权限来自可信 JWT 声明/平台主体；前端隐藏按钮、BFF 路由限制只是体验，不是安全边界。BFF 调用 HRM 必须携带/传递原用户主体和权限，不能用内部服务账号绕过 HRM 鉴权。P0 以功能权限 + 租户隔离为主，组织级数据范围尚无规则（见第 10 章开放项）。
3. **可信上下文**：租户、操作人 ID/姓名、traceId 由框架从可信令牌/请求上下文解析并注入；DTO 中的同名/相似字段拒绝绑定。审计人快照不取请求体姓名；系统/任务账号也必须对应可归因平台主体，不能伪造 `creator_id`。
4. **多租户**：所有 SQL 带租户条件由框架租户拦截器强化；不使用平台表白名单绕过；跨租户资源按“不存在”处理（避免泄露其他租户 ID 是否存在）。唯一性只在租户内，跨租户相同编码/工号合法；数据源、Outbox、迁移均按模块 Schema 隔离。
5. **越权与注入**：只读 DTO 投影不返回多余字段；更新只取允许字段白名单；所有 Mapper 参数用 `#{}` 绑定，禁止拼接用户输入、禁止 `${}`；排序字段使用枚举白名单映射列名，不接受任意列名；分页上限由框架防止大查询；文件上传/导出不属 P0。
6. **审计**：业务主表审计列自动记录创建/更新；异动流水 append-only；敏感资料 GET 写安全审计日志（操作人、员工 ID、时间、操作结果，不记录证件值）。服务端须记录失败登录/越权由框架安全审计约定负责；HRM 不重复记录密码类敏感信息。通用操作日志按 §7.8 通过 `@OperationLog` 接入（当前 HRM 尚未标注），写操作成功/失败留痕统一落 IAM `iam_audit_log(event_type=OPERATION)`；敏感字段必须脱敏，日志失败不阻断业务。
7. **CORS/CSRF**：P0 是管理端经 BFF 的 Bearer Token API，不启用浏览器 Cookie 会话；CORS 由 BFF/网关配置，不在 HRM 任意放行 `*`。

### 9.2 敏感资料保护与密钥

- **范围**：`hrm_employee_profile` 的证件号是敏感等级最高字段；手机号、邮箱、生日、性别为个人信息，详情接口才返回，列表不返回。仅采集业务必需字段，不添加家庭住址、银行卡、工资等未设计字段。
- **证件号落库**：应用在进入持久化前用框架可用的认证加密能力（AES-GCM 类，需含随机 nonce、认证标签和密钥版本的信封格式）加密为 `id_no_cipher`；同时用独立 HMAC 密钥对规范化证件号计算 `id_no_hash`（SHA-256/HMAC-SHA-256 的 64 位十六进制摘要）。原文不写库、不写缓存、不写 Outbox、不写日志/指标/trace；加密前校验证件类型存在，二者成对写入。
- **密钥管理**：加密密钥、HMAC 密钥与生产数据库凭据由部署的秘密管理/环境注入，不提交源码、不写 `application.yml` 明文、不打印异常堆栈中的密钥；加密密钥与 HMAC 密钥分离，权限分离。密文信封包含密钥版本；当前 P0 只配置单一当前密钥版本，版本不一致、密钥缺失或密文认证失败均失败关闭。多版本密钥环、保留旧密钥解密与在线重加密轮换尚未实现，后续按部署密钥策略扩展；HMAC 摘要不包含可读密钥版本列，轮换 HMAC 密钥需另行设计重算过程。
- **访问面**：`hrm:employee-profile:view` 与 `update` 独立于普通员工查看/异动权限；仅有 `hrm:change:create` 不能查看资料（onboard 若内嵌 profile 的写入还需 profile update 权限）。Controller 不记录请求体；网关/BFF/日志框架若默认记录 JSON body，必须为这些路径配置脱敏/关闭。异常响应只返回字段名/通用原因，不回显证件号/密文/密钥。
- **静态/传输**：传输 TLS 由网关与平台部署负责；数据库文件、备份、只读副本的磁盘加密由部署层负责，HRM 设计不假定未提供的数据库 TDE 已开启；开发/测试/演示数据必须使用伪造证件号码，禁止复制生产个人资料。
- **员工/账号无关**：profile 不含登录账号、凭据、银行账户；IAM 不读取 HRM profile 解密内容。

### 9.3 国际化与文案

- **静态资源**：starter 下 `src/main/resources/i18n/hrm/messages.properties`（默认/中文）、`messages_zh_CN.properties`、`messages_en_US.properties`（UTF-8）。部署在 `snail.i18n.message-basename` 中加入 `classpath:i18n/hrm/messages`（与现有 `classpath:i18n/messages` 并存）；key 统一 `hrm.` 前缀，错误码、枚举、校验提示用消息键。若框架资源加载对 properties 编码有特殊约定，按其要求转义/保存，构建后用真实 locale 请求验证而非仅检查文件存在。
- **语言解析**：P0 支持 `zh-CN`、`en-US`，默认/回退 `zh-CN`；HTTP 列表/详情按 `Accept-Language` 或显式 `locale` 查询（以最终接口约定为准，显式参数优先）。写入名称的 locale 必须已支持且规范化为 BCP 47，非支持语言返回 `hrm.locale.unsupported`。
- **动态名称与静态文案分离**：组织/岗位官方名称按 4.7 与 5.10 方案处理，缺译文按默认 Locale → 编码兜底；错误/枚举/按钮/状态等系统词只在 properties，不存数据库；不翻译员工规范姓名、工号、编码、原因编码值、备注原文。新增 locale 不要求修改表结构（方案 A）或新增员工字段。
- **事件**：不发送界面译文，只带名称映射/规范值；错误消息由客户端当前 Locale 在接收端解析，事件消费者不应把某语言的显示文本作为业务键。不在日志中输出翻译前的敏感自由文本（如 profile）。

### 9.4 可观测性与运维接口

- **日志**：应用日志结构化，至少包含时间、级别、线程、traceId、模块 `snail-platform-hrm`、用例/错误码、必要的实体 ID；不记录请求体原文、JWT、证件号/手机号/邮箱/密钥。HRM 不自建日志表或日志框架，使用框架日志/观测能力；方法级操作审计按 §7.8 使用 `framework-web` `@OperationLog`（标注待补），集中落 IAM 审计表，审计查询依赖 `iam:audit:view`；未接入前依赖数据库审计列/异动表，不打印敏感值做“审计”。
- **指标**：可使用框架观测的 Micrometer 能力记录低基数指标（如 HRM 各类异动成功/失败次数、锁冲突计数、异动耗时），标签不得是员工 ID、证件号等；无指标后端/CMDB 集成时不得假定监控告警已具备，部署需补。P0 性能容量指标未给定，不以无依据的 SLA 数字承诺；上线前以业务规模压测确定。
- **健康/就绪**：复用框架数据源/应用健康检查，HRM 不自建替代健康端点；数据库/加密密钥不可用时，读基础数据/写敏感资料应返回可识别 503/错误，不降级为明文写库。
- **运维排障**：按 traceId + 业务 ID 查询；异动失败先看错误码/流水是否提交（重放幂等会返回原结果），无法定位时由 DBA/平台按框架运维流程查 Outbox，不直接改异动表。任何数据库备份/恢复/监控告警阈值属于部署与运维方案，本文件只给设计约束。

### 9.5 一致性、性能与兼容性约束

| 主题 | 设计要求 |
| --- | --- |
| 事务一致性 | 单模块单库 ACID；业务变更、异动流水、Outbox 原子提交；不跨 HRM/IAM 数据源事务；不使用分布式事务/Seata 等未引入依赖 |
| 一致性级别 | 同步接口为强一致（提交后读取本库可见）；事件订阅为最终一致；P0 无缓存，避免缓存失效导致读到旧雇佣/任职；后续如加缓存需按变更事件淘汰并允许过期兜底 |
| 查询效率 | 所有主查询走 5.3 索引；列表固定分页；批量装配组织/岗位/中文名与当前任职，避免页内 N+1；不为不存在需求做复杂报表/EAV 通用查询 |
| 并发安全 | 员工异动使用行锁 + 应用区间校验 + 版本/幂等唯一键；禁止仅凭前端防重复提交；并发测试必须覆盖同键、不同键同日、跨员工互不影响 |
| 数据量增长 | 异动流水/历史任职为 append/close 模式，只增不删；需部署阶段规划备份与容量，P0 不做自动归档/分表；若员工数或历史量超预期，先测量再设索引/归档方案 |
| 兼容性 | JDK 21、Spring Boot 4.1.3、MyBatis-Plus 3.5.19、MySQL 8.4 的真实框架基线与 HRM 选型一致；MySQL 8.4 为生产目标，H2 只用于不涉及方言/约束/锁的快速测试；不引入独立 ORM/网关/消息客户端 |
| 依赖边界 | hrm-core 不依赖 iam-core、不读写 IAM 表；不引入 Redis/MQ 作为 P0 必需依赖；Outbox 适配走框架；若框架依赖/API 在实现时与本文名称不一致，以真实源码为准并更新设计记录，不臆造方法 |

## 10 实施、测试与验收设计

### 10.1 实现原则与阶段边界

1. **先纵向闭环、再扩展广度**：优先用一条完整业务链验证框架与模型——“建组织/岗位 → 员工首次入职 → 维护敏感资料 → 转正 → 调动 → 离职 → 再入职”，打通写库、权限、异动流水、Outbox 和查询，再补报表与批量测试。不要先做完全部 CRUD 才发现事务/事件无法衔接。
2. **先让设计可落地，再写业务代码**：编码前确认第 10.6 节会改变表结构或流程的事项（名称方案已确定为 A；是否必须支持未来生效离职、是否存在兼任仍待确认）。未确认的不能自行默认为已支持。
3. **模块内聚**：业务逻辑放在 `hrm-core`，对外 DTO/事件只在 `hrm-api`，运行时装配仅由 `hrm-starter` 完成。控制器只做协议绑定、校验、权限标注和响应组装，不直接写 Mapper；Mapper 不承载跨多表业务状态机；不在 Controller 中手工拼接审计字段、租户或时间戳。
4. **复用框架能力**：直接使用框架的租户拦截、自动审计、分页、统一响应/异常、JWT 资源服务器、`RequiresPermission`、消息资源、Flyway、Outbox、`SnailClock`/`CryptoUtils` 等已有能力。若发现某项能力只是占位或真实环境未验证，先在框架层补齐并记录，不在 HRM 复制一套基建设施。
5. **最小依赖**：不新增独立 ORM、状态机引擎、工作流引擎、MQ、缓存或前端框架；P0 的数据库只有 `snail_platform_hrm`。不修改框架公共契约来迁就 HRM；如必须修改，先按共享契约影响评估处理。
6. **装配与前端边界**：现有 `snail-hrm-app`、`snail-full-app` 等已引入 HRM starter，只需补 HRM 自身 POM 依赖和 starter 装配，不重复引入已由平台管理的依赖。管理端 UI 与 BFF 聚合属于后续/相邻交付，本文只给后端契约；实现时以既有 BFF 路由与前端规范接入，不在 HRM 暴露浏览器直连的例外网络路径。

### 10.2 包结构与职责落位

保持现有 `snail-platform-modules/snail-platform-base/snail-platform-hrm` 三模块结构，根包 `com.snail.platform.hrm`，在已有 package-info 的包内增量建设，不重命名现有模块。

| 位置 | 规划的类/子包 | 职责与约束 |
| --- | --- | --- |
| `hrm-api` | `com.snail.platform.hrm.api.dto` | REST 请求/响应记录、查询条件、分页结果项；只放稳定公共契约。请求 DTO 带 Jakarta 校验注解，响应不暴露 PO/代理对象。 |
| `hrm-api` | `...api.enums`（可在 dto 内按域拆分） | 稳定的组织类型、状态、异动类型、雇佣类型/状态等对外枚举或字符串编码；与持久化字符串一致，不承载展示中文。 |
| `hrm-api` | `...api.event` | `OrganizationSnapshot`、`PositionSnapshot`、`EmployeeBasicSnapshot`、`EmployeeMovementPayload` 及事件类型常量；payload 为可序列化记录，不含持久化类型/敏感字段。 |
| `hrm-api` | `...api.facade` | 预留对外同步调用契约；P0 无跨模块同步调用需求，事件订阅接口也不需要 HRM 提供。后续若确有同步调用需求，采用 Spring Cloud OpenFeign，不自研 Facade/RPC 框架。 |
| `hrm-core` | `...application` | 应用服务/用例编排：`OrganizationApplicationService`、`PositionApplicationService`、`EmployeeApplicationService`、`EmployeeChangeApplicationService`、报表查询服务等；负责权限外的事务边界（`@Transactional` 置于应用服务公共入口）、跨表校验、锁顺序、幂等、调用事件发布；返回 DTO，不返回 PO。 |
| `hrm-core` | `...domain` | 无框架持久化依赖的规则/策略：组织树合法性、名称回退与 locale 校验、日期与状态迁移校验、汇报链环检测所需接口/算法等。逻辑用清晰方法封装，避免在 Controller 或 Mapper XML 复制规则；不为每个表强造富血对象。 |
| `hrm-core` | `...infrastructure.persistence` | 持久化对象（PO，字段与表一一对应）、Mapper、Repository/网关、组装器；复杂锁查询/日期区间查询/报表聚合使用显式 SQL，简单单表操作走框架 MyBatis-Plus 约定；逻辑删除列仅框架填充，HRM 不调用删除。PO 不向 API 层泄漏。 |
| `hrm-core` | `...infrastructure.web` | REST Controller、参数绑定、校验、`@RequiresPermission`、调用应用服务及响应转换；实现 7.3 路径和状态码。禁止接收租户/操作人/审计字段，不在此处开启独立事务。 |
| `hrm-core` | `...infrastructure.event` | 事件 payload 构造和 Outbox 发布适配；使用框架模块发布器 `forModule("snail-platform-hrm")`，业务事务内发布；不自行建 HTTP 客户端/定时推送给 IAM。 |
| `hrm-core` | `...infrastructure.security` | 证件号加解密/HMAC、密钥版本信封、敏感字段组装等适配，调用框架已有密码算法能力；日志/异常处理器不输出原文。 |
| `hrm-core` | `...config` | `HrmProperties`（业务时区、默认 locale 等）及 HRM 内部 Bean 配置；不复制框架数据源/安全/事件配置。 |
| `hrm-starter` | `...starter.HrmAutoConfiguration` | 把上述配置、属性、Bean 装配进应用；只扫描 HRM 自身包，避免在 monolith 中与其他模块重复扫描。保留现有自动装配注册和 `snail-module.yml`。 |
| `hrm-starter` | `src/main/resources` | `db/migration/snail_platform_hrm/V...sql`（HRM 表及 Outbox 适配脚本）、`i18n/hrm/messages*.properties`、模块元数据；不放业务逻辑。 |

依赖方向必须保持：`starter → core → api`，`api` 不被 core 以外的基础设施反向引用；`core` 不依赖 IAM、BFF、前端或具体装配应用。ArchUnit 规则若后续补充，至少验证“不依赖 iam-core、不跨模块直接引用持久化对象”。控制器/应用服务类名是职责划分建议，不要求为每个名称再造空接口。

### 10.3 配置与依赖

**已有直接依赖**：`hrm-core` 已依赖 `snail-platform-hrm-api`、`framework-core`、`framework-data`、`framework-web`、`framework-security`、`framework-i18n`、`framework-event` 及 validation；版本全部由平台父 POM/BOM 管理，不写死版本号。`hrm-api` 保持纯契约，不引入 Spring Web、持久化或 BFF 依赖。

| 配置项 | 规划值/规则 | 说明 |
| --- | --- | --- |
| `snail.hrm.business-zone` | 默认 `Asia/Shanghai` | 用于“今天”、入职日和离职 `end_date=最后工作日+1` 的服务端业务日期；必须是有效 `ZoneId`。由 `HrmProperties` 绑定并校验；不是数据库会话时区，不改变审计时间戳的 UTC 规则 |
| `snail.hrm.default-locale` | 默认 `zh-CN` | 动态官方名称回退语言；必须属于框架 `supported-locales`。P0 支持 `zh-CN`、`en-US` |
| `snail.hrm.crypto.encryption-key` / `hmac-key` / `key-version` | 部署环境变量注入，无默认明文密钥 | AES-GCM 密钥 Base64（解码 16/24/32 字节）、独立 HMAC 密钥 Base64（至少 32 字节）、信封密钥版本默认 1；缺失/非法失败关闭，当前仅支持单版本 |
| `snail.i18n.supported-locales` / `snail.i18n.message-basename` | 沿用框架配置；HRM 追加 `classpath:i18n/hrm/messages` | 静态文案和 Locale 解析使用框架机制，不在 HRM 新造 Locale 解析器 |
| 数据源/Schema/迁移 | 沿用 `snail_platform_hrm` 与现有模块元数据 | 不新增数据源；不得把 HRM Mapper 指向 IAM 数据源。迁移脚本落地前核对框架 Flyway 配置与 Outbox 安装脚本 |
| 密钥与外部凭据 | 仅部署时通过秘密管理/环境变量注入 | 证件号加密密钥、HMAC 密钥及其版本由部署安全策略提供；不允许提交真实密钥或默认开发密钥到仓库；未配置/解密失败时敏感资料接口失败关闭，不写明文 |
| 配置前缀 | `snail.hrm.*` 由 HRM 自管 | 不通过新增全局魔法开关绕过权限、租户、审计；环境差异只开放经评审的属性，生产默认安全 |

### 10.4 建议实施步骤与完成标志

| 阶段 | 实施内容 | 完成标志（必须有证据） |
| --- | --- | --- |
| S0 准入与验证 | 评审本文待确认项；在真实 MySQL 8.4 验证 Flyway、约束、Outbox；核实 `SnailClock`、`CryptoUtils`、tenant/audit、权限与消息加载 API；确认部署所需密钥来源 | 待确认项有结论并回写本文；框架能力有可复现最小验证，不以“README 写了”代替运行验证；形成最终迁移草案 |
| S1 基础与主数据 | `HrmProperties`、错误码/消息资源、权限常量、PO/Mapper；组织、岗位的创建/详情/分页/树/修改/移动/启停用；i18n 名称采用方案 A；发布组织/岗位事件 | 两个主数据闭环及权限/租户/引用保护测试通过；Tree 查询正确；同事务 Outbox 测试通过 |
| S2 员工与敏感资料 | 员工档案查询/姓名维护、Profile 读取/新增更新、证件号加密与 HMAC 等值检索、审计与脱敏；员工创建不由通用 POST 暴露，由 S3 入职用例建主档 | 正常/无权限/跨租户测试；数据库/日志/事件中无证件明文；密文不可被等值直接检索原文，摘要可命中同口径数据 |
| S3 异动纵向闭环 | 首次入职、再入职、转正、同法人调动、跨法人调动、离职；行锁、半开区间、汇报人保护、幂等表/状态；异动前后快照查询；事件随事务原子写 Outbox | 每条规则有真实数据库集成/并发测试；重复请求不重复写；合法主干流程可从头走到尾，非法状态迁移有稳定错误码 |
| S4 查询、报表与对外集成 | 当前任职/历史 as-of 查询、员工花名册、组织人数、转正到期、下属查询；批量装配；Outbox 契约和消费者模拟；与 IAM 确认事件字段/订阅时机 | 固定样例日期与数据得到可人工核对结果；无 N+1；事件契约测试通过；IAM 消费未落地前不得宣称组织/账号已打通 |
| S5 加固与后续接入 | 真实 JWT/权限、国际化、性能与并发验证；修复问题；提供最终 API 文档/示例；后续再由管理端与 BFF 并行实现组织/岗位/档案/异动/花名册页面及验收 | 第 10.5 节验收项全部有证据；生产部署密钥/监控/备份方案由运维补齐；BFF/前端不在本模块代码内假装完成 |

允许按团队并行，但依赖顺序不能倒置：先有 S1 的主数据和 S2 的档案，才可能完成 S3 的入职；Outbox 与权限验证应随第一个写用例落地，不应拖到最后补。上述是交付顺序，不是时间承诺。

### 10.5 测试策略与验收清单

**测试层次**

| 层次 | 必测内容 | 环境与证据要求 |
| --- | --- | --- |
| 领域单元测试 | 编码规范、组织树环检测、启停用约束、半开区间边界、每种异动合法/非法迁移、转正一次性、汇报环、名称 locale 回退、日期计算（含周末/月末不自动推工作日，P0 按业务日期原值） | 使用固定业务时钟/时钟注入，不依赖当前系统日期；测试名对应业务规则编号 |
| 持久化集成测试 | Flyway 在 MySQL 8.4 空库一次成功；FK `RESTRICT`、CHECK、唯一键（含逻辑删除后仍占唯一键——与框架策略核对）、索引执行计划；`SELECT ... FOR UPDATE` 真的锁员工/组织行；半开区间查询与状态一起生效 | **真实 MySQL 8.4**（Testcontainers 或专用测试实例），多连接并发；H2 只可用于不含数据库特性的纯映射快速测试，不能代替 MySQL 验收 |
| API 与安全测试 | 每个接口允许/拒绝矩阵、401/403/404/409/参数错误统一格式、超长/非法编码、不信任租户/操作人字段、BFF 透传权限、响应不泄漏密文以外的敏感值（密文/摘要也不应返给普通接口）、按 locale 的消息 | 框架测试支持 + 测试令牌或真实 Keycloak/JWKS；真实认证链至少做一轮；
| 并发与幂等测试 | 同员工同键并发只生成一组数据与一条异动；同员工不同键同日成功一次其余 409；不同员工可并行；组织移动与新建子节点并发；移动产生环被拒；跨法人调动旧雇佣与新雇佣同时提交/回滚 | 线程池真实并发请求和多数据库连接，不用单线程顺序模拟；核对行数、Outbox 数量、响应一致 |
| 事件契约测试 | 每个事件类型与 payload 字段固定断言；事务回滚 Outbox 不增加；提交后 Outbox 写入一条；Relay 重投时消费者去重示例；旧快照/乱序不会回退状态的处理说明 | 利用框架 Outbox 本地后端/可用的真实适配；与 IAM 订阅方对齐样例；不把 MQ 未实现当作 P0 通过条件 |
| 敏感数据与日志测试 | 数据库列不含明文、错误响应不回显、日志/异常/trace/Outbox 不含证件号；密钥错误/缺失失败关闭；权限不足不能读 PII | 集成测试 + 日志捕获/敏感字段扫描；使用测试专用伪造证件号 |
| 国际化测试 | 静态错误/枚举文案 zh-CN/en-US 正常；未翻译回退默认语言或编码；不把回退值写回；员工法定姓名不翻译；事件不带界面语言文案 | 每个资源文件实际加载验证，不只看文件存在 |
| 迁移与兼容测试 | 只在发布前合并迁移文件；发布后以新版本脚本演进；不重复建表；`schema-history`/Outbox 脚本顺序正确；升级演练与备份恢复由运维验证 | 空库和已有上一版本库各跑一次；不修改已执行迁移 |
| BFF/前端验证（后续交付） | 组织树、岗位、档案、异动、花名册页面按既有前端规范；权限按钮与后端一致；表单错误码/多语言提示正确；无浏览器直连绕过 BFF | 仅在实际实现 BFF/前端时按项目验证矩阵执行 typecheck/lint/构建/页面验收；本设计不伪称这些测试已完成 |

**P0 验收清单（实现完成后逐项给出证据）**

- [ ] **AC-01 范围**：仅实现第 1.3 节 P0 能力；没有把审批、薪酬、账号/密码、工作流、MQ 或前端页面塞进 HRM 后端。
- [ ] **AC-02 主数据**：可建/改/移/启停用组织与岗位；编码租户内唯一且不可变；树查询、环校验、被引用不可停用/删除、父级启用链约束符合第 4.1/4.2 节。
- [ ] **AC-03 名称**：组织/岗位名称按确认后的唯一方案落地；Locale 精确→默认→编码回退；静态文案 zh-CN/en-US 资源加载正常；不翻译员工姓名和自由文本。
- [ ] **AC-04 档案**：员工/工号为员工主体稳定标识，无状态/部门/岗位/经理冗余字段；Profile 最多一条且无明文证件号；加密与等值摘要成对，读取需独立资料权限。
- [ ] **AC-05 入职/再入职**：首次入职建员工、雇佣、主任职、异动流水；再次入职复用同一 employeeId/employeeNo 并新建雇佣/任职；事件和前后 ID 符合第 4.6/8 节。
- [ ] **AC-06 转正**：仅 `PROBATION → ACTIVE` 同一雇佣/同一主职，记录实际生效日，原计划试用期结束日不被回写；非试用或第二次转正被拒。
- [ ] **AC-07 同法人调动**：同雇佣、原主职按生效日关闭、新主职生效，原记录未被覆盖；原任职有未关闭下属时拒绝并给出清晰错误。
- [ ] **AC-08 跨法人调动**：旧雇佣同日结束、新雇佣新起，旧主职关闭/新主职开启，目标组织属于目标法人且范围校验通过；不是原地改法人；原子提交或整体回滚。
- [ ] **AC-09 离职**：最后工作日次日作为不含的 `end_date`，当天任职查询仍有效、次日起无有效任职和有效雇佣；雇佣/任职结束、流水追加、Outbox 同事务完成。
- [ ] **AC-10 幂等与并发**：同 `Idempotency-Key` 重放返回首次业务结果且不重复写/发事件；同键改意图/员工冲突 409；真实并发下不出现双雇佣、双主职、零/负长度区间或部分写入。
- [ ] **AC-11 查询**：当前/历史日期查询满足 `[from,to)` 与日期当日边界；花名册人数合计与明细一致；试用到期/组织人数统计与明确过滤条件一致；分页无 N+1、无跨租户数据。
- [ ] **AC-12 安全**：无令牌 401、无权限 403、跨租户视为不存在；JWT 权限、操作人和租户可信；接口不接受客户端覆盖审计/租户；日志/响应/事件不泄漏 PII；密钥缺失失败关闭。
- [ ] **AC-13 事件**：10 个事件名称/版本/载荷符合第 8 章；业务提交与 Outbox 原子；回滚无事件；重复 Relay 可被消费者去重；无 profile 敏感字段；`.v1` 契约已与 IAM 或其他订阅方评审。
- [ ] **AC-14 数据库与框架**：目标 DDL 在真实 MySQL 8.4 执行成功；约束/索引/锁行为有测试证据；无跨 Schema 访问或 IAM 表访问；直接依赖、配置和装配符合框架规范。
- [ ] **AC-15 完成质量**：受影响后端完成编译、单测、真实集成测试；迁移检查通过；关键场景有可追溯用例与结果；已知未验证项（真实 Keycloak/JWKS、MQ、BFF/前端等）明确列出且不以“单元测试通过”冒充整链通过。

> 当前实现状态（2026-12-25）：P0 代码、契约、V1/V2 迁移及 21 个 H2/MockMvc 自动化测试已落地；真实 MySQL 8.4 迁移/锁与并发验收、真实 Keycloak/JWKS、MQ 中继与 BFF/前端验收尚未执行，多版本密钥轮换与目标组织法人子树校验未在 P0 实现。

### 10.6 风险、待确认事项与对策

| 编号 | 风险/待确认问题 | 当前设计处理 | 建议/确认时点 |
| --- | --- | --- | --- |
| O1 | **名称方案 A 还是 B**：P0 是否必须维护组织/岗位英文官方名称 | 已确认采用方案 A：V1 建立 `hrm_i18n_name`，接口/事件使用 `names` 映射；方案 B 未采用 | 已关闭；后续保持方案 A，如需变更按兼容迁移另行评审 |
| O2 | **组织层级规则**：集团→法人→公司→工厂→部门是否只允许固定父子类型，根是否必须集团 | P0 以 `parent_id` 自关联 + 环/启用/引用校验，类型规则集中到 `OrganizationTreePolicy`，不擅自在数据库写死 | 需求/架构确认实际组织的多法人、工厂归属、部门跨法人等；确认后补规则与测试，不能等开发按想象固化 |
| O3 | **是否允许兼任/多主任职**：集团跨法人兼任、董事/顾问等 | 表结构保留 `is_primary`，但 P0 公共 API 只允许一条有效雇佣及一条主职；兼任列 P1 | 若真实业务首期就必须兼任，须调整“唯一未结束雇佣”应用校验、接口和范围评审，不要暗用 P0 API 绕过 |
| O4 | **未来生效、提前登记离职、审批与回溯**：当前 P0 只允许业务当日生效，离职只能到最后工作日当天办理（`end_date=次日`） | P0 不建草稿/审批/定时表；保持即时生效的正确性 | 这是最可能影响实际使用的范围风险。若 HR 必须提前登记下月离职或审批，需把“未来生效/定时生效/审批”提升进 P0 或紧随其后，补充调度幂等、时间轴变更和权限设计；不可直接手改 `end_date` 规避 |
| O5 | **数据权限**：有 `hrm:employee:view` 是否可查看全租户所有法人/部门员工；BU/HRBP 仅看本组织如何划 | P0 仅“功能权限 + 租户隔离”，未设计组织范围数据权限；不假装已有行级数据权限 | 多法人/集团上线前与 IAM 一起确认数据范围模型（组织子树/法人/角色）；若需要，必须制定范围 SQL 注入与越权测试，不能用前端筛选代替授权 |
| O6 | **敏感资料范围与合规**：证件类型范围、手机号/邮箱是否需要、保留/删除/查阅留痕期限 | P0 只采集设计字段，证件密文+HMAC，独立权限，禁止日志；没有物理删除 API | 与安全/合规确认采集最小化、密钥托管与轮换责任、保留和匿名化流程；部署未落实密钥管理前不得上线敏感资料功能 |
| O7 | **跨法人调动目标组织范围**：目标组织是否必须是目标法人子树下 | 当前实现校验目标法人启用且为 `LEGAL_ENTITY`、目标组织/岗位启用且岗位归属一致，不强制目标组织属于目标法人子树 | 业务确认矩阵组织/工厂归属是否真如此；若需要强制子树归属，再在 `OrganizationTreePolicy` 补充校验与测试，不贸然放宽或收紧 |
| O8 | **跨系统事件消费与最终一致**：IAM 尚未实现/订阅未必就绪；Outbox 本地后端、Relay 和 MQ 适配成熟度不齐 | HRM 只负责同事务 Outbox 事件；不通过直接写 IAM 表或调用 IAM 补偿 | 实现 S3/S4 前与 IAM 契约联调，确认事件类型、字段、幂等、离职停号策略及本地消费者能力；MQ 未就绪时可先有本地 Outbox+消费者模拟/同进程，但生产整链需另行确认 |
| O9 | **框架前置能力真实环境未完全验证**：真实 MySQL 8.4 的迁移/锁/Testcontainers、Keycloak/JWKS、i18n 多资源加载、Outbox 脚本等 | 本文按已读源码/README 设计并在多个条目标注未验证；不将 M0 骨架等同于生产可用 | S0 在真实环境逐项验证；任何偏差回写本文，不能靠 H2 或纯单元测宣称整链完成 |
| O10 | **组织版本与历史追溯期望**：本稿只有员工/任职/异动有效期；组织名称/上级和岗位名称变更不保留生效历史（仅当前与更新审计），查询历史某日的组织名称不能还原当时改名前名称 | 明确列组织版本、组织架构图、更名追溯为 P1 | 如果薪酬/审计/合规要求历史组织快照（如按历史组织出报表），需在 P0 前重新评估组织/岗位版本表或快照策略，不应假设当前树能回答所有历史问题 |
| O11 | **容量与 SLA 未给定**：员工数、并发、可用性目标未知 | 设计覆盖索引、分页、行锁；不虚构性能/SLA 数字 | 有业务规模后补充压测目标与索引/归档验证；上线前由运维落实备份、监控和容量 |

> 上述待确认不是要求把所有 P1 都做成 P0；原则是先冻结“影响表结构、一致性或首期真实可用性”的事项，再开始编码。第 1.3 节列为 P1 的能力在未重新评审前不因开发便利而扩张范围。

## 11 结论与评审入口

### 11.1 设计结论

1. HRM P0 的合理首期是**组织与岗位主数据 + 员工主体 + 雇佣/任职有效期 + 入职/转正/调动/离职/再入职 + 敏感档案保护 + 稳定 API/权限/事件**，而不是一次性建设薪酬、考勤、招聘、审批和全部前端。
2. 数据核心采用“**员工（自然人/工号）→ 雇佣（法人，区间）→ 任职（组织/岗位/汇报，区间）→ 异动流水（只追加事实）**”，避免把部门、岗位、经理和在职状态冗余在员工表上。P0 共 8 张表：7 张必需表 + 已采用的方案 A `hrm_i18n_name`。对应迁移已落地为 `V1__create_hrm_tables.sql`，Outbox 迁移为 `V2__init_hrm_outbox.sql`；真实 MySQL 8.4 验收待执行。
3. 权限由框架 JWT 资源服务器和 `@RequiresPermission` 落实，租户/审计/Outbox/迁移/错误响应/国际化复用框架；账号和凭据仍归 IAM，不因员工档案建设而合并边界。
4. 设计对跨法人调动的同日衔接、离职最后工作日、再入职复用工号、任期内汇报经理、历史日期查询、幂等和并发均有明确规则；这些规则必须用真实 MySQL 8.4 集成与并发测试验收，不能用“只有编译通过”替代。

### 11.2 文档状态与下一步

- **当前状态**：P0 业务代码、DTO/事件/错误码契约、V1/V2 迁移、`snail-hrm-app` 等装配配置与 21 个 H2/MockMvc 自动化测试已落地；真实 MySQL 8.4、真实 Keycloak/JWKS、MQ 中继、并发压测与 BFF/前端验收尚未执行。多版本密钥轮换与目标组织法人子树校验未在 P0 实现。
- **建议下一步**：在真实环境执行 Flyway/约束/锁与并发验证（S0/S5），与 IAM 联调事件字段，再推进 BFF/前端；如需数据权限、密钥多版本轮换或目标法人子树校验，按 O5/O6/O7 另行评审并更新本文件“修订记录”和受影响章节，同时对接口/事件/DDL 做兼容性判断。
