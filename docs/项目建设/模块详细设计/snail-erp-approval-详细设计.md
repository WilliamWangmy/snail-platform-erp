# snail-erp-approval 审批流程服务详细设计（基于 Flowable 8，可插拔）

| 项目 | 内容 |
| --- | --- |
| 文档名称 | snail-erp-approval 审批流程服务详细设计（基于 Flowable 8，可插拔） |
| 文档版本 | V1.1（2026-12-30 同步 OpenFeign 三模式与 MyBatis-Plus 持久化返工） |
| 文档状态 | 详细设计（代码已落地，实现偏差与未完成项以开发计划为准） |
| 适用模块 | `snail-erp-approval`（`snail-erp-approval-api` / `-core` / `-starter` / `-client`；`-adapter-platform` 与独立应用 `snail-erp-app-approval` 仍为规划） |
| 目标数据库 | MySQL 8.4，Schema `snail_erp_approval`（审批平台表 + Flowable 引擎表） |
| 编写日期 | 2026-12-29 |
| 编制 | ERP 架构设计组（AI 初稿） |
| 需求来源 | REQ-20261229-01；用户会话决策（2026-12-29）；无正式 02 需求分析文档（以 3.1 等价基线为准，待补 02） |
| 代码基线 | `snail-platform-erp` HEAD `6bb125e`；参考 `snail-platform` HEAD `66b5b36` |
| 范围状态 | 全部「必须建设 + 非必须建设」能力均纳入本期（用户已确认） |

## 修订记录

| 版本 | 日期 | 修订内容 | 状态 |
| --- | --- | --- | --- |
| V1.0 | 2026-12-29 | 形成基于 Flowable 8 的完整可插拔审批流程服务详细设计初稿：范围与边界、技术选型、可插拔双形态架构、模块与引擎接入、数据模型、设计器、BPMN 安全与变量策略、运行时、业务集成与前端流程设计、安全部署、质量属性、实施测试与待确认事项 | 待评审 |
| V1.1 | 2026-12-30 | 同步返工实现：业务合同统一为 api 的 `ApprovalClient`，移除 `ApprovalFacade`；client 采用 OpenFeign 支持 LOCAL / URL / SERVICE_NAME 三模式；审批平台表由 MyBatis-Plus PO/Mapper/Repository 持久化，业务服务不再直接使用 `JdbcTemplate` 或内嵌 SQL | 已同步实现 |

---

## 1 方案概述

### 1.1 背景与目标

ERP 处于模块化单体与微服务双模骨架阶段，`snail-erp-approval`、`snail-erp-common`、`snail-platform-hrm-api.facade` 等仍为占位，尚无可用审批能力。本方案在 `snail-erp-approval` 上建设完整的审批流程服务：**基于 Flowable 8.0.0，不自研流程引擎**，并把设计器、流程模型与模板、实例运行时、任务中心、会签/加签/转办/委托、条件与并行、超时提醒与升级、自动审批、抄送通知、业务接入合同、运维与多租户安全全部纳入本期。

本方案重点回答以下目标：

1. **引擎能力完整可用**：用 Flowable 8 的 BPMN 2.0 运行时、历史、任务与作业调度承载流程；审批服务只做「网关封装 + 业务账本 + 合同适配 + 安全治理」，不复制引擎。
2. **可插拔**：同一套 `snail-erp-approval` 核心既可作为 starter 并入任意基于平台框架的服务（嵌入式模块形态），也可作为独立流程服务进程部署（独立形态）；业务方只依赖 `snail-erp-approval-api`，通过本地调用或远程客户端使用同一合同。
3. **业务系统与流程服务解耦**：业务单据数据与业务状态仍归业务模块所有；审批服务只保存审批台账、审批快照与流程运行时数据，结果通过可靠事件/回调通知业务模块，不跨模块直写业务表。
4. **本期范围一次覆盖**：前一版建议中被划分为「非必须建设」的能力，按用户确认全部纳入本期建设；内部按 W1~W4 波次实施，不改变本期验收范围。

### 1.2 设计原则

| 原则 | 说明 |
| --- | --- |
| 引擎只封装不自研 | 流程流转、任务分派、状态迁移、定时器、历史轨迹由 Flowable 8 承载；禁止重写状态机/流程图执行器 |
| 单一引擎入口 | 只有 `snail-erp-approval-core` 的 `infrastructure.flowable` 包允许 `import org.flowable.*`；不建 `ACT_*`/`FLW_*` 的 Mapper，不直接 SQL 读写引擎表；不引 Flowable REST/UI/IDM/CMMN/DMN/Form |
| 可插拔优先 | `api` 零实现依赖；`starter` 条件装配；`client` 远程适配；同一套 DTO、事件与 SPI，在两种部署形态下行为一致 |
| 业务边界清晰 | 审批服务是审批事实的唯一权威；业务单据是业务事实的唯一权威；跨模块只走 API/事件，不共享本地事务、不互写表 |
| 安全默认拒绝 | BPMN 元素/属性/表达式白名单、变量白名单、远程服务目录白名单、租户与参与者数据权限、操作留痕不可篡改 |
| 可靠可恢复 | 启动/办理与台账/发件箱同事务；事件投递幂等、可重试、可人工补偿；流程状态与引擎状态可对账修复 |
| 可演进 | API/事件带版本；流程定义按版本不可变；在途实例不因新版本发布而改变，迁移需显式操作 |

### 1.3 关键术语

| 术语 | 含义 |
| --- | --- |
| 模型（Model） | 租户内可编辑的流程设计草稿（BPMN XML + 表单/扩展配置），对应 `erp_approval_model` |
| 定义（Definition） | 已发布、不可变的流程版本，对应平台台账记录与 Flowable `ProcessDefinition` |
| 实例（Instance） | 一次审批运行，对应 Flowable `ProcessInstance` 与 `erp_approval_instance` |
| 任务（Task） | 待办/已办中的用户任务；包括引擎任务与平台侧的临时加签任务 |
| 审批台账 | 只增不改的审批动作记录（发起、签收、通过、驳回、转办、加签、撤回、终止等） |
| Outbox | 审批服务自有事务发件箱，与台账/实例更新同事务写入，再由中继线程可靠投递 |
| 嵌入式形态 | 宿主服务引入 `snail-erp-approval-starter`，审批模块随宿主进程启动、共享宿主部署单元 |
| 独立形态 | 新增独立应用 `snail-erp-app-approval`，审批服务拥有自己的进程与端口，供 BFF/网关调用 |

---

## 2 范围与边界

### 2.1 本期范围（必须建设 + 非必须建设全部包含）

| 域 | 本期建设内容 |
| --- | --- |
| 流程设计 | BPMN 2.0 可视化设计器（复用并改造 snail-platform bpmn-js 设计器）、完整属性面板、导入/导出 XML、草稿保存、发布前校验、流程测试/模拟、简易配置模式（节点链/审批人/条件生成标准 BPMN） |
| 模型与定义 | 租户模型管理、模板中心（系统模板/租户模板）、版本管理、发布/停用/挂起/激活、新建版本、差异查看、流程迁移管理 |
| 运行时 | 发起（业务单据绑定、幂等、重复运行防重）、撤回、通过、驳回（终止/回退到指定节点）、终止、挂起/激活实例管理、条件分支、并行网关、会签（全部/任意/比例）、或签、依次审批 |
| 任务中心 | 待办、已办、我发起的、抄送我的、我的消息、待办角标、批量审批、审批意见、附件引用、表单/业务摘要展示、下一节点预测、流程轨迹与流程图回放 |
| 高级流转 | 转办、委托（委派并归还）、前加签/后加签、减签、自动审批（满足条件自动通过）、空审批人策略、超时提醒/自动通过/自动驳回/升级、手动催办 |
| 通知与集成 | 站内消息、邮件、短信通道扩展、抄送；业务启动/撤回/状态查询合同；审批结果事件（本地订阅/远程 Webhook）、幂等消费、重试与死信；远程服务调用节点与受控脚本/处理器节点 |
| 管理与运维 | 流程定义管理、实例管理、作业与死信管理重试、流程迁移、操作与审计日志、审计报表导出、健康检查、指标监控、运维工具 |
| 多租户与安全 | 默认共享 schema + 租户 ID 隔离；可选租户独立 schema 模式；超级管理员（跨租户运维，显式切换并审计）；权限码与数据权限；BPMN 安全校验；变量策略；防 XXE/SSRF/越权/重放 |
| 前端 | 管理端 `platform-frontend-admin` 审批模块（设计器 + 运行页面 + 管理页面）；移动端审批待办/详情/通过驳回适配；响应式布局 |
| 可插拔 | 嵌入式（并入任意平台服务）与独立进程两种形态；统一 `ApprovalClient`；同一验收用例在两种形态各跑一遍 |

> 说明：对话中曾将部分能力划为「非必须建设」。用户已确认**全部纳入本期**。若与后续补齐的 02 文档存在条目差异，在 02 中逐项对齐并在本节补充，不缩减上述能力口径。

### 2.2 明确不包含

- 不 fork、不修改 Flowable 源码，不引入 Flowable 官方 UI、REST API、IDM、CMMN、DMN、Form 引擎。
- 不实现业务模块本身（采购请购/费用报销等业务单据的业务字段、业务状态、业务校验归业务模块；当前采购模块仍为占位，试点场景见 H01）。
- 不把业务表单数据、附件二进制作为审批服务所有权对象；审批只保存摘要快照、表单 schema、附件引用，二进制经文件服务/SPI 存取。
- 不引入新的 MQ/消息中间件；事件交付默认使用审批自有 Outbox + 本地投递或 HTTP Webhook；若未来平台统一消息总线，通过 `ApprovalEventDeliveryPort` 扩展，不改业务合同。
- 不迁移自研审批数据：当前 ERP 审批模块无自研实现与存量数据（仅占位骨架），属于新建，不需要从状态机迁移。
- 不承诺跨业务单据与审批流程的强一致分布式事务；采用事务内落账 + 事件最终一致。

### 2.3 方案粒度

| 层次 | 负责内容 | 不负责内容 |
| --- | --- | --- |
| 引擎接入层（`approval-core` 的 `infrastructure.flowable`） | BPMN 部署、启动、任务操作、历史查询、作业、迁移、安全校验、变量口径 | 业务校验、业务表、页面 |
| 审批应用层（`approval-core` 的 `application/domain`） | 模型/模板/定义管理、实例台账、任务编排、加签、超时策略、通知编排、Outbox、权限与租户 | 流程流转算法（交给引擎）、业务数据所有权 |
| 宿主装配层（`approval-starter`） | 条件自动装配、模块元数据、配置属性、打包进宿主 | 任何业务耦合 |
| 集成适配层（`approval-adapter-platform` / `approval-client`） | 安全上下文、用户/组织目录、消息通道、文件、远程服务调用、业务结果 Webhook | 业务规则判断 |
| 展示层（admin 前端 / 移动端 / BFF） | 设计器、待办/已办/我发起/抄送、详情、审批、管理 | 直接拼接多模块私有表 |

### 2.4 本期内部交付波次（范围不缩水，仅排优先级）

| 波次 | 目标 | 主要交付 |
| --- | --- | --- |
| W1 | 引擎可用与接入基础 | BOM 依赖、兼容性验证、approval 四件套骨架、Flowable 配置与 DDL 迁移、引擎网关、变量策略、BPMN 安全校验器、租户/身份桥、测试基线 |
| W2 | 核心业务闭环 | 平台表与 Mapper、模型/定义/模板、发布校验、发起/撤回/审批/驳回/查询、轨迹、转办/委托、会签/或签/并行、加签/减签、待办/已办/我发起/抄送 API |
| W3 | 完整能力 | 超时提醒/升级/自动审批、通知通道、下一节点预测、流程回放、版本/迁移、远程服务处理器、简易配置器、管理工具、审计报表、多租户独立 schema、超级管理员、移动端适配 |
| W4 | 集成与验收 | 平台适配器、业务试点接入、嵌入式与独立形态同套验收、BFF/前端联调、安全/负载/并发测试、运维文档、上线与回滚演练 |

---

## 3 输入、现状与约束

### 3.1 需求基线（等价输入，待 02 补齐）

当前未产出正式 02 需求分析文档。以下依据用户会话（2026-12-29）提炼，作为可回溯的等价需求基线；进入 05 代码开发前应补齐 02 或由人确认本基线，避免验收口径漂移。

**用户已明确约束**

- 审批流程使用 **Flowable 8，不自研**。
- **全部非必须建设内容也纳入本期**。
- 审批流程要求**插拔式**：既可与任意服务合并部署，也可单独作为流程服务部署。

**功能需求（FR 基线）**

| 编号 | 需求 | 验收要点 |
| --- | --- | --- |
| FR-01 | BPMN 流程设计器 | 可视化拖拽、属性面板、XML 导入导出、草稿保存、编辑撤销重做、客户端校验提示 |
| FR-02 | 简易审批配置 | 审批节点链、审批人/会签/或签/条件、抄送、超时配置，可生成标准 BPMN 并切到 BPMN 继续编辑 |
| FR-03 | 流程模板 | 系统模板与租户模板、从模板创建、模板版本与启停 |
| FR-04 | 发布与版本 | 发布前服务端白名单与语义校验、发布生成不可变版本、停用/挂起/激活、新版本不影响在途、版本对比、显式迁移 |
| FR-05 | 流程发起 | 业务类型+业务键绑定、幂等、业务单据摘要/表单数据快照、重复运行拦截、发起后立即可见待办 |
| FR-06 | 条件与并行 | 排他网关条件路由、默认流、并行审批、会签全部/任意/比例、或签 |
| FR-07 | 审批动作 | 通过、驳回至终止/指定节点、撤回（仅发起人）、终止（管理员）、批量通过、意见与附件引用、签收/释放 |
| FR-08 | 组织与办理人 | 指定人/候选人/角色/部门负责人/发起人自选/表单变量表达式；无审批人策略；动态加签/减签 |
| FR-09 | 转办与委托 | 转办改派；委托办理并归还；均留痕并产生待办变化通知 |
| FR-10 | 自动审批与空处理 | 满足条件自动通过并写审计；无人可派时按配置自动通过/驳回/转管理员 |
| FR-11 | 超时与催办 | 节点超时提醒/自动通过/自动驳回/升级，手动催办；作业重启可恢复、租户上下文正确 |
| FR-12 | 抄送与通知 | 节点抄送、站内消息、邮件/短信通道可配置；已读未读；通知失败不影响主流程 |
| FR-13 | 任务中心 | 待办/已办/我发起/抄送我的/消息、角标统计、分页筛选、详情与下一节点预测 |
| FR-14 | 流程轨迹 | 审批历史时间线、流程图高亮当前节点与已走路径、异常节点/驳回标记 |
| FR-15 | 业务集成 | 启动/撤回/状态查询 API；结果事件（通过/驳回/撤回/终止）；本地订阅与远程 Webhook；幂等重试；死信补偿 |
| FR-16 | 表单与摘要 | 业务摘要只读展示（SPI/快照）、动态表单 schema 渲染、节点字段权限（只读/可填）、附件引用 |
| FR-17 | 管理运维 | 模型/定义/实例/作业/死信/审计查询与管理、作业重试、实例迁移、报表导出、健康指标 |
| FR-18 | 多租户与权限 | 租户数据隔离、权限码控制、参与者数据可见性、超级管理员跨租户运维及审计 |
| FR-19 | 安全 | BPMN 白名单与防 XXE、表达式白名单、变量策略、远程服务目录与 SSRF 防护、Webhook 签名防重放、凭据不落盘 |
| FR-20 | 插拔部署 | 作为 starter 并入平台服务；作为独立进程运行；切换仅依赖/配置变化，业务合同不变 |
| FR-21 | 性能与可靠性（建议值待 H 确认） | 见第 7 章建议指标；核心动作事务一致；异常可对账修复 |
| FR-22 | 移动端适配 | 移动端可查待办、详情、通过/驳回/转办/加签；设计器仍以桌面端为主 |

**关键业务规则基线**

- 实例终态：`APPROVED`（通过）、`REJECTED`（驳回终止）、`WITHDRAWN`（发起人撤回）、`TERMINATED`（管理员终止/业务取消）。撤回仅发起人且仅运行中；终态不可再办理。
- 同一租户同一业务类型+业务键同时只允许一个运行中实例；终态后业务方可重新发起新实例。
- 审批中的并行分支：任一审批人驳回默认整单驳回终止（可配置），驳回至节点会终止其他活动分支并回到目标用户任务；目标节点必须存在于流程中（模板提供「申请人修改」节点以支持退回发起人）。
- 已发布版本不可编辑；在途实例默认按原版本走完，不自动迁移。

### 3.2 技术栈与选型依据

| 技术 | 版本 | 依据 |
| --- | --- | --- |
| Java | 21 | `snail-platform-erp/snail-platform-bom/pom.xml:39` |
| Spring Boot | 4.1.3 | `snail-platform-bom/pom.xml:44`；参考项目 `snail-platform-backend/pom.xml:76` 注释同样为 Boot 4.1.3 |
| Spring Cloud | 2025.1.3 | `snail-platform-bom/pom.xml:45` |
| MyBatis-Plus | 3.5.19 | `snail-platform-bom/pom.xml:47` |
| Flyway | 12.4.0 | `snail-platform-bom/pom.xml:60` |
| Flowable | 8.0.0（`flowable-spring-boot-starter-process`） | `snail-platform-backend/pom.xml:51`、`:237-239` 已在参考项目使用；`snail-framework-workflow/pom.xml:27-31` 仅引 process starter |
| 前端 | Vue 3.5.47、Element Plus 2.14.9、Vite 8.0.3、TypeScript | ERP 管理端现状（见 3.3） |
| 设计器 | `bpmn-js ^18.31.1`、`diagram-js 15.28.1`、`tiny-svg 4.1.4`（迁移到 ERP 时锁定兼容版本） | 参考项目 `snail-platform-frontend-workflow/package.json` |

选择 Flowable 8 的决定由用户确认（C01）；本方案不对自研状态机/其他引擎做兜底实现。**兼容性前提**：Flowable 8.0.0 与 ERP Boot 4.1.3 / MyBatis-Plus 3.5.19 / Flyway 12.4.0 的组合尚未在 ERP 工程验证，W1 第一项任务就是做编译+上下文启动+MySQL 迁移+核心 API 冒烟，失败时必须先解决依赖冲突再进入业务开发（见 10.1 R01）。

### 3.3 现状核实

| 现状 | 证据 | 对方案的影响 |
| --- | --- | --- |
| ERP 所有依赖与 Java 版本由独立 BOM 管理，当前无 Flowable | `snail-platform-erp/snail-platform-bom/pom.xml`；`pom.xml` 注释 | 需在 BOM 增 `flowable.version=8.0.0` 与 `flowable-spring-boot-starter-process` 管理，在 approval-core 引入 |
| 审批模块只有占位骨架（api/core/starter，migration 目录仅 `.gitkeep`） | `snail-platform-modules/snail-platform-support/snail-erp-approval/**` | 无历史代码包袱，属新建；schema `snail_erp_approval`、模块 id `snail-erp-approval` 已声明 |
| starter 的模块元数据已声明 requires 为空、provides 含 `approval`、schema 与迁移路径 | `snail-erp-approval-starter/src/main/resources/META-INF/snail-module.yml`；`ApprovalAutoConfiguration` 为空类 | 按平台模块装配机制补齐；是否新增 requires（如 security）在接入时按框架规则确认 |
| 环境配置端口：`snail-erp-app` 8081 | `snail-platform-assembly/snail-erp-app/src/main/resources/application.yml` | 独立审批应用建议端口 8090（可配置），避免与现有应用冲突 |
| 公共模块 `snail-erp-common` 为占位，无通知/文件 API | 模块源码仅 package-info 与空自动配置 | 通知、文件、编号等能力需本方案定义 SPI/最小实现，不能假定现成 |
| HRM 有真实业务实现与 DTO/事件，但 `hrm-api/facade` 仅 package-info，无现成 Facade | `snail-platform-modules/snail-platform-base/snail-platform-hrm/**` | 组织/汇报关系/员工目录适配需补只读 Facade 或独立适配器调用 API（由 W4 完成）；试点候选见 H01 |
| 采购/销售等 ERP 业务模块为占位 | `snail-erp-purchase-core` 仅 package-info | 「真实业务试点」不能用采购请购直接接入，需选 HRM 或先补最小业务单据（H01） |
| 平台事件为本地 Outbox/Inbox 模式，暂未发现现成 MQ 基础设施 | `snail-platform-framework-event`；部署仅 MySQL/Redis 及可选 Nacos/网关 | 独立形态下的事件投递需审批自有 Outbox + HTTP Webhook；不依赖 MQ |
| 平台安全基于 `PlatformPrincipal`、`@RequiresPermission`、`PermissionChecker`（精确匹配，无通配/角色兜底） | `snail-platform-framework-security` | 端点必须标具体权限码；新增权限码需在 IAM 侧登记；租户来自安全上下文 |
| 归档数据源按模块 schema；Flyway 模块化迁移由平台注册 | `framework-bootstrap`/`framework-data` | 审批表与 Flowable 引擎表放同一审批 schema；引擎事务必须与该 schema 的数据源一致 |
| 架构文档旧口径：审批服务=自研状态机，Flowable 仅用于非核心流程图展示 | `docs/项目建设/系统划分与服务建设方案.md:66` | 与用户 C01「用 Flowable 8，不自研」冲突，见 10.4；以人确认 C01 为准 |
| 管理端 `platform-frontend-admin` 现仅有 error/home/hrm/iam/login 视图 | `platform-frontend-admin/src/views` | 审批前端需新增；可复用页面壳/请求/权限基础设施；设计器从参考项目移植改造 |
| 参考项目 snail-platform 已用 Flowable 8.0.0 跑通引擎接入 | `snail-platform-backend/snail-platform-framework/snail-framework-workflow/**`、`snail-function-workflow/**`、`snail-platform-start/src/main/resources/db/migration/workflow/V3__init_workflow.sql` | 作为引擎配置、网关、校验器、变量策略、Outcome 分发、设计器复用的主要依据；两仓独立，不新增 Maven 依赖 |

### 3.4 约束与外部依赖

- **平台架构约束**：`api` 轻量、业务 core 不依赖外部模块内部实现、不得跨服务写表/跨模块本地事务；基础设施类（Nacos/RocketMQ/RabbitMQ/Spring AMQP 等）不得渗入 api/core 业务代码；模块有独立 schema 与迁移脚本；由 ArchUnit 基线校验。
- **Flowable 表由 Flyway 建表**：参考项目 `V3__init_workflow.sql`（47,612 字节）已手写 Flowable ACT_/FLW_ 表；引擎设置 `flowable.database-schema-update=false`、`check-process-definitions=false`、`idm.enabled=false`、JPA 关闭，且引擎 Bean 依赖 Flyway 初始化完成。ERP 沿用该模式并增加引擎 DDL 版本校验。
- **用户/组织目录**：工号/账号/角色来自 IAM，部门/汇报关系来自 HRM；任一方缺失时办理人解析会失败，必须有明确的空处理策略与告警。
- **通知/文件能力**：common 占位，站内消息可自建最小实现，邮件/短信通过 SPI 接入外部通道；附件二进制归属文件服务，未接入时仅支持引用或降级，见 H08。
- **无正式 02 需求文档**：本方案 3.1 为等价基线；02 缺失是流程门禁缺口（准入），需在开发前补齐或书面确认。

### 3.5 H 类关键决策（技术方案待拍板项）

| 编号 | 决策问题 | 选项 | 建议 |
| --- | --- | --- | --- |
| H01 | 首个业务试点场景 | A. HRM 员工异动/转正（已有真实实现）；B. 采购请购（需先补最小业务单据）；C. 费用报销（需新建）；D. 本期先不接业务试点 | **A**：现有 HRM 有真实代码，能最快验证合同；采购/费用放到后续接入 |
| H02 | 两种部署形态的验收口径 | A. 嵌入式与独立形态均为本期必过验收，共用同一套用例；B. 以独立为主，嵌入式仅验证装配 | **A**：这是「可插拔」需求的核心承诺 |
| H03 | 多租户默认模式 | A. 默认共享 schema+tenant_id，租户独立 schema 作为可配置选项同在本期交付（默认关闭）；B. 所有租户强制独立 schema；C. 只做共享 schema | **A**：兼顾轻量与有隔离诉求的租户；B 运维成本过高 |
| H04 | 引擎表落库方式 | A. Flowable 表与审批平台表同放 `snail_erp_approval` schema/数据源；B. 放宿主主 schema 并用表前缀区分 | **A**：与审批台账同事务，避免与业务表混放、避免动态 schema 路由影响引擎 |
| H05 | 新版本发布对在途实例 | A. 在途继续用旧版本，需显式迁移才变更；B. 发布时自动迁移 | **A**：避免运行中流程语义突变，符合审计要求 |
| H06 | 表单承载方式 | A. ERP 单据用业务摘要快照+只读展示，审批服务支持轻量动态表单 schema（用于独立审批场景）；B. 只存摘要，不做动态表单；C. 做完整低代码表单设计器 | **A**：覆盖单据审批与通用审批，不陷入表单低代码平台；C 超出本期合理边界，若确需请明示 |
| H07 | 脚本/远程服务节点安全边界 | A. 只允许引用已注册的处理器/SQL 服务目录（受控扩展）；B. 允许 BPMN 内嵌 JS/Groovy 任意脚本（需加脚本引擎与沙箱） | **A**：不引任意代码执行面；B 有远程代码执行与资源耗尽风险 |
| H08 | 附件能力 | A. 通过 `ApprovalFilePort` 接平台文件服务，未接入前给出本地最小实现（受控目录、访问鉴权）；B. 本期只做附件引用、不实存文件；C. 本期不做附件 | **A**：前端可用；本地实现需限制类型/大小/防穿越 |
| H09 | 非功能指标 | 确认第 7 章建议值（启动 P95≤800ms、办理 P95≤500ms、列表 P95≤1s、可用性 99.9% 等） | 按第 7 章建议值确认或修改 |
| H10 | 超级管理员边界 | A. 超级管理员仅用于跨租户运维查询/终止/迁移，需显式租户切换并全量审计，不能删改历史与审批记录；B. 完全不允许跨租户 | **A**：满足运维，同时保留审计底线 |

> 以上未拍板前按「建议」列推进设计；涉及变更范围/安全边界的项（H03/H07/H08/H10）须在对应开发波次前得到确认。

---

## 4 技术调研与选型

### 4.1 引擎选型

| 方案 | 结论 | 说明 |
| --- | --- | --- |
| 自研状态机 | 不采用 | 旧架构文档口径；用户已确认用 Flowable 8 不自研；自研在会签、并行、定时、迁移、历史轨迹上成本与缺陷风险高 |
| Flowable 8.0.0 | **采用** | 参考项目已接入并验证 Boot 4.1.3；BPMN 2.0 标准；Spring 事务一体化；支持多实例会签、并行网关、边界定时器、流程迁移、租户 ID |
| Camunda 7/8 等 | 不采用 | 无项目现状依据，且用户指定 Flowable 8 |

### 4.2 设计器选型

| 方案 | 结论 | 说明 |
| --- | --- | --- |
| bpmn-js 改造 | **采用为主设计器** | 参考项目已有 `BpmnCanvas.vue`、`customModules.ts`、`flowableExtension.ts`、`bpmnValidator.ts`、属性面板等可移植资产；标准 BPMN XML 便于导入导出与迁移 |
| 简易审批配置器 | **采用为增强入口** | 面向非技术管理员，表单化配置节点/审批人/条件/超时/抄送，生成受白名单约束的 BPMN 子集；与 BPMN 设计器共用同一模型与运行时，绝不维护第二套执行器 |
| 钉钉式纯 JSON 配置 | 不单独采用 | 会形成两套模型/执行语义；作为简易配置器的前端交互参考即可 |

具体复用评估（参考项目文件核实）：

- `snail-platform-frontend-workflow/src/views/modeler/designer/` 下存在 `BpmnCanvas.vue`（约 10.9KB）、`DesignerPage.vue`（约 43.5KB）、`customModules.ts`（约 17.4KB，自定义元素工厂/元素栏裁剪/连线规则/驳回回线渲染）、`flowableExtension.ts`（Flowable 扩展属性读写，所有写入走 commandStack 支持撤销）、`flowable.json`、`flowType.ts`、`bpmnValidator.ts`（约 22.8KB）及 `panel/`（UserTaskPanel 约 26.6KB 等），可整体移植后改造。
- 当前参考设计器 v1 只开放有限元素栏、只支持部分 Flowable 属性（`assignee/candidateGroups/candidateUsers/actionButtons/notifyType/ccUsers/ccGroups/collection/elementVariable`）；本期需扩展：边界定时器、条件表达式编辑、会签/或签多实例配置、加签/自动审批/超时策略、服务任务处理器 key、简易配置器入口，并同步扩展服务端白名单与属性映射。
- 参考项目设计器是独立 `frontend-workflow` 应用，不能直接作为 npm 包依赖；应把所需源码**复制/改造进 ERP 管理端**（放到 `platform-frontend-admin/src/views/approval/designer/`，如需供移动端/其他端复用可后续抽到 `@snail/platform-shared`），保留版权/来源说明，按 ERP 的 Element Plus 版本、主题变量与请求封装适配。

### 4.3 通知、调度与事件方案

| 备选 | 结论 | 说明 |
| --- | --- | --- |
| 复用平台内建通知 | 部分可用（未核验到现成通知 API 时按未提供处理） | `snail-erp-common` 占位；审批侧定义 `ApprovalNotificationPort`，默认站内消息落审批通知表，邮件/短信为可插拔实现 |
| Flowable 定时器 | **引擎超时/自动动作采用** | 生成/允许的边界定时器由 Flowable Job Executor 持久化调度，重启可恢复；处理器在系统身份+租户上下文中执行 |
| 平台调度器/自建扫描 | 辅助 | 用于手动催办补偿、台账对账、历史清理、Outbox 重试；不替代 Flowable 定时器承担节点超时流转 |
| 平台 Outbox 本地事件 | 嵌入式/独立内部可用 | 审批自有 `erp_approval_outbox_event` 保证「动作+事件」同事务；同一 JVM 内投递给本地订阅者 |
| HTTP Webhook | **独立形态跨服务结果通知采用** | 签名、重试、死信、对端幂等；业务→审批的启动调用由 `ApprovalClient` 同步发起 + 业务侧幂等/补偿重试 |
| 新引入 MQ | 不采用 | 现状只有本地 outbox 能力，不引入新中间件；预留 `ApprovalEventDeliveryPort` 扩展点 |

### 4.4 开源/商业合规

Flowable、bpmn-js、diagram-js 等均按各自开源许可证使用；前端移植保留原版权声明；上线前由合规确认许可证义务（避免引入未授权组件）。生产环境不启用 Flowable 商业 UI 产品。

---

## 5 总体设计

### 5.1 总体架构（嵌入式与独立形态共用核心）

```
                       ┌──────────────────────────────────────────────┐
业务模块/前端/BFF ─────►│ 合同层 snail-erp-approval-api                 │
                       │  DTO / Commands / Events / SPI / Facade       │
                       └───────────────┬──────────────────────────────┘
                                       │ 本地实现（emb）或 HTTP Client（remote）
                       ┌───────────────▼──────────────────────────────┐
                       │ 应用层 application：模型、实例、任务、通知、   │
                       │ 模板、迁移、管理、定时策略                    │
                       ├──────────────────────────────────────────────┤
                       │ 领域层 domain：状态校验、规则、加签计划、     │
                       │ 台账记录、事件构造                            │
                       ├───────────────┬──────────────────────────────┤
                       │ 基础设施层     │                              │
                       │ Flowable 网关  │ 平台表 Mapper（MyBatis-Plus）│
                       │ 校验器/变量策略│ 通知/目录/文件/远程服务适配   │
                       │ 定时作业/历史  │ 事务发件箱 Outbox + 中继      │
                       └───────┬───────┴───────────────┬──────────────┘
                               │                       │
                     ┌─────────▼────────┐     ┌────────▼─────────────┐
                     │ schema           │     │ 外部能力（SPI）      │
                     │ snail_erp_approval│    │ IAM 用户/权限        │
                     │ 审批平台表        │     │ HRM 组织/汇报        │
                     │ ACT_*/FLW_* 引擎表│     │ 文件/邮件/短信       │
                     └──────────────────┘     └──────────────────────┘
```

### 5.2 可插拔形态与任意服务合并（直接回答核心诉求）

**可以做，且是推荐形态**：通过「合同层零实现依赖 + starter 条件装配 + 独立应用装配 + `ApprovalClient` 统一合同 + OpenFeign 远程客户端」实现可插拔，而不是把 Flowable 散落在业务模块里。业务侧只面向 `ApprovalClient`，集成方式由配置决定：

| 集成模式 | 配置 `snail.approval.integration.mode` | 装配行为 | 适用场景 |
| --- | --- | --- | --- |
| LOCAL | `LOCAL`（默认） | 审批服务端 starter 注册 `@Primary` 本地适配器，直接调用 `ApprovalInstanceService`；client 模块的远程自动配置不创建远程 Bean | 业务服务已引入审批 starter，在同一 JVM 内以模块化单体方式运行 |
| URL | `URL` | client 注册 `ApprovalUrlFeignClient`，使用 `snail.approval.integration.url` 直连审批服务 | 审批独立部署且地址固定、无服务发现 |
| SERVICE_NAME | `SERVICE_NAME` | client 注册 `ApprovalServiceNameFeignClient`，使用 `snail.approval.integration.service-name` 经注册中心与 Spring Cloud LoadBalancer 路由 | 审批独立部署且接入服务发现 |

远程客户端由 `FeignApprovalClientAdapter` 将服务端响应解包为同一 `ApprovalClient` 结果或业务异常；请求头透传调用方认证与追踪上下文，租户与操作人仍由审批服务端重新解析。SERVICE_NAME 模式要求宿主提供 Spring Cloud LoadBalancer（本仓库离线环境未捆绑该依赖），缺失时自动配置在启动阶段给出明确错误；LOCAL 与 URL 模式不依赖 LoadBalancer。

| 维度 | 嵌入式模块形态（与宿主服务合并） | 独立流程服务形态 |
| --- | --- | --- |
| 打包 | 宿主服务引入 `snail-erp-approval-starter` 时可将审批模块嵌入运行（传递 core/api/client）；业务服务若仅远程调用则只依赖 `snail-erp-approval-api` + `snail-erp-approval-client` | 独立进程 `snail-erp-app-approval` 依赖 starter；端口建议 8090；业务服务依赖 api + client，也可由 BFF/网关直连 REST |
| 调度 | 宿主进程内模块，按需选 LOCAL 本地适配或 URL/SERVICE_NAME 远程适配 | 业务服务使用 OpenFeign 客户端（URL/SERVICE_NAME），也可由 BFF/网关直连 |
| 数据库 | 宿主 MySQL 实例中的 `snail_erp_approval` schema；引擎表与平台表同 schema、同数据源、同本地事务 | 独立应用自己的数据源/schema（仍建议 `snail_erp_approval`），可独立库/独立实例 |
| 跨模块事务 | 审批自身动作+台账+引擎+outbox 同事务；与业务模块仍不共享事务 | 同左；业务调用为远程调用，天然无跨服务事务 |
| 事件 | Outbox 中继在本 JVM 投递本地订阅者/Spring 监听 | Outbox 中继以签名 HTTP Webhook 投递业务回调端；可选扩展其他投递端口 |
| 身份 | 宿主安全上下文（`PlatformPrincipal`），应用层取当前操作人 | 用户经 BFF/网关带令牌访问；服务间调用需可信服务身份/令牌传播；写接口校验操作人 |
| 租户 | 宿主租户上下文；网关强制 Flowable tenantId | 同样强制租户；独立模式更容易实施租户独立 schema（H03） |
| 前提 | 宿主需具备平台 core/安全/租户/数据/Flyway 能力；缺 HRM/IAM 目录适配则办理人解析会失败 | 独立应用内自带平台安全/数据/Flyway 等所需平台组件与适配器 |
| 运维 | 随宿主发布、共用资源；引擎线程/表随宿主存在 | 独立发布/扩缩容/故障隔离，运维成本更高 |
| 切换 | 改依赖与配置、迁移运行方式，数据在同一 schema 可平滑；切换前停止旧形态写入，避免双活 | 反向同理 |

**与任意服务合并不等于零前提**：宿主必须是基于平台框架（Spring Boot 4.1.3 + 平台模块装配/Flyway/安全上下文）的服务，能提供 `snail_erp_approval` schema 与数据源、身份与租户上下文。若宿主没有 HRM/IAM 目录能力，需要提供目录适配或使用独立形态。这是本方案明确的前提，不承诺给完全无关的第三方技术栈「加个依赖就可用」。

**可插拔的关键设计约束**

1. `approval-api` 不依赖 Spring/MyBatis/Flowable，只放 DTO、Command、Event、统一客户端合同 `ApprovalClient`、SPI 与结果模型；业务模块只依赖它（远程调用再依赖 `approval-client`）。
2. `approval-core` 不依赖任何业务模块（采购/销售/HRM 等）；需要外部数据时只调 SPI 接口，由适配层或宿主提供实现。
3. `approval-starter` 提供自动装配与模块元数据；宿主是否启用由是否引入 starter + `snail.approval.enabled` 控制。需在 W1 验证：Flowable 官方自动装配在 `enabled=false` 时可能仍会尝试创建引擎——若不能通过条件/排除关闭，则改为手动 `ProcessEngineConfiguration` 装配（依赖 `flowable-spring` 而非 Boot starter）或提供不引入 starter 的宿主打包约束，确保「不启用 = 不创建引擎、不建表、不启动作业线程」。
4. 引擎事务数据源必须与审批平台表一致；**不得**把 Flowable 放在宿主主库而把平台表放另一个数据源（否则部署/发布/启动无法原子回滚）。
5. 独立形态不与嵌入式同时写同一个库；切换是一次运维动作，不是运行时双活。
6. 同一宿主内若还存在其他 Flowable 引擎，需隔离引擎 Bean 名/配置前缀/表前缀，并在 W1 做多引擎共存验证（当前 ERP 无其他引擎）。

### 5.3 模块与构件拆分

| 构件 | 位置 | 职责与依赖约束 |
| --- | --- | --- |
| `snail-erp-approval-api` | 现有模块 `.../snail-erp-approval-api` | `client`（统一合同 `ApprovalClient`、启动/撤回/终止命令、状态与结果视图）、`spi`（`ApprovalDirectoryPort`、`ApprovalBusinessDataPort`、`ApprovalFilePort`、`ApprovalNotificationPort`、`ApprovalEventDeliveryPort`、`ApprovalServiceHandler` 注册接口、`ApprovalIdentityPort`）；纯 Java，不使用 Flowable/MyBatis/Spring Web |
| `snail-erp-approval-core` | 现有模块 `.../snail-erp-approval-core` | `application`（应用服务/事务边界）、`domain`（领域规则、枚举、台账与加签计划）、`infrastructure.flowable`（唯一 Flowable import 区：引擎网关、配置、BPMN 校验、变量策略、身份桥、作业处理器）、`infrastructure.persistence`（平台表 PO/Mapper/Repository；MyBatis-Plus）、`infrastructure.client`（LOCAL 本地适配）、`infrastructure.web`（REST 与内部集成端点）、`config`（配置属性）；Outbox/通知/目录等默认实现位于 application/infrastructure |
| `snail-erp-approval-starter` | 现有模块 `.../snail-erp-approval-starter` | `AutoConfiguration` 条件装配，注册核心 Bean、引擎、Flowable 迁移资源与 `snail-module.yml`、平台表 Mapper 扫描定义；LOCAL 模式注册 `@Primary ApprovalClient` 本地适配；默认无业务耦合 |
| `snail-erp-approval-client` | 现有模块 `.../snail-erp-approval-client` | 业务侧统一客户端自动装配：OpenFeign URL / SERVICE_NAME 两个远程客户端，统一包装为 `ApprovalClient`；透传认证、语言与追踪头，超时与错误码映射；依赖 `approval-api`、OpenFeign、平台 core；LoadBalancer 由 SERVICE_NAME 使用方提供 |
| `snail-erp-approval-adapter-platform`（规划，未独立成模块） | `snail-platform-support` 下新增子模块或并入 starter 的可选装配 | 平台身份/权限、IAM 用户/角色与组织只读适配、通知/文件 SPI；当前代码的 IAM 目录回退查询直接位于审批 core 的 Repository，HRM/邮件/短信/文件等外部适配仍未实现 |
| 独立应用 `snail-erp-app-approval`（建议新增） | `snail-platform-assembly/snail-erp-app-approval` | 独立 Flowable 流程服务进程：引入 starter + 平台安全/数据/装配、适配器、独立配置与 schema 迁移；不引任何业务模块 |
| 前端（修改现有） | `snail-platform-frontends/platform-frontend-admin/src/views/approval/**` | 设计器、模型/模板、待办/已办/我发起/抄送、详情/轨迹、管理页；移动端在现有移动端工程新增审批页面 |
| 测试/迁移资源 | `approval-core` 或 starter 的 `src/main/resources/db/migration/snail_erp_approval/` | Flowable 8.0.0 引擎表 DDL + 平台表 DDL，Flyway 版本化 |

后端包结构建议（`approval-core`）：

```
com.snail.erp.approval
├── application/{model,template,instance,task,notification,admin}   # 应用服务，声明事务
├── domain/{model,instance,task,outbox,common}                      # 领域对象/规则/台账构造
├── infrastructure/
│   ├── flowable/     # ProcessEngineGateway、FlowableConfig、BpmnSecurityValidator、变量策略、事件监听、JobHandler
│   ├── persistence/  # PO/Mapper/Repository（仅平台表，不写 ACT_*）
│   ├── integration/  # OutboxRelay、WebhookSender、通知/目录/文件 SPI 实现
│   └── timer/        # 对账、催办补偿、清理任务
├── adapter/          # REST Controller（管理端/任务/实例/设计器目录/管理运维）
└── config/           # ApprovalProperties、条件装配配置
```

### 5.4 引擎接入设计

沿用参考项目 `snail-framework-workflow` 的成熟做法，移植到 `approval-core/infrastructure/flowable`：

- **自动配置禁用引擎自建表/自检/IDM/JPA**：`flowable.database-schema-update=false`、`flowable.check-process-definitions=false`、`flowable.idm.enabled=false`、`jpa-enabled=false`；引擎配置 Bean 声明依赖 Flyway 初始化，确保迁移先完成；`async-executor-activate=true`（定时器/异步任务需要），`async-history-executor-activate=false`（历史同步，保证轨迹立即可查），`history-level=audit`，`enable-safe-xml=true`，`definition-cache-limit` 按默认/调优。以上属性名以 Flowable 8 Spring Boot 实际配置为准，W1 用启动测试锁定。
- **引擎 DDL**：从 Flowable 8.0.0 发行包/引擎资源提取 MySQL DDL，纳入 Flyway 版本脚本（参考项目 `snail-platform-backend/snail-platform-start/src/main/resources/db/migration/workflow/V3__init_workflow.sql` 含 ACT_/FLW_ 表可对照）；启动时执行 `FlowableSchemaCompatibilityChecker`（校验 `ACT_GE_PROPERTY` 版本与引擎常量一致），不匹配则拒绝启动并给出升级指引。后续升级 Flowable 必须同时提交 DDL 迁移与兼容性测试，禁止引擎运行中自动改表。
- **单一网关**：`ProcessEngineGateway` 定义 deploy/undeploy/suspend/activate、start、complete/reject/stateChange、claim/transfer/delegate/resolve、terminate/withdraw、queryTodo/queryDone、getHistory/trace、nextNodes、jobs 等；所有 Flowable API 调用集中此层，application 层只依赖接口。网关不做业务事务声明（由应用服务经 `store.inTx` 控制边界），不建 ACT_* Mapper、不拼引擎表 SQL。
- **租户/身份**：Flowable 的 tenantId 由网关从安全上下文强制设置，绝不信任入参 tenant；操作人由应用层从 `PlatformPrincipal` 取，网关拒绝空操作人；异步 Job（定时器/超时）由系统上下文根据流程实例的租户设置 `TenantContext` 并在 finally 清理；不依赖 Flowable IDM 的 Security 上下文。
- **异常映射**：Flowable 的 NotFound/IllegalArgument 类映射业务可读的 `ApprovalException`（404/409/400）；引擎内部错误映射 500 并记录 traceId；不把 Flowable 堆栈/内部 SQL 泄露给前端。
- **事务一致性**：发布、启动、办理、撤回、终止等应用服务方法在本地事务内调用引擎并通过 MyBatis 写审批平台表/Outbox；引擎表与平台表同一数据源和事务管理器，任一失败整体回滚。单测/集成测试必须覆盖「引擎成功但平台写失败/反之」的原子性。
- **多实例/并行支持**：Flowable 原生支持 multiInstance（会签）、parallelGateway；参考项目有 `WorkflowParallelJoin`/并行汇聚校验与 `WorkflowNextNodePredictor` 可参考移植预测算法；但本方案不依赖参考实现的业务语义，预测按新审批规则实现并覆盖会签/条件/汇合测试。

---

## 6 详细设计

### 6.1 数据模型

#### 6.1.1 表归属与命名

- 审批平台表统一前缀 `erp_approval_`，位于 schema `snail_erp_approval`。
- 引擎表沿用 Flowable 默认名 `ACT_*`、`FLW_*`，与审批平台表同 schema；由 Flowable 负责运行时读写，平台代码只通过网关调用。禁止在其上建业务外键/触发器/自定义索引改动（除明确的性能索引评审后添加）。
- 主键：平台表使用 `BIGINT`（雪花 ID）或 `VARCHAR(32)` 业务 ID，按平台现有约定；本文用 `id` 表示主键。通用审计字段：`created_at`、`created_by`、`updated_at`、`updated_by`；平台表带 `tenant_id`。
- 所有时间存 UTC（DATETIME(3)），展示层按用户时区转换；`deleted` 仅模型/模板等可逻辑删除，台账、实例历史、Outbox 不物理删除（清理策略见 7.4）。
- **持久化实现（V1.1）**：14 张平台表由审批 core 的 MyBatis-Plus PO（`infrastructure.persistence.po`）→ Mapper（`...mapper`，继承 `BaseMapper` 或带参数化注解 SQL 的查询 Mapper）→ Repository（`...repository`）访问；应用服务通过 Repository 读写，不直接使用 `JdbcTemplate` 或内嵌 SQL，PO 通过 `@NoAuditColumns` 适配平台审计拦截器。系统模板查询（`tenant_id=0`）与无租户上下文的后台 Outbox/超时扫描在 Mapper 方法上显式 `@InterceptorIgnore(tenantLine="true")`，SQL 仍逐项携带 `tenant_id` 条件并保留租户隔离测试。Flowable 的 `ACT_*`/`FLW_*` 表仍只通过 `infrastructure.flowable` 网关访问，不建平台 Mapper。

#### 6.1.2 核心表

| 表 | 关键字段 | 说明 |
| --- | --- | --- |
| `erp_approval_model` | id, tenant_id, model_key, name, category, description, status(DRAFT/PUBLISHED/DISABLED), current_definition_id, form_schema_json, version_lock, created/updated | 租户内可编辑模型；`model_key` 租户内唯一；原始 BPMN/表单存在版本表中，草稿保存到当前草稿版本记录或单独草稿列；乐观锁防并发覆盖 |
| `erp_approval_definition` | id, tenant_id, model_id, model_key, process_definition_id, flowable_deployment_id, version_no, status(DRAFT/PUBLISHED/SUSPENDED/DISABLED), bpmn_xml(LONGTEXT), form_schema_json, xml_checksum, published_by, published_at, created | 平台定义台账与 Flowable 部署映射；每个发布版本不可变（DRAFT 行发布时生成新 PUBLISHED 行或更新草稿行状态后冻结）；`version_no` 模型内递增；同一 model_key 可多版本并存 |
| `erp_approval_template` | id, tenant_id(0=系统), template_key, name, category, description, bpmn_xml, form_schema_json, status, version_no, created/updated | 模板中心；复制模板到租户模型时做 key 重写；系统模板不允许租户修改 |
| `erp_approval_instance` | id, tenant_id, business_type, business_key, active_key(运行中=业务键,终态=NULL), business_title, model_key, definition_id, definition_version, process_instance_id, start_user_id, start_user_name, status(RUNNING/APPROVED/REJECTED/WITHDRAWN/TERMINATED), status_reason, start_time, end_time, finish_action, variables_snapshot_json, subject_snapshot_json, form_data_json, idempotency_key, created/updated | 实例台账与运行索引；唯一索引：`(tenant_id, business_type, active_key)` 防同一单据并行运行；`(tenant_id, idempotency_key)` 防重复启动；`process_instance_id` 唯一；变量快照受大小限制；业务摘要用于列表/详情快速展示（不可作为业务权威） |
| `erp_approval_task_record` | id, tenant_id, instance_id, task_id, task_def_key, task_name, action(START/CLAIM/UNCLAIM/APPROVE/REJECT/RETURN/TRANSFER/DELEGATE/DELEGATE_RESOLVE/ADD_SIGN/REMOVE_SIGN/WITHDRAW/TERMINATE/AUTO_APPROVE/TIMEOUT_REMIND/TIMEOUT_AUTO_PASS/TIMEOUT_AUTO_REJECT/CC/COMMENT), operator_id, operator_name, target_user_id, target_user_name, comment, variables_json, attachments_json, occurrence_time, created_at | 审批动作台账：只增不改；每次动作一条；提供代办记录与时间线；不存敏感个人信息明文（展示名可存快照，禁止身份证/银行卡等） |
| `erp_approval_adhoc_sign` | id, tenant_id, instance_id, engine_task_id, node_key, sign_type(BEFORE/AFTER), signer_user_id, signer_name, status(PENDING/APPROVED/REJECTED/CANCELED), original_operator_id, held_variables_json, comment, created_by, created_at, finished_at | 平台侧加签计划：前加签/后加签/减签；与引擎任务协作控制；状态机见 6.5.3 |
| `erp_approval_cc` | id, tenant_id, instance_id, user_id, user_name, node_key, read_at, created_at | 抄送我的/已读；唯一 `(tenant_id, instance_id, user_id, node_key)` 幂等 |
| `erp_approval_notification` | id, tenant_id, user_id, channel(IN_APP/MAIL/SMS), type, title, content, ref_type, ref_id, read_at, status(PENDING/SENT/FAILED), retry_count, sent_at, created_at | 站内消息与外部通道发送记录；站内消息供消息中心查询；按事件+收件人去重 |
| `erp_approval_outbox_event` | id, tenant_id, event_id(UUID唯一), event_type, event_version, aggregate_type, aggregate_id, payload_json, status(NEW/PROCESSING/SENT/FAILED/DEAD), retry_count, next_retry_at, lease_owner, lease_until, last_error, created_at, sent_at | 事务发件箱；与动作同事务插入；中继线程领取/投递/退避/死信；可人工重试 |
| `erp_approval_idempotent_command` | id, tenant_id, idempotency_key, command_type, request_hash, result_ref, status(SUCCESS/PROCESSING), expires_at, created_at | 关键命令幂等去重（启动/办理/撤回等）；同 key+同哈希返回原结果，同 key 异哈希报冲突；过期清理 |
| `erp_approval_admin_log` | id, tenant_id, operator_id, action, target_type, target_id, detail_json, reason, created_at | 管理动作审计：终止、迁移、定义启停、作业重试、模板管理、超级管理员跨租户访问；不可篡改 |
| `erp_approval_migration_record` | id, tenant_id, instance_id, from_definition_id, to_definition_id, from_version, to_version, operator_id, reason, status(DRY_RUN/SUCCESS/FAILED), detail_json, created_at | 实例迁移记录 |
| `erp_approval_remote_service` | id, tenant_id, service_key, name, base_url, auth_type, secret_ref, timeout_ms, enabled, created/updated | 远程服务节点目录（白名单）；凭据仅存引用名，不存明文密钥 |
| `erp_approval_tenant_config` | tenant_id, timezone, notification_channels_json, reject_default, retention_days, schema_mode, updated_at | 租户级配置（是否独立 schema、保留天数、通道开关等） |

索引原则：实例列表 `(tenant_id, status, start_time)`、`(tenant_id, start_user_id, start_time)`；待办查询依赖 Flowable 任务表索引 + 平台任务记录/抄送索引；台账 `(tenant_id, instance_id, created_at)`、`(operator_id, created_at)`；Outbox `(status, next_retry_at)`；通知 `(tenant_id, user_id, read_at)`；模型 `(tenant_id, model_key)` 唯一。

#### 6.1.3 草稿与版本的不可变性

- 模型 DRAFT 状态可反复覆盖保存（只允许一个编辑者时用乐观锁 `version_lock`；多人并发以版本冲突提示刷新）。
- 发布时：校验 XML → 生成不可变定义记录（保存 XML 校验和、版本号）→ 调引擎部署到 Flowable（tenantId + 流程 key）→ 引擎返回 deploymentId/processDefinitionId → 同事务回写定义记录与模型指针 → 提交后缓存失效/事件通知。
- 同一 model_key 再次发布时 Flowable 自动递增版本，但业务展示版本以 `erp_approval_definition.version_no`（从 1 开始）为准，映射保存 `process_definition_id`（Flowable `key:version:id` 格式）。
- 停用/挂起：新实例不可再按该定义启动（模型停用/定义挂起）；在途实例继续执行（Flowable 挂起定义时不挂起已有实例，或按需只禁止新启动）。恢复激活可重新启动新实例；对旧版本停用不影响新版本。
- 删除模型：仅当从未发布且无实例时可物理/逻辑删除；否则仅允许停用，定义与实例永久保留。

### 6.2 流程定义与设计器

#### 6.2.1 前端设计器功能

- 画布：复用 bpmn-js 18.x（`BpmnCanvas.vue` 模式），支持缩放/拖动/连线/撤销重做/对齐；元素栏按本期白名单开放：开始、结束、用户任务、排他网关、并行网关、包容网关（可选，见 6.3）、服务任务（受控处理器）、定时边界事件、连线（条件/默认）。
- 属性面板：
  - 用户任务：名称、办理人规则（见 6.4.2）、多人模式（单人/会签全部/会签比例/或签/依次）、审批按钮策略（通过/驳回/转办/加签是否显示）、驳回策略（默认终止/可退回指定节点）、超时配置（时长/触发动作/提醒次数）、通知与抄送（站内/邮件/短信、用户/角色）、表单字段权限（只读/可填）、自动审批条件。
  - 网关/连线：条件表达式、默认流；
  - 服务任务：登记处理器 key（从后端已注册列表选择，不可手输任意类名/URL）；
  - 边界定时器：timeDuration/timeDate/timeCycle（受控格式）及触发动作处理器；
  - 流程级：流程 key/名称/分类/说明、发起人是否可撤回、重复发起策略、表单 schema。
- 客户端校验（`bpmnValidator.ts` 增强）与提交前服务端校验双保险；服务端校验为最终权威，错误需返回元素 id/行号/可读原因，前端定位高亮。客户端校验不能替代服务端白名单。
- 导入/导出：导出 `.bpmn20.xml` + `form-schema.json`（可打包为 zip）；导入时重写流程 id 为租户模型 key（参考 `BpmnKeyRewriter` 只改 process id 与相关引用属性），导入后进入草稿并强制走发布校验。
- 简易配置模式：表单向导（节点列表、审批人/会签模式、条件分支、超时、抄送）→ 后端/前端模板生成标准 BPMN XML → 保存为模型草稿；之后可在 BPMN 设计器继续编辑；不支持的能力（子流程、任意脚本）不生成，保证生成的 XML 通过校验。
- 流程测试/模拟：发布前对草稿做「校验 + 示例变量模拟」—用校验器检查结构，用规则解析计算示例办理人/下一节点路径（无副作用、不创建正式实例）；测试运行可创建标记为 TEST 的隔离实例（不通知外部、不写业务回调，查询标注，不占业务唯一键）或仅做无状态预测；推荐先做无状态校验+路径预测，真实测试实例作为可选项在 H 确认。**方案取舍**：为避免测试实例污染生产数据，默认提供无状态预测与校验，若要「测试实例」需使用独立测试租户/测试环境，不放到生产租户。

#### 6.2.2 模板中心

- 系统模板：平台预置（如通用审批、请假、费用报销、采购请购等仅流程骨架），`tenant_id=0`，只读；租户从模板复制生成自己的模型（key 重写为租户模型 key，Flowable process id 与模型 key 对应）。
- 租户模板：租户管理员可将本租户模型另存为模板、启停模板；模板版本与模型版本类似。
- 模板不包含业务核心语义；业务表单/摘要由业务模块提供。

### 6.3 BPMN 安全校验与变量策略

#### 6.3.1 BPMN 白名单（服务端最终校验）

参考 `snail-platform-backend/.../BpmnSecurityValidator.java`（已有元素/属性/表达式白名单、大小/数量限制、并行扇出/汇聚规则），ERP 按本期扩展并实现为 `BpmnSecurityValidator`：

| 校验类别 | 规则 |
| --- | --- |
| 文档 | 仅 UTF-8 XML；大小 ≤ 2MB；元素总数 ≤ 300（可配置，建议值）；禁止 `DOCTYPE`、外部实体、XInclude、外部 DTD；仅一个 `process`；必须有且仅有 1 个开始事件、≥1 个结束事件、≥1 个用户任务 |
| 元素白名单 | `definitions`、`process`、`startEvent`、`endEvent`、`userTask`、`exclusiveGateway`、`parallelGateway`、`inclusiveGateway`（若启用）、`serviceTask`、`boundaryEvent`+`timerEventDefinition`、`sequenceFlow`、`conditionExpression`、`incoming`、`outgoing`、`multiInstanceLoopCharacteristics`、`completionCondition`、`documentation`、`extensionElements`（仅受控扩展）；**禁止**脚本任务、调用活动、子流程（本期）、信号/消息事件、任意 Java 类/表达式监听器 |
| 属性白名单 | 结构属性（id/name/sourceRef/targetRef 等）与受控扩展属性（办理人规则、按钮策略、通知/抄送、超时、自动审批、多实例、处理器 key 等）；禁止 `flowable:class`、`flowable:delegateExpression`、`activiti:*` 与任意未列入属性 |
| 表达式 | 仅 `${...}` 内允许：变量标识符、字符串/数字/布尔字面量、空白、括号、比较/逻辑/算术运算符（如 `== != < <= > >= &&`、逻辑或、`! + - * /`）；禁止 `. , [ ] # @`、方法调用、Bean 引用、类型引用、赋值、构造；服务端用白名单词法/语法解析校验，并由 Flowable 的受限表达式求值；变量名必须通过变量策略校验 |
| 并行/包容 | 并行网关必须成对扇出/汇聚；扇出分支各自只有一条无条件出线且最终汇合到对应汇聚网关；禁止扇出同时汇聚；条件仅允许在排他网关出线或默认流使用；禁止无条件循环/回环（审批回退由运行时状态变更实现）；包容网关若启用需实现同等汇合校验（H/评审确认后可先禁用包容网关） |
| 服务任务 | 只能引用已注册处理器 key；处理器实现由审批服务内置或管理员在服务目录登记；禁止在 XML 中直接写 URL、类名、脚本 |
| 定时器 | 仅允许合法 ISO-8601 duration/date/cycle 格式；循环次数/间隔上限校验，防止风暴 |
| 其他 | 节点 ID 唯一；连线引用存在；用户任务必须有办理人规则（无规则时按空策略处理并校验通过但提示）；多实例 collection 只能来自受控变量或平台解析规则，不能是任意表达式 |

校验失败返回结构化错误列表（code、elementId、message、severity），发布接口拒绝保存为已发布版本。客户端校验规则同步维护但仅作提示。

#### 6.3.2 流程变量策略（`ApprovalVariablePolicy`）

参考 `WorkflowVariablePolicy` 的限制并适配：

- 只接受标量类型：`String`、`Integer`、`Long`、`Double`、`BigDecimal`、`Boolean`、`List<String>`（列表项上限建议 20~50 可配置）；拒绝对象/Map/日期/文件/二进制/`null` 变量值（null 视为未传）。
- 变量数量上限（默认建议 32，可配置）；变量名正则 `[A-Za-z][A-Za-z0-9_]{1,63}`；字符串长度默认 ≤1024 字符（可配置）；整体序列化快照上限（如 32KB）；错误文案点名具体变量。
- 启动/办理时的变量必须通过策略；条件表达式引用未定义变量应失败可读错误（或按显式默认值，校验阶段要求变量声明/示例）。
- `initiator`、`tenantId`、系统保留变量由平台注入，调用方传入同名变量直接拒绝；业务敏感字段（证件号/银行卡/联系方式等）不得作为流程变量；如需条件判断用脱敏/派生字段并在业务侧校验。
- 变量写入 Flowable 供表达式/预测使用；平台实例保存快照；历史中变量可能被引擎记录，需按敏感数据分级控制流程变量范围。

### 6.4 运行时设计

#### 6.4.1 实例状态机

```
(发起) → RUNNING ──最终审批通过/超时自动通过──► APPROVED
             ├──驳回终止/超时自动驳回──► REJECTED
             ├──发起人撤回──► WITHDRAWN
             ├──管理员终止/业务取消──► TERMINATED
             ├──驳回至指定节点──► RUNNING（回到目标用户任务）
             └──通过非最终节点/会签未完成──► RUNNING
```

- 状态由审批应用服务在同一本地事务内写入 `erp_approval_instance`，引擎执行结果决定去向；`finish_action`/`status_reason` 记录具体来源（如 `REJECT_TERMINATE`、`TIMEOUT_AUTO_REJECT`、`ADMIN_TERMINATE`、`BUSINESS_CANCEL`）。
- **状态对账**：定时对账任务比对 Flowable 历史实例结束标志/活动节点与平台实例状态（及活动任务集合），发现漂移记录告警并修复（只修平台可推断项，不凭空改审批记录）；另注册 Flowable 全局事件监听（PROCESS_COMPLETED/PROCESS_CANCELLED）在同事务兜底更新终态，防止异步分支漏写。
- 任何终态变更必须在同一事务写 Outbox（`approval.instance.*`），业务侧据此更新单据状态。
- 实例终止（管理员/业务取消）删除引擎运行时实例并保存原因，历史保留供查询；引擎删除通过网关统一执行，禁止直连表。

#### 6.4.2 发起流程

1. 业务方（同 JVM 模块或远程服务/BFF）调用 `ApprovalClient.start(ApprovalStartCommand)` 或 `POST /api/approval/instances`。
2. 应用层从安全上下文取租户、用户（不接受请求体中的租户/操作人）；校验业务类型与业务键非空、标题长度、变量策略、表单快照大小；校验模型/定义存在且处于可启动状态（最新已发布版本或指定版本）。
3. 幂等与防重：若相同 `idempotency_key` 已成功返回原结果；若同租户同业务类型+业务键已有 RUNNING 实例，返回 409/现有实例信息（按合同约定，默认重复启动返回已存在实例信息并标记幂等，不重复创建）。
4. 事务内：创建 `erp_approval_instance`（status=RUNNING，active_key=业务键，预生成平台实例 id）→ 调引擎 `startProcessInstanceByKeyAndTenantId`，以平台实例 id 作为 Flowable businessKey，注入保留变量（发起人、租户、实例 id）→ 回写 `process_instance_id` → 记录 `START` 台账 → 写 Outbox `approval.instance.started`。
5. 启动后：若首个用户任务解析到办理人，生成通知/待办（任务来自引擎查询）；自动审批节点在启动事务内按策略自动通过并记录；如首节点就是终审且自动通过，则直接完成实例（状态由后续同步逻辑落终态）。「发起即办结」需要业务模板支持（校验阶段确保）。
6. 提交后事件投递异步进行；过程内失败整体回滚，不留下孤立实例/孤儿引擎实例。

#### 6.4.3 任务查询（待办/已办/我发起）

- 待办：合并查询 Flowable 活动任务与平台 `erp_approval_adhoc_sign` 中待本人处理的加签任务；按以下维度命中：指派人=我 / 候选用户包含我 / 候选组包含我的角色或组织 / 委托给我 / 加签给我 / 未签收但可由我办理的候选人任务（是否必须签收才可办可按模板配置，默认候选人可直接办理，办理即签收，与参考项目一致）。数据必须限定当前租户与当前用户。
- 候选组解析：角色/部门等由 `ApprovalDirectoryPort` 解析为当前用户对应组集合；租户隔离和权限：只查当前租户；列表分页排序（创建时间倒序）。
- 已办：来自 `erp_approval_task_record` 中本人作为操作人的动作与结束任务；按实例/时间/动作筛选。
- 我发起：`erp_approval_instance.start_user_id = 当前用户`；抄送我的：`erp_approval_cc`。
- 列表返回统一摘要 DTO（实例 id、标题、业务类型、当前节点、状态、发起人、发起时间、当前办理人、我的待办动作等），不返回敏感全量表单。
- 权限边界：普通用户只能看到自己参与（发起/办理/抄送/被加签）的实例详情；管理员按权限码可查看租户内；超级管理员跨租户需显式切换并审计。查询接口与详情接口均做此校验（不能只靠列表过滤）。

#### 6.4.4 任务动作与并发规则

| 动作 | 前置校验 | 引擎/平台实现 | 结果与事件 |
| --- | --- | --- | --- |
| 签收 claim | 任务活动、租户匹配、本人是候选人或指派人；未签收；未被他人签收 | 调引擎 claim；写 CLAIM 记录 | 待办归属更新；可选事件 `approval.task.claimed`（本期不必对外） |
| 通过 approve | 任务活动且属于当前办理人（或候选人/委托/加签合法）；加签前置门槛已满足；变量合规；若为会签节点按多实例规则；目标节点校验（若选择驳回不用） | 无加签挂起时调引擎 complete；触发多实例完成条件/网关流转；若流程结束则同步终态 | 写 APPROVE 台账；Outbox 任务/流程事件；若结束写终态事件 |
| 驳回 reject | 同上权限；驳回目标合法（终止模式无需节点；退回模式目标必须是当前流程中存在的用户任务且允许退回；默认整单驳回） | 终止模式：`deleteProcessInstance`（原因 reject）并设置 REJECTED；退回模式：取消其他活动分支并将执行移至目标节点（Flowable `createChangeActivityStateBuilder`；会签/并行残余任务取消）；写 REJECT/RETURN 台账 | 实例 REJECTED 或保持 RUNNING 回退；通知发起人/相关人；Outbox 终态或退回事件 |
| 撤回 withdraw | 仅发起人、实例 RUNNING、流程配置允许撤回；当前节点若在最终审批中不可撤回（按配置/默认允许仅非终审节点） | 删除引擎运行时实例（原因 withdraw）；置 WITHDRAWN | 写 WITHDRAW 台账；Outbox 终态事件；通知当前办理人 |
| 终止 terminate | 管理权限 `erp:approval:admin:instance` 或业务取消合法签名；原因必填 | 删除引擎实例；置 TERMINATED；写管理员日志 | 写 TERMINATE 台账；Outbox 终态事件 |
| 转办 transfer | 当前办理人可转办；目标用户同租户有效；目标任务非终态；不得转给当前任务其他无效对象 | 更新 Flowable 任务指派人；写 TRANSFER 记录；通知目标人 | 原用户待办消失，目标人出现待办 |
| 委托 delegate | 支持临时委派：任务委托给他人办理后归还原办理人（或明确委托模式）；目标有效同租户 | Flowable delegateTask/resolveTask；平台记录 DELEGATE/DELEGATE_RESOLVE 台账 | 办理状态区分委托人与原办理人；审批意见归属最终操作人 |
| 加签/减签 | 当前任务活动且操作人有权限（当前办理人/管理员）；目标用户有效；节点支持；前加签/后加签/会签中加签规则见 6.4.5 | 平台 `erp_approval_adhoc_sign` 控制 + 引擎协作（扣住/释放引擎 complete）；写 ADD_SIGN/REMOVE_SIGN 台账 | 新待办生成/移除；审批记录保留 |
| 批量通过 | 对每个任务逐项校验；允许部分成功并返回逐条结果 | 逐任务调用同一应用服务（独立事务或逐项事务，建议逐项独立事务避免一个失败拖累全部） | 返回成功/失败列表；失败原因明确 |
| 催办 | 操作人须为发起人、当前办理人或管理员；节流（同一实例同一接收人 N 分钟内去重） | 记录 REMIND 台账；Outbox 通知任务 | 通知被催办人；不改流程状态 |

**并发控制**：所有写动作校验任务状态 + 实例状态，依赖数据库行锁/乐观版本与 Flowable 自身任务并发控制；同一任务并发通过只能成功一次，另一请求返回 409/已处理；幂等键相同返回首次结果。必须写并发测试（见 8.4）。

#### 6.4.5 会签、或签、加签与减签

- **原生会签/或签**：用户任务配置 `multiInstanceLoopCharacteristics`：
  - 会签全部：`completionCondition = ${nrOfCompletedInstances == nrOfInstances}`（或由 Flowable 默认全部完成）；
  - 任意/或签：`completionCondition = ${nrOfCompletedInstances >= 1}`；
  - 比例会签：生成条件如 `${nrOfCompletedInstances * 100 >= nrOfInstances * requiredPercent}`，比例由节点属性 `approval:approveRatio` 控制并校验范围（如 60~100），表达式由系统生成而非用户手写；
  - 依次会签：`isSequential=true`，按解析出的用户列表顺序生成任务。
  - 用户集合：由办理人规则在进入节点时解析为变量（例如 `approverList`），或使用受控 collection 表达式；解析失败按空处理策略。
  - 任一审批人驳回：默认整单 REJECTED 终止并取消其余分支（是否允许会签中单人驳回终止由节点 `rejectPolicy` 控制，默认整单终止）。
  - 平台记录每一位的通过/驳回与时间；`nrOfCompletedInstances` 等由引擎维护，平台不重算。
- **平台加签（Ad-hoc）**：为支持前加签/后加签/中途追加/撤销某一加签而不修改 BPMN，采用「平台加签任务 + 引擎任务闸门」：
  - 加签任务展示在待办中，带 `FIRST`/`AFTER` 类型与来源任务；由加签人通过/驳回，写台账；其意见进入时间线；
  - **前加签**：当前引擎任务保持活动但平台闸门锁定，原办理人通过前校验其所有前加签任务已完成（全部通过）；若前加签被驳回，按当前节点驳回策略处理（整单驳回/退回），原任务不再通过；前加签人通过后释放原任务。
  - **后加签**：原办理人先通过时，其动作先校验并暂存变量/意见，若存在待完成后加签任务，则不立即调用引擎 complete（任务仍在引擎活动，但平台标记为「等待后加签」并对原办理人隐藏待办）；后加签全部通过后，由系统使用原办理人的暂存变量与意见执行引擎 complete；后加签驳回则按整单驳回处理，原通过不生效。审计记录区分原通过意见/后加签意见/最终生效时间。
  - **减签**：只允许撤销尚未办理的加签任务（PENDING），写 CANCELED 记录；已审批完成的记录不可撤销删除。
  - 为覆盖会签节点的加签：平台闸门同时适用于多实例下各引擎任务，最后一个引擎任务被扣住直到所有加签完成；不加签时直接调用引擎，零额外行为。
  - 该机制复杂度高，必须在 W2/W3 做状态机与并发测试（含引擎异常补偿：引擎 complete 成功但平台更新失败的回滚一致性）。
- **自动审批**：节点/实例进入用户任务时，若配置 `autoApproveCondition`（受控表达式）满足，则由应用服务在同一事务（或紧随的同步处理）调用引擎 complete 并记录 `AUTO_APPROVE`（操作人=系统，原因记录）；自动通过同样触发通知/后续节点；空审批人策略：
  - `AUTO_APPROVE`：解析不到办理人自动通过并审计；
  - `REJECT`：自动驳回并通知发起人；
  - `TO_ADMIN`：转给租户管理员/超级管理员（配置指定），生成待办；
  - `BLOCK`：启动/办理失败，返回可读错误。默认按节点配置，全局默认 `AUTO_APPROVE`（需 H 确认，建议默认 `TO_ADMIN` 更安全？此处给出建议：默认 `BLOCK` 对可预测性最好，但阻断流程；企业审批常用 `TO_ADMIN`。建议全局默认 `TO_ADMIN` 并在设计器显式提示）。为避免歧义在文档写「建议默认 `TO_ADMIN`，允许按节点覆盖」，列入 H 或 10.3 待确认。

#### 6.4.6 超时、催办与定时作业

- 节点超时在 BPMN 用边界定时器表达（`timeDuration`/`timeDate`/`timeCycle`，从节点进入时间计算），由 Flowable Async Executor 持久化调度；定时器触发进入 `ApprovalTimeoutHandler`（受控服务任务处理器）执行业务动作：发送超时提醒/升级通知、自动通过（代系统 complete）、自动驳回（整单终止）、或退回等。重复提醒用 cycle 定时器 + 最大次数控制。
- 手动催办走应用服务，写台账 + Outbox 通知（站内/短信/邮件）；按接收人+实例+时间窗口去重节流。
- 定时作业/异步处理器必须建立系统身份上下文与租户上下文（从流程实例/事件取 tenantId）；不能在无租户状态下调引擎（参考项目网关对无租户直接拒绝，ERP 网关同样强制）。
- 调度可靠性：Flowable Job Executor 集群锁保证执行一次（至少一次语义，处理器需幂等）；处理器失败按 Flowable 重试机制重试，超过阈值进入死信可观测；未来作业表可被运维查询与人工重试（通过引擎 API，不直接改表）。
- 平台定时任务（如 `@Scheduled`/调度适配）用于：Outbox 补偿中继、超时兜底对账、通知重试、幂等键清理；多实例部署需加分布式锁/抢占租约（Flowable 自身作业无需重复加锁）。

#### 6.4.7 CC、通知与下一节点预测

- **抄送**：节点进入/流程结束时由受控监听/服务处理器按节点配置（`ccUsers`/`ccGroups`/表单字段）解析接收人，写入 `erp_approval_cc` 与通知；同一实例同一用户同一节点去重；抄送不产生待办审批动作，可读详情（权限同参与人）。
- **站内通知**：审批自有 `erp_approval_notification` 表 + 站内消息 API；待办/通过/驳回/撤回/加签/催办/超时/抄送等按业务规则生成；已读未读；系统不双写业务表。
- **邮件/短信**：通过 `ApprovalNotificationPort` SPI 发送；通道开关/地址/凭据来自宿主配置或密钥管理，不存动态表明文；发送在事务外/中继中异步执行，失败重试与死信；站内消息失败不影响审批主流程。邮件模板、短信模板可配置（模板文件/租户配置），禁止在日志中输出手机号完整值。
- **下一节点预测**：接口 `GET /api/approval/tasks/{taskId}/next-nodes`（含 `targetNodeId` 参数可选）返回系统预测的通过/驳回/主要分支后的后续用户任务、办理人解析结果与是否终审；仅作 UI 辅助，不改变流程走向。预测算法候选：对引擎运行状态做假设推演或基于 BPMN 图 + 变量白名单静态/动态结合；参考项目 `WorkflowNextNodePredictor` 可移植思路，但需适配会签、并行汇合、包容网关与加签；对不确定性（表达式无法静态确定/未到汇聚/多分支）返回 `requireSelect/blockedReason` 类似结构由前端提示；预测失败不影响审批。
- **流程图回放**：`GET /api/approval/instances/{id}/trace` 返回节点历史（到达/离开/耗时/办理人/动作/意见摘要）与当前活动节点 id、走过的连线；前端 `InstanceFlowDiagram.vue`（移植改造参考项目）按高亮渲染；不把 Flowable 原始历史对象直接暴露给前端，使用平台 DTO。

### 6.5 业务任务与前端流程设计

#### 6.5.1 前端页面与路由（管理端 `platform-frontend-admin`）

建议在既有管理端路由下新增权限控制的「审批中心」分组：

| 路由（建议） | 页面 | 内容要点 |
| --- | --- | --- |
| `/approval/todo` | 我的待办 | 待办列表（带类型/来源/时间筛选、批量通过、角标）；点击进入详情；办理动作弹窗（意见、附件、下一节点预览、加签/转办/驳回对话框） |
| `/approval/done` | 已办 | 本人已处理记录（动作类型/结果/时间） |
| `/approval/started` | 我发起的 | 实例列表、状态、撤回/催办入口、重新发起（业务方允许时） |
| `/approval/cc` | 抄送我的 | 抄送记录、已读标记、查看详情 |
| `/approval/messages` | 消息中心 | 站内通知、已读/全部已读、跳转关联实例 |
| `/approval/instances/:id` | 审批详情 | 业务摘要/表单、流程轨迹时间线、流程图回放弹窗、当前节点与办理人、操作按钮（按权限/状态动态）、意见与附件、重试/错误提示 |
| `/approval/designer`、`/approval/designer/:modelId` | 流程模型列表/设计器 | 新建（空白/从模板）、搜索筛选、状态标签、复制/停用；设计器内画布+面板+校验、保存草稿、发布、版本历史/对比、导入导出、简易配置切换、模拟预测 |
| `/approval/admin/definitions`、`/approval/admin/instances`、`/approval/admin/jobs`、`/approval/admin/audit`、`/approval/admin/templates` | 管理后台 | 仅管理权限可见；挂起/激活/终止/迁移/作业重试/审计查询导出/模板管理/租户设置 |

**权限路由**：前端路由守卫按菜单/权限码控制；按钮按后端 DTO 返回的 `allowedActions` 与权限码双重控制，后端仍需独立鉴权。

#### 6.5.2 设计器迁移与改造步骤

1. 在 ERP 管理端 `package.json` 增加 `bpmn-js`、`diagram-js`、`tiny-svg`（版本对齐参考项目并锁定；`element-plus`/Vue 沿用 ERP 现有版本，不改主技术栈）。
2. 将参考项目 `snail-platform-frontend-workflow/src/views/modeler/designer/` 下 `BpmnCanvas.vue`、`customModules.ts`、`flowableExtension.ts`、`flowable.json`、`flowType.ts`、`bpmnValidator.ts`、`panel/*`、`DesignerPage.vue`、`demoFlow.ts` 移植到 `platform-frontend-admin/src/views/approval/designer/`，把 API 调用替换为 ERP approval API（`src/api/approval/*.ts`），把 UI 组件/样式/国际化（如平台已有 i18n）对齐 ERP。
3. 扩展 moddle descriptor 与面板：
   - 新增扩展属性：超时 `approval:timeoutDuration/timeoutAction/timeoutMaxRemind`、多实例 `approval:approveType(ALL/ANY/RATIO/SEQUENTIAL)/approveRatio`、加签按钮 `approval:allowAddSign`、驳回策略 `approval:rejectPolicy`、自动审批条件 `approval:autoApproveCondition`、服务任务 `approval:handlerKey`、边界定时器动作；前后端白名单同步（以共享契约文档/测试清单锁定，避免漂移）。
   - 元素栏开放本期元素；会签/或签从当前参考项目「不开放新建」扩展为可视化配置；保留参考项目对连线/默认流/回线样式等已实现规则。
4. 校验：保留客户端 `bpmnValidator.ts` 并新增上述规则提示；发布前调用后端校验接口，将错误映射到画布元素；客户端不承担安全。
5. 简易配置器：新增 `SimpleConfigurator.vue`，用结构化表单填写节点/审批人/条件/超时/抄送，调用后端生成 BPMN 草稿（或前端模板生成后交后端校验保存），与 BPMN 设计器互切；可作为从模板创建后的快捷编辑入口。
6. 运行页面复用与新建：将参考项目 `InstanceFlowDiagram.vue` 的「流程图高亮/回放」能力移植为 `ApprovalFlowDiagram.vue`；任务/实例/模型列表结构参考参考项目但按 ERP 视觉与权限体系重写；不复用参考项目登录/布局/请求/SSO 壳。

#### 6.5.3 移动端

- 现有移动端工程新增审批待办列表、详情、通过/驳回/转办/加签（简化交互）；设计器、管理后台不做移动适配；采用同一 REST API 与权限模型；列表使用分页与下拉刷新。
- 通知实时性：优先按当前平台能力做轮询角标/SSE（若平台已有推送机制则接入），不新增重型消息中间件。

#### 6.5.4 前端错误与状态处理

- 统一基于 ERP 现有请求封装（`ApiResponse`/`PageResult`），处理 401 会话、403 权限、409 任务已被处理（提示刷新待办）、422 校验错误高亮、5xx 友好提示+追踪号。
- 设计器离开前未保存提示、发布二次确认、版本冲突提示刷新；待办批量操作逐项结果展示；加载/空态/失败重试标准组件。

### 6.6 业务集成设计

#### 6.6.1 Java 合同（`approval-api`）

```java
public interface ApprovalClient {
    ApprovalStartResult start(ApprovalStartCommand command);
    ApprovalStatusView withdraw(ApprovalWithdrawCommand command);
    ApprovalStatusView status(String instanceId);
    ApprovalStatusView terminate(ApprovalTerminateCommand command);
}
```

- `ApprovalStartCommand`：`businessType`、`businessKey`、`businessTitle`、`modelKey`（或显式 `definitionId`）、`idempotencyKey`、`variables`（受策略约束的 Map）、`formData`（可选）、`subjectSnapshot`（业务摘要快照，大小受限）；租户与操作人由服务端安全上下文解析，不在命令中传递。
- `ApprovalWithdrawCommand` / `ApprovalTerminateCommand`：`instanceId` + `reason`（终止原因必填）；`withdraw` 仅发起人可调用，`terminate` 需管理员权限或经审批服务端校验的业务取消入口。
- `ApprovalStartResult`：`instanceId`、`processInstanceId`、`status`、`created`（是否新建/幂等命中）。
- `ApprovalStatusView`：`instanceId`、`businessType`、`businessKey`、`status`、`statusReason`、`currentNodes`、`startUserId`、`startTime`、`endTime`（当前节点以逗号拼接展示）。
- `ApprovalOutcome` 枚举：`APPROVED`、`REJECTED`、`WITHDRAWN`、`TERMINATED`；事件类型 `approval.instance.approved.v1` 等（及 started/returned/terminated），用信封承载 `eventId`、`tenantId`、`instanceId`、`businessType/businessKey`、`outcome`、`occurredAt`、`version`、`traceId`，不携带业务明细与敏感数据。
- SPI：
  - `ApprovalIdentityPort`：当前操作人/租户/是否具备权限（嵌入由宿主提供；独立由安全上下文/远程令牌提供）；
  - `ApprovalDirectoryPort`：按用户 id/关键字查询用户、角色成员、部门负责人/上级组织负责人、当前用户角色与部门；分页；租户隔离；
  - `ApprovalBusinessDataPort`：按 businessType/businessKey 取业务摘要/校验/是否允许撤回/表单字段权限；可空（无实现时只用快照）；
  - `ApprovalFilePort`：上传/下载/元数据/访问鉴权（附件引用）；
  - `ApprovalNotificationPort`：邮件/短信等外部通道发送；站内消息由审批服务内建；
  - `ApprovalEventDeliveryPort`：结果事件投递（本地/HTTP Webhook/未来 MQ）；
  - `ApprovalServiceHandler`：可注册的受控服务任务处理器（`handlerKey` ↔ bean），如 `httpCall`、`businessCallback`、`timeoutAction` 等。
- 业务接入步骤（LOCAL 嵌入）：业务模块引入审批 starter 并保持 `snail.approval.integration.mode=LOCAL`，直接注入 `ApprovalClient`（由 starter 注册的本地适配器实现，委托 `ApprovalInstanceService`）；业务事务提交后调用 `ApprovalClient.start`（或先落业务本地 outbox 投递，保证最终可重试）；可订阅本地审批事件；消费终态事件时以 `eventId`/业务状态机幂等处理，不得回写审批表。业务取消调用 `terminate` 并写原因，审批服务端校验权限。
- 业务接入步骤（独立 / 远程）：业务服务依赖 `snail-erp-approval-api` + `snail-erp-approval-client`（不引入 starter、不携带 Flowable）。`mode=URL` 配置 `snail.approval.integration.url`；`mode=SERVICE_NAME` 配置 `service-name`（默认 `snail-erp-approval`）并由宿主提供 Service Discovery 与 Spring Cloud LoadBalancer。client 注册 `ApprovalUrlFeignClient` 或 `ApprovalServiceNameFeignClient`，统一包装为 `ApprovalClient`，OpenFeign 调用内部端点 `/api/approval/integration/instances/start|withdraw|{instanceId}/status|terminate`；透传 `Authorization`、`Accept-Language`、`X-Request-Id`、`X-Trace-Id`、`traceparent`，连接/读取超时默认 2000/5000ms，HTTP 400/401/403/404/409/429 映射业务异常，其余映射 `SERVICE_UNAVAILABLE`。结果事件的生产级 Webhook 订阅/签名与业务回调仍需按生产要求补齐（见开发计划偏差）；业务→审批调用的失败补偿由业务方使用相同 `idempotencyKey` 重试，审批侧保证幂等。
- 安全边界：LOCAL 与远程适配器都不提供 `ApprovalFacade`；业务服务不得直接调用审批表或 Flowable 表。集成端点的租户、操作人与权限由审批服务端鉴权上下文与业务校验决定（`start` 校验 `erp:approval:instance:start`，`withdraw` 校验发起人身份，`terminate` 校验管理员权限，`status` 校验参与者/管理权限）。

#### 6.6.2 REST API（管理端/业务/BFF 可用，前缀 `/api/approval`，最终以 BFF/网关路由约定为准）

所有接口需登录态与权限码；请求/响应使用平台 `ApiResponse`/`PageResult`；写接口支持 `Idempotency-Key` 头或命令字段（与平台约定一致）。

| 分组 | 方法与路径 | 说明 |
| --- | --- | --- |
| 模型/设计器 | `GET /models` | 分页（租户/关键字/状态/分类） |
| | `POST /models` | 新建空白或 `{templateKey}` 从模板创建 |
| | `GET /models/{id}` | 模型详情（草稿/最新 XML/schema/状态） |
| | `PUT /models/{id}/draft` | 保存草稿（bpmnXml/formSchema/versionLock） |
| | `POST /models/{id}/validate` | 校验（不落发布版本）；返回结构化错误 |
| | `POST /models/{id}/publish` | 校验+发布；幂等/版本锁；返回定义摘要 |
| | `POST /models/{id}/disable` / `POST /models/{id}/new-version` | 停用/基于已发布版本新建草稿 |
| | `GET /models/{id}/versions` / `GET /definitions/{definitionId}/xml` | 版本历史/查看不可变 XML |
| | `POST /models/import` / `GET /models/{id}/export` | 导入/导出 |
| | `GET /templates` / `POST /templates` / `DELETE /templates/{id}` | 模板中心（管理权限） |
| | `POST /models/simple-config` | 简易配置生成草稿 BPMN（可选前端生成+校验） |
| | `POST /definitions/{id}/suspend`、`POST /definitions/{id}/activate` | 挂起/激活（管理权限） |
| | `POST /models/{id}/simulate` | 无状态模拟/预测（可选） |
| 运行时 | `POST /instances` | 发起（业务方或前端通用发起） |
| | `POST /instances/{id}/withdraw` | 发起人撤回 |
| | `GET /instances/{id}` / `GET /instances/{id}/trace` | 详情/轨迹+图高亮 |
| | `GET /instances/started` | 我发起的（分页） |
| | `POST /instances/{id}/terminate` | 管理员终止（原因必填） |
| | `POST /instances/{id}/notify` | 催办（发起人/管理员） |
| | `POST /instances/{id}/migrate` | 管理员迁移（支持 `dryRun`） |
| 任务 | `GET /tasks/todo` / `GET /tasks/done` / `GET /tasks/counts` | 待办/已办/角标 |
| | `GET /tasks/{taskId}` / `GET /tasks/{taskId}/next-nodes` | 任务详情/预测 |
| | `POST /tasks/{taskId}/claim` / `release` | 签收/释放 |
| | `POST /tasks/{taskId}/approve` / `reject` / `return` | 通过/驳回终止/退回指定节点（`reject` 请求可带 `targetNodeId`；`return` 可独立） |
| | `POST /tasks/{taskId}/transfer` / `delegate` / `resolve` | 转办/委托/委托归还 |
| | `POST /tasks/{taskId}/add-sign` / `remove-sign` | 前/后加签、减签 |
| | `POST /tasks/{taskId}/comments` | 仅评论（不动作，若不需可不提供） |
| | `POST /tasks/batch-approve` / `batch-reject` | 批量（逐项结果） |
| 抄送/消息 | `GET /cc` / `GET /notifications` / `POST /notifications/{id}/read` / `POST /notifications/read-all` | 抄送我的/消息/已读 |
| 目录 | `GET /directory/users` / `roles` / `org-leaders`（设计器/选人组件用） | 受控搜索（租户内） |
| 管理 | `GET /admin/instances`、`GET /admin/jobs`、`POST /admin/jobs/{id}/retry`、`GET /admin/deadletters`、`GET /admin/audit-logs`、`POST /admin/outbox/{id}/retry`、`GET /admin/tenant-config`/`PUT`、`GET /admin/health` | 管理权限；写操作写管理员日志 |
| 定义/引擎 | `GET /health`（引擎/异步执行器/迁移是否可用） | 供宿主健康检查/监控 |

> 详细字段级 OpenAPI 在 W2 产出 `docs/项目建设/模块详细设计/api/approval-openapi.yaml`（若项目约定放其他位置则随代码维护），本表确定资源与语义。

#### 6.6.3 权限码（需在 IAM 侧注册）

建议前缀 `erp:approval:`（具体前缀按平台现有 IAM 权限码规范对齐）：

- `erp:approval:model:list` / `:read` / `:create` / `:update` / `:delete` / `:publish` / `:import` / `:export`
- `erp:approval:template:list` / `:create` / `:delete`
- `erp:approval:instance:start` / `:read` / `:withdraw`（发起人身份校验）/ `:terminate`（管理）/ `:notify`
- `erp:approval:task:read` / `:approve` / `:reject` / `:claim` / `:transfer` / `:delegate` / `:add-sign` / `:remove-sign` / `:remind` / `:batch`
- `erp:approval:admin:definition` / `:instance` / `:job` / `:audit` / `:tenant-config` / `:super-admin`

除权限码外，任务办理必须做业务级参与者校验（assignee/candidate/delegatee/adhoc signer/管理员），详情/轨迹做实例参与人或管理权限校验；权限码不能替代数据权限。

### 6.7 安全设计

| 威胁 | 设计控制 |
| --- | --- |
| 恶意 BPMN 入侵 | 2MB/300 元素限制；XXE/DOCTYPE/external entity/XInclude 禁止；元素/属性白名单；服务任务仅处理器 key；表达式白名单；无脚本/无任意类；发布前校验并保存校验报告 |
| 表达式注入/越权访问 Bean | 自定义受限语法校验，禁止属性/方法/Bean/类型引用/赋值；Flowable 表达式仅消费受控变量；变量策略、类型/长度限制 |
| 多租户越权（IDOR） | 租户只取自安全上下文；所有查询/写操作带租户条件；Flowable 部署/实例使用引擎 tenantId；跨租户超级管理员需显式切换并审计；详情/轨迹/任务全部校验参与人或管理权限；测试覆盖跨租户 ID 访问 |
| 审批越权办理 | 操作人不能自改/代填；任务权属校验（assignee/candidate/委托/加签）；管理员代为操作须特定权限并留痕；重复/过期任务拒绝 |
| 路由/SSRF（远程服务/回调） | 仅允许登记的服务目录；URL 校验 scheme/host/port；禁止 metadata/link-local/非登记内网地址；限制响应大小/超时；重定向默认不跟随 |
| Webhook 伪造/重放 | HMAC-SHA256 签名（密钥仅密钥管理/环境注入，不写日志/表明文）、时间戳容忍窗口、eventId 去重、HTTPS 传输（按部署）、失败重试不改变事件体 |
| 凭据泄露 | 数据库/邮件/短信/webhook 密钥走平台配置/环境/密钥服务；代码、仓库、日志、审计表不落明文；输出脱敏（手机号/邮箱掩码） |
| 敏感数据 | 审批变量不放敏感字段；业务摘要/表单按需最小化；列表不返回全量；附件访问鉴权/有效期；日志不打印完整表单/令牌/凭证 |
| 篡改审计 | `erp_approval_task_record`、`erp_approval_admin_log` 只增不删改（应用层无 update/delete Mapper）；数据库账号最小权限；定期归档而非删除（保留期内） |
| 重放/重复提交 | 命令幂等键 + 请求哈希；任务状态冲突校验；Outbox eventId 唯一；通知按事件+接收人去重 |
| 定时任务/租户上下文丢失 | 系统身份与租户上下文从流程实例显式恢复，finally 清理；无租户直接拒绝 |
| 文件安全（H08 A） | 类型/大小/文件名白名单，随机存储名，防路径穿越，上传下载均鉴权，拒绝可执行文件/HTML/脚本类型 |

### 6.8 配置与部署设计

#### 6.8.1 配置属性（建议前缀 `snail.approval.*`，最终属性名实现后落入属性元数据文档）

| 属性 | 说明 | 默认/建议 |
| --- | --- | --- |
| `snail.approval.enabled` | 是否启用审批模块自动装配（嵌入） | 显式引入 starter 时 `true`；关闭不得创建引擎/作业 |
| `snail.approval.integration.mode` | 业务统一客户端 `ApprovalClient` 的集成模式 | `LOCAL`（默认）/ `URL` / `SERVICE_NAME`；LOCAL 由 starter 注册本地适配 |
| `snail.approval.integration.url` | URL 模式审批服务基地址 | 仅 `mode=URL` 使用，例如 `http://127.0.0.1:8090` |
| `snail.approval.integration.service-name` | 服务名模式注册中心服务名 | 默认 `snail-erp-approval`；仅 `mode=SERVICE_NAME` 使用，需宿主提供 Spring Cloud LoadBalancer |
| `snail.approval.integration.connect-timeout-ms` / `read-timeout-ms` | OpenFeign 连接/读取超时 | 默认 2000 / 5000 ms |
| `snail.approval.deploy-mode` | `embedded` / `standalone`（决定默认客户端/事件投递/身份适配） | 按启动工程显式配置 |
| `snail.approval.datasource.*` / 模块 schema | 审批数据源/schema；引擎与平台表共用 | `snail_erp_approval` |
| `snail.approval.definition.max-bytes` / `max-elements` | BPMN 校验限制 | 2MB / 300（可调） |
| `snail.approval.variables.max-count` / `max-string-length` / `max-list-size` / `max-snapshot-bytes` | 变量策略 | 32 / 1024 / 50 / 32768（建议值，需压测/业务确认） |
| `snail.approval.outbox.*` | 轮询间隔、批量、租约、最大重试、退避、死信阈值 | 同参考事件框架风格，可配置 |
| `snail.approval.notification.*` | 通道开关、重试次数、去重窗口、模板配置引用 | 站内消息默认开；邮件/短信按宿主配置 |
| `snail.approval.webhook.*` | 超时、重试、签名密钥引用、订阅配置 | 独立形态必需；密钥不入库 |
| `snail.approval.tenant.schema-mode` | `shared` / `dedicated`（H03 选项） | 默认 `shared` |
| `snail.approval.tenant.schema-prefix` / 独立模式模板 | 租户独立 schema 命名规则/建表迁移 | 仅 dedicated 使用 |
| `snail.approval.job.*` | Flowable async executor 开关/线程数、对账任务周期 | `async-executor-activate=true`，线程数按宿主资源压测确定 |
| `snail.approval.admin.*` | 超级管理员开关/跨租户许可、内部服务身份配置 | 默认关闭超级管理员跨租户能力或仅显式角色 |
| `snail.approval.notification` 等外部通道凭据 | 仅环境变量/密钥服务引用 | 禁止明文配置入仓 |

#### 6.8.2 嵌入式装配（`snail-erp-app` 或其他服务）

1. 宿主 POM 增加 `snail-erp-approval-starter`（传递 core/api），BOM 加 Flowable 8.0.0 管理；宿主数据源需能访问审批 schema；平台模块装配按既有 `snail-module.yml` 机制加载 `id: snail-erp-approval`、`schemas: [snail_erp_approval]`、`migrations: classpath:db/migration/snail_erp_approval`。
2. 应用配置 `snail.approval.enabled=true`、deploy-mode=embedded；若为每模块独立数据源，则审批模块数据源指向含引擎表与平台表的同一 schema；Flowable 引擎依赖 Flyway。
3. 启动顺序：配置校验 → Flyway 迁移（创建引擎表+平台表）→ Flowable Schema 兼容检查 → 构建 ProcessEngine/Async Executor → 启动 Outbox 中继/定时补偿 → 发布本地 API Bean。
4. 业务模块只调 `ApprovalClient`（LOCAL 本地适配或 URL/SERVICE_NAME 远程 OpenFeign）/订阅事件；不引 Flowable；不建审批表；不分享事务。
5. 关闭/停用：`snail.approval.enabled=false` 时审批 Bean/引擎/作业/迁移全部不生效（迁移跟随模块元数据是否装载）；宿主不引入 starter 则不加载审批依赖。

#### 6.8.3 独立形态（`snail-erp-app-approval`）

1. 新建独立装配应用（`snail-platform-assembly/snail-erp-app-approval`），端口建议 8090，引入 starter + 平台安全/数据/装配 + adapter-platform；只依赖审批与平台能力，不依赖业务模块。
2. 独立配置数据源指向 `snail_erp_approval`（可独立数据库实例）；Flyway、引擎、Outbox、作业执行器随应用启动；健康检查暴露引擎/异步执行器/Outbox。
3. BFF/网关将 `/api/approval/**` 路由到该服务，用户请求携带 SSO/平台令牌；服务间调用通过 `snail-erp-approval-client` + 可信服务身份/令牌，`ApprovalIdentityPort` 在独立形态下从安全上下文取身份并校验服务身份。
4. 业务结果回调订阅在审批侧配置（租户/业务类型 → callback URL/密钥引用），由 Outbox 中继 HTTPS POST；业务方端点需校验签名与 eventId 幂等；调用方负责启动/撤回调用的超时/重试补偿。
5. 独立部署不共享宿主进程资源；扩缩容按 Flowable async executor 多实例（DB 锁）与 Outbox 租约（多实例安全）设计；MySQL 备份/恢复按审批 schema。

#### 6.8.4 双形态切换与兼容

- 同一套 API/事件/表结构；切换为运维动作：停止旧写入 → 确认数据均在审批 schema 且无未投递 Outbox（或切换前完成投递）→ 切换部署形态与路由 → 启动新形态 → 对账任务校验一致性。禁止双写双活。
- 两种形态使用同一集成测试套件（Boot ApplicationContext 启动器化）验证；嵌入式测试宿主用平台最小应用，独立测试启动器独立启动。

### 6.9 兼容、升级、迁移与回滚

- **存量**：审批模块为占位无自研数据，新建 schema 与表；Flyway 从空库顺序执行（V1 引擎 DDL、V2 平台表 DDL、后续增量）。上线前在预生产用生产同版本 MySQL 8.x 演练迁移耗时/锁表。
- **Flowable 升级**：单独版本任务：拿目标版本 DDL 生成 Flyway 增量 → 兼容性测试（核心流程、会签、迁移、作业）→ 预发布 → 发布；引擎版与 DDL 校验失败会拒绝启动，回滚先回退应用并保持数据库向后兼容（DDL 只做加法；破坏性变更需独立升级窗口与备份）。禁止在启动时开启自动 schema 更新。
- **API/事件兼容**：REST 与事件 DTO 以字段追加为主；事件带 `event_version`/主题 `v1`；破坏性变更升 `v2`，旧版保留至少一个发布周期；`ApprovalClient` 作为业务统一 Java 合同，变更需评审影响清单并同步 LOCAL 适配器与 OpenFeign 客户端。
- **流程定义兼容**：发布只新增版本；在途按原定义；停用/恢复不影响在途；迁移工具需校验节点映射，失败不改实例，支持干跑。
- **回滚**：应用回滚依赖数据库迁移向后兼容；如果新版本写了旧版不识别的数据，旧版只读展示可接受；发布回滚以停用新版本/恢复旧版本启动为主（Flowable 版本按 key 递增，不删除定义）；数据恢复用备份（文档化 RPO/RTO 目标待确认）。
- **兼容性验证清单**（W1 必过）：Boot 4.1.3 + Flowable 8.0.0 启动；MyBatis-Plus 与 Flowable 共存事务；Flyway 12.4.0 执行引擎 DDL；`enabled=false` 不建引擎（或给出替代装配）；嵌入式与独立两种启动；Java 21 编译运行。

### 6.10 审计、运维与可观测

- **审计**：所有审批动作进 `erp_approval_task_record`；管理动作进 `erp_approval_admin_log`；不提供删除接口；查询/导出受 `erp:approval:admin:audit` 控制；报表统计基于平台表（不读 ACT_* 私有 SQL）。
- **作业管理**：查询 Flowable 死信/失败作业（通过网关 API）、重试/迁移/删除需权限与原因并写管理员日志；Outbox 死信可手工重试/查看错误（错误信息脱敏，不打印 payload 敏感内容）。
- **健康检查**：DB、Flyway/引擎 schema 校验、Flowable 引擎可创建/查询、异步执行器状态、Outbox 积压（阈值告警）、最近中继错误、目录适配可用性（可选降级）；独立形态暴露 Actuator 健康分组（仅内网/受控访问）。
- **指标**：启动/办理/驳回 P50/P95/P99、按状态实例数、超时任务数、待办任务数、Outbox 积压/投递失败/重试次数、通知失败、Webhook 成功率、作业失败数、目录查询延迟、缓存命中（如有）；日志带 tenantId、instanceId、taskId、traceId，脱敏。
- **对账与补偿**：实例状态对账（引擎历史结束但平台仍 RUNNING、平台终态但引擎仍运行）、Outbox 超时未投递、通知发送失败重试、超时事件漏触发兜底；补偿任务可开关、埋点告警，不静默修改审批记录（修复写管理员日志）。
- **归档/清理**：保留期限按租户配置（默认建议长周期保留，具体待合规/H确认）；Flowable 历史清理谨慎启用（绝不清理运行中/未归档数据）；Outbox/通知/idempotency 过期清理分批执行，避免大事务锁表。

### 6.11 性能与容量设计要点

- 待办查询避免全量拉取后在内存合并：引擎查询按 assignee/candidate 条件与分页下推；候选组列表可能很大时限制组数并使用批量查询；加签任务与引擎任务合并用查询后按时间排序（必要时先各自取 top N 再合并）保证正确分页。
- 列表 DTO 从平台实例表读摘要，必要时批量按实例 id 查引擎当前节点（一次批量调用，避免 N+1）；Flowable 历史查询/变量查询控制范围，不把大型变量历史拉回。
- 启动/办理单事务短小：网络调用（Webhook/邮件/短信/远程服务节点）不在数据库事务内同步执行；业务 SPI 校验/摘要获取调用本地很快，远程回调/HTTP 服务节点作为流程节点需独立事务边界与超时控制，失败处理明确（重试/死信/人工）。
- 流程定义 XML 缓存/Flowable 定义缓存合理配置；发布频繁场景不缓存旧 XML 无限增长。
- 索引见 6.1；对账/清理任务分批、低峰执行；Outbox 异步不阻塞主链路。
- 压测对象：启动、通过、驳回、待办列表、详情轨迹、发布；多租户混合数据量、会签 20 人任务、并行分支 5 条；目标见第 7 章（待 H 确认）。

---

## 7 质量属性与非功能目标

> 下表中性能/可用性数值为**建议目标**，当前无用户/02 给出的硬指标，需在 H09 确认后作为测试验收基线；确认前不对外承诺 SLA。

| 属性 | 指标（建议） | 验证方式 |
| --- | --- | --- |
| 性能 | 启动 P95 ≤ 800ms、办理 P95 ≤ 500ms（单实例数据库、50 并发内）；待办/已办/我发起分页 P95 ≤ 1s（单租户 100 万实例、每人 1000 待办场景）；发布 P95 ≤ 2s | 压测脚本（JMeter/k6 或项目现有工具）+ 慢 SQL/火焰图；瓶颈定位后优化 |
| 容量 | 单租户 100 万实例/500 万台账可水平分页查询；任务表查询走索引；Outbox 积压不影响主流程 | 数据构造压测、EXPLAIN 审查 |
| 可用性 | 审批服务 99.9%（独立形态）；嵌入式随宿主；单实例故障不影响已提交数据；引擎作业重启恢复 | 故障演练、重启测试、数据库主从/备份（部署环境能力待确认） |
| 一致性 | 审批动作+台账+Outbox+引擎本地事务原子；跨业务最终一致；重复事件幂等 | 注入失败回滚测试；Outbox 故障恢复测试 |
| 安全 | 通过第 6.7 项威胁自检与安全测试（XXE/表达式注入/越权/SSRF/重放/敏感信息） | 安全单元/集成测试、代码审计、依赖扫描 |
| 可维护性 | 单一 Flowable import 区域、ArchUnit 规则、模块边界门禁；核心路径覆盖测试；契约文档 | ArchUnit + 测试覆盖率报告 + 03/05 审核 |
| 可移植性 | 嵌入式与独立形态共用核心；切换配置化；数据在审批 schema | 双形态同套集成测试、切换演练 |
| 可观测性 | 关键指标/日志/追踪齐备，告警可配置；健康检查反映引擎/异步/Outbox | 监控看板/告警演练 |
| 兼容性 | Boot 4.1.3/Flowable 8.0.0/MySQL/Flyway 12.4.0 组合通过验证；引擎升级流程文档化 | W1 兼容性验证与后续升级测试 |

---

## 8 实施拆解与下游交接

### 8.1 任务清单（W1~W4）

| 编号 | 波次 | 任务 | 负责角色 | 主要产出/验收 |
| --- | --- | --- | --- | --- |
| T01 | W1 | BOM 增 Flowable 8.0.0 管理；approval-core 引 starter；兼容性冒烟（Boot 4.1.3 + Java 21 + MySQL + Flyway） | 后端 | 编译、启动、建表、简单流程部署/启动/完成任务冒烟通过；依赖树无冲突告警处理 |
| T02 | W1 | 审批数据源/模块装配：审批 schema、引擎配置、Flyway 迁移（引擎 DDL+平台表+SchemaCompatibilityChecker）、enabled=false 验证 | 后端 | 嵌入式最小宿主启动成功；关闭不建引擎；迁移重复执行幂等 |
| T03 | W1 | `ProcessEngineGateway`、租户/身份上下文、变量策略、异常映射、BpmnSecurityValidator、单测 | 后端 | 单元/集成测试覆盖主要引擎 API、校验规则、变量策略 |
| T04 | W1 | ArchUnit 规则：仅 infrastructure.flowable import Flowable、api 不依赖实现、core 不依赖业务模块、无 ACT_* Mapper | 后端 | 架构测试纳入构建门禁 |
| T05 | W2 | 平台表 Mapper/Repository/DDL；模型/模板/定义/发布/挂起/激活/删除/导入导出 API | 后端 | 模型生命周期集成测试、并发版本锁测试 |
| T06 | W2 | 运行时：发起/幂等/撤回/终止/查询/轨迹、任务动作（claim/approve/reject/return/transfer/delegate）、待办/已办/我发起/抄送查询 | 后端 | 核心流程 API 集成测试（含条件/并行/会签/或签） |
| T07 | W2 | 平台加签/减签与引擎闸门、自动审批/空策略、会签比例/依次、驳回回退与并行语义 | 后端 | 加签状态机/并发/回滚测试；并行驳回测试 |
| T08 | W2 | Outbox 表/中继/本地投递/事件合同、幂等命令、实例状态对账任务 | 后端 | 事件必达/重试/死信测试；事务回滚测试 |
| T09 | W3 | Flowable 定时器超时处理器、提醒/升级/自动通过/自动驳回、催办节流；作业/死信运维 API | 后端 | 定时器重启恢复/多实例/租户上下文测试 |
| T10 | W3 | 通知中心：站内消息、已读、抄送；邮件/短信 SPI 及默认实现/配置；文件 SPI/附件引用（按 H08） | 后端 | 通知幂等/失败不影响主流程/模板配置测试 |
| T11 | W3 | 下一节点预测、流程轨迹回放 DTO；版本对比、实例迁移（dry-run/迁移/审计）、报表/审计查询导出 | 后端 | 预测覆盖会签/并行/终止；迁移失败不改数据测试 |
| T12 | W3 | 远程服务节点/受控处理器目录、HTTP Handler 安全控制；简易配置生成 BPMN；模板中心完整功能 | 后端 | SSRF/白名单/超时/重试测试；模板生成 XML 通过校验 |
| T13 | W3 | 多租户独立 schema 模式（H03 交付）、超级管理员（H10）、租户配置 | 后端 | 隔离/跨租户审计/开通迁移测试 |
| T14 | W3 | 前端：设计器移植与扩展（属性面板/校验/导入导出/简易配置/版本对比）、运行页面（待办/已办/我发起/抄送/消息/详情/回放）、管理页面、移动端审批页 | 前端 | typecheck/lint/build；逐页核对交互与 API；响应式检查 |
| T15 | W4 | 平台适配器：安全身份、IAM 用户角色、HRM 组织/汇报只读 Facade、通知通道、文件；目录接口 | 后端 | 适配器集成测试；无目录时错误可读 |
| T16 | W4 | 独立应用 `snail-erp-app-approval` + `snail-erp-approval-client` + 网关/BFF 路由；嵌入式宿主装配 | 后端/运维 | 两种形态同套验收用例；路由/鉴权/健康检查 |
| T17 | W4 | 业务试点接入（H01 建议 HRM 员工异动/转正）：启动/摘要/回调/状态联动、业务幂等 | 后端 | 端到端试点流程通过；业务状态与审批终态最终一致 |
| T18 | W4 | 安全测试（XXE/注入/越权/SSRF/重放/脱敏）、并发压测、升级/回滚演练、文档（部署/运维/OpenAPI/权限码） | QA/后端/运维 | 测试报告、压测报告、演练记录、操作文档 |

### 8.2 04 原型设计输入

- 需出原型页面（按 04 原型设计链路）：① 流程模型列表（新建/模板/从模板创建）；② BPMN 设计器（元素栏、画布、属性面板含审批人/会签/超时/通知/驳回策略、校验错误列、保存/发布/版本对比）；③ 简易配置器；④ 待办列表与办理弹窗（通过/驳回/退回/加签/转办/委托/下一节点预测）；⑤ 审批详情（业务摘要/表单、时间线、流程图回放）；⑥ 已办/我发起/抄送/消息中心；⑦ 管理页面（定义/实例/作业/审计/模板/租户设置）；⑧ 移动端待办与详情。
- 视觉规范沿用 ERP 管理端（Element Plus 2.14.9）；设计器交互参考 `snail-platform-frontend-workflow/src/views/modeler/`（可打开参考项目运行或源码），但不照搬其登录/布局。

### 8.3 05 代码开发输入

- 必须先完成：3.5 H01~H10 拍板（至少 H01/H03/H06/H07/H08/H10 在对应波次前确认）；02 需求基线补齐/确认；W1 兼容性验证通过。
- 模块/包结构按 5.3；接口按 6.6；表按 6.1；安全按 6.3/6.7；前端按 6.5。
- 关键接口与实现：`ProcessEngineGateway`、`BpmnSecurityValidator`、`BpmnKeyRewriter`、`ApprovalVariablePolicy`、`FlowableIdentityContext`、`ApprovalInstanceService`、`ApprovalTaskService`、`AdhocSignService`、`ApprovalModelService`、`ApprovalOutboxService`/中继、`ApprovalDirectoryService`、api 的 `ApprovalClient`、starter 的 `ApprovalLocalClientAdapter`、client 的 `ApprovalUrlFeignClient`/`ApprovalServiceNameFeignClient`/`FeignApprovalClientAdapter`。
- 禁止项（开发必须遵守）：不得在 `approval` 之外的业务模块 import Flowable；不得在 application 层直连 `ACT_*`；不得用前端校验替代服务端；不得把租户/操作人从请求体直接信任；不得在事务内同步调用外部 HTTP/邮件/短信/Webhook；不得在日志输出令牌/密钥/完整敏感表单；不得新增未经批准的 MQ/脚本引擎依赖。

### 8.4 06 测试用例点（摘要，后续 06 展开）

1. **模型/发布**：创建/保存草稿/版本冲突；模板复制与 key 重写；导入合法/恶意 BPMN（XXE、脚本、外部服务、超大文件、非法表达式）被拒；发布成功生成定义并部署；重复发布版本递增；停用/挂起/激活对新实例/在途实例影响；在途实例不随新版本变化。
2. **运行时核心**：直线流程发起→待办→通过→终态；条件分支（变量决定路径）；排他默认流；并行分支汇聚；会签全部/任意/比例/依次；驳回终止/退回节点（含并行撤回其余分支）；并发会签；撤回（仅发起人/非终态限制）；管理员终止；重新发起（旧实例终态后）。
3. **任务动作**：签收/释放/候选人办理；转办/委托/归还；前加签（通过前必须完成、驳回）、后加签（原办理人暂存意见与变量、最终生效）、减签仅未办理；自动审批与空审批人策略；批量审批部分失败；重复请求幂等/冲突；过期任务拒绝。
4. **超时与通知**：超时提醒/自动通过/自动驳回/升级；重复提醒次数；引擎重启恢复；租户上下文正确；抄送去重与已读；站内消息；邮件/短信 SPI 失败重试；通知失败不影响流程。
5. **集成/事件**：启动幂等/同业务键防重/并发发起唯一运行实例；Outbox 与动作同事务回滚；事件投递成功/失败/重试/死信/人工重试；本地订阅重复投递幂等；独立形态 Webhook 验签/防重放/超时/重试；业务状态最终一致；业务取消终止。
6. **查询/预测/回放**：待办/已办/我发起/抄送/角标正确性；分页筛选排序；下一节点预测（条件/并行/会签/终审/不确定性）；轨迹节点耗时和活动节点正确；无权限/跨租户访问返回拒绝。
7. **版本/迁移**：新版本发布后新实例走新版本、在途走旧版本；实例迁移 dry-run/成功/失败不破坏数据；停用/删除约束；审计完整。
8. **多租户/权限/超级管理员**：不同租户模型/实例/任务完全隔离；跨租户 ID 访问拒绝；权限码缺失拒绝；参与者与非参与者看到的数据/按钮不同；超级管理员跨租户操作审计留痕、不可改历史。
9. **架构/兼容**：ArchUnit 规则；api 无实现依赖；Flowable 仅一处 import；引擎表无 Mapper/手写 SQL；双形态启动与核心流程；enabled=false 不创建引擎；Flyway/DDL 与引擎版本一致。
10. **性能/安全**：压测指标（H09 确认）；并发通过同一任务仅一次成功；XXE/表达式注入/SSRF/Webhook 重放/上传文件安全/日志脱敏验证；灾难恢复/重启后作业与 Outbox 恢复。
11. **前端**：设计器拖拽/属性面板/校验错误定位/保存发布/导入导出/版本对比/简易配置；待办审批闭环；详情轨迹与图高亮；移动端待办操作；typecheck/lint/build 与关键页面手工核对。

### 8.5 依赖顺序

W1 兼容性（T01）是硬前置 → 数据/引擎网关（T02/T03）→ 模型与运行时核心（T05~T08）→ 高级能力（T09~T13）与前端（T14，可在 API 合同确定后并行，但发布/审批闭环需联调）→ 适配器/独立装配/试点（T15~T17）→ 安全压测与交付（T18）。目录/通知/文件 SPI 需尽早与 HRM/common 负责人确认，避免阻塞 W4 试点。

---

## 9 依据清单

### 9.1 源码依据（S）

| 编号 | 依据 | 位置/说明 |
| --- | --- | --- |
| S01 | Java 21、Boot 4.1.3、Cloud 2025.1.3、MyBatis-Plus 3.5.19、Flyway 12.4.0 | `snail-platform-erp/snail-platform-bom/pom.xml:39,44,45,47,60` |
| S02 | ERP 聚合 POM、BOM 管理全部版本 | `snail-platform-erp/pom.xml` |
| S03 | 审批模块占位与模块元数据（id/schemas/migrations） | `snail-erp-approval/**`、`starter/src/main/resources/META-INF/snail-module.yml`、`ApprovalAutoConfiguration.java` |
| S04 | 现有装配应用端口 8081/8080、模块启用清单 | `snail-platform-assembly/snail-erp-app/src/main/resources/application.yml`；`snail-platform-assembly/snail-platform-app/src/main/resources/application.yml` |
| S05 | 平台框架：schema-per-module、Flyway 装配、安全权限、事件 outbox-local、ArchUnit | `snail-platform-framework/*` 源码与 README（bootstrap/data/security/event/archunit） |
| S06 | HRM 现状：有员工异动等实现，无对外 facade | `snail-platform-hrm-core/**EmployeeChange*`、`snail-platform-hrm-api/**/facade/package-info.java` |
| S07 | 采购模块占位 | `snail-erp-purchase-api/core` 仅 package-info |
| S08 | 公共模块占位 | `snail-erp-common` 仅 package-info/空自动配置 |
| S09 | 旧架构口径（自研状态机/Flowable 仅展示） | `docs/项目建设/系统划分与服务建设方案.md:66`（冲突见 10.4） |
| S10 | 参考项目 Flowable 8.0.0 版本与 process starter | `snail-platform-backend/pom.xml:51,237-239`；`snail-framework-workflow/pom.xml:27-31` |
| S11 | 参考 Flowable 配置（禁自动建表/IDM、Flyway 依赖、异步执行器）、网关、变量策略、BPMN 校验器、结果分发、下一节点预测/并行汇聚 | `snail-platform-backend/.../framework/workflow/**`（`WorkflowEngineConfig`、`WorkflowEngineGateway`、`WorkflowVariablePolicy`、`BpmnSecurityValidator`、`WorkflowOutcomeDispatcher`、`WorkflowNextNodePredictor`、`WorkflowParallelJoin`） |
| S12 | 参考引擎 DDL 迁移示例 | `snail-platform-backend/snail-platform-start/src/main/resources/db/migration/workflow/V3__init_workflow.sql`（47,612 字节，含 ACT_/FLW_ 表） |
| S13 | 参考设计器资产与依赖 | `snail-platform-frontend-workflow/src/views/modeler/designer/**`（BpmnCanvas/DesignerPage/customModules/flowableExtension/flowable.json/flowType/bpmnValidator/panel）、`src/components/InstanceFlowDiagram.vue`、`package.json`（bpmn-js ^18.31.1、diagram-js 15.28.1、tiny-svg 4.1.4） |
| S14 | ERP 管理端现状：Vue/Element Plus/Vite 版本、无审批视图 | `snail-platform-frontends/platform-frontend-admin/package.json`、`src/views` |

### 9.2 官方文档/开源资料（O/R）

| 编号 | 来源 | 用途 |
| --- | --- | --- |
| O01 | Flowable 8.0.0 官方文档/发行说明与 GitHub（flowable/flowable-engine） | 引擎配置、Spring Boot 集成、BPMN、多实例、定时器、迁移 API、DDL 兼容 |
| O02 | bpmn-js / bpmn.io 文档 | 设计器 API、moddle 扩展、自定义模块 |
| R01 | snail-platform 参考实现（同组织项目） | 引擎接入、校验器、变量策略、Outcome、预测器、设计器 |

> 具体官方链接在 05 开发任务中按需补充到代码注释/依据记录；本方案不引用无法核实的外部版本特性。

### 9.3 人确认依据（C）

| 编号 | 确认内容 | 来源 |
| --- | --- | --- |
| C01 | 审批流程基于 Flowable 8，不自研 | 用户会话（2026-12-29） |
| C02 | 全部非必须建设内容纳入本期建设 | 用户会话（2026-12-29） |
| C03 | 要求可插拔：可与任意服务合并，也可单独作为流程服务 | 用户会话（2026-12-29） |
| C04 | 要求编写完整技术方案（含基于 Flowable 8 搭建方式） | 用户会话（2026-12-29） |

### 9.4 未确认清单

- 无正式 02 需求基线（FR/NFR、验收口径、性能指标、保留期限均待补/确认）；
- H01~H10 见 3.5 均未拍板（除 C01~C03 外均为 AI 建议）；
- Flowable 8.0.0 与 ERP Boot 4.1.3 实际兼容性未验证（W1 验证）；
- 文件/通知/HRM facade 的落地方式未确认（H06/H08 与依赖确认）；
- 旧架构文档冲突（10.4）需文档负责人修订。

---

## 10 风险、假设与待确认

### 10.1 主要风险与缓解

| 编号 | 风险 | 影响 | 缓解 |
| --- | --- | --- | --- |
| R01 | Flowable 8.0.0 与 Boot 4.1.3 / MyBatis-Plus 3.5.19 / Flyway 12.4.0 存在依赖冲突或启动失败 | 阻塞全部 | W1 第一天做兼容性冒烟（T01）；参考项目已验证同 Boot 4.1.3 + Flowable 8.0.0，但仍以 ERP 实测为准；冲突时按 BOM 调整/排除并记录 |
| R02 | 嵌入式关闭时 Flowable 官方自动配置仍创建引擎/作业 | `enabled=false` 失效、额外线程/建表 | W1 验证条件装配效果；必要时改用手动 `ProcessEngineConfiguration` 或非 Boot starter 依赖（T02） |
| R03 | 引擎 DDL 与 Flowable 版本不一致或升级漏迁移 | 启动失败/运行异常 | 启动 Schema 兼容检查拒绝错误版本；升级清单化、增量 Flyway、演练 |
| R04 | 加签/后加签闸门与会签/并行并发状态机复杂，易产生挂死/重复通过 | 流程卡住/数据不一致 | 独立设计状态转换与不变量；数据库锁/幂等；全面并发与故障注入测试；保留管理员修复工具（终止/重试，留审计） |
| R05 | Flowable 定时器/异步任务在无用户上下文/无租户下执行失败 | 超时动作不生效 | 系统上下文+租户从实例恢复；finally 清理；重启与多实例测试；对账兜底 |
| R06 | 独立形态远程事件/回调丢失或重复 | 业务状态不一致 | Outbox+退避重试+死信+人工重试+Webhook 验签/幂等；业务侧幂等；对账任务；管理端可视化补偿 |
| R07 | 目录/通知/文件平台能力缺失 | 办理人解析/通知/附件不可用 | SPI 先行；默认最小实现（站内消息、文件受控本地实现）；W4 前与平台负责人确认 HRM facade/common 能力；无目录时明确空策略与告警 |
| R08 | HRM 缺对外 Facade、采购占位导致试点无法启动 | W4 延期 | 试点选已有真实实现的 HRM 员工异动/转正（H01 建议 A）；W2 起同步补只读 Facade；采购/费用待业务实现后再接入 |
| R09 | 前端从参考项目移植后白名单/扩展属性漂移、后端校验与设计器不一致 | 保存/发布失败或安全绕过 | 前后端扩展属性清单/规则由同一合同文档与契约测试锁定；后端始终最终校验；设计器测试样本含合法/非法 XML |
| R10 | 待办/列表在大会话量或大候选组下性能不达标 | 体验差/超时 | 索引与查询下推、避免 N+1、分页合并策略；压测与 EXPLAIN 审查；候选组限制批量 |
| R11 | 多租户独立 schema（H03）运维复杂度与 Flowable 多引擎/多租户配置复杂 | 交付风险 | 默认共享 schema；独立 schema 作为显式模式，先做兼容性验证与小范围交付，不默认启用 |
| R12 | 无正式 02、用户未确认性能/安全边界 | 返工/验收争议 | 本文 3.1 基线 + 3.5 待确认清单进入 02；开发前关闭 H 项；建议评审 08 技术方案审核（当前阶段未执行） |
| R13 | 任意脚本/远程调用若放开将引入 RCE/SSRF 风险 | 安全事件 | 采用 H07 方案 A：仅登记处理器与服务目录；安全校验与 SSRF 控制；禁止 BPMN 内嵌脚本 |
| R14 | 宿主机/独立服务存在其他 Flowable 引擎或配置冲突 | 启动失败/互相影响 | 引擎 Bean/配置/表前缀隔离验证；当前 ERP 无其他引擎；嵌入式接入文档写明冲突检查 |
| R15 | 数据保留、脱敏、附件访问不合规 | 合规风险 | 敏感变量禁入；脱敏与权限；保留策略配置化并待法务/合规确认；审计不可改 |

### 10.2 假设

- ERP 后续 02/开发沿用本方案列出的模块与平台框架版本，不引入与 Flowable 8 冲突的引擎或重复审批实现。
- 用户会确认 3.5 中的 H 项后进入 05 开发；未确认时 AI 按建议执行仅限不改变范围/安全底线的细节。
- 业务试点选择 HRM 现有真实业务（待 H01 确认），且 HRM 可补充只读组织/汇报 Facade。
- 如无正式 02，则本方案 3.1 等价基线经人书面确认后可作为验收依据；否则需先补 02。

### 10.3 待确认问题（请回复，如「全部按推荐」或按编号选择）

1. H01 首个试点：HRM 员工异动/转正（推荐）/ 采购请购 / 费用报销 / 暂不接业务？
2. H02 双形态验收：嵌入式+独立都必过（推荐）/ 以独立为主？
3. H03 多租户：默认共享 + 可选独立 schema（推荐）/ 强制独立 schema / 只共享？
4. H04 引擎表：与审批平台表同 schema（推荐）/ 放宿主主 schema？
5. H05 在途版本：继续旧版本、迁移需显式（推荐）/ 发布自动迁移？
6. H06 表单：摘要快照+轻量动态表单（推荐）/ 只摘要 / 完整低代码表单设计器？
7. H07 服务/脚本：登记处理器与服务目录（推荐）/ 允许内嵌 JS/Groovy 脚本？
8. H08 附件：接文件服务 SPI+未接入时本地受控实现（推荐）/ 仅引用 / 不做？
9. H09 第 7 章非功能指标是否按建议值确认或修改？
10. H10 超级管理员：跨租户运维可查询/终止/迁移、显式切换并审计、不可删改记录（推荐）/ 不设跨租户？

### 10.4 冲突与处理

- **旧架构文档 vs 用户决策**：`docs/项目建设/系统划分与服务建设方案.md:66` 将审批工作流服务描述为「自研状态机（流程定义/实例/任务/规则）…（Flowable 仅用于非核心流程图展示）」，与 C01「基于 Flowable 8，不自研」冲突。本方案以用户最新确认 C01 为准，技术方案不采用自研状态机；旧文档不擅自修改，标注为过时口径，交由文档负责人按管理流程更新（可能影响 IAM 统一审批门户、HRM 入转调离流程章节的关联描述）。
- 参考项目 snapshot 的旧 README/文档与代码可能有滞后（README 提到的类名与实际包路径不一致等），本方案以实际源码与版本号为准；不把参考项目的功能范围直接当本方案范围。
- 暂无其他需要退回 02 的冲突；若后续 02 写「必须自研状态机」或「仅做必须建设项」则需重新确认范围。

---

## 11 02 确认回填与变更影响

- 本技术方案尚未获得正式 02 需求文档输入；3.1 为等价基线，**待补 02 需求分析文档**并回填本方案引用。进入 05 代码开发前应完成：02 文档（含 FR/UC 与验收）、用户确认 3.1 等价基线与 H 项、或按项目规范进行准入豁免记录。
- 02 补齐后需要核对/回填：流程范围与节点可配置项（会签/加签/超时策略/空审批人）、表单与附件边界、业务试点与接口、性能目标（H09）、权限与数据权限口径、保留期限、多租户模式（H03）、超级管理员边界（H10）。
- 对下游影响：04 原型按 8.2 产出；05 开发按 5.3/6.x/8.3 实施；06 测试按 8.4 展开并覆盖双形态；若项目配置要求 08 审核，本方案需经 08 技术方案审核后进入下游。

---

## 12 技术方案确认

### 12.1 对话确认记录

| 日期 | 确认人 | 确认内容 | 状态 |
| --- | --- | --- | --- |
| 2026-12-29 | 用户 | 基于 Flowable 8（不自研）建设审批流程服务 | 已确认（C01） |
| 2026-12-29 | 用户 | 全部非必须建设内容纳入本期 | 已确认（C02） |
| 2026-12-29 | 用户 | 审批流程服务支持插拔：可与任意服务合并，也可独立部署 | 需求要求已提出（C03），详细 H 项待确认 |
| 2026-12-29 | 用户 | 编写完整技术方案 | 已提出（C04） |

### 12.2 AI 自检（技术方案审核项）

- 章节完整性：目标/范围、输入与现状、调研选型、总体与详细设计、数据模型、接口、部署、安全、质量属性、实施拆解、依据、风险、待确认、确认章节齐全。
- 依据可回溯：版本号、模块占位、参考实现位置均给出来源；无依据的性能数字标注为“建议值待确认”；不确定的 Flowable 配置/自动装配行为标注为 W1 验证项，不当作已验证事实。
- 设计覆盖：C01~C03 全部有落地章节（第 4/5/6 章）；「全部非必须纳入本期」在 2.1/3.1/2.4 明确并拆解到 W2~W4。
- 风险显式：H01~H10、R01~R15、旧文档冲突已记录；未把未确认事项写成已完成。
- 未做：08 技术方案独立审核（如需按项目配置执行）；02 输入缺失为流程门禁待补项。

### 12.3 人最终确认（待填）

- [ ] 选择 H01~H10（或“全部按建议”）
- [ ] 确认/修改第 7 章非功能指标（H09）
- [ ] 确认是否补 02 需求文档或对本等价基线书面确认
- [ ] 确认是否需要进行 08 技术方案审核

确认人：__________  日期：__________  结论：□通过 □修改后通过 □退回
