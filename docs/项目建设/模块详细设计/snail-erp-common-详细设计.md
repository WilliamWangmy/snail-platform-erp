# snail-erp-common 通用支撑服务详细设计

| 项目 | 内容 |
| --- | --- |
| 文档名称 | snail-erp-common 通用支撑服务详细设计 |
| 文档版本 | V0.1 |
| 文档状态 | 详细设计（待评审，代码未落地） |
| 适用模块 | `snail-erp-common`（`snail-erp-common-api` / `snail-erp-common-core` / `snail-erp-common-starter`） |
| 目标数据库 | MySQL 8.4，Schema `snail_erp_common`（17 张业务表 + 框架 Outbox/Inbox 表） |
| 编写日期 | 2026-12-29 |
| 编制 | ERP 架构设计组 |

> 状态说明：本文是 `snail-erp-common` P0 的设计基线，不是已实现说明。当前仓库中 common 仅有 `api` / `core` / `starter` 三个 Maven 子模块、空包占位、空的 `CommonAutoConfiguration` 与空 Flyway 迁移目录（仅 `.gitkeep`）；`snail-erp-common-api` / `-core` / `-starter` 尚无 DTO、Facade、领域服务、Controller、PO/Mapper、迁移脚本与测试。本文的数据表、类名、配置项、接口路径与时间/容量默认值均为设计约定，编码时以实现与评审后的修订为准。跨进程 MQ 适配（缺口文档 `G-FW-01`）尚未实现，P0 只使用框架 `outbox-local` 本地投递。

## 修订记录

| 版本 | 日期 | 修订内容 | 状态 |
| --- | --- | --- | --- |
| V0.1 | 2026-12-29 | 形成 common P0 详细设计初稿：范围与边界、id / file / notify 三子域总体设计、17 张表完整 DDL、核心用例与实现时序、REST / Facade / 事件契约、错误码、安全可靠性、实施测试验收与待确认事项 | 待评审 |

## 1 概述

### 1.1 编制目的

`framework-core/data/web/security/i18n/event/cache/observability/excel` 已提供技术内核，IAM、HRM 已按各自详细设计落地纵向业务；`snail-erp-common` 仍只有契约与装配骨架，而采购、销售、库存、生产、财务等后续模块都依赖「单据取号、附件存储、站内消息与公告」三项公共能力。本文回答四个问题：

1. common 第一阶段到底建设什么、不建设什么，与框架、IAM/HRM、BFF 及业务服务如何划清边界；
2. 取号、文件、通知如何建模，租户、幂等、并发、状态流转、异常与清理如何保证；
3. 对外提供哪些 REST / Facade / 事件 / 权限码 / 错误码，前端与 BFF 需要配套什么；
4. 如何分期实施、如何验收，哪些事项必须在编码前由人确认。

### 1.2 设计依据

| 编号 | 依据 | 本文使用的内容 |
| --- | --- | --- |
| S1 | [`系统划分与服务建设方案.md`](../系统划分与服务建设方案.md) | common 定位「编号 / 文件 / 通知」与内部 `id` / `file` / `notify` 模块隔离（§服务清单）；管理端含编号规则配置；门户含消息/公告/站内信；common 负责通知模板与文件打印模板按 Locale 渲染 |
| S2 | [`项目结构与模块设计方案.md`](../项目结构与模块设计方案.md) | 三模块模板 `api / core / starter`、多子域在 core 下按子域拆包、模块间只依赖 `api`、一服务一 Schema |
| S3 | [`技术选型清单.md`](../技术选型清单.md) | MySQL 8.4 + MyBatis-Plus + Flyway；Java 21 / Spring Boot 4.1.3；S3 兼容对象存储与 AWS SDK v2；RabbitMQ 4.3.8 默认规划；Caffeine/Redis；Freemarker / OpenPDF / ZXing 版本；BOM 当前未纳入 Leaf、AWS SDK v2 S3、Tika、ClamAV |
| S4 | [`snail-platform-framework-详细设计.md`](snail-platform-framework-详细设计.md) | `framework-core` 统一响应/异常与 `IdUtils` 只做技术标识；`framework-web` `@OperationLog` + `OperationLogSink` SPI；`framework-data` 租户/审计/迁移/MyBatis 约定；`framework-event` 事务性 Outbox/Inbox、本地投递、重试与恢复；`framework-i18n` 消息与 Locale；`framework-observability` 指标约定 |
| S5 | [`README.md`](../../../README.md) | 19 个逻辑服务、一服务一 Schema、跨服务只依赖 api、事件/幂等命令优先、基础设施客户端不在框架内设适配层、文档先行与测试门禁 |
| S6 | 当前 common 源码与配置（2026-12-29 查阅） | `snail-erp-common/pom.xml`、`snail-module.yml`（`id: snail-erp-common`、provides `numbering/file/notification`、Schema `snail_erp_common`、迁移目录 `classpath:db/migration/snail_erp_common`）、`CommonAutoConfiguration` 空壳、包占位与空迁移目录 |
| S7 | [`snail-platform-iam-详细设计.md`](snail-platform-iam-详细设计.md)、[`snail-platform-hrm-详细设计.md`](snail-platform-hrm-详细设计.md) | 文档结构与工程约定、表前缀/租户/审计/乐观锁/外键/CHECK 约定、`@OperationLog` 接入 IAM Sink；HRM P0 不建通用字典表；MDM 负责主数据及编码规则 |
| S8 | [`IAM-HRM-Framework建设缺口与后续路线.md`](../IAM-HRM-Framework建设缺口与后续路线.md) | `G-FW-01` 跨进程 MQ 适配未实现；真实 MySQL/Redis/Keycloak/S3 等集成验收待执行 |

开源调研（2026-12-29 查阅，仅用于设计参考，不复制源码；引用代码前须做许可证兼容性审查）：

| 项目 | 已核实的做法/思路 | 本设计的取舍 |
| --- | --- | --- |
| [Meituan Leaf](https://github.com/Meituan-Dianping/Leaf) | `segment` 号段模式：数据库按 `step` 更新 `max_id` 预留区间，内存内发号与双缓冲预取 | 借鉴号段 + 双缓冲 + 趋势步长思想，但 P0 自研轻量组件、不自带 Leaf 客户端；BOM 当前无 Leaf 依赖 |
| [TinyID](https://github.com/didi/tinyid)、[uid-generator](https://github.com/baidu/uid-generator) | 号段/预加载/多实例无中心锁的发号思路 | 只借鉴「按实例预取、失败可跳号」的边界；不引入雪花/时间回拨体系，因为业务单据号需要可读规则格式 |
| [Nextcloud Server](https://github.com/nextcloud/server)、[Seafile](https://github.com/haiwen/seafile) | 文件元数据与对象数据分离、生命周期、回收站/配额 | P0 只做对象元数据 + 绑定 + 软删与清理；版本历史、分享、配额、回收站界面列 P1 |
| [Mayan EDMS](https://gitlab.com/mayan-edms/mayan-edms)、[OpenKM](https://github.com/openkm/document-management-system) | 文档元数据、分类、检索、权限模型 | 只借鉴「元数据与业务绑定分离、权限跟随业务」；不建通用文档管理系统与全文检索 |
| [tus / tusd](https://github.com/tus/tus-resumable-upload-protocol) | 断点续传与分片上传协议 | P0 单次预签名 PUT（受大小上限约束）；断点续传/分片上传列 P1 |
| [Apache Tika](https://tika.apache.org/)、[ClamAV](https://www.clamav.net/) | 基于魔数/MIME 的类型识别与病毒扫描 | P0 用魔数校验扩展名/MIME 一致性；病毒扫描、脱敏、图片转缩略图列 P1 |
| [Novu](https://github.com/novuhq/novu) | 模板版本、通道、Inbox、偏好、广播、投递可观测思路 | P0 只落地站内信 + 公告 + 模板版本；不引入其工作流/摘要/延迟/第三方通道体系 |
| [Apprise](https://github.com/caronc/apprise)、[Listmonk](https://github.com/knadh/listmonk) | 通道插件与能力声明、模板/定时/分组/统计/退订思路 | P0 只留 `NotificationChannel` SPI；外部通道、订阅/退订、群发统计列 P1 |

### 1.3 范围与边界

**P0 建设范围（必须交付）：**

- **id 编号子域**：编号规则配置（新增、查询、修改名称/步长、启停、预览、分配水位查询）；业务单据取号（单号 / 批量）；号段持久化、事务抢占、内存双缓冲、异步预取、重置周期（不重置/日/月/年）、格式渲染；多实例不重号；监控指标；权限与审计。
- **file 文件子域**：对象元数据与业务绑定；S3 兼容对象存储预签名直传、完成确认、短时下载 URL、元数据查询；文件类型/大小/魔数校验；未绑定临时文件、软删文件与存储对象的清理；权限、审计与测试。
- **notify 通知子域**：通知模板及多语言/版本/发布/预览；站内信消息、收件箱、投递记录、用户偏好；公告草稿/定时/发布/撤回/过期、分类/优先级/置顶、多语言、附件、已读；未读数汇总；轮询式站内信与公告。
- **集成与质量**：REST API、内部 Facade、权限码、稳定错误码、`zh-CN/en-US` 文案；事务性 Outbox/Inbox（`outbox-local`）；Flyway 迁移、单元/集成/并发/安全测试与验收清单。
- **明确不接管**：业务单据本身、业务权限、业务审批流、账号/角色/组织主数据、主数据编码、邮件/短信/企业微信真实发送。

**P1 及以后（非首批必须）：**

- id：动态步长自适应、跨实例共享缓存、手动重置/回收、号段管理页面、趋势监控看板、取号审计明细。
- file：断点续传/分片、版本历史、缩略图、Office 在线预览、病毒扫描、配额、分享链接、水印/签章、回收站页面、图片处理、批量导入导出任务中心。
- notify：邮件/短信/企业微信/钉钉/飞书真实通道与适配、跨进程 MQ 中继、SSE/长连接推送、用户完整 Locale 偏好读取、摘要/免打扰/静默时段、公告定时发布可视化、公告版本/编辑、组织/角色受众在 common 内的动态解析、消息导出、站内信全文检索、渠道成本与配额。
- 其他公共能力：打印模板与单据 PDF 渲染、编码/条码/二维码标签（ZXing）、数据字典与系统参数（见下）、Web 水印/电子签章。

**归属待确认（不纳入本文 P0 实现清单）：**

- **数据字典与系统参数**：管理端规划包含「字典与系统设置」，`技术选型清单` 提到字典缓存，但现有系统划分未明确其拥有的服务；HRM P0 明确不建通用字典表，MDM 只负责主数据及其编码规则。建议二选一：在 common 增加独立 `config/dict` 子域（需修订服务边界与模块元数据），或明确归 IAM 作为平台配置。归属确认后再出专项详细设计，**各业务模块不得各自新建字典表**。本文不擅自把字典/系统参数并入 common 的 `id / file / notify` 三子域。

**明确不在 common：**

- 不做业务单据 CRUD、审批、库存/财务等业务规则；不替业务判断附件属于哪张单据、某用户能否查看该单据。
- 不签发/校验 JWT、不维护账号/角色/组织/员工主数据、不访问 IAM/HBM/MDM 的 Schema；不把账号表复制进通知库。
- 不实现主数据编码规则（归 MDM）；不实现技术主键生成（`framework-core` `IdUtils` 负责 UUID/短 ID）。
- 不在 common 内做完整通用通知编排工作台（P0 仅站内信）；不将 RabbitMQ 客户端写入框架或 common 编译期硬依赖。
- 不实现前端页面与 BFF 聚合代码；BFF/前端需要按 §10 的配套清单实现。

### 1.4 与相邻系统的边界

| 对象 | common 的职责 | 相邻系统的职责 | 交互约束 |
| --- | --- | --- | --- |
| `framework-core/web/data/security/i18n/event/observability` | 使用统一响应、分页、异常、错误码与消息；使用框架数据源/迁移/租户/审计/操作日志；使用 Outbox/Inbox、Locale 与指标约定 | 提供技术内核；`@OperationLog` 落 IAM Sink；`framework-excel` 仅做 xlsx 流式导入导出 | common 不重写框架能力；Outbox/Inbox 表与 `event_*` 命名按框架规范 |
| IAM | 只消费当前安全上下文（租户、操作人、权限码）；管理员操作经 `@OperationLog` 由 IAM Sink 落审计 | 账号/角色/权限/菜单/租户策略/审计查询；用户、角色、组织数据；员工与岗位主数据归 HRM | common 不直连 IAM/HRM 表；受众「组织/角色」→ 用户 ID 由 BFF 调 IAM/HRM 只读契约展开后传给 common；P0 通知库只存 `user_id` 逻辑引用 |
| HRM | 不建组织/员工模型；通知/公告与文件不写 HRM 数据 | 组织、岗位、员工、雇佣、任职；组织/员工事件 | common 不依赖 HRM 的 `api` 实现 P0 in-app；需要组织受众时由 BFF 解析 |
| MDM | 不负责物料、客商、仓库、计量单位等主数据；不负责主数据编码规则 | 主数据与主数据编码 | 业务单据取号与主数据编码分开；业务引用 MDM 的 ID/编码 |
| ERP 业务服务（sales/purchase/inventory/manufacture/finance/scm/wms/mom） | 提供稳定的取号、文件、通知内部 Facade 与 REST 管理 API；发布自身领域事件（P1 扩展） | 在保存业务单据/状态变化时按业务事务调用取号；业务库只存 `file_id` 与业务绑定；需要通知时发布自己的事件或直接调用 `NotificationFacade.send`（幂等键由业务决定） | 跨服务只走 `api` Facade / 事件；不共享事务；文件绑定不是业务事务的一部分，业务需做补偿或依赖清理任务 |
| `snail-erp-approval` | 通知作为审批结果的送达渠道之一；公告不承载审批任务 | 审批流程定义、实例、待办、会签/驳回/催办 | 审批待办在审批域；common 只发站内信/公告/读状态；P0 不从业务事件直接订阅，需审批模块调用通知 Facade |
| BFF（admin/mobile/portal） | 暴露领域 REST；返回当前用户收件箱/公告与未读数 | 聚合页面数据、裁剪字段、业务权限校验、展开组织/角色受众、调用多个服务 | 前端不直连 common 实现或数据库；BFF 必须校验业务数据访问权后再取文件/业务通知；common 不信任前端传入的 `tenantId` |
| `platform-frontend-admin` / 门户 / 移动端 | 提供接口契约与状态码 | 管理端规则/模板/公告页面、门户消息中心/铃铛角标/公告详情/偏好、移动端适配 | P0 前端轮询未读；不承诺 WebSocket；UI 语言资源在前端 `shared/src/locales` 维护 |
| S3 兼容对象存储 | 通过 AWS SDK v2 S3 适配器读写对象、签名 URL | 提供存储、生命周期、可用性；不负责业务权限 | common 不存二进制；对象桶禁止公共读；凭据由环境/密钥注入；存储方案切换不改表结构 |
| RabbitMQ / XXL-Job 等基础设施 | P0 不依赖消息中间件；本地中继 + 定时扫描；P1 接 MQ 中继后可跨进程 | 消息分发、定时任务调度、运维 | 当前框架 `event` 无 RabbitMQ 工厂；中继适配缺口 `G-FW-01` 未闭环前不得假定跨进程可靠通知 |

### 1.5 代码基线

| 项目 | 现状（2026-12-29 核对） |
| --- | --- |
| 父工程与版本 | `snail-erp-common` 已纳入 BOM（`snail.erp.common.version` 与项目 `revision` 均为 `1.0.0-SNAPSHOT`）与业务模块聚合；父 POM 仅聚合 `api/core/starter` |
| `common-api` | 仅有 `package-info.java`（`api`、`dto`、`event`、`facade`）；无 DTO、错误码、事件载荷、Facade 接口 |
| `common-core` | 仅有 `application/domain/infrastructure/config` 空包占位；依赖仅 `common-api` + `framework-core` |
| `common-starter` | 仅 `CommonAutoConfiguration` 空类与 `AutoConfiguration.imports`；`snail-module.yml` 已声明 `snail-erp-common`、`provides: numbering/file/notification`、Schema `snail_erp_common`、迁移路径与空迁移目录 |
| 数据库迁移 | `snail-erp-common-starter/src/main/resources/db/migration/snail_erp_common/.gitkeep`；无 `V1+` 迁移脚本，尚无业务表/Outbox 表 |
| 装配入口 | README 规划 common 进入 `snail-trade-app`、`snail-erp-app`、`snail-full-app`；P0 启用前需确认这些装配的配置与依赖 |
| 框架能力边界 | `framework-event` 已有 Outbox/Inbox、本地投递、重试恢复；`framework-web` 已有 `@OperationLog`；`framework-data` 契约已具备；真实 MySQL 8.4、真实对象存储、真实 IAM 权限/审计链路验收仍未执行；RabbitMQ 适配未实现 |
| 当前缺口 | 所有 P0 业务代码、17 张业务表迁移、i18n 文案、BOM 新依赖（AWS SDK v2 S3、FreeMarker 已在 BOM、HTML 清洗组件待确认）、测试与前端/BFF 配套均未落地；字典/系统参数归属未决 |

### 1.6 关键设计决策

| 编号 | 决策 | 理由 |
| --- | --- | --- |
| D1 | P0 自研轻量号段组件（数据库号段 + 内存双缓冲 + 异步预取），数据模型借鉴 Leaf `segment`，不在 common 直接引入 Leaf 客户端/Snowflake | BOM 当前无 Leaf 依赖；业务单据号需要可读规则格式（前缀/日期/流水/后缀），不追求全局趋势唯一数字；组件简单可验证，必要时 P1 再评估 Leaf |
| D2 | 编号规则的 `rule_code`、`biz_type`、`prefix`、`suffix`、`date_pattern`、`seq_length`、`reset_cycle` 创建后不可变；可改 `name`、`step_size`、启停状态 | 修改格式/长度/重置周期会造成已有编号与新编号冲突或可读性断裂；需要新格式必须新建规则。`step_size` 只影响新号段，不改已发号码 |
| D3 | 取号不保证连续、不回收；进程崩溃、重启、停用前已预取未用完的号码允许空洞；同一规则同一周期内已发出的值不重复 | 号段预留即视为已分配，这是多实例高性能与不重号之间的取舍；业务不得把连续性作为约束。P0 不提供在线重置/回收，避免重号 |
| D4 | 全模块单 Schema `snail_erp_common`，表统一前缀 `common_` 并按子域命名；业务表数据迁移只追加 Flyway 脚本；不跨 Schema 建外键 | 符合「一服务一 Schema」与框架 Flyway 注册约定；文件名、表前缀区分 subdomain；跨服务只用 ID 逻辑引用 |
| D5 | 文件「元数据在 MySQL、二进制在 S3 兼容对象存储」；业务库只存 `file_id` 与绑定（`biz_type/biz_id`）；对象 Key 随机生成并包含租户前缀，禁止用户指定路径 | 元数据可查询/鉴权/生命周期管理，对象存储可替换；随机 Key 避免路径穿越与枚举 |
| D6 | P0 上传采用预签名 PUT 直传 + 完成确认时服务端校验（大小、类型、魔数），超过上限或主动内容拒绝；不做病毒扫描与分片/断点续传 | 直传避免大文件过应用服务器内存；Tika 魔数在 completion 阶段做足够兜底；病毒扫描依赖 ClamAV 且需额外运维，列 P1 |
| D7 | P0 通知只实现站内信（IN_APP）通道；定义 `NotificationChannel` SPI 与 `common_notify_channel_config` 表，邮件/短信/企微只预留 P1，不引入其 SDK | 先把站内信、公告、模板、已读、偏好闭环做对；RabbitMQ/第三方通道未就绪，不制造「假已发送」 |
| D8 | 通知发送走 `message + delivery + Outbox`：业务调用 `NotificationFacade.send` 只创建消息/投递记录并写事务性 Outbox，订阅方异步写入收件箱；不阻塞业务事务，`outbox-local` 下同进程异步投递 | 与框架 Outbox 契约一致；后续接 MQ 只需替换中继；`notify` 不与业务同事务写业务表 |
| D9 | 公告不做逐用户预分发：公告主档保存受众类型（`ALL`/`USER`，`USER` 用 `common_notify_announcement_target` 存显式用户），已读按需写 `common_notify_announcement_read`；列表/未读按发布状态 + 时间窗 + 受众实时判定 | 避免「全租户公告」发布时膨胀出大量收件箱行；大批量公告不阻塞发布事务；已读统计按已读记录汇总 |
| D10 | 通知模板有版本（草稿/发布/退役）与多语言内容；发送固定使用已启用模板的 `active_version`，消息保存标题/正文快照；P0 模板为纯文本变量占位，公告内容为服务端白名单清洗后的富文本 | 模板修改不影响已发消息；快照保证收件箱内容可追溯；服务端清洗防 XSS；正文不存原始变量/敏感载荷 |
| D11 | P0 消息 locale 取发送命令的 `locale`（缺省 `zh-CN`，支持 `zh-CN/en-US`），模板缺失时回退到默认语言；不向 IAM 读取每个用户语言偏好 | 避免为语言解析引入跨服务耦合；门户 UI/通知内容在同一请求语言下呈现；用户级语言偏好列 P1 |
| D12 | 受众组织/角色展开不在 common 做跨服务查询：P0 管理端/BFF 调用 IAM/HRM 只读契约把「组织/角色」解析成用户 ID 后再创建公告（`audience_type=USER`）；common 只保存 `user_id` 与 `ALL` | common 不直连 IAM/HRM Schema、不依赖它们的 core；P0 先保证显式用户与全租户可用，动态受众 P1 再评估引入目录适配端口 |
| D13 | 站内信实时性采用前端轮询（未读汇总/列表），P0 不做 WebSocket/SSE；未读不缓存，按索引直接 SQL 统计；P1 可加 SSE | 当前无消息推送基础设施与前端统一长连接；轮询实现简单、可正确失效；索引可支撑首期数据量 |
| D14 | 通知幂等键 `dedupe_key` 在同一租户 + 通道 + Locale 内唯一；重复命令返回已存在消息，不重复发给收件人；`inbox`/`delivery` 以唯一键保证消费幂等 | 业务重试、Outbox 重复投递不产生重复站内信；同一业务事件按不同通道/语言可分别发送 |
| D15 | 危险文件不进入可用状态；下载短时预签名 URL 由 common 生成但业务访问授权由 BFF/业务服务负责；预签名 URL 不进日志/审计 | 对象存储不暴露公网读；common 不感知业务 ACL；避免 URL 作为凭据泄漏 |
| D16 | 管理端写操作接 `@OperationLog`，由 IAM Sink 落 `iam_audit_log`；当前用户「读消息/标记已读/改自己的偏好」属于 authenticated-self 操作，不写操作日志但保留业务审计字段 | 与 IAM §13 的通用操作日志设计一致；避免把高频自服务动作写成审计噪音；文件上传/下载等敏感动作记录目标 ID |
| D17 | 字典/系统参数 P0 不并入 common；作为跨模块归属待确认项跟踪 | 不擅自改变服务边界；归属确认后按独立设计建设，避免各模块自行建字典 |

## 2 建设内容与阶段范围

### 2.1 P0 功能清单

| 能力域 | P0 必须交付 | 验收关注点 |
| --- | --- | --- |
| 编号规则管理 | 新增规则、查询列表/详情、修改名称与步长、启用/停用、预览、查询当前周期分配水位 | `rule_code` 租户内唯一且不可改；格式字段首次发放后不可改；预览不消耗号码；启停阻止新号段分配；操作审计 |
| 业务取号 | 单号与批量 `next/batchNext`；格式渲染（前缀 + 日期段 + 补零流水 + 后缀）；重置周期 NONE/DAY/MONTH/YEAR；按业务时区计算周期 | 租户内按规则不重号；并发/多实例不重号；跨日/月/年重置不重号；批量上限校验；不保证连续；超时/号段异常稳定错误码 |
| 号段与预取 | 号段表原子分配、内存双缓冲、阈值异步预取、首次懒加载/可选预热、失败退避与恢复 | 进程崩溃可接受跳号但绝不重号；运行中数据库不可用时已预取号段可继续发放（在容量内）；预取失败有指标/告警；实例无单点 |
| 文件上传/下载 | 上传初始化预签名 URL、完成确认、元数据查询、短时下载/预览 URL、删除（仅无有效绑定且为上传人或管理员）；业务查询/绑定/解绑 Facade | 不泄露存储凭据；Key 随机不可枚举；大小/类型/魔数校验；租户越权拒绝；临时文件过期；绑定幂等；对象软删后不可下载；关键动作审计 |
| 文件绑定与清理 | 业务绑定/解绑/按业务查询；定时清理未确认/未绑定临时文件、过期软删对象与拒绝对象；业务库不存对象二进制 | 绑定记录唯一；已绑定文件不可物理删除；清理任务分批/可恢复；对象删除幂等；对象存储不可用时记录失败并重试 |
| 通知模板 | 模板头新增/查询/改名；版本草稿/编辑/发布/退役；多语言（`zh-CN` 默认、`en-US` 回退）；变量 schema 校验；模板预览（不发送）；启停 | 模板编码 + 通道租户内唯一；发布切换 active version 原子；已发消息快照不变；变量缺失/非法明确报错；模板内容不执行任意代码/不泄漏数据 |
| 站内信 | 通过 `NotificationFacade.send` 创建消息与投递；`IN_APP` 异步写收件箱；当前用户列表（含未读筛选、游标分页）、详情、单条已读、全部已读、移除/归档；未读数与汇总；过期不可见 | 发送幂等；收件人只看到自己的收件箱；已读/未读状态正确且幂等；越权 ID 不可读写他人消息；消息不因模板修改而改变；重复消息不重复入箱 |
| 通知偏好 | 当前用户按 `category` 查询/修改站内信开关；缺失默认开启；安全/系统强制类别不可关；公告不受偏好影响 | 只能改自己的偏好；修改幂等；强制类别拒绝关闭；偏好不影响已发送消息 |
| 公告 | 管理端草稿保存/编辑、定时或立即发布、撤回、详情/列表/已读统计；分类/优先级/置顶；多语言标题/正文；受众 `ALL` 或显式用户列表；附件复用 file；门户列表/详情/标记已读/未读筛选/未读数 | 草稿/定时/已发布/撤回/过期状态流转合法；发布后内容/受众不可改；定时发布只发生一次；撤回/过期对用户不可见；已读唯一；附件访问鉴权；富文本 XSS 清洗 |
| 集成与契约 | REST API、内部 Facade、稳定错误码、权限码、i18n 文案、Outbox 事件（异步分发）、`@OperationLog` 审计、OpenAPI/README（如项目约定） | 权限码精确匹配；响应统一 `ApiResponse`；出参不返回存储凭据/对象内部异常堆栈；错误码与消息同步维护；事件载荷不含敏感数据 |
| 可靠性/可观测 | 取号指标（QPS/耗时/号段余量/预取失败）、通知投递状态与重试、清理任务指标、存储/调度健康、日志 traceId；敏感字段脱敏 | 指标低基数（不含用户/文件 ID 等高基数标签）；日志不出现对象 Key/URL/正文/手机号等敏感信息；有运维告警建议 |
| 迁移与测试 | `V1` 业务表、`V2` Outbox/Inbox 迁移；单测、MySQL/H2 集成、并发取号、文件存储集成、通知端到端、MockMvc 权限/错误码测试；真实 MySQL 8.4 与 S3 兼容存储验收 | 迁移可在空库重复执行；`mvn -B test`、`scripts/verify-arch.sh` 通过；真实环境验证结果记录在验收记录，不以 H2 替代生产结论 |

### 2.2 P0 不交付及原因

| 不交付项 | 原因 / 后续安排 |
| --- | --- |
| 邮件、短信、企业微信、钉钉、飞书等外部通道 | 依赖云/第三方凭据、模板审核与真实 MQ 中继；P0 只落 `IN_APP` + SPI + 通道配置表，P1 按通道专项接入；`G-FW-01` MQ 适配未闭环前不承诺跨进程可靠通知 |
| 通知实时推送（WebSocket / SSE / 移动端推送） | 当前前端统一基础设施与移动端未建；P0 采用轮询未读汇总/列表，P1 视体验评估 |
| 通知摘要、静默时段、退订/订阅中心、群发营销、渠道配额与成本 | 属通知增强能力，需要业务规则与运营后台；P1 |
| 公告发布时逐用户 fan-out、已读名单导出、公告版本/在线编辑、审批后发布 | P0 以受众规则 + 已读按需写入解决全租户/显式用户；发布后内容冻结；复杂公告流程 P1 |
| 组织/角色受众在 common 内自动解析、跨租户公告、按菜单/数据权限过滤公告 | P0 由 BFF/IAM/HRM 解析后传用户 ID；跨租户授权与部门树规则未定，P1；公告只做租户内 |
| 用户级 Locale 偏好、通知语言自动切换、多语言动态回退到多种第三语言 | P0 模板支持 `zh-CN/en-US` + 默认回退，locale 由命令/请求决定；用户偏好读取需 IAM 契约，列 P1 |
| 文件断点续传/分片上传、版本历史、回收站页面、分享链接、配额、缩略图、Office 在线预览、病毒扫描、OCR、水印/签章 | P0 只覆盖单次 PUT（大小上限内）、短时下载、软删与清理；其余依赖额外存储/安全组件或前端能力，P1 专项 |
| 分布式对象存储跨区域多活、CDN、存储桶自动建桶/生命周期配置 | P0 由部署方预置桶与凭据；应用只做应用层清理与签名；多活属部署架构 |
| 编号动态步长、在线重置/回收、手工调整号码、连续号保证、按业务类型自动路由多规则 | 连续性/重置与多实例不重号冲突；P0 规则显式指定；动态步长需压测数据；P1 评估 |
| 打印模板/PDF 渲染、异步导入导出任务中心、条码/二维码标签 | 选型有 OpenPDF/Freemarker/ZXing，但不在 common P0 三个子域内；后续由专项设计确定归属与阶段 |
| 数据字典与系统参数 | 归属未决（见 §1.3、§10.6 R1）；归属确认后再建设；各业务不得自行建字典表 |
| 前端/BFF 页面与聚合实现 | 本文只定义后端契约与配套清单；管理端/门户/移动端实现由对应前端与 BFF 模块负责 |

### 2.3 涉及模块与依赖

| 层次 | 模块 | 目标依赖/说明 |
| --- | --- | --- |
| 契约 | `snail-erp-common-api` | 纯契约：DTO（Java record/POJO）、枚举、`CommonErrorCode`、事件载荷、`IdFacade` / `FileFacade` / `NotificationFacade`；不引用 Spring Web、MyBatis、对象存储 SDK、数据库类型 |
| 实现 | `snail-erp-common-core` | 依赖 `common-api` 与框架 `core/data/web/security/i18n/event`（按需 `observability`、`cache`）；实现三子域 application/domain/infrastructure、Controller、Mapper、Outbox 适配、对象存储适配、模板渲染、调度任务 |
| 装配 | `snail-erp-common-starter` | 聚合 core；`CommonAutoConfiguration`、`CommonProperties`、条件装配、模块元数据、Flyway 迁移、i18n 资源、`ModuleMapperDefinition`；不写业务规则 |
| 上游框架 | `framework-core`、`framework-web`、`framework-data`、`framework-security`、`framework-i18n`、`framework-event`、`framework-observability` | 统一响应/错误/异常、请求校验与 `@OperationLog`、数据源/Flyway/租户/审计/MyBatis、权限拦截、消息源、Outbox/Inbox、指标约定；`framework-cache` 仅在 P1 共享缓存需要时接入，P0 取号本地缓冲不依赖 Redis |
| 外部依赖 | AWS SDK v2 S3（需补 BOM）、Freemarker（BOM 已有）、HTML 清洗组件（待确认，需补 BOM） | 仅在 `common-core` 实现层使用；版本由 BOM 管理；不得把 S3/HTML 清洗库暴露到 api 或业务领域 |
| 外部系统 | MySQL 8.4、S3 兼容对象存储、IAM（审计 Sink/安全上下文）、BFF/前端 | P0 不依赖 RabbitMQ/Redis 运行时；Outbox 本地投递由框架完成；真实环境由部署提供 |

约束：

1. 业务模块只依赖 `snail-erp-common-api`，禁止依赖 `common-core` 或直接写 `snail_erp_common` 表；同进程也保持逻辑边界。
2. `common-core` 的 Mapper 只能访问 `snail_erp_common`；不出现 `iam_*`、`hrm_*`、`mdm_*` 或其他业务表的 SQL；与业务单据/用户的关联只做 ID 逻辑引用，不建跨 Schema 外键、不联表。
3. `framework-event` 的 Outbox/Inbox 表按框架规范注册在 common 模块 Schema 内；业务模块自己发布的 Outbox 事件归其自身 Schema，不共享表。
4. `common-api` 不出现 `AmazonS3`、`FreeMarker`、`org.springframework`、`com.baomidou` 等第三方/实现类型；跨进程 Facade 契约只使用基础类型、记录与稳定枚举。
5. `CommonAutoConfiguration` 排在框架 `DataAutoConfiguration`、`SnailMybatisAutoConfiguration`、`SecurityAutoConfiguration`、`I18nAutoConfiguration`、`SnailEventAutoConfiguration` 之后，声明 `ModuleMapperDefinition`；模块被禁用或配置缺失时不得影响其他模块启动（文件存储显式启用后缺配置则启动失败，见 §3.3）。

## 3 总体设计

### 3.1 逻辑架构

```mermaid
flowchart TB
    FE["管理端 / 门户 / 移动端"] --> BFF["BFF: snail-erp-bff-admin / portal / mobile"]
    BFF --> REST["common REST: /api/v1/common"]
    BIZ["业务服务: sales/purchase/..."] --> FACADE["common-api Facade: IdFacade / FileFacade / NotificationFacade"]
    REST --> APP["common 应用层: 编排 / 事务 / 幂等 / 校验"]
    FACADE --> APP
    APP --> ID["id 子域: 规则 / 号段 / 缓冲 / 发号"]
    APP --> FILE["file 子域: 元数据 / 绑定 / 校验 / 清理"]
    APP --> NOTIFY["notify 子域: 模板 / 消息 / 收件箱 / 公告 / 偏好"]
    ID --> DB[("MySQL 8.4 / snail_erp_common")]
    FILE --> DB
    NOTIFY --> DB
    FILE --> S3[("S3 兼容对象存储")]
    NOTIFY --> OUTBOX[("Outbox / Inbox")]
    OUTBOX -. "outbox-local / 本地中继" .-> CONSUMER["Delivery Worker: NotificationChannel SPI (P0: IN_APP)"]
    CONSUMER --> DB
    IAM["IAM: 权限上下文 / 审计 Sink"] -. "JWT / @OperationLog Sink" .-> APP
```

common 是「编号、文件、通知」三类通用能力的权威来源：编号规则与号段、文件对象元数据/绑定、通知模板/消息/公告/已读均只在此 Schema 持久化。业务服务只持有 `file_id`、`message_id`、取到的业务单据号等引用，不读取 common 表。BFF 负责跨域聚合和业务访问授权；common 不理解业务单据的 ACL。

### 3.2 分层与包设计

在现有骨架包基础上落位，子域作为业务归属的第一层业务包，不新增第二套体系：

| 位置 | 计划内容 | 约束 |
| --- | --- | --- |
| `common-api/.../api/dto` | `id`、`file`、`notify` 请求/响应 DTO、查询条件、枚举（`ResetCycle`、`FileStatus`、`NotifyMessageStatus` 等） | 纯数据契约；不引用 Spring/MyBatis/S3 类型；DTO 不直接当 Entity |
| `common-api/.../api/facade` | `IdFacade`、`FileFacade`、`NotificationFacade` 及命令/结果记录 | 跨模块只走这里；方法不再对外暴露 Mapper/PO/存储对象；租户取当前上下文 |
| `common-api/.../api/event` | 事件类型常量与载荷（如 `NotifyDispatchEventPayload`）；P1 完成事件载荷 | 只含最小必要字段（消息 ID/状态等），不含正文、变量、手机号、邮箱 |
| `common-api/.../api/error` | `CommonErrorCode`（枚举）与消息 key 约定 | 消息 key 使用 `snail.erp.common.error.*`，与框架 `snail.common.error.*` 区分；状态映射见 §7.6 |
| `common-core/.../common/application/{id,file,notify}` | `NumberRuleApplicationService`、`NumberingFacadeImpl`、`FileApplicationService`、`FileCleanupService`、`NotifyTemplateApplicationService`、`NotificationApplicationService`、`NotificationDispatchService`、`AnnouncementApplicationService`、`NotifyPreferenceService` | 每个用例一个事务边界；Controller 不直接调 Mapper；不直接用 `IService` 堆业务；调用 Facade 与应用服务 |
| `common-core/.../common/domain/{id,file,notify}` | 值对象/策略：`NumberFormatPolicy`、`ResetCyclePolicy`、`SegmentAllocator`、`FilePolicy`、`FileStateMachine`、`TemplateRenderer`、`TemplateVariableSchema`、`NotificationStateMachine`、`AnnouncementStateMachine`、`AnnouncementAudiencePolicy`、`AnnouncementContentSanitizer`（接口） | 格式规则、状态迁移、并发不变量、清洗策略集中；不依赖 Spring MVC/Mapper/对象存储客户端 |
| `common-core/.../common/infrastructure/{id,file,notify}` | 各子域 `web` Controller、`persistence` PO/Mapper/Converter、`storage` S3 适配、`template` Freemarker 渲染、`html` 清洗实现、`event` 事件发布/订阅、`job` 调度、`cache`（P1） | 技术实现与端口适配；不跨 Schema；PO/DO 不进入领域签名；不返回给前端 |
| `common-core/.../common/config` | 模块 Bean、`CommonProperties`、事务/调度配置、`ModuleMapperDefinition` | 不承载业务规则；属性前缀 `snail.common` |
| `common-starter` | `CommonAutoConfiguration`、`CommonProperties` 绑定、条件装配、`META-INF/snail-module.yml`、`db/migration/snail_erp_common`、`i18n/common/messages*.properties` | 迁移与消息只在 starter 资源路径；自动装配默认条件化、可关闭；不写业务逻辑 |

依赖方向：Controller → Application → Domain；Infrastructure 实现 Domain/Application 所需端口并处理技术细节。禁止 Controller 直接调 Mapper、禁止把 MyBatis 注解/PO 返回给前端、禁止把 `AmazonS3` 注入领域层。三子域之间不直接跨域调用 Mapper：`notify` 附件走 `FileFacade`（application 层调用），`file` 不依赖 `notify`；`id` 不依赖其他子域。

### 3.3 部署与配置设计

common 随装配模块（`snail-trade-app` / `snail-erp-app` / `snail-full-app`，以及引入其 starter 的其他装配）启动；Schema 由 `framework-data` 的 Flyway 按 `snail-module.yml` 注册。目标配置项（属性类 `CommonProperties`，前缀 `snail.common`；生产通过环境变量/密钥注入覆盖，示例值不是生产值）：

```yaml
snail:
  common:
    id:
      business-zone: Asia/Shanghai          # 计算重置周期(日/月/年)的业务时区，P0 租户级不单独配置
      default-step-size: 100                # 新规则未指定时的步长
      max-batch-size: 1000                  # batchNext 单次上限
      prefetch-threshold-percent: 20        # 当前号段剩余 <= 阈值时触发异步预取
      allocate-timeout-ms: 3000             # 等待新号段分配的超时
      preheat-rule-codes: []                # 启动预热的规则编码列表（可选；懒加载为主）
    file:
      storage:
        enabled: true                       # 显式启用对象存储；true 时下列必填项缺失则启动失败
        provider: s3                        # P0 仅 S3 兼容协议
        endpoint: ${COMMON_S3_ENDPOINT:}     # 例如 https://s3.example.com
        region: ${COMMON_S3_REGION:}
        bucket: ${COMMON_S3_BUCKET:}
        access-key: ${COMMON_S3_ACCESS_KEY:}
        secret-key: ${COMMON_S3_SECRET_KEY:}
        path-style-access: true             # 自建 S3 兼容存储按部署取值
      max-size-bytes: 104857600              # 单文件 100 MiB 上限（业务确认后可调）
      upload-url-ttl: 15m                    # 预签名 PUT 有效期
      download-url-ttl: 5m                   # 预签名下载/预览 URL 有效期
      init-expire: 24h                       # INIT 未完成上传的清理期限
      unbound-retention: 7d                  # AVAILABLE 但未绑定文件的保留期
      delete-grace: 7d                       # DELETED 软删到物理删除对象的宽限期
      cleanup-batch-size: 200
      allowed-extensions: [pdf, png, jpg, jpeg, gif, webp, bmp, txt, csv, xlsx, xls, docx, doc, pptx, ppt, zip]
      max-image-pixels: 100000000            # 图片解码尺寸防炸弹上限
    notify:
      default-locale: zh-CN
      supported-locales: [zh-CN, en-US]
      max-recipients-per-request: 500        # 单次 NotificationFacade.send 的收件人上限
      max-message-content-length: 32768      # 单条站内信渲染后字符上限（UTF-8 字节按实现校验）
      max-announcement-content-length: 262144
      max-announcement-attachments: 10
      max-link-length: 512
      retention-days: 180                    # 站内信收件箱/投递记录保留期（过期/清理策略见 §4.7）
      dispatch-batch-size: 200
      dispatch-scan-interval: 30s            # 定时任务扫描间隔（调度器由部署/XXL-Job 或应用调度承载）
      max-retry-attempts: 5
      retry-backoff: [30s, 2m, 10m, 30m, 2h] # 外部通道/失败重试退避，P0 IN_APP 主要用于故障恢复
      announcement-scan-interval: 60s
      allowed-link-schemes: [https]          # 站内跳转链接允许相对路径；外部绝对链接仅 https；如内网确需 http 须显式加入白名单
      allowed-link-hosts: []                 # 若允许外部绝对 URL，需显式配置主机白名单
```

说明：

- 文件存储 `enabled=true` 时缺少 endpoint/region/bucket/access-key/secret-key 任一项，应用启动失败并指出属性名（不含值/密码）；`enabled=false` 时文件上传/下载接口返回 `COMMON_FILE_STORAGE_UNAVAILABLE`（503），元数据历史查询仍可工作，便于无对象存储的本地开发/测试显式降级。P0 推荐本地开发使用显式内存/S3 沙箱配置，不在生产关闭存储。
- `snail.data.tenant.enabled` 必须为 `true` 才能承载租户数据；common 的 17 张业务表全部带 `tenant_id`，不加入平台表白名单。Outbox/Inbox 的租户/平台规则按框架要求处理（框架表由事件模块管理，本文不重定义）。
- `snail.event.mode=outbox-local`（当前框架可用模式）；`snail.event.modules` 包含 `snail-erp-common`；对应数据源注册到 common Schema。P0 不把 RabbitMQ 引入 common 编译期依赖。
- 定时任务（定时公告发布、站内信定时发送/重试、文件清理）由 common 内调度入口触发；若项目统一引入 XXL-Job，可将任务方法注册为 XXL-Job Handler，P0 同时提供本地调度兜底（配置开关控制，单实例/多实例均需 CAS 幂等，见 §6.8）。P0 不新增独立调度基础设施。
- 对象存储桶和访问策略由部署预置：禁止公共读/公共写、启用 TLS（生产）、按需启用服务端加密；建议配置桶前缀/生命周期作为额外保障，但应用层清理仍是正确性责任（不能只依赖桶策略）。
- 管理端/门户前端通过 BFF 访问 `/api/v1/common`；`snail-trade-app` 等装配的端口/前缀由部署决定，common 不自行暴露独立端口。

### 3.4 领域模型总览

```mermaid
erDiagram
    COMMON_ID_RULE ||--o{ COMMON_ID_SEGMENT : "按 rule_id + cycle_key 分配号段"
    COMMON_FILE_OBJECT ||--o{ COMMON_FILE_BINDING : "被业务绑定"
    COMMON_NOTIFY_TEMPLATE ||--o{ COMMON_NOTIFY_TEMPLATE_VERSION : "拥有版本"
    COMMON_NOTIFY_TEMPLATE_VERSION ||--o{ COMMON_NOTIFY_TEMPLATE_I18N : "多语言内容"
    COMMON_NOTIFY_MESSAGE ||--o{ COMMON_NOTIFY_INBOX : "分发到收件箱"
    COMMON_NOTIFY_MESSAGE ||--o{ COMMON_NOTIFY_DELIVERY : "按收件人/通道投递"
    COMMON_NOTIFY_ANNOUNCEMENT ||--o{ COMMON_NOTIFY_ANNOUNCEMENT_I18N : "多语言"
    COMMON_NOTIFY_ANNOUNCEMENT ||--o{ COMMON_NOTIFY_ANNOUNCEMENT_TARGET : "显式用户受众"
    COMMON_NOTIFY_ANNOUNCEMENT ||--o{ COMMON_NOTIFY_ANNOUNCEMENT_FILE : "附件"
    COMMON_FILE_OBJECT ||--o{ COMMON_NOTIFY_ANNOUNCEMENT_FILE : "文件引用"
    COMMON_NOTIFY_ANNOUNCEMENT ||--o{ COMMON_NOTIFY_ANNOUNCEMENT_READ : "用户已读"
    COMMON_NOTIFY_CHANNEL_CONFIG
    COMMON_NOTIFY_PREFERENCE
```

`common_notify_channel_config`（按租户/通道）与 `common_notify_preference`（按租户/用户/分类）是独立配置/偏好实体，不与模板或公告强关联。Outbox/Inbox 表由 `framework-event` 创建与管理，不在本图业务关系内。

### 3.5 核心业务对象

| 对象 | 代表什么 | 不代表什么 | 关键生命周期 |
| --- | --- | --- | --- |
| `common_id_rule` | 某租户内一套业务单据编号规则（规则编码 + 格式 + 重置周期 + 步长） | 不是主数据编码规则；不保存当前流水值 | 创建 → 启用/停用；名称/步长可改；格式字段首开后冻结；不物理删除 |
| `common_id_segment` | 某规则在某重置周期内已被数据库分配出去的最大值（号段水位） | 不是每个已发号码的明细；不是单个号码 | 首次取号插入；每次预取原子增大；周期切换产生新行；不回收 |
| `common_file_object` | 一份已注册对象的元数据与生命周期状态 | 不存二进制；不决定业务访问权；不是业务附件本身 | INIT（初始化）→ AVAILABLE（完成校验）或 REJECTED；AVAILABLE → DELETED（软删）；对象最终从存储物理删除 |
| `common_file_binding` | 文件与业务对象的绑定关系（`biz_type/biz_id/usage_type`） | 不是业务单据的外键；不包含业务状态 | 绑定/解绑；唯一约束防重复；解绑为物理删除关联，文件对象保留 |
| `common_notify_template` / `..._version` / `..._i18n` | 通知模板头、不可变发布版本、按语言的主体/正文 | 不是已发送消息；模板修改不回写历史消息 | 模板头创建 → 草稿版本 → 发布（active_version 切换、旧版本退役）→ 启停/禁用；版本不删除 |
| `common_notify_channel_config` | 租户级通道开关与非敏感配置 | 不保存第三方密钥/凭据；P0 不做邮件/短信真实配置 | P0 仅 IN_APP 默认启用（无记录=启用）；P1 扩展外部通道 |
| `common_notify_message` | 一次通知发送在某通道/语言下渲染后的逻辑消息快照 | 不是按用户收件箱；不含原始变量；不保存模板解析期的敏感数据 | SCHEDULED/PENDING →（分发）→ SENT / PARTIAL / FAILED / CANCELLED；到终态后不变 |
| `common_notify_inbox` | 某用户在站内信通道的一条收件箱记录 | 不是消息正文副本（正文在 message）；不代表邮件已读 | 分发时插入；用户读/归档/移除更新自己的字段；唯一键保证只入箱一次 |
| `common_notify_delivery` | 一条消息对一名收件人在一个通道的投递状态与重试记录 | 不是审计日志；不保存用户联系方式 | PENDING → SENDING → SENT；失败/重试/DEAD/CANCELLED；P0 只驱动 IN_APP 收件箱 |
| `common_notify_preference` | 用户对某通知分类是否接收站内信的偏好 | 不控制公告；不覆盖强制安全/系统类别 | 首次修改插入；后续更新；删除记录等价恢复默认开启（P0 不提供删除） |
| `common_notify_announcement` | 一条租户内公告的主档与状态/受众/时间窗口 | 不是站内信消息；不做逐用户收件箱 fan-out | DRAFT → SCHEDULED/PUBLISHED → WITHDRAWN/EXPIRED；发布后内容/受众冻结 |
| `common_notify_announcement_i18n` | 公告某语言标题/正文（清洗后的富文本） | 不是模板；不参与变量渲染 | 随公告草稿维护；发布后不再修改 |
| `common_notify_announcement_target` | 公告面向的显式用户受众 | 不是组织/角色表；不保存用户信息 | 草稿/定时阶段保存；发布后冻结 |
| `common_notify_announcement_read` | 某用户对某公告的已读事实 | 不是已读人数缓存；不保存阅读时长 | 首次标记已读插入；重复标记幂等返回原时间；撤回/过期后记录保留 |
| `common_notify_announcement_file` | 公告与文件对象的关联 | 不复制文件；不绕过文件访问校验 | 随公告保存；发布后冻结；草稿删除附件时解除绑定按 file 规则处理 |

## 4 领域规则与数据语义

### 4.1 编号规则与格式

- `rule_code`：`^[A-Z][A-Z0-9_]{1,63}$`，租户内唯一、创建后不可变；`biz_type`：业务类型稳定编码（如 `SALES_ORDER`、`PURCHASE_ORDER`、`WORK_ORDER`），同一 `rule_code` 对应一个业务类型，`biz_type` 字段仅用于分类检索/界面展示，不参与自动路由。P0 一个 `biz_type` 不强制唯一（业务可拆多规则，如按组织/单据类型）；是否需要唯一由业务评审确定。
- 规则格式 = `prefix + render(date_pattern) + zeroPad(sequence, seq_length) + suffix`。`prefix`/`suffix` 仅允许 `[A-Za-z0-9_-]`，长度 ≤ 32；`date_pattern` 仅允许 `yyyy`、`yy`、`MM`、`dd` 与字面量 `-`、`_`（如 `yyyyMMdd`、`yyyy-MM`、空串），禁止时间/时区/任意表达式；使用 `snail.common.id.business-zone`（默认 `Asia/Shanghai`）计算日期。`seq_length` 范围 1–20；`reset_cycle` 取 `NONE`/`DAY`/`MONTH`/`YEAR`；`step_size` 1–10000，默认 100。
- `cycle_key` 由规则重置周期与服务业务日期生成：`NONE` → `""`；`DAY` → `yyyyMMdd`；`MONTH` → `yyyyMM`；`YEAR` → `yyyy`。同一规则跨周期各自从 1 开始；例如 `PO` + `yyyyMMdd` + 4 位流水在 2026-12-29 首次取号为 `PO202612290001`。
- **格式字段冻结**：`rule_code` 创建后不可改；`biz_type`、`prefix`、`suffix`、`date_pattern`、`seq_length`、`reset_cycle` 在规则创建后（更严格地说，在首次产生号段/发放后）不可修改，编码时统一以「创建后不可修改」约束实现，避免「未发号可改、发号后不可改」的双态复杂度。可修改项：`name`（租户内展示名）、`step_size`（只影响后续新号段）。要变更格式/周期/长度必须新建规则并切换调用方；旧号码保持有效。
- 预览接口使用当前已分配水位 + 1 的候选值渲染，不更新数据库、不占用号段；返回「仅预览、并发下不保证等于实际下一个」提示；`count` 1–10。预览不要求规则启用：启用/停用均可预览，但停用规则不可取号。
- 规则停用：阻止新号段分配；P0 单实例下清空/冻结该规则本地缓冲并拒绝后续取号；多实例下通过短 TTL 本地规则状态缓存（建议 ≤ 5s）使停用最迟在缓存到期后生效；已预取但未消费的号码在缓存到期/缓冲未清时可能继续发出，业务应以「停用只阻止新分配」理解。若业务要求多实例立即停止发放，P1 引入共享失效机制（需 Redis/配置中心或 MQ），不得声称 P0 已保证跨实例强一致停用。
- 规则不存在、停用、号段分配超时、格式/参数非法等返回稳定错误码（§7.6）；取号 API 不返回数据库内部异常文本。

### 4.2 取号与号段不变量

- 所有号码按 **租户 + 规则 + 周期** 独立递增；首批发号起始值为 1，最大值到 `10^seq_length - 1`；达到上限后分配成功但格式化溢出时返回 `COMMON_ID_FORMAT_OVERFLOW`（或分配前预校验周期容量，超限直接失败且不产生超长串）。建议在号段分配时检查 `(allocated_max + step_size) <= 10^seq_length - 1`，否则不分配新号段并报错；已预留但未发完的号段仍可发至上限。
- 号段分配语义：`common_id_segment` 一行代表某 `(tenant_id, rule_id, cycle_key)` 已分配到的最大序列值 `allocated_max`。分配一个步长 `step` 时，在数据库原子扩大 `allocated_max`（不存在则插入 `step`），得到本实例可用的闭区间 `[newMax - step + 1, newMax]`。数据库行是唯一协调点；不使用应用级锁/Redis 锁保证正确性。
- 每个实例按 `(tenantId, ruleId, cycleKey)` 维护当前号段游标与预取号段；当前号段剩余数量 ≤ `prefetch-threshold-percent` 时异步预取下一号段；若预取未完成而当前号段耗尽，取号线程在 `allocate-timeout-ms` 内同步等待；超时返回失败（不阻塞无限等待、不重发已发号码）。单次 `next` 失败后调用方可重试，重试可能得到新号码（原号未发出则跳过）；业务不得假定失败不消耗号码。
- 多实例安全性：每实例拿到互不重叠的号段；进程崩溃、重启、停用、缓存清理、分配重试都可能跳过号码；不保证全局连续。P0 不提供号码回收、重置、人工改号、同一业务键与号一一绑定（业务单据自己去重）。
- 批量 `batchNext(count)`：`1 ≤ count ≤ max-batch-size`（默认 1000）；批量内按连续序列返回（同一号段内连续，跨号段仍连续递增但可能之前有空缺），一次性预留并推进游标；不保证跨实例全局连续。建议业务对批量大小做上限校验，超限返回 `COMMON_ID_BATCH_LIMIT_EXCEEDED`。
- 幂等性：发号本质上是「取新值」操作，不承诺调用方按幂等键返回同一号码；业务模块若需「同一单据只取一次号」，应在业务侧持久化已取号码/唯一约束，或调用方按业务幂等处理。P0 不新增发号幂等表，避免高频取号写入放大。

### 4.3 文件对象状态与绑定

- 文件状态：
  - `INIT`：上传初始化后、对象尚未确认完成；有 `expire_at`，超时清理。
  - `AVAILABLE`：完成确认且校验通过；可绑定、可下载；无过期时间（按保留期/清理策略处理未绑定文件）。
  - `REJECTED`：完成确认校验失败（类型/大小/魔数不匹配、对象不存在等）；不可绑定/下载，等待清理对象后可按保留期删除元数据。
  - `DELETED`：软删除（未绑定保留期到期或上传人/管理员删除、清理任务标记）；不可新绑定/不可下载；`deleted_at`/`delete_reason` 记录；宽限期后物理删除对象，元数据按保留策略保留或清理（P0 保留墓碑记录，避免业务引用突然无法解释）。
- 上传初始化（`POST /files/uploads`）：接受 `originalName`、`sizeBytes`（声明）、`contentType`（声明）、可选 `sha256`；校验大小上限、扩展名白名单、字段长度；生成 `fileId`、随机对象 Key（如 `tenantId/yyyy/MM/dd/{fileId}-{random}`，仅服务端生成），插入 `INIT` 记录（`expire_at = now + init-expire`），返回预签名 PUT URL（TTL `upload-url-ttl`）与 `fileId`。预签名上传必须限定 `Content-Type`/大小签名条件（按 SDK 支持）；对象桶禁止公共写。`sha256` 仅作可选客户端声明，P0 不作为安全/去重依据。
- 完成确认（`POST /files/{fileId}/complete`）：仅 `INIT` 状态且未过期；服务端对对象执行 `HEAD` 校验存在性/实际大小/Content-Type；通过 Range GET 读取头部少量字节并用 Tika 类魔数识别校验「声明的扩展名/Content-Type 与内容一致」以及拒绝可执行/脚本/主动内容（如 html、svg、js、exe、dll、sh、php 等，具体拒绝清单按白名单之外的主动类型）；图片需校验可解码且像素不超过 `max-image-pixels`（可延后到异步校验，但 P0 在完成确认时同步执行）；通过后置 `AVAILABLE`、更新实际 `size_bytes`/`content_type`/`extension`、记录 `available_at`。失败态 `REJECTED` 并返回 `COMMON_FILE_CONTENT_MISMATCH` / `COMMON_FILE_TYPE_NOT_ALLOWED` / `COMMON_FILE_TOO_LARGE`，对象进入清理。重复调用已完成文件：状态 `AVAILABLE` 时幂等返回元数据（不重复校验）；`REJECTED`/`DELETED` 返回状态冲突。
- 绑定（`FileFacade.bind`）：仅 `AVAILABLE` 文件可绑定；`biz_type`/`biz_id` 非空、长度符合限制；唯一键 `(tenant_id, file_id, biz_type, biz_id, usage_type)` 防重复；绑定操作幂等（重复返回已存在绑定）；绑定由业务服务在确认业务已存在并有权关联后调用，common 不校验业务对象存在性（避免跨域同步依赖）。解绑（`unbind`/按业务解除）物理删除绑定行，但不得删除仍被其他绑定/公告引用的文件对象。
- 下载/预览（`FileFacade.presignedDownload` 或 REST 下载 URL）：仅 `AVAILABLE`；由调用方 BFF/业务服务完成业务访问授权后调用；返回短时预签名 GET URL 与 `expiresAt`；`disposition=attachment|inline` 仅影响响应头，不改变对象权限。P0 图片/PDF/TXT 浏览器原生预览；Office 在线预览 P1。预签名 URL 不落库、不写日志、不返回给未授权用户。
- 文件删除：上传人可删除自己 `INIT`/`AVAILABLE` 且无有效绑定的文件；管理员/运维可删除违规文件；存在有效绑定时拒绝（`COMMON_FILE_BOUND`）或要求先由业务解绑（业务删除单据时须调用 FileFacade 解绑或通过 Biz 清理约定解绑；P0 不做跨服务事务，提供 `listByBiz`、`unbind`、`unbindByBiz`，业务删除流程必须显式处理）。软删后 `DELETED`，对象在 `delete-grace` 后清理；`REJECTED` 对象可在较短宽限期后直接清理。软删不返还配额（P0 无配额）。
- 清理任务：按 `status` + `expire_at`/`deleted_at`/`create_time` 分批扫描：
  1. `INIT` 且 `expire_at <= now` → `DELETED`（reason `UPLOAD_EXPIRED`）→ 后续删除对象；
  2. `REJECTED` 且超过短宽限期（如 1 天，可配置）→ 删除对象后标记元数据可清理（P0 默认保留 30 天墓碑或按部署配置）；
  3. `AVAILABLE` 且无任何绑定且 `create_time < now - unbound-retention` → `DELETED`（reason `UNBOUND_EXPIRED`）；
  4. `DELETED` 且 `deleted_at < now - delete-grace` → 删除存储对象；成功后记录 `object_deleted_at`（可在元数据增加字段或标记 `delete_status`，见 DDL）；失败保持 `DELETED` 并记录重试，不重复标记成功；对象不存在（404）视为删除成功（幂等）。
- 若对象存储不可用，文件下载/上传初始化/完成返回 503 `COMMON_FILE_STORAGE_UNAVAILABLE`；cleanup 任务保持待处理并记录指标，不删除数据库记录以免丢失引用。

### 4.4 通知模板与渲染

- 模板头 `(template_code, channel)` 租户内唯一；`template_code` 格式 `^[A-Z][A-Z0-9_]{1,63}$`，不可变。`channel` P0 只允许 `IN_APP`（其他通道在 P1 启用后校验）；`category` 为稳定分类编码（如 `SYSTEM`、`APPROVAL`、`BUSINESS`、`SECURITY`），用于用户偏好与运营筛选，默认 `BUSINESS`；`SYSTEM`/`SECURITY` 为强制类别，用户不可关闭站内信。
- 模板版本：版本号从 1 递增、租户+模板内唯一；状态 `DRAFT` → `PUBLISHED`（发布后不可修改）→ `RETIRED`（被新版本替换或模板停用时退役）；P0 只允许存在一个 `PUBLISHED` 版本。发布新版本事务内：锁模板行 → 校验草稿 i18n 至少包含默认语言内容、变量 `variable_schema` 合法 → 旧 `PUBLISHED` 置 `RETIRED` → 新版本置 `PUBLISHED` 并写发布人/时间 → `template.active_version = version_no`；若模板为 `DRAFT` 同时置 `ENABLED`，若为 `DISABLED` 保持停用。发布失败的并发请求通过模板 `version` 乐观锁/唯一约束拒绝。发布后的版本不可编辑；需要修改则基于最新版本创建新草稿。
- 多语言：`common_notify_template_i18n` 的 `(version_id, locale)` 唯一；支持 `zh-CN`、`en-US`；发送时按请求 locale 精确匹配 → 同语言（`zh`/`en` 主语言）匹配 → 默认 `zh-CN` 回退；缺失译文不落一份复制内容到 DB，运行时回退并记录 `template_i18n_fallback` 指标；若默认语言也不存在发布应被拒绝，运行时仍按缺失配置返回 `COMMON_NOTIFY_TEMPLATE_NOT_ACTIVE`/`COMMON_NOTIFY_TEMPLATE_CONTENT_MISSING`。
- 渲染：P0 使用 FreeMarker（BOM 已有 `2.3.34`）并由 `TemplateRenderer` 封装：严格模式（未定义变量报错、不允许任意类/方法/对象访问、不启用对象包装器暴露 Java 类型、限制输出长度/模板大小、禁止模板内包含 `<#include>`/`<#import>`/脚本/任意方法调用）；上下文字段只来自 `variable_schema` 声明的白名单变量（字符串/数字/布尔/日期等简单值），P0 对 HTML 不直接拼接，站内信正文作为纯文本展示（前端用文本节点渲染，禁止 `v-html`），若未来通道输出 HTML 由通道适配器负责转义。模板变量缺失/类型不符/超长返回 `COMMON_NOTIFY_VARIABLE_INVALID`（400）；模板预览用示例值但同样执行严格校验与长度限制，不产生消息。
- 消息发送快照：`common_notify_message.subject/content` 保存本次渲染结果（受 `max-message-content-length` 限制），`template_code/template_version/locale` 留存溯源；之后模板变更/停用不影响已发送消息。发送必须使用模板 `status=ENABLED` 且 `active_version` 非空；停用/草稿模板返回 `COMMON_NOTIFY_TEMPLATE_NOT_ACTIVE`。
- P0 模板正文为纯文本，可包含换行；不需要 HTML 清洗。P1 若支持富文本模板，需走与公告相同的服务端白名单清洗。

### 4.5 站内信消息、投递与收件箱

- 发送入口只有 `NotificationFacade.send(SendNotificationCommand)`（REST 不开放任意 `send` 给普通用户；如需管理端测试发送另设受权限保护接口，P0 可不提供）。命令字段：`templateCode`、`channel`（P0 缺省/仅 `IN_APP`）、`recipientUserIds`（1–500 去重后非空）、`locale`（缺省 `zh-CN`）、`variables`（白名单变量映射）、`linkUrl`（可选，相对路径 `/...` 或允许的 https 白名单地址）、`priority`（`LOW/NORMAL/HIGH/URGENT`）、`bizType`/`bizId`（可选，仅审计/检索）、`dedupeKey`（可选，业务幂等键，≤128）、`scheduledAt`（可选，未来时间）、`expireAt`（可选，消息过期时间，必须晚于当前/发送时间）。`recipientUserIds` 只校验正整数/去重/上限，不校验用户在 IAM 是否存在/启用（common 不查 IAM；由调用方负责有效收件人）。
- 发送事务（ingress）：校验命令、模板启用与 active version、渲染模板、校验链接/长度 → 生成/复用 `(tenant_id, channel, dedupe_key, locale)` 消息：
  - 若幂等键已存在，直接返回已有消息 ID/状态（不重新渲染、不重复创建投递）；若已有消息与本次模板/业务字段不一致，返回已存在消息（记录告警日志，不覆盖）。
  - 否则创建 `common_notify_message`（`scheduled_at > now` → `SCHEDULED`，否则 `PENDING`；`expire_at` 必须为空或晚于 `max(now, scheduled_at)`，不满足直接拒绝）与每个实际收件人的 `common_notify_delivery`（`PENDING`）。收件人按当前偏好过滤：非强制分类且收件人关闭该类别的，不创建投递；强制类别忽略偏好。全部收件人被过滤时返回 `COMMON_NOTIFY_RECIPIENTS_EMPTY`，不创建消息/投递。实际投递数以 `common_notify_delivery` 行聚合计算，不落冗余 `total_count` 列。偏好关闭后再开启不补发历史消息。事务内若立即发送（非定时）通过 `EventPublisher.publish` 写 `common.notify.message.dispatch.v1` Outbox 事件，事务提交后由框架中继异步触发；定时消息不写分发事件，由定时扫描选出后 CAS 置 `PENDING` 并发布。
  - 事务产物：message + 每个实际收件人的 delivery（+ Outbox 事件）同事务提交；业务调用方不被等待收件箱写入。
- 异步分发（`NotificationDispatchService` / Outbox 订阅）：事件处理按消息 ID 幂等；加载消息及 `PENDING` 投递；对 `IN_APP`：逐条将 delivery 从 `PENDING` CAS 置 `SENDING`（`attempt_count + 1`）→ `INSERT ... ON DUPLICATE KEY`/唯一键幂等写 `common_notify_inbox`（`message_id, recipient_user_id`）→ delivery 置 `SENT`（`sent_at`）。若收件人已归档/删除旧消息不影响新消息；重复事件不产生重复收件箱。全部投递 `SENT` → message `SENT`；部分成功部分失败 → `PARTIAL`；全部失败 → `FAILED`（终态由后续重试再更新）；消息过期/撤回无（站内信 P0 不支持撤回；过期后不展示）。
- 投递状态：`PENDING`（待投递）、`SENDING`（处理中，需超时回收，避免故障卡死）、`SENT`（成功）、`RETRY_WAIT`（可重试失败，等待退避）、`FAILED`（不可重试失败）、`DEAD`（超过最大重试次数/死信）、`CANCELLED`（消息过期或取消）。P0 `IN_APP` 正常情况下一次成功；数据库异常等按事件框架重试与本地重试策略处理，超过 `max-retry-attempts` 转 `DEAD` 并产生运维告警；`POST /api/v1/common/notify/deliveries/{id}/retry` 仅允许运维对 `FAILED`/`DEAD` 重置为 `PENDING` 并重新发布分发事件，受权限保护；`IN_APP` 重试不改变收件箱已有记录（唯一键幂等）。
- 收件箱读取：所有「我的」接口从安全上下文取 `userId` 与 `tenantId`，查询 `common_notify_inbox JOIN common_notify_message`；过滤 `inbox.deleted_at IS NULL` 且消息未过期（`expire_at IS NULL OR expire_at > now`）；归档项（`archived_at` 非空）不出现在默认收件箱列表和未读统计中，P0 提供归档/取消归档基础接口但不提供查看归档列表的筛选（P1 页面再补）；`deleted_at` 为用户移除，不在任何列表显示。消息状态只展示 `SENT/PARTIAL` 下已入箱消息（以 inbox 行存在为准，因此 `PARTIAL` 下只展示成功入箱的收件人）。已读：单条已读与全部已读均幂等，已读时间只首次写入（`read_at IS NULL` 才更新）；全部已读只更新当前过滤范围内未读，不跨越租户/用户。未读数 = `inbox` 未删除、未归档、`read_at IS NULL`、消息未过期、消息状态有效；与公告未读数相加返回汇总。
- 通知偏好：`GET /my/preferences` 返回已知分类（从当前租户模板/系统默认分类汇总）+ 默认值；`PUT /my/preferences` 逐项 upsert `common_notify_preference`；只能改本人；强制类别（`SYSTEM`/`SECURITY`）关闭请求返回 `COMMON_NOTIFY_PREFERENCE_IMMUTABLE`；偏好只影响未来新建投递，不回溯已投递/已发消息。没有记录 = 默认开启。

### 4.6 公告状态、受众与已读

- 公告主档状态：`DRAFT`（草稿，可编辑）→ `PUBLISHED`（立即发布成功）或 `SCHEDULED`（定时发布待执行）；`SCHEDULED` → `PUBLISHED`（到期发布由调度器执行）或 `WITHDRAWN`（取消定时/未发布撤回）；`PUBLISHED` → `WITHDRAWN` 或 `EXPIRED`（到期）。`WITHDRAWN`/`EXPIRED` 终态。P0 不支持删除已发布公告、不支持发布后编辑正文/受众/附件；需要修改时撤回后新建公告（新 `announcement_code`），避免已读语义混乱。草稿可重复修改覆盖；`announcement_code` 租户内唯一且创建后不可变。
- 字段：`category`（默认 `NOTICE`，分类可配置为 `NOTICE/POLICY/SYSTEM/...` 稳定编码）、`priority`（`LOW/NORMAL/HIGH/URGENT`）、`pinned`（置顶 0/1）、`publish_at`（计划/实际生效起点，必填；保存草稿时未来时间表示计划时间）、`expire_at`（可空，必须晚于 `publish_at`）、`published_at`（实际发布时刻）、`withdrawn_at`。`publish` 接口语义：若 `publish_at <= now`（或未传）则立即 `PUBLISHED`（`publish_at/published_at = now`）；若 `publish_at > now` 则 `SCHEDULED`。P0 不允许把已过期时间设置为新发布。
- 受众：`audience_type=ALL` 表示当前租户所有登录用户可见（不逐用户写 target）；`audience_type=USER` 表示仅 `common_notify_announcement_target` 中的 `user_id` 可见；P0 API 接收 `targetUserIds`（1–? 上限按配置/分批；建议单公告 ≤ 10000 显式用户，超出用 P1 组织受众/异步）去重。受众语义由 BFF 负责解释「组织/角色 → 用户 ID」；common 只存结果快照。`ALL` 时不允许同时存 target；`USER` 时发布前至少 1 个 target。用户只能看到自己匹配的公告。租户隔离由框架保证。
- 可见窗口：公告对用户可见当且仅当 `status=PUBLISHED` 且 `publish_at <= now` 且（`expire_at IS NULL OR expire_at > now`）且（`audience_type=ALL` 或存在 target(user_id)）；`EXPIRED` 或超过 `expire_at` 不可见；`WITHDRAWN` 不可见。定时发布任务用 CAS 将 `SCHEDULED` 且 `publish_at <= now` 更新为 `PUBLISHED`；过期任务将 `PUBLISHED` 且 `expire_at <= now` 更新为 `EXPIRED`。即使调度器延迟，查询条件也按当前时间实时过滤，避免用户看到过期/未到点公告；`published_at` 是实际调度执行时间，`publish_at` 是计划生效时间。
- 多语言：公告至少维护默认 `zh-CN` 标题（≤200）/正文；`en-US` 可选；门户按请求 Locale 精确匹配 → 语言回退 → `zh-CN`；缺少译文显示回退并记录指标。正文为富文本：保存/发布前服务端用白名单清洗器移除 `<script>`、`<style>`、`<iframe>`、表单、事件属性、`javascript:`/`data:` 等危险内容，仅保留基本排版标签与安全属性（白名单实现使用明确维护的清洗库，依赖需补入 BOM 并评审）；超长/仅含危险内容导致空正文拒绝（`COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID`）；前端展示时仍不得以未清洗 HTML 直接渲染。标题为纯文本。
- 附件：`common_notify_announcement_file` 关联 `AVAILABLE` 文件对象（最多 `max-announcement-attachments` 个）；保存草稿时由 BFF/管理端先上传文件并传 `fileIds`，common 校验文件存在/状态可用/未删除且属于当前租户，写入关联并在 `file_binding` 绑定 `biz_type=ANNOUNCEMENT, biz_id=announcementId, usage_type=ANNOUNCEMENT`；草稿修改移除的附件解除该业务绑定（但不物理删除文件对象，按 file 生命周期处理）；发布后附件冻结。门户详情按可见性校验后通过 FileFacade 获取短时下载 URL；附件分享/水印等 P1。
- 已读：`POST /my/announcements/{id}/read` 幂等 upsert `common_notify_announcement_read`（唯一 `(announcement_id, user_id)`），只能对当前可见公告标记；已撤回/过期/不可见统一返回 404 `COMMON_NOTIFY_ANNOUNCEMENT_NOT_VISIBLE`，避免枚举；重复标记返回原已读时间。已读记录在撤回/过期后保留用于统计/审计，但公告不可见。
- 公告未读数：`ALL`：当前租户可见已发布公告数 − 当前用户已读记录数（已读只能针对可见公告写入，撤回/过期记录不计入当前已删/过期可见集合中已读但公告不再展示的部分需通过 EXIST/子查询按同一可见条件统计，避免把已撤回公告的已读算入减项导致负数）；`USER`：当前用户 target 中可见公告数 − 对其中已读的数量。列表按 `pinned DESC, priority DESC(按枚举顺序), publish_at DESC, id DESC` 稳定排序；游标分页（`publishAt` + `id` 或发布排序键）避免深分页；P0 目录保持简单顺序。已读统计接口 `GET /notify/announcements/{id}/stats` 返回 `readCount`；`audience_type=USER` 返回 `targetCount`、`readCount`、`readRate`；`ALL` 时 `targetCount/readRate` 为 null（无租户用户总数来源，不乱用 IAM 数据）。

### 4.7 时间、保留期与清理

- 所有时间戳统一 UTC `DATETIME(3)` 存储；响应以 ISO-8601 UTC（如 `2026-12-29T05:00:00Z`）；编号日期段按业务时区 `Asia/Shanghai` 计算；公告/消息的时间窗口以 UTC 当前时刻比较；前端按用户时区展示（前端职责）。
- 站内信保留期：消息/收件箱/投递记录默认保留 `retention-days`（180 天，可配置）；定时任务分批清理超过保留期且（已读/已归档/已移除或已过期）的记录。P0 不物理删除仍在保留期内的未读消息；归档/删除只影响用户可见性。清理顺序按 FK 依赖顺序：先清理投递/收件箱等子表，再清理消息主表（或按消息级联）；P0 若未启用清理任务，仅保留数据不物理清理。任务行为与批大小见 §6.7。
- 公告保留期：P1 增加；P0 撤回/过期记录保留，不做物理删除；已读记录保留。
- 文件对象：保留与清理见 §4.3；对象清理在 DB 事务外调用存储删除（先标记再删除，失败可重试），避免长事务持锁。暂不物理删除 `common_file_object` 元数据（P0 保留墓碑；若后续需要清理由专项设计）。
- 定时任务均需幂等与多实例安全：使用 CAS/乐观锁/唯一约束声明任务归属，不依赖「单实例假设」；任务失败只记录指标并等待下次扫描，不阻塞业务请求。

## 5 数据模型与存储设计

### 5.1 数据库与字段约定

- 目标 MySQL 8.4，InnoDB，`utf8mb4` / `utf8mb4_0900_ai_ci`；时间统一 `DATETIME(3)` UTC；布尔用 `TINYINT` 0/1；枚举用 `VARCHAR` + `CHECK` 约束并在应用层校验（跨库兼容时 `CHECK` 仍需应用层保证）；`JSON` 仅用于 `variable_schema`、通道配置 `config_json` 等无强查询需求的半结构化数据。
- 主键全部 `BIGINT AUTO_INCREMENT id`；所有租户业务表带 `tenant_id BIGINT NOT NULL`，并建 `UNIQUE (tenant_id, id)` 作为同 Schema 复合外键目标；租户行过滤由 `framework-data` 租户拦截器按上下文注入，禁止 SQL 中手工信任客户端 `tenantId`。不建平台级无租户业务表（`common_notify_channel_config` 也按租户存储；无记录=默认值）。
- 同 Schema 内业务表可使用外键（`(tenant_id, xxx_id)` 复合外键，`ON DELETE RESTRICT ON UPDATE RESTRICT`）保证引用完整性；跨服务实体（`user_id`、`biz_id` 等）不建外键、不联表。外键与 CHECK 约束命名 `fk_common_*` / `chk_common_*` 以避免跨模块重名。
- 审计列：管理型配置表（规则、模板头/版本、公告）含 `creator_id`/`creator_name`、`updater_id`/`updater_name`、`create_time`、`update_time`、`version`；系统运行时表按需使用最小字段（如 inbox 不含创建人；delivery 无操作人；segment 只记分配水位与更新时间）。`creator_id=0`/`updater_id=0`、`name='SYSTEM'` 表示系统任务/定时任务写入，避免将系统动作伪装成人工操作。操作日志仍由 `@OperationLog` 写 IAM。
- 软删除/状态：文件、公告、模板等业务对象用明确状态表达，不提供任意物理删除；`file_binding` 解绑为物理删除关联行；`inbox` 用户移除是软删除时间戳字段。Flyway 迁移只追加，不改历史脚本；种子/默认数据用迁移或首次使用时默认，不插租户数据到全局脚本（`channel_config` 默认不写行，缺省视为 IN_APP 启用）。

### 5.2 表清单与关系

| 序号 | 表名 | 子域 | 用途 | 关键唯一性/关系 |
| --- | --- | --- | --- | --- |
| 1 | `common_id_rule` | id | 编号规则 | `(tenant_id, rule_code)` 唯一；`(tenant_id, id)` |
| 2 | `common_id_segment` | id | 规则某周期号段分配水位 | `(tenant_id, rule_id, cycle_key)` 唯一；FK 到规则 |
| 3 | `common_file_object` | file | 对象元数据与状态 | `(tenant_id, object_key)` 唯一；`(tenant_id, id)` |
| 4 | `common_file_binding` | file | 文件与业务绑定 | `(tenant_id, file_id, biz_type, biz_id, usage_type)` 唯一；FK 到文件 |
| 5 | `common_notify_template` | notify | 模板头 | `(tenant_id, template_code, channel)` 唯一；`(tenant_id, id)` |
| 6 | `common_notify_template_version` | notify | 模板版本与变量 schema | `(tenant_id, template_id, version_no)` 唯一；FK 到模板 |
| 7 | `common_notify_template_i18n` | notify | 版本的多语言标题/正文 | `(tenant_id, version_id, locale)` 唯一；FK 到版本 |
| 8 | `common_notify_channel_config` | notify | 租户通道开关与非敏感配置 | `(tenant_id, channel)` 唯一 |
| 9 | `common_notify_message` | notify | 已渲染站内信消息快照 | `(tenant_id, channel, dedupe_key, locale)` 唯一（`dedupe_key` 可空）；`(tenant_id, id)` |
| 10 | `common_notify_inbox` | notify | 用户站内信收件箱 | `(tenant_id, message_id, recipient_user_id)` 唯一；FK 到消息 |
| 11 | `common_notify_delivery` | notify | 消息按收件人/通道投递状态 | `(tenant_id, message_id, recipient_user_id, channel)` 唯一；FK 到消息 |
| 12 | `common_notify_preference` | notify | 用户分类级站内信偏好 | `(tenant_id, user_id, category)` 唯一 |
| 13 | `common_notify_announcement` | notify | 公告主档/状态/受众/时间窗 | `(tenant_id, announcement_code)` 唯一；`(tenant_id, id)` |
| 14 | `common_notify_announcement_i18n` | notify | 公告多语言内容 | `(tenant_id, announcement_id, locale)` 唯一；FK 到公告 |
| 15 | `common_notify_announcement_target` | notify | 公告显式用户受众 | `(tenant_id, announcement_id, user_id)` 唯一；FK 到公告 |
| 16 | `common_notify_announcement_file` | notify | 公告附件关联 | `(tenant_id, announcement_id, file_id)` 唯一；FK 到公告/文件 |
| 17 | `common_notify_announcement_read` | notify | 公告用户已读事实 | `(tenant_id, announcement_id, user_id)` 唯一；FK 到公告 |
| — | `outbox_*` / `inbox_*`（框架定义） | 事件 | Outbox/Inbox、投递与重试 | 由 `framework-event` 管理，common 仅注册模块/迁移，不重定义 |

表族命名说明：为避免「id 子域」与 SQL 保留字冲突，表前缀统一使用 `common_id_*`、`common_file_*`、`common_notify_*`；`snail_erp_common` Schema 内不混入 IAM/HRM 表。

### 5.3 common P0 完整 DDL（MySQL 8.4）

以下 DDL 为设计基线，编码时落为 `snail-erp-common-starter/src/main/resources/db/migration/snail_erp_common/V1__create_common_tables.sql`；Outbox/Inbox 表由 `V2__init_common_outbox.sql` 按 `framework-event` 标准结构创建（不在此重复定义）。脚本需在真实 MySQL 8.4 空库执行验证。

```sql
-- ============================================================
-- snail-erp-common P0 业务表（MySQL 8.4 / InnoDB）
-- Schema: snail_erp_common
-- 约定：时间 DATETIME(3) UTC；所有业务表带 tenant_id；同 Schema 复合外键带 tenant_id
-- 跨服务实体（user_id/biz_id）只做逻辑引用，不建跨 Schema 外键
-- ============================================================

-- 1. 编号规则
CREATE TABLE common_id_rule (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    rule_code VARCHAR(64) NOT NULL COMMENT '规则编码，租户内唯一，创建后不可变',
    name VARCHAR(128) NOT NULL COMMENT '规则展示名称',
    biz_type VARCHAR(64) NOT NULL COMMENT '业务类型稳定编码，仅分类/展示，不参与自动路由',
    prefix VARCHAR(32) NOT NULL DEFAULT '' COMMENT '编号前缀，字符集 [A-Za-z0-9_-]，创建后不可变',
    suffix VARCHAR(32) NOT NULL DEFAULT '' COMMENT '编号后缀，字符集 [A-Za-z0-9_-]，创建后不可变',
    date_pattern VARCHAR(32) NOT NULL DEFAULT '' COMMENT '日期段模板，白名单 yyyy/yy/MM/dd 与 -/_，创建后不可变',
    seq_length INT NOT NULL COMMENT '流水位数 1-20，创建后不可变',
    reset_cycle VARCHAR(16) NOT NULL DEFAULT 'NONE' COMMENT '重置周期：NONE/DAY/MONTH/YEAR，创建后不可变',
    step_size INT NOT NULL DEFAULT 100 COMMENT '号段步长 1-10000，修改只影响后续号段',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID，系统任务为 0',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID，系统任务为 0',
    updater_name VARCHAR(64) NOT NULL COMMENT '最后更新人姓名快照',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_id_rule_code (tenant_id, rule_code),
    UNIQUE KEY uk_common_id_rule_tenant (tenant_id, id),
    KEY idx_common_id_rule_status (tenant_id, status),
    CONSTRAINT chk_common_id_rule_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_common_id_rule_reset CHECK (reset_cycle IN ('NONE', 'DAY', 'MONTH', 'YEAR')),
    CONSTRAINT chk_common_id_rule_seq CHECK (seq_length BETWEEN 1 AND 20),
    CONSTRAINT chk_common_id_rule_step CHECK (step_size BETWEEN 1 AND 10000),
    CONSTRAINT chk_common_id_rule_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 编号规则';

-- 2. 编号号段水位
CREATE TABLE common_id_segment (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    rule_id BIGINT NOT NULL COMMENT '编号规则 ID',
    cycle_key VARCHAR(16) NOT NULL DEFAULT '' COMMENT '周期键：NONE 为空；DAY=yyyyMMdd；MONTH=yyyyMM；YEAR=yyyy',
    allocated_max BIGINT NOT NULL COMMENT '该规则该周期已分配到的最大序列值（号段上界）',
    step_size INT NOT NULL COMMENT '本次/最近一次号段步长（审计用）',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后分配时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_id_segment_cycle (tenant_id, rule_id, cycle_key),
    CONSTRAINT fk_common_id_segment_rule FOREIGN KEY (tenant_id, rule_id)
        REFERENCES common_id_rule (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_common_id_segment_max CHECK (allocated_max >= 0),
    CONSTRAINT chk_common_id_segment_step CHECK (step_size BETWEEN 1 AND 10000),
    CONSTRAINT chk_common_id_segment_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 编号号段分配水位';

-- 3. 文件对象元数据
CREATE TABLE common_file_object (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID/对象 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    storage_provider VARCHAR(32) NOT NULL DEFAULT 'S3' COMMENT '存储适配类型，P0 仅 S3',
    storage_bucket VARCHAR(128) NOT NULL COMMENT '对象所在桶',
    object_key VARCHAR(512) NOT NULL COMMENT '对象 Key，服务端随机生成，不信任客户端',
    original_name VARCHAR(255) NOT NULL COMMENT '原始文件名（展示用，需前端转义）',
    extension VARCHAR(32) NOT NULL DEFAULT '' COMMENT '规范化小写扩展名（不含点）',
    content_type VARCHAR(128) NOT NULL COMMENT '声明的 Media Type，完成确认后更新为校验后的类型',
    size_bytes BIGINT NOT NULL DEFAULT 0 COMMENT '声明/实际大小（字节）',
    sha256 CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '可选客户端声明 SHA-256，P0 不作为安全/去重依据',
    status VARCHAR(16) NOT NULL DEFAULT 'INIT' COMMENT '状态：INIT/AVAILABLE/REJECTED/DELETED',
    uploader_id BIGINT NOT NULL COMMENT '上传人 ID（逻辑引用 IAM，不建外键）',
    expire_at DATETIME(3) NULL COMMENT 'INIT 清理截止时间；AVAILABLE 为 NULL',
    available_at DATETIME(3) NULL COMMENT '完成确认时间 UTC',
    deleted_at DATETIME(3) NULL COMMENT '软删除时间 UTC',
    delete_reason VARCHAR(32) NULL COMMENT '删除原因：UPLOAD_EXPIRED/UNBOUND_EXPIRED/USER_DELETE/ADMIN_DELETE/VERIFY_FAILED',
    object_deleted_at DATETIME(3) NULL COMMENT '存储对象物理删除成功时间 UTC',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_file_object_key (tenant_id, object_key),
    UNIQUE KEY uk_common_file_tenant (tenant_id, id),
    KEY idx_common_file_cleanup (tenant_id, status, expire_at),
    KEY idx_common_file_soft_deleted (tenant_id, status, deleted_at),
    KEY idx_common_file_uploader (tenant_id, uploader_id, create_time),
    CONSTRAINT chk_common_file_status CHECK (status IN ('INIT', 'AVAILABLE', 'REJECTED', 'DELETED')),
    CONSTRAINT chk_common_file_size CHECK (size_bytes >= 0),
    CONSTRAINT chk_common_file_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 文件对象元数据';

-- 4. 文件业务绑定
CREATE TABLE common_file_binding (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    file_id BIGINT NOT NULL COMMENT '文件对象 ID',
    biz_type VARCHAR(64) NOT NULL COMMENT '业务类型稳定编码，如 SALES_ORDER/ANNOUNCEMENT',
    biz_id VARCHAR(64) NOT NULL COMMENT '业务对象 ID 字符串（逻辑引用，不建外键）',
    usage_type VARCHAR(32) NOT NULL DEFAULT 'ATTACHMENT' COMMENT '用途：ATTACHMENT/IMAGE/PRINT/ANNOUNCEMENT 等',
    created_by BIGINT NOT NULL COMMENT '绑定操作人 ID，系统任务为 0',
    create_time DATETIME(3) NOT NULL COMMENT '绑定时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_file_binding_unique (tenant_id, file_id, biz_type, biz_id, usage_type),
    KEY idx_common_file_binding_biz (tenant_id, biz_type, biz_id, create_time),
    KEY idx_common_file_binding_file (tenant_id, file_id),
    CONSTRAINT fk_common_file_binding_file FOREIGN KEY (tenant_id, file_id)
        REFERENCES common_file_object (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 文件与业务对象绑定';

-- 5. 通知模板头
CREATE TABLE common_notify_template (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    template_code VARCHAR(64) NOT NULL COMMENT '模板编码，租户内按通道唯一，创建后不可变',
    channel VARCHAR(16) NOT NULL DEFAULT 'IN_APP' COMMENT '通道：P0 仅 IN_APP',
    category VARCHAR(32) NOT NULL DEFAULT 'BUSINESS' COMMENT '通知分类：SYSTEM/SECURITY/BUSINESS/APPROVAL 等稳定编码',
    name VARCHAR(128) NOT NULL COMMENT '模板展示名',
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT '状态：DRAFT/DISABLED/ENABLED',
    active_version INT NULL COMMENT '当前启用版本号；无发布版本为 NULL',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    updater_name VARCHAR(64) NOT NULL COMMENT '最后更新人姓名快照',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_template_code (tenant_id, template_code, channel),
    UNIQUE KEY uk_common_notify_template_tenant (tenant_id, id),
    KEY idx_common_notify_template_status (tenant_id, status, channel),
    CONSTRAINT chk_common_notify_template_status CHECK (status IN ('DRAFT', 'DISABLED', 'ENABLED')),
    CONSTRAINT chk_common_notify_template_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 通知模板头';

-- 6. 通知模板版本
CREATE TABLE common_notify_template_version (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    template_id BIGINT NOT NULL COMMENT '模板头 ID',
    version_no INT NOT NULL COMMENT '版本号，从 1 递增',
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT '状态：DRAFT/PUBLISHED/RETIRED',
    variable_schema JSON NULL COMMENT '变量 schema（JSON），声明允许的变量名/类型/必填/最大长度',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    updater_name VARCHAR(64) NOT NULL COMMENT '最后更新人姓名快照',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    published_by_id BIGINT NULL COMMENT '发布人 ID',
    published_by_name VARCHAR(64) NULL COMMENT '发布人姓名快照',
    published_at DATETIME(3) NULL COMMENT '发布时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_template_version (tenant_id, template_id, version_no),
    UNIQUE KEY uk_common_notify_template_version_tenant (tenant_id, id),
    KEY idx_common_notify_template_version_status (tenant_id, template_id, status),
    CONSTRAINT fk_common_notify_template_version_template FOREIGN KEY (tenant_id, template_id)
        REFERENCES common_notify_template (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_common_notify_template_version_no CHECK (version_no >= 1),
    CONSTRAINT chk_common_notify_template_version_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'RETIRED')),
    CONSTRAINT chk_common_notify_template_version_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 通知模板版本';

-- 7. 通知模板版本多语言内容
CREATE TABLE common_notify_template_i18n (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    version_id BIGINT NOT NULL COMMENT '模板版本 ID',
    locale VARCHAR(16) NOT NULL COMMENT 'BCP 47 语言标签，如 zh-CN/en-US',
    subject VARCHAR(200) NOT NULL COMMENT '标题模板（纯文本，支持变量，发送时渲染）',
    content MEDIUMTEXT NOT NULL COMMENT '正文模板（纯文本，支持变量，FreeMarker 严格模式渲染）',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_template_i18n (tenant_id, version_id, locale),
    CONSTRAINT fk_common_notify_template_i18n_version FOREIGN KEY (tenant_id, version_id)
        REFERENCES common_notify_template_version (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 通知模板多语言内容';

-- 8. 通知通道配置
CREATE TABLE common_notify_channel_config (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    channel VARCHAR(16) NOT NULL COMMENT '通道编码：IN_APP/EMAIL/SMS/WECOM 等',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用：0/1；无记录默认 IN_APP 启用',
    config_json JSON NULL COMMENT '非敏感配置；禁止保存密钥/令牌/密码',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_channel_config (tenant_id, channel),
    CONSTRAINT chk_common_notify_channel_enabled CHECK (enabled IN (0, 1)),
    CONSTRAINT chk_common_notify_channel_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 通知通道配置';

-- 9. 通知消息快照
CREATE TABLE common_notify_message (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    template_code VARCHAR(64) NOT NULL COMMENT '模板编码快照',
    template_version INT NULL COMMENT '模板版本号快照',
    channel VARCHAR(16) NOT NULL DEFAULT 'IN_APP' COMMENT '通道，P0 仅 IN_APP',
    category VARCHAR(32) NOT NULL COMMENT '通知分类快照，用于偏好/筛选',
    locale VARCHAR(16) NOT NULL COMMENT '渲染语言',
    subject VARCHAR(200) NOT NULL COMMENT '渲染后的标题快照',
    content MEDIUMTEXT NOT NULL COMMENT '渲染后的正文快照（纯文本）',
    link_url VARCHAR(512) NULL COMMENT '站内跳转链接，经允许列表校验',
    priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL' COMMENT '优先级：LOW/NORMAL/HIGH/URGENT',
    biz_type VARCHAR(64) NULL COMMENT '业务类型（逻辑引用）',
    biz_id VARCHAR(64) NULL COMMENT '业务对象 ID（逻辑引用）',
    dedupe_key VARCHAR(128) NULL COMMENT '发送幂等键（同一租户+通道+语言唯一）',
    scheduled_at DATETIME(3) NULL COMMENT '计划发送时间 UTC；空/过去表示立即',
    expire_at DATETIME(3) NULL COMMENT '消息过期时间 UTC；空表示不过期',
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT '状态：SCHEDULED/PENDING/SENT/PARTIAL/FAILED/CANCELLED',
    creator_id BIGINT NOT NULL COMMENT '发起人 ID，系统任务为 0',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_message_tenant (tenant_id, id),
    UNIQUE KEY uk_common_notify_message_dedupe (tenant_id, channel, dedupe_key, locale),
    KEY idx_common_notify_message_due (tenant_id, status, scheduled_at),
    KEY idx_common_notify_message_biz (tenant_id, biz_type, biz_id),
    CONSTRAINT chk_common_notify_message_status CHECK (status IN ('SCHEDULED', 'PENDING', 'SENT', 'PARTIAL', 'FAILED', 'CANCELLED')),
    CONSTRAINT chk_common_notify_message_priority CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
    CONSTRAINT chk_common_notify_message_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 通知消息快照';

-- 10. 用户站内信收件箱
CREATE TABLE common_notify_inbox (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    message_id BIGINT NOT NULL COMMENT '通知消息 ID',
    recipient_user_id BIGINT NOT NULL COMMENT '收件用户 ID（逻辑引用 IAM，不建外键）',
    read_at DATETIME(3) NULL COMMENT '首次已读时间 UTC',
    archived_at DATETIME(3) NULL COMMENT '归档时间 UTC；归档后默认列表不展示',
    deleted_at DATETIME(3) NULL COMMENT '用户移除时间 UTC；软删除',
    create_time DATETIME(3) NOT NULL COMMENT '入箱时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_inbox_message_user (tenant_id, message_id, recipient_user_id),
    KEY idx_common_notify_inbox_user (tenant_id, recipient_user_id, deleted_at, archived_at, create_time),
    KEY idx_common_notify_inbox_unread (tenant_id, recipient_user_id, deleted_at, read_at),
    CONSTRAINT fk_common_notify_inbox_message FOREIGN KEY (tenant_id, message_id)
        REFERENCES common_notify_message (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 用户站内信收件箱';

-- 11. 通知投递记录
CREATE TABLE common_notify_delivery (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    message_id BIGINT NOT NULL COMMENT '通知消息 ID',
    recipient_user_id BIGINT NOT NULL COMMENT '收件用户 ID（逻辑引用）',
    channel VARCHAR(16) NOT NULL COMMENT '投递通道',
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING/SENDING/SENT/RETRY_WAIT/FAILED/DEAD/CANCELLED',
    attempt_count INT NOT NULL DEFAULT 0 COMMENT '已尝试次数',
    next_retry_at DATETIME(3) NULL COMMENT '下次重试时间 UTC',
    last_error VARCHAR(512) NULL COMMENT '最近一次失败摘要（脱敏、截断，不含正文/凭据）',
    sent_at DATETIME(3) NULL COMMENT '成功送达时间 UTC',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_delivery_unique (tenant_id, message_id, recipient_user_id, channel),
    KEY idx_common_notify_delivery_due (tenant_id, status, next_retry_at),
    KEY idx_common_notify_delivery_message (tenant_id, message_id, status),
    CONSTRAINT fk_common_notify_delivery_message FOREIGN KEY (tenant_id, message_id)
        REFERENCES common_notify_message (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_common_notify_delivery_status CHECK (status IN ('PENDING', 'SENDING', 'SENT', 'RETRY_WAIT', 'FAILED', 'DEAD', 'CANCELLED')),
    CONSTRAINT chk_common_notify_delivery_attempt CHECK (attempt_count >= 0),
    CONSTRAINT chk_common_notify_delivery_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 通知投递记录';

-- 12. 用户通知偏好
CREATE TABLE common_notify_preference (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    user_id BIGINT NOT NULL COMMENT '用户 ID（逻辑引用 IAM，不建外键）',
    category VARCHAR(32) NOT NULL COMMENT '通知分类稳定编码',
    in_app_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否接收站内信：0/1；无记录默认 1',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_preference_user (tenant_id, user_id, category),
    CONSTRAINT chk_common_notify_preference_enabled CHECK (in_app_enabled IN (0, 1)),
    CONSTRAINT chk_common_notify_preference_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 用户通知分类偏好';

-- 13. 公告主档
CREATE TABLE common_notify_announcement (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    announcement_code VARCHAR(64) NOT NULL COMMENT '公告编码，租户内唯一，创建后不可变',
    category VARCHAR(32) NOT NULL DEFAULT 'NOTICE' COMMENT '公告分类稳定编码',
    priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL' COMMENT '优先级：LOW/NORMAL/HIGH/URGENT',
    pinned TINYINT NOT NULL DEFAULT 0 COMMENT '是否置顶：0/1',
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT '状态：DRAFT/SCHEDULED/PUBLISHED/WITHDRAWN/EXPIRED',
    audience_type VARCHAR(16) NOT NULL DEFAULT 'ALL' COMMENT '受众类型：ALL=全租户，USER=显式用户列表',
    publish_at DATETIME(3) NULL COMMENT '计划/实际生效时间 UTC；SCHEDULED/PUBLISHED 时必填',
    expire_at DATETIME(3) NULL COMMENT '过期时间 UTC；空表示不过期',
    published_at DATETIME(3) NULL COMMENT '实际发布时刻 UTC',
    withdrawn_at DATETIME(3) NULL COMMENT '撤回时间 UTC',
    publisher_id BIGINT NULL COMMENT '发布人 ID',
    publisher_name VARCHAR(64) NULL COMMENT '发布人姓名快照',
    withdrawer_id BIGINT NULL COMMENT '撤回人 ID',
    withdrawer_name VARCHAR(64) NULL COMMENT '撤回人姓名快照',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    updater_name VARCHAR(64) NOT NULL COMMENT '最后更新人姓名快照',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_announcement_code (tenant_id, announcement_code),
    UNIQUE KEY uk_common_notify_announcement_tenant (tenant_id, id),
    KEY idx_common_notify_announcement_due (tenant_id, status, publish_at),
    KEY idx_common_notify_announcement_expire (tenant_id, status, expire_at),
    KEY idx_common_notify_announcement_feed (tenant_id, status, publish_at, expire_at),
    CONSTRAINT chk_common_notify_announcement_status CHECK (status IN ('DRAFT', 'SCHEDULED', 'PUBLISHED', 'WITHDRAWN', 'EXPIRED')),
    CONSTRAINT chk_common_notify_announcement_audience CHECK (audience_type IN ('ALL', 'USER')),
    CONSTRAINT chk_common_notify_announcement_priority CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
    CONSTRAINT chk_common_notify_announcement_pinned CHECK (pinned IN (0, 1)),
    CONSTRAINT chk_common_notify_announcement_window CHECK (expire_at IS NULL OR publish_at IS NULL OR expire_at > publish_at),
    CONSTRAINT chk_common_notify_announcement_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 公告主档';

-- 14. 公告多语言内容
CREATE TABLE common_notify_announcement_i18n (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    announcement_id BIGINT NOT NULL COMMENT '公告 ID',
    locale VARCHAR(16) NOT NULL COMMENT '语言标签，如 zh-CN/en-US',
    title VARCHAR(200) NOT NULL COMMENT '纯文本标题',
    content MEDIUMTEXT NOT NULL COMMENT '服务端白名单清洗后的富文本正文',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_announcement_i18n (tenant_id, announcement_id, locale),
    CONSTRAINT fk_common_notify_announcement_i18n FOREIGN KEY (tenant_id, announcement_id)
        REFERENCES common_notify_announcement (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 公告多语言内容';

-- 15. 公告显式用户受众
CREATE TABLE common_notify_announcement_target (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    announcement_id BIGINT NOT NULL COMMENT '公告 ID',
    user_id BIGINT NOT NULL COMMENT '目标用户 ID（逻辑引用 IAM）',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_announcement_target (tenant_id, announcement_id, user_id),
    KEY idx_common_notify_announcement_target_user (tenant_id, user_id, announcement_id),
    CONSTRAINT fk_common_notify_announcement_target FOREIGN KEY (tenant_id, announcement_id)
        REFERENCES common_notify_announcement (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 公告显式用户受众';

-- 16. 公告附件
CREATE TABLE common_notify_announcement_file (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    announcement_id BIGINT NOT NULL COMMENT '公告 ID',
    file_id BIGINT NOT NULL COMMENT '文件对象 ID',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序号，小值靠前',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_announcement_file (tenant_id, announcement_id, file_id),
    KEY idx_common_notify_announcement_file_sort (tenant_id, announcement_id, sort_order),
    KEY idx_common_notify_announcement_file_file (tenant_id, file_id),
    CONSTRAINT fk_common_notify_announcement_file_ann FOREIGN KEY (tenant_id, announcement_id)
        REFERENCES common_notify_announcement (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_common_notify_announcement_file_file FOREIGN KEY (tenant_id, file_id)
        REFERENCES common_file_object (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_common_notify_announcement_file_sort CHECK (sort_order >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 公告附件关联';

-- 17. 公告已读
CREATE TABLE common_notify_announcement_read (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    announcement_id BIGINT NOT NULL COMMENT '公告 ID',
    user_id BIGINT NOT NULL COMMENT '已读用户 ID（逻辑引用 IAM）',
    read_at DATETIME(3) NOT NULL COMMENT '首次已读时间 UTC',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_announcement_read (tenant_id, announcement_id, user_id),
    KEY idx_common_notify_announcement_read_user (tenant_id, user_id, announcement_id),
    CONSTRAINT fk_common_notify_announcement_read FOREIGN KEY (tenant_id, announcement_id)
        REFERENCES common_notify_announcement (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 公告用户已读';
```

### 5.4 索引与查询模式

| 查询 | 主要索引 | 说明 |
| --- | --- | --- |
| 取号/号段分配 | `uk_common_id_segment_cycle(tenant_id, rule_id, cycle_key)` | 按唯一键原子更新 `allocated_max`；不存在时插入；每分钟/每日切换产生新 `cycle_key` 行，旧行保留供审计/水位查询 |
| 规则管理分页 | `uk_common_id_rule_code`、`idx_common_id_rule_status` | 按租户 + 状态筛选；规则编码唯一冲突用于幂等创建 |
| 当前用户收件箱 | `idx_common_notify_inbox_user(tenant_id, recipient_user_id, deleted_at, archived_at, create_time)` | 过滤本人未删除未归档后按 `create_time` 倒序/游标分页；配合 `UNIQUE (tenant_id, message_id, recipient_user_id)` 防重复入箱 |
| 未读数 | `idx_common_notify_inbox_unread(tenant_id, recipient_user_id, deleted_at, read_at)` + 关联 message 有效期 | 低基数字段等值/IS NULL 后计数；避免对正文大字段做索引；P0 不做缓存 |
| 公告列表（当前用户） | `idx_common_notify_announcement_feed(tenant_id, status, publish_at, expire_at)` + `idx_common_notify_announcement_target_user` | `ALL` 直接按租户/状态/时间窗过滤；`USER` 与 target 存在性匹配；已读用 `idx_common_notify_announcement_read_user` |
| 公告已读统计 | `UNIQUE(tenant_id, announcement_id, user_id)` / `idx..._read_user` | 按公告计数；`USER` 受众目标数按 target 行数；`ALL` 不提供分母 |
| 定时发送/公告发布/过期 | `idx_common_notify_message_due(tenant_id, status, scheduled_at)`、`idx...announcement_due`、`idx...announcement_expire` | 调度扫描范围小、按状态+时间范围；CAS 更新防多实例重复执行 |
| 文件清理 | `idx_common_file_cleanup(tenant_id, status, expire_at)`、`idx...soft_deleted(tenant_id, status, deleted_at)` | 分批按状态+时间取待处理；删除对象在事务外执行 |
| 业务附件列表 | `idx_common_file_binding_biz(tenant_id, biz_type, biz_id, create_time)` | 业务保存后查附件；`biz_id` 为字符串以兼容不同业务主键形态；业务查询接口需 BFF 先做业务权限校验 |

### 5.5 数据库无法单独保证、必须由服务层保证的不变量

1. **编号规则格式字段不可变**：DDL 无法表达「创建后不可更新」，由 `NumberRuleApplicationService.update` 只允许修改 `name`、`step_size`，其他字段全部忽略/拒绝；状态迁移经独立接口。
2. **编号号段上限/溢出**：`allocated_max + step_size` 不得超过 `10^seq_length - 1`，在分配号段事务内先校验规则/当前水位再更新；数据库 `CHECK` 只能校验非负/步长范围。周期键由服务按业务时区正确计算，数据库无法跨字段验证日期格式。
3. **同规则同周期不重号**：由号段表的唯一键 + 原子增加保证「号段不重叠」；实例内游标推进由并发原语/单飞控制保证同一实例不重发同值。数据库不记录每个已发号码，不能靠唯一索引检查单号重复。
4. **文件状态机与绑定前置条件**：上传确认只能 `INIT` → `AVAILABLE/REJECTED`；绑定只能针对 `AVAILABLE` 文件；删除前校验无有效绑定；校验由服务层在事务中带锁/条件更新完成，`CHECK` 无法表达状态迁移。
5. **对象存储与 DB 一致性**：对象存在性/大小/类型由完成后校验保证；`INIT` 元数据可能对应未上传对象；`DELETED` 后对象删除可能延迟；服务必须容忍对象不存在、删除幂等并设计补偿清理。
6. **模板只有一个 PUBLISHED / active_version 指向存在版本**：唯一索引无法表达「同模板仅一个 PUBLISHED」的部分索引；发布事务锁模板行 + 校验旧版本状态 + 应用层不变量；`active_version` 的引用完整性由服务层校验（不建 `active_version` 外键，避免循环引用与历史版本退役问题）。
7. **公告发布后内容/受众冻结、受众类型与 target 一致性**：`ALL` 不应存在 target、`USER` 发布时至少一个 target、发布后禁止修改 i18n/target/file；由 `AnnouncementApplicationService` 在事务中校验；数据库 CHECK 不跨表。
8. **消息/投递/收件箱状态聚合与幂等**：消息 `SENT/PARTIAL/FAILED` 由投递状态聚合更新；`inbox` 唯一键只保证收件箱不重复，无法保证「投递状态与收件箱一致」，需幂等消费者事务保证；消息不可在终态回到进行态（重试只对未过期/失败投递，且 P0 限制）。
9. **用户偏好强制类别不可关闭**：强制分类清单在应用配置/枚举中维护，DDL 不枚举所有分类；服务层拒绝。
10. **租户隔离**：依赖框架租户拦截器 + 上下文 scope；任何 SQL 不得绕过租户条件或接受请求体 `tenantId` 覆盖；跨租户外键均带 `tenant_id` 复合约束提高数据库层防护。

### 5.6 事务、并发与幂等控制

| 场景 | 事务边界 | 并发/幂等做法 |
| --- | --- | --- |
| 创建/修改/启停规则 | 单库本地事务 | `(tenant_id, rule_code)` 唯一键防重复创建；修改用 `version` 乐观锁/`WHERE version=?`；启停只更新状态；停用与取号本地缓冲清理之间通过状态校验/失效策略处理（见 §4.1） |
| 号段分配 | 每个分配请求一次本地短事务（必要时独立事务模板，避免套在业务大事务中长时间占用） | 先 `UPDATE common_id_segment SET allocated_max = allocated_max + ?, step_size = ?, version = version + 1, update_time = ? WHERE tenant_id=? AND rule_id=? AND cycle_key=? AND allocated_max + ? <= ?`；影响 0 行再尝试 `INSERT ... ON DUPLICATE KEY UPDATE`（或先插入后更新），按唯一键冲突重试；校验规则处于 ENABLED；返回新水位后计算号段区间；不在应用层持有 DB 锁跨网络等待 |
| 取号（内存） | 无 DB 事务（正常命中内存）；耗尽/预取才触发号段分配小事务 | 每规则每周期一个 `SegmentBuffer`（当前游标 `AtomicLong` + 下一号段引用 + 预取中标志），同一实例通过 CAS/锁保证游标不重发；`next` 不写业务/发号明细；异常/超时返回错误，绝不回退游标 |
| 上传初始化/完成/删除 | 每次状态变更一个本地事务 | 状态条件更新 `WHERE id=? AND tenant_id=? AND status='INIT'` 影响 1 行才继续；重复 complete 对 AVAILABLE 幂等返回；删除前在事务内先锁文件对象行再检查有效绑定数为 0，才置 DELETED；对象存储调用尽量在 DB 事务外，先落状态再调用删除，失败可重试 |
| 文件绑定/解绑 | 默认加入调用方业务事务（`REQUIRED`）；清理任务独立短事务 | `bind` 先 `SELECT ... FOR UPDATE` 锁 `common_file_object` 行并确认 AVAILABLE，再插入绑定（唯一键幂等）；清理任务以相同锁顺序锁定文件行并重新检查有效绑定数为 0 后才置 DELETED，二者串行化，避免绑定与清理竞态；解绑物理删除绑定行，不影响对象，未绑定文件到期清理 |
| 创建通知模板/草稿版本/发布 | 模板头写一个事务；发布版本一个事务（锁模板行） | 模板编码唯一键；版本号 `MAX+1` 通过锁模板行串行化，避免并发重复版本；发布用条件更新旧 PUBLISHED→RETIRED + 新版本目标状态；若并发发布失败返回冲突，调用方重试/刷新 |
| 发送通知（同步入口） | 消息 + deliveries + Outbox 事件同一本地事务 | `dedupe_key` 唯一键保证重复发送返回已有消息（捕获唯一冲突后查询返回，不重复写 deliveries）；收件人偏好在事务内按当前值过滤；幂等键为空不去重（调用方需自行保证业务幂等） |
| 异步分发（收件箱写入） | 每个消息/投递处理在本地事务；Outbox 中继按框架语义 | 事件至少一次；投递条件更新 `PENDING→SENDING`（或 `RETRY_WAIT` 到期→`SENDING`）才写收件箱；`inbox` 唯一键 `INSERT IGNORE`/幂等 upsert；成功后投递 `SENDING→SENT`，最后按投递聚合更新消息状态；崩溃卡在 `SENDING` 的记录由回收任务超时置回 `PENDING`（`attempt_count` 不回退，超限转 `DEAD`） |
| 定时消息/公告发布/过期任务 | 每个批次一个短事务按行 CAS | 多实例通过 `UPDATE ... WHERE status='SCHEDULED' AND publish_at<=?` 等条件更新 + 乐观锁避免重复执行；发布事件与状态更新同事务；调度失败记录日志/指标，下一次扫描重试；查询侧始终按当前时间/状态过滤，调度延迟不造成错误展示 |
| 已读/归档/删除/偏好 | 单用户单条或批量本地事务 | 已读 `UPDATE inbox SET read_at=COALESCE(read_at, ?) ... WHERE id=? AND recipient_user_id=?` 幂等；全部已读带 `recipient_user_id/tenant` 条件；偏好 upsert 唯一键；公告已读 `INSERT ... ON DUPLICATE KEY UPDATE announcement_id=announcement_id`（保留原 `read_at`）；所有「我的」操作强制绑定当前用户 |

### 5.7 Flyway 迁移与发布

- 迁移脚本位于 `snail-erp-common-starter/src/main/resources/db/migration/snail_erp_common/`，由 `framework-data` 统一注册执行；`V1__create_common_tables.sql` 为 §5.3 的 17 张表；`V2__init_common_outbox.sql` 按 `framework-event` 标准 DDL 初始化 Outbox/Inbox 所需表与索引（表名/字段以框架详细设计为准，实现时不得手写与框架不一致的版本）。后续变更一律追加 `V3+`，禁止修改已发布脚本。
- 发布顺序：先执行迁移（应用启动自动或独立迁移任务均可）→ 启动应用 → 健康检查/预热（可选）→ 开放流量。由于 P0 为新模块首次建表，无历史数据迁移；若未来加字段/索引，需评估大表 DDL 的在线变更策略。
- 回滚：Flyway 不做自动回滚；发布失败回退应用版本时，数据库结构向后兼容是原则（新增表不影响旧模块）；如必须回退脚本，应提供经验证的手工回滚 SQL 并在发布单记录，不可直接删列/删表导致数据不可恢复。
- 迁移测试：空库执行 V1+V2 成功、重复执行幂等（Flyway）、约束/外键/CHECK 生效验证；真实 MySQL 8.4 Testcontainers 分组待具备环境后执行；当前设计不把 H2 通过等同于 MySQL 验收。

## 6 关键用例与实现时序

### 6.1 业务取号 `next`

1. 调用方（业务应用/本地 Facade）传入 `ruleCode`；租户与用户从安全/任务上下文取，不信任请求体租户。
2. `IdFacadeImpl` 查规则本地状态缓存（TTL ≤ 5s，缺失加载 DB；停用则拒绝）并计算当前业务日期/`cycleKey`。
3. 取 `SegmentBuffer`（按 tenant+ruleId+cycleKey）：有足够余量且未耗尽 → CAS 取当前游标值 → 渲染 `prefix + date + zeroPad(seq,length) + suffix` → 返回。
4. 余量 ≤ 预取阈值 → 触发异步预取下一号段（原子设置 `prefetching`，失败记录指标并按退避重试，不阻塞当前发号）；当前号段耗尽时等待预取完成或同步分配下一号段（超时 `allocate-timeout-ms`）。
5. 分配号段：开启短本地事务 → 校验规则存在且 ENABLED（`rule` state/DB）→ 计算最大允许值 → 原子更新/插入 `common_id_segment` 得到 `newMax` → 提交 → 新号段 `[newMax - step + 1, newMax]` 加入缓冲；若与当前号段同一周期则顺序递增，不重叠。
6. 取到序号后立即渲染；若格式化溢出返回错误（该序号可能已跳过，不回收）；如配置的 `step_size` 在分配前被改为更小/更大，使用**分配时读取的最新步长**，结果以数据库返回水位为准。
7. 返回 `IssuedNumber{ruleCode, number, cycleKey, sequence}`（序列仅审计/不保证对外承诺）；错误按 §7.6 映射，不返回内部堆栈。

```mermaid
sequenceDiagram
    participant BIZ as 业务服务
    participant ID as IdFacade / SegmentBuffer
    participant DB as MySQL common_id_segment
    BIZ->>ID: next(ruleCode)
    ID->>ID: 本地规则状态 + cycleKey + 当前号段CAS取号
    alt 当前号段耗尽且预取未完成
        ID->>DB: UPDATE allocated_max = allocated_max + step ... (短事务)
        alt 行不存在
            ID->>DB: INSERT ... ON DUPLICATE KEY UPDATE ...
        end
        DB-->>ID: newMax
        ID->>ID: 下一号段 [newMax-step+1, newMax]
    end
    ID-->>BIZ: number
    Note over ID,DB: 进程崩溃/预取失败可跳号，但不重号
```

### 6.2 规则创建、修改、启停与预览

- 创建（管理员）：权限校验 `common:id-rule:write` → 校验编码/格式正则/长度/周期/步长 → 插 `common_id_rule`（捕获唯一冲突返回冲突错误）→ `@OperationLog(module="common", action="id-rule:create", targetType="NumberRule", targetSpEL="#result.id")` 由切面记录结果（targetSpEL 以实际实现参数/返回为准）→ 返回规则详情。
- 修改：仅允许 `name`、`step_size`，必须携带 `version` 做乐观锁；`rule_code`、格式字段不在更新 DTO 内，服务端显式拒绝传入这些字段并返回 400（或既有错误响应），不得静默忽略。修改 `step_size` 只影响后续号段分配；已预取缓冲继续使用。
- 启停：`POST /rules/{id}/enable|disable`；停用后阻止新分配，本实例清理/冻结该规则缓冲并让正在等待分配的调用返回 `COMMON_ID_RULE_DISABLED`；多实例失效窗口见 §4.1。重复启用/停用幂等。
- 预览：权限 `common:id-rule:read`；读规则 + 当前周期 `allocated_max`（无则 0）；按规则格式生成 `count` 个候选（`allocated_max+1..+count`），仅渲染不更新 DB；同时校验容量；返回提示「预览不占用号段，实际取号可能因并发不同」。

### 6.3 文件上传与完成确认

```mermaid
sequenceDiagram
    participant C as 前端/BFF
    participant F as FileApplicationService
    participant S3 as S3 兼容对象存储
    participant DB as common_file_object
    C->>F: POST /files/uploads (name,size,type)
    F->>DB: 校验大小/扩展名，插入 INIT + expire_at
    F->>S3: 生成预签名 PUT (TTL 15m，服务端随机 Key)
    F-->>C: fileId + uploadUrl + expiresAt
    C->>S3: PUT 文件（直传）
    C->>F: POST /files/{fileId}/complete
    F->>DB: 条件加载 INIT (tenant/fileId)
    F->>S3: HEAD + Range GET 头部做大小/类型/魔数/图片校验
    alt 校验通过
        F->>DB: 置 AVAILABLE，写 actual size/type/available_at
        F-->>C: 文件元数据
    else 校验失败
        F->>DB: 置 REJECTED
        F-->>C: 415/422/413 稳定错误码
        F->>S3: 后续清理任务删除对象
    end
```

### 6.4 文件绑定、下载与清理

- 绑定：业务服务保存业务数据成功后调用 `FileFacade.bind(FileBindCommand{fileId, bizType, bizId, usageType})`（租户从安全上下文取）；common 先在当前事务内锁定 `common_file_object` 行并校验状态为 AVAILABLE，再写 `common_file_binding`（唯一键幂等）→ 同一锁顺序与清理任务串行化；若文件已 DELETED/REJECTED 返回冲突，业务需提示重新上传。若业务保存失败，已上传文件成为未绑定文件，由 `unbound-retention` 后清理；业务也可立即调用删除接口/任务补偿（业务侧无分布式事务，需在方案中明确）。
- 下载：BFF/业务完成业务权限校验 → 调 `FileFacade.presignedDownload(fileId, disposition)` → common 校验文件 AVAILABLE、租户一致 → 调 S3 SDK 生成短时 GET URL → 返回 URL/过期时间；前端直接跳转/下载，不在 common 反代大文件。
- 清理：调度任务按 `cleanup-batch-size` 取候选文件 ID → 逐个短事务内 `SELECT ... FOR UPDATE` 锁定文件对象行，按 §4.3 规则重新确认状态/过期时间且无任何有效绑定后，条件更新为 `DELETED`（或读取已 DELETED 且超过宽限期的记录）并取得对象 Key → 事务提交 → 事务外调 S3 `DeleteObject`（不存在视为成功）→ 成功后更新 `object_deleted_at`；失败记录指标与下次重试。对象存储错误不影响正常业务；多实例通过文件行锁、状态条件更新与对象删除幂等避免重复处理。

### 6.5 模板发布与消息发送、分发

```mermaid
sequenceDiagram
    participant BIZ as 业务服务
    participant N as NotificationApplicationService
    participant DB as common 通知表
    participant OUT as Outbox/本地中继
    participant D as NotificationDispatchService
    BIZ->>N: NotificationFacade.send(command)
    N->>DB: 校验模板/渲染/链接/收件人；按 dedupe 查重
    alt 新消息
        N->>DB: INSERT message(SCHEDULED/PENDING) + deliveries + outbox(dispatch)
        DB-->>N: commit
        N-->>BIZ: messageId(s)/status
    else 已存在幂等键
        N-->>BIZ: 已有 messageId/status
    end
    OUT-->>D: 投递 common.notify.message.dispatch.v1
    D->>DB: 加载 PENDING 投递，CAS PENDING->SENDING
    D->>DB: INSERT IGNORE inbox(message_id, recipient_user_id)
    D->>DB: delivery -> SENT, 聚合 message 状态
```

- 模板预览：管理端传草稿版本内容或版本号 + 样本变量 + locale → `TemplateRenderer` 严格渲染 → 返回标题/正文与长度；不创建消息/投递。
- 发送校验顺序：命令字段/收件人上限 → 模板头/active version/模板启用 → locale 模板回退 → 变量校验与渲染 → 链接允许列表 → 收件人偏好过滤（至少一个实际收件人，否则返回 `COMMON_NOTIFY_RECIPIENTS_EMPTY`（400））→ 幂等键查重 → 创建。若全部收件人因偏好关闭，不创建消息/投递，返回 `COMMON_NOTIFY_RECIPIENTS_EMPTY`（400），避免“假成功”。
- 定时消息：创建 `SCHEDULED` 消息 + deliveries；定时扫描任务按 `scheduled_at <= now AND status=SCHEDULED` 取批，CAS 置 `PENDING` 并发布分发事件；若已过 `expire_at` 则置 `CANCELLED` 并投递 `CANCELLED`。
- 已读/未读：`POST /my/notifications/{id}/read` 条件更新本人的 inbox 行；`POST /my/notifications/read-all` 只更新当前用户未读；`POST /my/notifications/{id}/archive`/`DELETE` 只操作本人的行（`deleted_at` 软删）；`GET /my/unread-summary` 两条计数查询 + 公告未读汇总。重复操作幂等，不跨用户。

### 6.6 公告发布、定时、撤回与已读

- 草稿创建/编辑：管理端 `POST /notify/announcements`（编码、分类、优先级、置顶、受众与 targetUserIds、计划 publishAt/expireAt、多语言标题/正文、fileIds）→ 校验/清洗正文、时间窗、受众非空（USER）、附件可用且存在 → 保存主档/i18n/target/附件关联及文件绑定；状态 DRAFT。更新只允许 DRAFT/SCHEDULED，且不改变状态：DRAFT 保持 DRAFT，即使 publishAt ≤ now 也不自动发布，必须显式调用 publish；SCHEDULED 保持 SCHEDULED，若 publishAt 被改为当前或过去，下一次调度扫描即发布。发布后禁止编辑。
- 发布：`POST /notify/announcements/{id}/publish` → 锁公告行 → 仅 DRAFT/SCHEDULED 可发布；校验/冻结内容/受众/附件；从 DRAFT/SCHEDULED 转为 SCHEDULED 或 PUBLISHED 时记录 `publisher_id/publisher_name` 为本次发起操作人。若 `publish_at` 为未来则置 SCHEDULED（published_at 置空，等调度器发布）；若 `publish_at <= now` 立即置 PUBLISHED、`published_at=now`、`publish_at=now`。调度器将 SCHEDULED 转 PUBLISHED 时只写 `published_at=now`，不改 publisher 字段；只有系统自动创建且无操作人的公告才写 `publisher_id=0, publisher_name='SYSTEM'`。发布后禁止编辑 i18n/target/file/内容。
- 定时发布任务：每分钟（配置 `announcement-scan-interval`）扫描 `status=SCHEDULED AND publish_at<=now`，CAS 更新 `status=PUBLISHED, published_at=now WHERE id=? AND status='SCHEDULED'`；失败/多实例只有一个成功；过期任务 `status=PUBLISHED AND expire_at<=now` → `EXPIRED`；查询侧始终按时间窗过滤，调度延迟不会展示过期/未到点公告。
- 撤回：`POST /notify/announcements/{id}/withdraw`；仅 SCHEDULED/PUBLISHED 可撤回；CAS 置 WITHDRAWN + withdrawn_at；撤回后用户列表/详情/未读不可见；已读记录保留；重复撤回幂等/状态冲突。
- 已读：门户列表只返回当前用户可见公告；详情校验可见性后再查 i18n（locale 回退）；`POST /my/announcements/{id}/read` 先校验可见性再幂等插入已读；统计接口按公告统计已读数与（USER）目标数/已读率。

### 6.7 定时任务与故障恢复清单

| 任务 | 触发 | 幂等/多实例 | 失败处理 |
| --- | --- | --- | --- |
| 定时消息置 PENDING + 发布事件 | `dispatch-scan-interval` | CAS `SCHEDULED→PENDING`；过期则 CANCELLED | 记录指标；下次扫描重试；查询不依赖事件即时到达 |
| 通知分发消费 | Outbox 本地中继/事件订阅 | 事件至少一次；投递 CAS + inbox 唯一键 | 框架事件重试/死信；投递超时回收 `SENDING→PENDING`；超上限 `DEAD` |
| 失败投递重试 | 调度/事件重试 | `RETRY_WAIT→SENDING` 条件更新；退避时间 | 超过 `max-retry-attempts` 转 `DEAD`，告警；人工重试接口 |
| 公告定时发布 | 公告调度 | CAS `SCHEDULED→PUBLISHED` | 下次扫描重试；查询按时间过滤 |
| 公告过期 | 公告调度 | CAS `PUBLISHED→EXPIRED` | 同上；查询按时间过滤 |
| 文件清理 | 清理调度 | 按状态+时间分批，文件状态条件更新，对象删除幂等 | 存储失败记录并下轮重试；不删 DB 元数据避免失联 |
| 旧消息/收件箱保留期清理 | 清理调度（P0 可延后启用） | 分批按保留期，先依赖后主表；幂等 | 记录失败指标，不阻塞业务 |

任务方法应放在 `infrastructure.job`，通过 `@Transactional` 控制单批事务大小；不得在事务中调用外部对象存储/HTTP（文件删除、未来外部通道调用在事务外/提交后执行）。P0 本地调度在多实例部署时允许并发扫描，靠 CAS/条件更新保证正确性；若部署统一使用 XXL-Job，则用其分片/防重能力替代本地调度，业务逻辑不变。

## 7 接口设计

### 7.1 约定

- 基础路径 `/api/v1/common`；响应统一 `ApiResponse<T>`，分页使用 `PageResult<T>` + `PageQuery`（大列表如当前用户收件箱/公告可用游标分页）；时间 ISO-8601 UTC；错误统一 HTTP 状态 + 稳定错误码 + 本地化消息（`Accept-Language`，`zh-CN`/`en-US`）。
- 所有接口从框架安全上下文获取租户与用户；不接收/不信任客户端 `tenantId`；需要跨租户的系统任务只能由受控内部服务以明确上下文调用，不暴露管理端跨租户接口。
- 管理端接口用 `@RequiresPermission("...")` 声明权限码（由 IAM 权限注册中心登记）；当前用户接口属于 authenticated-self，要求已认证，不要求额外权限码。`@OperationLog` 只标注在指定管理/文件写接口（见 §7.7），敏感字段通过 `mask` 脱敏、参数按框架规则截断。
- 修改类接口使用 `PUT/POST` 幂等设计；创建/发布/绑定等使用唯一键/状态条件保证重复调用安全；错误返回不包含堆栈、SQL、对象存储内部签名/凭据。内部 Facade 只供同 JVM 或后续远程适配使用，不直接作为公开 HTTP 路径暴露。
- 分页/排序：管理端列表支持 `page`/`size`（上限按框架分页约束）；当前用户消息/公告使用 `cursor` + `size`（默认 20，最大 100）避免深分页；排序键在响应中返回不透明游标，客户端不得拼接 SQL 排序字段。

### 7.2 权限码清单

| 权限码 | 适用接口 | 说明 |
| --- | --- | --- |
| `common:id-rule:read` | 规则列表/详情/预览/水位查询 | 管理端编号规则查看与预览 |
| `common:id-rule:write` | 规则创建/修改/启停 | 管理端编号规则配置（审计） |
| `common:file:upload` | 文件上传初始化/完成 | 已认证用户上传文件（业务可再叠加自己的上传权限；公共上传需登录） |
| `common:file:read` | 文件元数据/下载 URL/业务附件查询 | 读取文件；实际业务访问权仍由 BFF/业务校验后调用 |
| `common:file:delete` | 文件软删除 | 本人文件或管理员删除；无绑定时允许；审计 |
| `common:notify-template:read` | 模板列表/详情/版本/预览 | 管理端模板查看与预览 |
| `common:notify-template:write` | 模板头/草稿版本创建与修改、启停 | 模板维护（审计） |
| `common:notify-template:publish` | 版本发布 | 发布模板版本（高影响操作，审计） |
| `common:announcement:read` | 管理端公告列表/详情/统计 | 管理端查看草稿/定时/已发布公告与统计 |
| `common:announcement:write` | 公告草稿创建/修改 | 公告内容维护（审计） |
| `common:announcement:publish` | 公告发布/定时发布 | 公告发布（审计） |
| `common:announcement:withdraw` | 公告撤回 | 公告撤回（审计） |
| `common:notify-delivery:read` | 投递记录查询 | 运维/管理员查看投递状态 |
| `common:notify-delivery:retry` | 投递重试 | 运维/管理员重试失败投递（审计） |
| 无（authenticated-self） | `/my/**` 收件箱、已读、公告阅读、偏好 | 仅当前登录用户本人；由安全上下文取 userId，不接受路径/参数指定他人 userId |

> 权限码登记到 IAM 权限码注册中心（与 IAM 详细设计 §7.2 的 `iam_permission` 初始化/启动校验机制一致，由实现阶段在 IAM/装配中登记）；新增/变更权限码需同步 IAM 权限目录与消息资源，不在 common 内自建权限表。管理端为配置操作授权，门户用户的自服务不依赖管理员角色。

### 7.3 编号接口

**管理端 REST（前缀 `/api/v1/common/id`）**

| 方法 | 路径 | 权限 | 请求/说明 | 响应 |
| --- | --- | --- | --- | --- |
| POST | `/rules` | `common:id-rule:write` | `CreateNumberRuleRequest{ruleCode,name,bizType,prefix,suffix,datePattern,seqLength,resetCycle,stepSize}`；校验格式与唯一性 | `NumberRuleDto{id,ruleCode,name,bizType,prefix,suffix,datePattern,seqLength,resetCycle,stepSize,status,version,createTime,updateTime}` |
| GET | `/rules` | `common:id-rule:read` | 查询参数 `ruleCode`（精确匹配）、`status`、`bizType`、分页 | `PageResult<NumberRuleDto>` |
| GET | `/rules/{id}` | `common:id-rule:read` | 规则详情 | `NumberRuleDto` |
| PUT | `/rules/{id}` | `common:id-rule:write` | `UpdateNumberRuleRequest{name,stepSize,version}`；仅允许名称/步长；携带 version 乐观锁 | `NumberRuleDto` |
| POST | `/rules/{id}/enable` | `common:id-rule:write` | 启用规则；幂等 | `NumberRuleDto` |
| POST | `/rules/{id}/disable` | `common:id-rule:write` | 停用规则；阻止新号段分配；幂等 | `NumberRuleDto` |
| POST | `/rules/{id}/preview` | `common:id-rule:read` | `PreviewNumberRequest{count=1}`（1–10）；不消耗号段 | `PreviewNumberResponse{samples:[{sequence,number}],note}` |
| GET | `/rules/{id}/segments` | `common:id-rule:read` | 查询 `cycleKey`（可选，默认当前周期）已分配水位 | `SegmentUsageDto{cycleKey,allocatedMax,stepSize,updatedAt}`（仅 DB 已分配水位，非各实例内存余量） |

**内部 Facade（`snail-erp-common-api`）**

```java
public interface IdFacade {
    IssuedNumber next(String ruleCode);
    List<IssuedNumber> batchNext(String ruleCode, int count);
}
```

- `IssuedNumber` 为 API record：`ruleCode`、`number`、`cycleKey`、`sequence`（Long）；`count` 1..`max-batch-size`，越界抛/返回 `COMMON_ID_BATCH_LIMIT_EXCEEDED` 对应业务异常（Facade 异常类型在 api 中声明，由框架异常体系/业务错误码映射）。
- Facade 不提供 `tenantId` 参数；租户取自当前上下文（`TenantContext`/安全上下文），系统任务必须显式建立系统身份/租户作用域，禁止通过参数越权跨租户取号。
- REST 不提供对外发号；业务模块只能通过 Facade 取号（同进程/远程适配同一契约）。批量返回按调用顺序的号码列表，失败时整个批次不保证部分成功语义：若内部已预留但格式化异常，调用方按失败处理并可重试获取新号（可能跳号）。

### 7.4 文件接口

**REST（前缀 `/api/v1/common/files`）**

| 方法 | 路径 | 权限 | 请求/说明 | 响应 |
| --- | --- | --- | --- | --- |
| POST | `/uploads` | `common:file:upload` | `InitUploadRequest{originalName,sizeBytes,contentType,sha256?}`；校验大小/扩展名白名单；插入 INIT 元数据，生成预签名 PUT | `InitUploadResponse{fileId,uploadUrl,expiresAt,originalName}` |
| POST | `/{fileId}/complete` | `common:file:upload` | 完成确认（无请求体或 `CompleteUploadRequest{sha256?}` 可选）；服务端 HEAD + 魔数/图片校验；重复完成 AVAILABLE 幂等 | `FileObjectDto{fileId,originalName,extension,contentType,sizeBytes,status,availableAt,uploaderId,createTime}` |
| GET | `/{fileId}` | `common:file:read` | 读取元数据；仅返回本人上传或管理员/有权限的调用方；业务附件元数据通常经 BFF 业务授权后查（见下） | `FileObjectDto` |
| GET | `/{fileId}/download-url` | `common:file:read` | 查询参数 `disposition=inline\|attachment`；仅 AVAILABLE；返回短时 GET URL | `PresignedDownloadResponse{fileId,url,expiresAt,disposition}` |
| DELETE | `/{fileId}` | `common:file:delete` | 软删除：本人文件或管理员；存在有效绑定返回冲突；已 DELETED 幂等返回 | `FileObjectDto` |
| GET | `/` | `common:file:read` | 查询参数 `bizType`、`bizId`、`usageType`（可选）；返回业务绑定文件列表；**BFF/调用方必须先校验业务访问权**，common 仅按租户+条件查询 | `List<FileBindingDto{fileId,originalName,extension,contentType,sizeBytes,usageType,status,boundAt}>` |

**内部 Facade**

```java
public interface FileFacade {
    List<FileBindingDto> listByBiz(String bizType, String bizId);
    void bind(FileBindCommand command);        // fileId, bizType, bizId, usageType
    void unbind(FileUnbindCommand command);    // fileId, bizType, bizId, usageType 四元组精确解除
    void unbindByBiz(String bizType, String bizId); // 解除某业务对象全部附件绑定（业务对象删除时调用）
    PresignedDownload presignedDownload(Long fileId, DownloadDisposition disposition);
}
```

- `FileBindCommand` 含 `fileId`、`bizType`、`bizId`、`usageType`；`FileUnbindCommand` 为同一四元组，精确解除一条绑定（重复解除幂等）；`unbindByBiz` 解除某业务对象下全部绑定，供业务单据删除时调用。`PresignedDownload` 含 `url`、`expiresAt`、`disposition`（URL 不写日志、不缓存）。
- 业务模块不得直接拼对象存储 URL；业务库只存 `fileId`；删除业务单据时由业务模块调用 `FileFacade.unbind`/`unbindByBiz` 解除绑定（或按业务约定在事务后处理），否则文件会作为未绑定文件在 `unbound-retention` 后清理（不是立即删除，给补偿留窗口）。
- 上传初始化和完成的前端/网关请求体大小与上传直传配置需协调：预签名 PUT 走对象存储域名，不经过 BFF 大文件转发（若部署网络限制，P1/部署方案可改用服务端代理上传，表结构与 API 语义保持、实现适配替换，但需评估内存/超时）。

### 7.5 通知与公告接口

**管理端模板（前缀 `/api/v1/common/notify/templates`）**

| 方法 | 路径 | 权限 | 请求/说明 | 响应 |
| --- | --- | --- | --- | --- |
| GET | `/` | `common:notify-template:read` | 查询 `templateCode`、`channel`、`category`、`status`、分页 | `PageResult<NotifyTemplateDto>` |
| POST | `/` | `common:notify-template:write` | `CreateTemplateRequest{templateCode,channel,category,name}`；P0 channel=IN_APP；初始 DRAFT、activeVersion 为空 | `NotifyTemplateDto` |
| GET | `/{id}` | `common:notify-template:read` | 模板详情（含版本列表摘要） | `NotifyTemplateDetailDto` |
| PUT | `/{id}` | `common:notify-template:write` | `UpdateTemplateRequest{name,version}`；仅改名称/乐观锁；编码/通道/分类不可改（分类需兼容偏好，P0 不允许运行中变更） | `NotifyTemplateDto` |
| POST | `/{id}/enable` | `common:notify-template:write` | 启用（要求 activeVersion 非空且存在 PUBLISHED 版本） | `NotifyTemplateDto` |
| POST | `/{id}/disable` | `common:notify-template:write` | 停用（不影响已发消息） | `NotifyTemplateDto` |
| POST | `/{id}/versions` | `common:notify-template:write` | `CreateTemplateVersionRequest{variableSchema, contents:[{locale,subject,content}]}`；生成新草稿版本（versionNo = 当前最大 + 1） | `TemplateVersionDto` |
| PUT | `/{id}/versions/{versionNo}` | `common:notify-template:write` | 修改 DRAFT 版本内容/schema；PUBLISHED/RETIRED 不可改 | `TemplateVersionDto` |
| POST | `/{id}/versions/{versionNo}/preview` | `common:notify-template:read` | `PreviewTemplateRequest{locale,variables}`；渲染并校验变量/长度，不发送 | `PreviewTemplateResponse{subject,content,locale,versionNo}` |
| POST | `/{id}/versions/{versionNo}/publish` | `common:notify-template:publish` | 发布版本：老 PUBLISHED → RETIRED，新版本 PUBLISHED，activeVersion 切换；DRAFT 模板自动 ENABLED | `TemplateVersionDto` |

**管理端公告（前缀 `/api/v1/common/notify/announcements`）**

| 方法 | 路径 | 权限 | 请求/说明 | 响应 |
| --- | --- | --- | --- | --- |
| GET | `/` | `common:announcement:read` | 查询 `status`、`category`、`keyword`、分页 | `PageResult<AnnouncementSummaryDto>` |
| POST | `/` | `common:announcement:write` | `UpsertAnnouncementRequest{announcementCode,category,priority,pinned,audienceType,targetUserIds?,publishAt?,expireAt?,contents:[{locale,title,content}],fileIds?}`；创建 DRAFT；清洗/校验 | `AnnouncementDto`（状态 DRAFT） |
| GET | `/{id}` | `common:announcement:read` | 管理端详情（含全部语言、受众目标、附件、状态/发布信息） | `AnnouncementDetailDto` |
| PUT | `/{id}` | `common:announcement:write` | 编辑 DRAFT/SCHEDULED（不含已发布）；同 `UpsertAnnouncementRequest`（`announcementCode` 不可改；发布后编辑拒绝） | `AnnouncementDetailDto` |
| POST | `/{id}/publish` | `common:announcement:publish` | 立即或定时发布（按 `publishAt` 与当前时间决定 PUBLISHED/SCHEDULED）；冻结受众/内容/附件 | `AnnouncementDto` |
| POST | `/{id}/withdraw` | `common:announcement:withdraw` | 撤回 SCHEDULED/PUBLISHED；置 WITHDRAWN + withdrawn_at | `AnnouncementDto` |
| GET | `/{id}/stats` | `common:announcement:read` | 已读统计：`readCount`；USER 另返回 `targetCount`/`readRate`；ALL 后两者 null | `AnnouncementStatsDto` |

**投递运维（前缀 `/api/v1/common/notify/deliveries`）**

| 方法 | 路径 | 权限 | 请求/说明 | 响应 |
| --- | --- | --- | --- | --- |
| GET | `/` | `common:notify-delivery:read` | 查询 `messageId`、`status`、`channel`、分页；仅返回脱敏摘要，不含消息正文 | `PageResult<DeliveryDto>` |
| POST | `/{id}/retry` | `common:notify-delivery:retry` | 对 FAILED/DEAD 投递重置重试并重新分发；仅幂等安全范围 | `DeliveryDto` |

**当前用户接口（前缀 `/api/v1/common/notify/my`，全部 authenticated-self）**

| 方法 | 路径 | 请求/说明 | 响应 |
| --- | --- | --- | --- |
| GET | `/notifications` | 查询 `unreadOnly`（默认 false）、`category`、`cursor`、`size`；仅返回本人未删除未归档、未过期消息；默认按 `createTime DESC, id DESC` | `CursorPageResult<InboxMessageDto{id,messageId,title,summary,linkUrl,category,priority,read,readAt,createTime,expireAt}>`（不返回完整长正文；详情接口返回） |
| GET | `/notifications/{id}` | `{id}` 固定为收件箱条目 ID（`common_notify_inbox.id`，非 `message_id`）；仅本人条目，不属于本人/已删除返回 404 | `InboxMessageDetailDto{id,messageId,title,content,linkUrl,category,priority,read,readAt,createTime,expireAt}`（正文纯文本，不含变量） |
| POST | `/notifications/{id}/read` | 幂等标记本人该条已读 | `InboxMessageDto` |
| POST | `/notifications/read-all` | 可选 `ReadAllRequest{category?}`；仅本人当前未读且未删除未归档，可限定分类 | `ReadAllResponse{updatedCount}` |
| POST | `/notifications/{id}/archive` | 归档本人该条（`archived_at=now`）；重复归档幂等 | `InboxMessageDto` |
| DELETE | `/notifications/{id}` | 软删除本人该条（`deleted_at=now`）；重复删除幂等 | `204 No Content` |
| GET | `/announcements` | 查询 `unreadOnly`、`category`、`cursor`、`size`；返回当前用户可见公告（发布+时间窗+受众） | `CursorPageResult<AnnouncementSummaryDto{id,announcementCode,title,summary,category,priority,pinned,publishAt,expireAt,read,readAt}>` |
| GET | `/announcements/{id}` | 当前用户可见公告详情；不可见返回 404 | `AnnouncementDetailDto{id,title,content,locale,category,priority,pinned,publishAt,expireAt,read,readAt,files:[{fileId,originalName,sizeBytes,contentType}]}`（内容为清洗后富文本） |
| POST | `/announcements/{id}/read` | 幂等标记当前用户已读；仅可见公告 | `ReadResponse{announcementId,readAt}` |
| GET | `/unread-summary` | 汇总未读数 | `UnreadSummaryDto{notificationUnread,announcementUnread,totalUnread}` |
| GET | `/preferences` | 查询当前用户通知偏好（按已知分类返回，缺失=默认开启及是否强制） | `List<NotifyPreferenceDto{category,inAppEnabled,mandatory}>` |
| PUT | `/preferences` | `UpdatePreferencesRequest{items:[{category,inAppEnabled}]}`；仅本人；拒绝修改强制分类；upsert | `List<NotifyPreferenceDto>` |

**内部通知 Facade（`snail-erp-common-api`）**

```java
public interface NotificationFacade {
    SendNotificationResult send(SendNotificationCommand command);
}
```

`SendNotificationCommand` 字段见 §4.5；`SendNotificationResult` 返回 `List<MessageRef{messageId,channel,locale,status}>`（立即发送可能随后异步分发，状态为 PENDING；幂等命中返回已有消息）；Facade 抛出的业务异常类型/错误码由实现按框架错误体系约定，REST 层再映射 HTTP 状态。Facade 不允许调用方传入租户覆盖；系统任务通过系统上下文/权限调用。

`UpsertAnnouncementRequest`/`CreateTemplateVersionRequest` 字段均在 §7.5 表内；DTO 仅基础类型/记录/枚举，不暴露存储细节；响应对象不包含 `storage_bucket`、`object_key`、签名凭据、内部重试堆栈。

### 7.6 错误码与异常映射

模块错误码枚举 `CommonErrorCode`（API 包），消息 key 前缀 `snail.erp.common.error.*`，与 `zh-CN/en-US` 资源同步；HTTP 状态映射如下（具体 HTTP 状态以 `framework-web` 错误响应约定为准，下表为语义约定）：

| 错误码 | HTTP | 场景/说明 |
| --- | --- | --- |
| `COMMON_VALIDATION_ERROR` | 400 | 通用参数校验失败（与框架校验错误区分时使用） |
| `COMMON_ID_RULE_CODE_CONFLICT` | 409 | 规则编码租户内重复 |
| `COMMON_ID_RULE_NOT_FOUND` | 404 | 规则不存在（含跨租户不可见） |
| `COMMON_ID_RULE_DISABLED` | 409 | 规则停用，拒绝新号段/取号 |
| `COMMON_ID_RULE_FORMAT_IMMUTABLE` | 409 | 尝试修改创建后冻结的格式字段 |
| `COMMON_ID_INVALID_FORMAT` | 400 | 前缀/后缀/日期段/长度/周期/步长非法 |
| `COMMON_ID_BATCH_LIMIT_EXCEEDED` | 400 | 批量数量越界 |
| `COMMON_ID_FORMAT_OVERFLOW` | 409 | 当前周期/位数已不足以分配下一个号段或格式化溢出 |
| `COMMON_ID_ALLOCATE_TIMEOUT` | 503 | 等待号段分配超时（可重试；可能跳号） |
| `COMMON_ID_ALLOCATE_FAILED` | 503 | 号段分配/数据库不可用 |
| `COMMON_FILE_NOT_FOUND` | 404 | 文件不存在或跨租户不可见 |
| `COMMON_FILE_STATE_CONFLICT` | 409 | 状态不允许当前操作（如 INIT 未过期却被绑定、重复完成失败态等） |
| `COMMON_FILE_TOO_LARGE` | 413 | 声明/实际大小超过上限 |
| `COMMON_FILE_TYPE_NOT_ALLOWED` | 415 | 扩展名/声明类型不在白名单 |
| `COMMON_FILE_CONTENT_MISMATCH` | 422 | 魔数/内容与声明类型不一致、图片损坏/尺寸超限等 |
| `COMMON_FILE_FORBIDDEN` | 403 | 无操作权限（非上传人/非管理员/无权限码） |
| `COMMON_FILE_BOUND` | 409 | 存在有效业务绑定，不能删除 |
| `COMMON_FILE_STORAGE_UNAVAILABLE` | 503 | 对象存储不可用或未配置 |
| `COMMON_FILE_STORAGE_ERROR` | 502/503 | 对象存储调用失败（对外可合并为 503） |
| `COMMON_NOTIFY_TEMPLATE_NOT_FOUND` | 404 | 模板/版本不存在 |
| `COMMON_NOTIFY_TEMPLATE_NOT_ACTIVE` | 409 | 模板未启用/无 active version/缺内容 |
| `COMMON_NOTIFY_TEMPLATE_CODE_CONFLICT` | 409 | 模板编码+通道重复 |
| `COMMON_NOTIFY_TEMPLATE_PUBLISH_CONFLICT` | 409 | 版本状态/并发发布冲突 |
| `COMMON_NOTIFY_VERSION_IMMUTABLE` | 409 | 修改已发布/退役版本 |
| `COMMON_NOTIFY_VARIABLE_INVALID` | 400 | 变量缺失、类型不符、长度超限、模板语法/渲染错误 |
| `COMMON_NOTIFY_RECIPIENTS_EMPTY` | 400 | 收件人列表为空、全部被偏好过滤或去重后为空 |
| `COMMON_NOTIFY_RECIPIENT_LIMIT_EXCEEDED` | 400 | 收件人超过单次上限 |
| `COMMON_NOTIFY_LINK_NOT_ALLOWED` | 400 | 跳转链接格式/主机不在允许列表 |
| `COMMON_NOTIFY_MESSAGE_NOT_FOUND` | 404 | 消息/收件箱条目不存在或不属于当前用户 |
| `COMMON_NOTIFY_ANNOUNCEMENT_NOT_FOUND` | 404 | 公告不存在 |
| `COMMON_NOTIFY_ANNOUNCEMENT_NOT_VISIBLE` | 404 | 对当前用户不可见（未发布/非受众/过期/撤回） |
| `COMMON_NOTIFY_ANNOUNCEMENT_STATE_CONFLICT` | 409 | 非法状态迁移/发布后编辑 |
| `COMMON_NOTIFY_ANNOUNCEMENT_CODE_CONFLICT` | 409 | 公告编码重复 |
| `COMMON_NOTIFY_ANNOUNCEMENT_AUDIENCE_EMPTY` | 400 | USER 受众未提供用户或全被去重为空 |
| `COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID` | 422 | 正文超长、清洗后为空、标题为空/非法 |
| `COMMON_NOTIFY_ANNOUNCEMENT_TOO_MANY_ATTACHMENTS` | 400 | 附件数超限或文件不可用 |
| `COMMON_NOTIFY_PREFERENCE_IMMUTABLE` | 409 | 尝试关闭强制分类 |
| `COMMON_NOTIFY_DELIVERY_NOT_FOUND` | 404 | 投递记录不存在 |
| `COMMON_NOTIFY_DELIVERY_NOT_RETRYABLE` | 409 | 当前投递状态不允许重试 |
| `COMMON_INTERNAL_ERROR` | 500 | 未预期内部错误（不泄漏内部细节） |

错误消息 key 与错误码一致可追溯（如 `snail.erp.common.error.idRuleDisabled`），`zh-CN`/`en-US` 同步新增；业务代码不得依赖错误文案做逻辑判断。

### 7.7 通用操作日志接入设计

按 IAM §13 的 `@OperationLog` + `OperationLogSink` 设计，common 写接口在实现阶段标注（示例以实际参数名/SpEL 变量为准，target 表达式只在求值成功时填 ID，失败置空不影响业务）：

| 方法/动作 | 注解建议 | 说明 |
| --- | --- | --- |
| 创建/修改/启停编号规则 | `@OperationLog(module="common", action="id-rule:create|update|enable|disable", targetType="NumberRule", targetSpEL="#id")` | 记录配置变更；参数中无敏感凭据 |
| 上传初始化/完成/删除文件 | `@OperationLog(module="common", action="file:upload-init|complete|delete", targetType="File", targetSpEL="#fileId")` | 不记录二进制/预签名 URL/对象 Key；原始文件名按框架脱敏规则处理（如需可加 `mask`） |
| 文件下载 URL 获取 | 可按安全要求记录 `file:download-url`（目标 fileId，不记录 URL） | 高频下载是否全量审计由评审决定；至少上传/删除/管理员查看需留痕 |
| 模板创建/修改/启停/版本保存/发布 | `@OperationLog(module="common", action="notify-template:...", targetType="NotifyTemplate", targetSpEL="#id")` | 发布动作留痕；不记录完整模板正文变量样本中的敏感值 |
| 公告创建/修改/发布/撤回 | `@OperationLog(module="common", action="announcement:create|update|publish|withdraw", targetType="Announcement", targetSpEL="#id")` | 发布/撤回必须留痕；不记录完整富文本正文 |
| 投递重试 | `@OperationLog(module="common", action="notify-delivery:retry", targetType="NotifyDelivery", targetSpEL="#id")` | 运维操作留痕 |
| 当前用户读消息/标记已读/改偏好/读公告 | 不标注操作日志 | authenticated-self 高频动作；只保留业务表读取/已读/偏好记录；失败返回错误响应 |

日志落库由 IAM Sink 完成（`iam_audit_log(event_type=OPERATION)`）；common 不新建审计表。当前 common 写接口尚未标注，属于实现工作清单的一部分（与 HRM §7.8 当前缺口同理）。

## 8 领域事件与集成契约

### 8.1 事件原则

- 使用 `framework-event` 事务性 Outbox：事件只在发布模块本地事务中通过 `EventPublisher.publish(EventEnvelope<?>)` 持久化；不在业务线程直接调用订阅者/发送 MQ；当前模式 `outbox-local` 由框架中继异步投递至同进程订阅者；跨进程 MQ 适配待 `G-FW-01` 完成后由部署替换中继（不修改事件契约与业务代码）。
- 事件载荷只包含必要 ID/状态/版本/发生时间等非敏感字段；不传通知正文、模板变量、文件二进制、预签名 URL、手机号/邮箱、令牌。租户/语言/追踪上下文由框架事件信封/上下文传播提供（`EventTenantContext`、`I18nEventLocaleContext` 等），业务载荷不自带可伪造租户覆盖。
- 事件类型使用点分命名 + `v1` 版本后缀（如 `common.notify.message.dispatch.v1`）；事件 schema 演进只追加可选字段、不改变既有字段语义；破坏性变更升 `v2` 并双写过渡。P0 common 不订阅任何 IAM/HRM/业务领域事件，避免把业务通知映射逻辑耦合进 common；业务模块在自己的事件订阅中调用 `NotificationFacade.send`，或由 BFF/应用服务直接调用。通知发送的业务事件由业务模块自己发布在其 Schema 的 Outbox，不跨模块写表。

### 8.2 事件目录

| 事件类型 | 生产者 | 消费者 | 触发/语义 | 载荷（P0） |
| --- | --- | --- | --- | --- |
| `common.notify.message.dispatch.v1` | `common-notify`（事务性 Outbox） | `common-notify` 本地订阅（`NotificationDispatchService`） | 站内信消息已创建且可分发（立即或定时消息被调度置 PENDING 后）时发布；表示「请将 messageId 的待投递记录写入收件箱」；至少一次 | `messageId`（Long）、`channel`（String，P0 `IN_APP`） |
| `common.notify.message.completed.v1` | `common-notify` | 调用方/审计消费方（P1 建议） | 消息进入终态（SENT/PARTIAL/FAILED/CANCELLED）后可选通知业务方；P0 不要求业务依赖该事件，若实现则同一事务/一致方式发布 | `messageId`、`status`、`channel`、`bizType`、`bizId`、`dedupeKey`（可空，均为非敏感标识） |

- P0 只有内部 `dispatch` 事件是必需交付；`completed` 事件列 P1 可选（实现成本低但不作为 P0 验收前置，避免同步语义误导）。事件目录变更需同步框架事件模块注册/文档与消息资源。
- `common.file` / `common.id` 在 P0 不发布领域事件；文件绑定/删除由业务同步 Facade 调用或清理任务处理，避免事件最终一致导致业务误以为附件已删除/已绑定；后续如需「文件清理通知业务」走 P1 专项设计。
- 平台/数据模块若要消费 common 事件，必须通过平台事件订阅机制注册并处理租户/幂等；P0 不直接向 `platform-data` 推送。

### 8.3 投递语义、顺序与版本

- 至少一次（at-least-once）；不保证跨消息顺序；同一消息的投递/重试可能重复触发；消费者/投递处理必须幂等（投递 CAS + inbox 唯一键 + 消息状态条件更新）。框架事件重试/死信/恢复能力按框架详细设计执行，common 不重造重试框架；业务级投递重试字段与 `DEAD` 状态用于可观测与人工重试。
- 发布时机与事务：发送入口在创建 message/deliveries 的同一本地事务写 Outbox；定时消息在调度任务 CAS 更新 message 为 PENDING 的同一事务写 Outbox；回滚则事件不落库。订阅者处理事件时若异常，事件处理失败由框架重试/死信；`delivery` 状态可能处于 `SENDING` 卡住，需要超时回收任务（见 §6.7），不能假设「事件重投一次就一定成功」。
- P0 跨进程限制：`outbox-local` 只在同 JVM 内投递；若 common 以独立进程部署而业务/接收方不在同进程，本地订阅者仍会在 common 进程处理分发（因为通知数据与分发逻辑都在 common），因此 P0 单 common 进程/单体部署可工作；若 common 独立部署多实例，Outbox 本地中继与数据库 CAS 仍保证事件被本实例/各实例消费一次成功（至少一次 + 幂等），不依赖 MQ。跨系统将 `completed` 通知给其他服务时则需要 MQ 中继（P1/`G-FW-01`）。

## 9 安全、可靠性与工程约束

### 9.1 身份、授权与租户安全

- 认证/令牌校验、权限码拦截由 `framework-security` 完成，common 不重写过滤器；Controller 用 `@RequiresPermission` 声明管理端权限（§7.2），`/my/**` 只用当前安全上下文身份，取不到用户/租户直接拒绝，不接受路径/请求体指定其他 `userId`/`tenantId`。
- 所有 Mapper 查询/写入必须受框架租户拦截器约束；DDL 的租户复合外键/唯一键提供额外防线；跨租户 ID 操作统一返回 404/403，不泄漏存在性。定时/系统任务在明确系统身份/租户作用域下运行（`creator_id=0` 等），不得借系统任务绕过租户隔离。
- 文件访问：预签名 URL 是短期 bearer 凭据，仅返回给已授权调用方；业务附件访问由 BFF/业务先做业务 ACL 校验再取 URL；对象桶禁止公共读、公共列目录；上传 Key 不可由请求指定；预签名上传限定方法/内容类型/大小（按 SDK 能力）；下载响应头 `Content-Disposition` 对文件名做安全编码，避免响应头注入。
- 公告/通知内容安全：公告富文本服务端白名单清洗（防存储型 XSS），模板正文纯文本，前端禁止对站内信正文使用 `v-html`；站内信跳转链接仅允许站内相对路径 `/...` 或配置白名单内的 https 主机（防开放重定向/钓鱼），禁止 `javascript:` 等；外部链接若打开新窗口加 `noopener noreferrer`（前端）。
- 权限/身份数据不复制到 common：`recipient_user_id`/`user_id` 只是逻辑引用；不对已删除/停用用户做自动清理（P0 无 IAM 查询），由展示端按当前身份过滤；历史记录保留。

### 9.2 敏感数据保护与密钥

- 对象存储访问密钥、数据库密码、第三方通道密钥不得写入代码、仓库、`common_notify_channel_config` 或日志；通过环境变量/密钥管理系统注入（如 Vault/部署 Secret），配置文件仅引用占位符；启动校验错误信息打印属性名不打印值。
- 日志与指标不得输出：预签名 URL、对象 Key 全量（可脱敏后短前缀/哈希）、模板变量明文、通知正文、公告正文、手机号/邮箱/账号、令牌/密钥；错误 `last_error` 截断并脱敏；操作日志由框架截断/掩码。`common_notify_message` 只存渲染结果不含原始变量，降低敏感泄漏面；仍应在模板规范中禁止要求用户填写密码/证件号等敏感变量（如业务确需发送含敏感字段的通知，改为站内信跳转链接让用户登录后查看）。
- 传输：生产 HTTPS；对象存储通信 TLS；预签名 URL 短 TTL（默认上传 15 分钟、下载 5 分钟，可配置但需评审上限）。存储桶建议服务端加密与私有 ACL；备份/归档按部署安全策略。
- 个人信息：`original_name` 可能含个人信息，按数据分级管理；导出/批量日志功能 P0 不做；审计留痕包含操作人/时间/对象 ID，文件下载内容不写入日志。

### 9.3 国际化与文案

- 后端消息资源放在 `snail-erp-common-starter/src/main/resources/i18n/common/messages*.properties`（如 `messages.properties` 默认、`messages_zh_CN.properties`、`messages_en_US.properties`；具体 basename 接入装配配置的 `snail.i18n.message-basename`，不覆盖平台已有资源）；错误响应遵循 `Accept-Language` / `snail.i18n.*`，默认 `zh-CN`、支持 `zh-CN/en-US`。
- 通知模板/公告内容为业务数据，按各自表/模板 i18n 存储；支持语言以配置为准（P0 `zh-CN/en-US`），回退链：精确 locale → 同语言主标签 → `default-locale`；记录缺失语言告警/指标；不将动态业务内容硬编码到 Java 字符串。
- 枚举展示值由前端/消息资源解析（状态码稳定值不作为展示文案）；后端日志用英文/稳定编码便于检索，面向用户错误用消息资源。

### 9.4 可观测性与运维接口

- 指标（Micrometer/框架观测约定，低基数标签）：
  - 取号：`common_id_next_total{rule}`、`common_id_next_duration`、`common_id_allocate_fail_total{rule}`、`common_id_segment_remaining{rule}`（gauge，当前实例当前号段余量）、`common_id_prefetch_fail_total{rule}`、`common_id_allocate_timeout_total{rule}`、`common_id_rule_status{rule}`（可选）。
  - 文件：`common_file_upload_init_total`、`common_file_upload_complete_total{result}`、`common_file_verify_fail_total{reason}`、`common_file_cleanup_total{result}`、`common_file_storage_error_total{operation}`、`common_file_delete_total{reason}`；耗时可记录但注意标签基数。
  - 通知：`common_notify_send_total{channel,result}`、`common_notify_dispatch_total{channel,result}`、`common_notify_delivery_status_total{status}`、`common_notify_delivery_retry_total`、`common_notify_message_dead_total`、`common_notify_inbox_read_total`、`common_notify_announcement_publish_total`/`expire_total`/`withdraw_total`、定时任务耗时/失败。
- 日志：沿用框架 MDC traceId/tenantId 字段；关键业务日志含模块、动作、对象 ID（非敏感）、结果；不得输出正文/URL/凭据。指标/日志不把用户 ID/文件名作为标签。
- 健康检查：数据库（框架统一）、对象存储可达性/桶可访问性（条件化健康指示器；`storage.enabled=false` 时显示禁用/未知而非 DOWN 导致启动循环）、事件中继状态（框架已有）、调度任务最近成功时间（可选健康项）。
- 告警建议（部署侧）：号段分配失败/超时连续升高、预取连续失败、文件存储错误率/清理积压、通知 `DEAD` 数量、定时任务长时间未成功、对象删除失败积压；具体阈值部署/运维确认。管理端水位/投递查询接口提供排障入口；P0 不承诺内置告警规则实现，只提供指标/日志。

### 9.5 一致性、性能与兼容性约束

- 一致性：common 内部单库本地事务保证；与业务服务之间无分布式事务——取号由业务在保存单据前/时调用（允许预取），文件绑定在业务保存后调用（允许未绑定文件暂存/补偿清理），通知发送只保证「消息与投递记录 + Outbox 原子落库」，收件箱异步最终可见；公告发布/撤回是单库事务即时生效（查询按状态时间过滤）。业务方必须按这些语义设计补偿/重试，不得假定跨服务强一致。
- 性能：P0 取号走内存游标（每实例每个规则周期一把轻量同步/原子操作），数据库只在号段切换/预取时访问；号段步长默认 100 可按规则调整。收件箱/公告查询按 §5.4 索引，不对正文/JSON 做大字段过滤；公告 `ALL` 未读按关联查询，P0 无缓存，若数据量大 P1 增加汇总缓存/异步计数（注意一致性）。文件大文件走对象存储直传/直下载，不经应用服务器转发。
- 容量/上限：单文件默认 100 MiB、模板正文 32 KiB、公告正文 256 KiB、单次通知收件人 500、单公告附件 10；默认值可配置但上线前需评审；超限返回明确错误码。数据保留期/清理批大小可配置；大批量清理需分页避免长事务/锁表。
- 兼容性：MySQL 8.4 / `utf8mb4` / Flyway；与项目 Spring Boot 4.1.3 / Java 21 / MyBatis-Plus 3.5.19 对齐；BOM 新增依赖（AWS SDK v2 S3、HTML 清洗库）需冻结版本并更新依赖清单；不引入未经评估的 Leaf/Snowflake/S3 其他客户端。接口与事件变更遵循向后兼容/版本化约定；数据库结构变更追加 Flyway。

## 10 实施、测试与验收设计

### 10.1 实现原则与阶段边界

- 以本文评审通过后的设计为编码基线；先建公共基座（POM/Properties/自动装配/迁移/错误码/i18n/安全与审计接线），再按 id → file → notify（模板 + 站内信 + 公告）顺序交付；每阶段可独立编译/测试，不把未完成的外部通道/MQ 提前放入主链路。
- 严格 TDD/测试补充：领域规则（格式渲染、状态机、变量校验、清洗策略、权限逻辑）单测；持久化/迁移/并发/API 用框架测试基座（H2 快速测试 + 真实 MySQL/S3 验收分组）；架构规则接入 `scripts/verify-arch.sh`。
- 每次只改本次需求必需代码；common 为空壳，改动集中在 common 三模块、装配 POM/配置、BOM 依赖与权限/消息资源登记（IAM/装配如需）。不改 IAM/HRM/前端无关代码。前端/BFF 配套另行排期，不在本文后端实现提交中混入。

### 10.2 包结构与职责落位

| 包 | 职责/主要类（计划） |
| --- | --- |
| `...common.api.dto.id` / `file` / `notify` | 请求/响应 DTO、枚举（`ResetCycle`、`FileStatus`、`FileDeleteReason`、`NotifyMessageStatus`、`DeliveryStatus`、`AnnouncementStatus`、`AudienceType`、`TemplateStatus` 等） |
| `...common.api.facade` | `IdFacade`、`FileFacade`、`NotificationFacade`；命令/结果 record |
| `...common.api.event` | `CommonEventTypes`、`NotifyDispatchEventPayload` 等 |
| `...common.api.error` | `CommonErrorCode` |
| `...common.application.id` | `NumberRuleApplicationService`、`NumberingFacadeImpl`、`NumberSegmentService`（分配事务）、`SegmentBufferManager`（缓存/缓冲，或在 infrastructure 实现） |
| `...common.domain.id` | `NumberFormatPolicy`、`ResetCyclePolicy`、`SequenceOverflowPolicy`、`SegmentWindow` 值对象 |
| `...common.domain.file` | `FilePolicy`（大小/扩展名/类型校验规则）、`FileStateMachine`、`FileBindingPolicy` |
| `...common.domain.notify` | `TemplateRenderer` 接口、`TemplateVariableSchema`、`NotificationStateMachine`、`DeliveryStateMachine`、`AnnouncementStateMachine`、`AnnouncementAudiencePolicy`、`AnnouncementContentSanitizer` 接口、`LinkPolicy` |
| `...common.application.file` | `FileApplicationService`、`FileFacadeImpl`、`FileCleanupService`、`ObjectStoragePort`（端口定义在 application/domain，适配在 infrastructure） |
| `...common.application.notify` | `NotifyTemplateApplicationService`、`NotificationApplicationService`、`NotificationFacadeImpl`、`NotificationDispatchService`、`AnnouncementApplicationService`、`NotifyPreferenceService`、`NotificationScheduler`、`AnnouncementScheduler`、`NotificationRetryService` |
| `...common.infrastructure.id` | `web.NumberRuleController`、`persistence`（`NumberRulePo`/`Mapper`、`NumberSegmentPo`/`Mapper`、Converter/XML）、`buffer`（本地缓冲与预取实现） |
| `...common.infrastructure.file` | `web.FileController`、`persistence`、`storage.S3ObjectStorageAdapter`（AWS SDK v2 + Presigner，封装 `ObjectStoragePort`）、`verify.MagicTypeDetector`（Tika 或等价）、`cleanup` |
| `...common.infrastructure.notify` | `web.NotifyTemplateController`、`AnnouncementController`、`DeliveryAdminController`、`MyNotificationController`、`persistence`（17 表对应 PO/Mapper）、`template.FreeMarkerTemplateRenderer`、`html.WhitelistAnnouncementSanitizer`、`event.NotifyDispatchSubscriber`、`channel.InAppNotificationChannel`、`channel.NotificationChannel` SPI、`job` 调度 |
| `...common.infrastructure.event` | Outbox 发布适配（`EventPublisher` 封装，统一事件类型/信封构造） |
| `...common.config` | `CommonProperties`、`CommonModule`/`ModuleMapperDefinition`、事务/调度/Jackson/条件装配 |
| `...common.starter` | `CommonAutoConfiguration`（装配 Bean、属性绑定、条件）、`META-INF/snail-module.yml`、迁移、i18n |

`NotificationChannel` SPI 设计（P1 扩展点）：`channel()` 返回通道编码；`supports(ChannelCapability)` 声明能力（标题/正文/链接/富文本/附件等）；`deliver(DeliveryContext)` 执行发送并返回结果/可重试错误。P0 仅 `InAppNotificationChannel` 实现（通过写收件箱/更新投递状态），不引入第三方 SDK；后续邮件/短信等通道作为独立适配实现并注册，token/密钥不入库。

### 10.3 配置与依赖清单

| 项 | 实施动作 | 验收 |
| --- | --- | --- |
| BOM | 增加 AWS SDK v2 S3 版本管理（版本以技术选型清单为准，锁定不浮动）；评估并加入 HTML 白名单清洗组件（OWASP Java HTML Sanitizer 或等价）；确认 FreeMarker 2.3.34 已在 BOM；不新增 Leaf | `mvn -B dependency:tree` 确认版本唯一；`mvn -B test` 通过 |
| common POM | api 保持轻依赖；core 增加 `common-api`、框架模块（core/web/data/security/i18n/event，按需 observability）、AWS SDK S3、Freemarker、HTML 清洗、validation（如项目惯例）、测试依赖（框架测试基座、MockMvc、Testcontainers 标注等）；starter 依赖 core + autoconfigure | 编译与依赖收敛；api 无 Spring/MyBatis/S3 依赖 |
| 自动装配 | `CommonAutoConfiguration` 使用 `@AutoConfiguration(after = {...})`、`@ConditionalOnProperty`/显式配置启用；注册 `CommonProperties`、`ModuleMapperDefinition`、Controller/Mapper 扫描、调度 Bean（按需条件）；不覆盖其他模块 Bean | 装配启动/禁用测试；元数据模块校验通过 |
| 配置 | 在装配模块 application.yml 增加 `snail.common.*`（至少 file storage 环境变量占位、id/notify 默认值）；密钥只通过环境变量/Secret；测试配置使用显式 `storage.enabled=false` 或测试容器 | 配置绑定测试；缺失关键配置时报错属性名不含值 |
| 迁移 | `V1__create_common_tables.sql`、`V2__init_common_outbox.sql`；注册迁移路径；真实 MySQL 8.4 验证 | 空库迁移、表/约束核对；重复启动幂等 |
| 消息/权限 | common 错误消息 `zh-CN/en-US`；权限码登记到 IAM 权限目录（实现阶段与 IAM/装配协同）；README/文档同步 | 错误响应国际化；权限拒绝测试；架构校验通过 |
| 测试 | 单测/集成/并发/安全/存储适配测试；MockMvc；Testcontainers 分组（Docker 不可用时标注待执行） | `mvn -B test`、`scripts/verify-arch.sh`；真实环境验收记录 |

### 10.4 建议实施步骤与完成标志

| 阶段 | 工作内容 | 完成标志 |
| --- | --- | --- |
| 1. 工程基座 | 补齐 BOM 依赖、common 三模块 POM、`CommonProperties`、自动装配、V1/V2 迁移、错误码 `CommonErrorCode`、中英文消息资源、通用异常/响应接入、`ModuleMapperDefinition`、测试基座与最简 Controller（健康/占位） | `mvn -B test` 通过；§5.3 DDL 在真实 MySQL 8.4 空库执行成功；模块元数据/装配校验通过；错误码与消息成对；无实现类依赖泄漏到 api |
| 2. id 子域 | 规则 CRUD/启停/预览/水位、号段分配事务、SegmentBuffer/预取/超时、`IdFacade`、`NumberRuleController`、指标、操作日志、测试（规则约束、并发取号、多实例模拟、周期切换、停用/溢出/超时、Facade 调用） | 领域/集成/并发测试通过；真实 MySQL 并发与多实例验收记录；同规则同周期无重复；预取失败可恢复；REST 权限/审计验证通过 |
| 3. file 子域 | 元数据/状态机、S3 适配器与预签名 URL、上传初始化/完成校验（含魔数/图片校验）、元数据/下载/删除接口、绑定 Facade、清理任务、指标、审计、测试（模拟/真实 S3 兼容存储上传下载、类型/大小/魔数拒绝、越权/跨租户、绑定/清理/幂等） | `FileFacade` 与 Controller 集成通过；真实存储集成验收记录；桶禁止公共读验证；越权/危险文件拒绝测试通过；清理任务可重试且幂等 |
| 4. notify 模板 + 站内信 | 模板头/版本/i18n/发布/预览；模板渲染严格模式；`NotificationFacade.send`、幂等、deliveries/outbox、分发订阅、收件箱查询/已读/归档/删除/偏好/未读汇总、投递重试接口、指标、测试（模板版本/回退/变量/渲染安全、发送幂等、并发/重复事件、偏好、跨用户隔离、定时消息、重试/死信） | 单测/集成/MockMvc 通过；模板发布/发送/收件箱端到端；权限与跨租户/跨用户测试通过；Outbox 本地投递与幂等验证；前端/BFF 可联调的接口契约文档齐全 |
| 5. notify 公告 | 公告 CRUD/状态机/受众/多语言/附件/发布/定时/撤回/过期/已读/统计、富文本清洗、查询/索引、调度任务、指标、审计、测试（状态迁移、发布后冻结、定时与过期、ALL/USER 受众可见性、已读幂等/未读汇总、XSS 清洗、附件鉴权/绑定、跨用户/跨租户） | 公告端到端与安全测试通过；定时/过期任务多实例 CAS 验证；与 file 附件链路联调通过；统计口径测试通过 |
| 6. 交付收口 | 清理/保留期任务、健康检查/指标接口、文档（类/字段/接口注释按项目规范）、架构校验、依赖收敛、真实 MySQL 8.4/S3/（如具备）Redis/浏览器验收、缺口与后续路线更新（字典归属、G-FW-01、前端/BFF 配套） | 代码=已测试/已评审；全部验收证据记录；已知未做项（外部通道/MQ/病毒扫描/字典等）明确列 P1 或待确认，不虚报完成 |

### 10.5 测试策略与验收清单

| 类别 | 必测项 | 验收口径 |
| --- | --- | --- |
| 编号规则/格式 | `rule_code`/前缀/日期段/长度/周期/步长校验；重复编码；修改冻结字段；启停；预览不消耗；日期格式/业务时区；`NONE/DAY/MONTH/YEAR` 周期键；格式化溢出；批量上限 | 非法输入稳定错误码；预览前后 DB 水位不变；同一规则跨周期从 1 开始；格式字段修改被拒绝；启停后按约定生效 |
| 取号并发/多实例 | 单实例多线程并发取号；>=2 个模拟实例共享 MySQL 并发取号；号段耗尽/预取；进程模拟重启/崩溃；停用/配置变更；数据库短时不可用 | 无重复（同租户同规则全周期集合无重复）；可接受跳号；超时/失败返回稳定错误且不复用/不重发；恢复后可继续；并发测试记录线程/数量/结果 |
| 文件元数据/上传 | 初始化/完成/下载/删除全链路；大小/扩展名/魔数/图片炸弹/损坏文件；不存在的对象；未完成/过期/拒绝/软删/重复完成；租户与上传人越权；绑定唯一/解绑/已绑定不可删；清理任务与存储失败重试 | 拒绝越权与危险文件；合法文件可上传下载并保持原内容/类型；未绑定过期可清理；绑定幂等；已绑定不可删；删除对象幂等且失败不丢记录；存储不可用返回 503 |
| 模板/通知 | 模板版本并发发布、发布后不可改、启用状态约束、多语言回退、严格模式未定义变量/恶意模板、变量必填/类型/长度、链接白名单；发送校验；幂等键重复/并发；收件人上限/去重/偏好过滤；定时消息；重复事件分发；投递失败/重试/死信/恢复；收件箱列表/详情/已读/全部已读/归档/删除/未读汇总；跨用户越权/跨租户 | 同一幂等键只发一次；重复事件不重复入箱；只读本人数据；已读/未读与汇总一致；过期消息不可见；恶意模板/正文/链接被拒绝或清洗；错误码符合契约 |
| 公告 | 草稿编辑/发布/定时/撤回/过期状态机；发布后冻结；ALL/USER 受众可见性；target 去重；i18n 回退；富文本 XSS 清洗（script/事件属性/javascript: 等）；附件可用性/上限/绑定/可见性；已读幂等与统计；并发发布/撤回/定时任务 | 状态非法迁移 409；定时/过期查询按时间窗；ALL 所有人可见/USER 仅目标可见；已读唯一；统计正确；危险脚本不进入 DB 或被清洗；未授权附件不可获取 |
| API/权限/错误码/审计 | 认证/授权拦截、权限码精确匹配、未登录/无权限/跨租户访问、`/my` 只能本人；统一响应/分页/错误消息中英文；`@OperationLog` 管理/文件写操作落 IAM 审计、敏感参数脱敏；Facade 不进公开 HTTP | 权限拒绝无越权；错误码与消息成对；审计记录含模块/动作/目标/操作人/结果且无敏感内容；当前用户接口无管理员权限也可用，但不可访问他人 |
| 迁移/部署/静态门禁 | Flyway V1/V2 空库/重复启动；表名/索引/外键/CHECK 检查；自动装配启用/禁用；`mvn -B test`；`scripts/verify-arch.sh`；依赖树收敛；真实 MySQL 8.4/S3 兼容存储集成（具备环境时）与前端/BFF 联调 | 全部自动化通过；真实环境验收记录归档；未执行项明确标注原因/责任人，不以 H2 结果代替真实环境结论 |
| 性能（建议基线，需评审确认） | 取号并发 QPS/P95；收件箱/未读/公告在目标数据量下查询耗时；文件签名/清理耗时；定时任务大批量处理；资源上限 | 建议基线（待确认）：取号 50 线程并发 10000 次无重复、单次本地取号 P95 < 20ms；收件箱 10 万行查询 P95 < 200ms；具体指标以评审确认后写入验收记录，不在设计中冒充已确认业务指标 |

测试数据与隔离：每个测试使用独立租户/数据清理策略；并发测试使用真实 MySQL（H2 不足以证明行锁/并发语义）；对象存储测试用本地/容器 S3 兼容适配器或明确记录的 Fake 适配器（Fake 只验证应用逻辑，真实存储验收另行执行）；测试不得访问生产桶/生产数据库；测试日志不打印密钥/URL。真实容器/浏览器验证在具备 Docker/环境的执行阶段完成并记录证据（当前设计阶段不宣称已通过）。

### 10.6 风险、待确认事项与对策

| 编号 | 风险/待确认事项 | 影响 | 建议/对策 | 责任/状态 |
| --- | --- | --- | --- | --- |
| R1 | 数据字典与系统参数归属未定（§1.3） | 管理端菜单/页面与业务模块无法统一字典；各模块可能重复建表 | 评审拍板放 common 新增 `config/dict` 子域或归 IAM；确认后另行详细设计；P0 先完成 id/file/notify，不阻塞三项能力交付，但相关管理端页面/业务字典需求须等归属确定 | 架构/产品待确认 |
| R2 | `G-FW-01` 跨进程 MQ 适配未实现；P0 仅 `outbox-local`/本地调度 | 多服务/多进程部署下跨系统通知/事件无法可靠外送；外部通道无法上线 | P0 交付站内信/公告走 common 内部分发（独立进程仍可工作）；在引入外部通道或跨服务事件通知前完成 MQ 中继适配与验收；不要用数据库轮询伪装成 MQ 契约 | 平台/架构待排期 |
| R3 | BOM 未纳入 AWS SDK v2 S3、HTML 清洗库；对象存储选型/桶策略未落地 | 文件功能无法编码或部署；XSS 清洗不可靠/新增依赖未评审 | 评审确认依赖与版本并更新 BOM/技术选型清单；部署方预置私有桶与凭据；P0 不引入 Leaf；若组织要求必须使用 Leaf/其他 S3 SDK，需重新评估 D1/D5 | 架构/开发待确认 |
| R4 | P0 不做病毒扫描/下载内容隔离；仅做类型/魔数/图片校验 | 无法保证彻底防恶意文件、零日漏洞/社会工程附件 | 业务规范限制上传来源/类型；对象桶私有+短时 URL；P1 接入 ClamAV/沙箱/隔离桶；高安全场景先做需求评估 | 安全/业务待确认 |
| R5 | 文件绑定/业务删除无分布式事务 | 业务失败/删除后可能遗留未绑定文件或悬空引用 | P0 清理未绑定文件 + 业务删除时显式解绑；方案/前端提示用户重新上传；后续可加业务事件补偿；不得由业务直接删 common 表 | 业务/架构待确认 |
| R6 | 编号格式冻结、跳号、停机/预取失败行为与业务预期可能不一致 | 业务若要求连续号/允许改格式会不满足 | 在业务模块详细设计中明确接受跳号与格式不可改；取号前先明确规则；如必须连续/回收，需专项设计并接受性能/可用性代价 | 业务/架构待确认 |
| R7 | 组织/角色受众展开依赖 BFF 调 IAM/HRM 只读接口；相关只读 Facade/API 未必已具备 | 管理端无法按组织/角色选择公告受众；招募/员工变更影响受众解析 | 先交付 ALL/显式用户；由 IAM/HRM/ BFF 既有查询接口完成解析并传 `targetUserIds`；若缺接口在对应模块排期补齐；不在 common 直连他库 | BFF/IAM/HRM 待确认 |
| R8 | 公告富文本/模板渲染安全依赖第三方库与配置；公告附件访问授权由 BFF 业务权限承担 | 配置不当导致 XSS/越权访问附件 | 依赖评审、默认白名单最小化、安全测试；BFF 必须先校验业务访问权再取下载 URL；生产关闭调试/堆栈 | 安全/开发待确认 |
| R9 | 默认容量/保留期/上限（100 MiB、180 天、500 收件人等）未经业务确认 | 不符合业务/合规要求或带来成本 | 上线前由产品/运维确认并调整配置；文档列默认值便于评审；涉及性能/合规的值不硬编码死 | 产品/运维待确认 |
| R10 | P0 无缓存（未读/公告/规则状态仅本地缓存）、P1 规模增长可能带来查询压力 | 大规模租户/高并发下查询延迟或数据库压力 | 指标/压测评估；先保证正确性（不用缓存引入一致性问题）；P1 视数据量增加缓存/汇总/异步计数/分表或归档策略 | 架构/开发待评估 |
| R11 | 前端/BFF 尚未接入（管理端只有基础页面、通知铃铛为占位） | 后端接口完成但用户无法看到消息/公告/管理入口 | 后端按契约交付并提供联调文档；前端/BFF 按 §2.2/§7 清单排期；验收包含真实页面闭环（如要求） | 前端/BFF 待排期 |
| R12 | 多实例停用规则生效有 TTL 窗口、实例本地缓冲未消费号码可继续发出（§4.1） | 停用后短时间内仍可能发号 | 业务按「停用阻止新分配」理解；若要求多实例立即停止，P1 引入共享失效/协调机制；监控停用后发号异常 | 架构/业务待确认 |

## 11 结论与评审入口

### 11.1 设计结论

1. `snail-erp-common` P0 聚焦三项通用能力：**编号（id）**、**文件（file）**、**通知（notify，站内信 + 公告）**；不把业务单据、主数据编码、审批、外部通道、打印/导出、字典/系统参数混入本期。
2. 编号采用数据库号段 + 内存双缓冲 + 异步预取，自研轻量组件、不引入 Leaf 客户端；规则格式字段创建后冻结，接受跳号/不保证连续，以并发不重号为第一目标。
3. 文件采用「MySQL 元数据 + S3 兼容对象存储」分离，业务库只存 `file_id` 与绑定；P0 预签名直传 + 完成校验 + 短时下载 + 清理，权限跟随业务。
4. 通知采用模板版本/多语言 + 消息/投递/收件箱 + Outbox 本地异步分发；公告采用受众/时间窗查询 + 按需已读，不做逐用户 fan-out；P0 只发站内信，外部通道与 MQ 中继明确 P1。
5. 表结构 17 张业务表全部落在 `snail_erp_common`，以租户/唯一键/条件更新/乐观锁保证不变量；功能落地前需评审并确认 §10.6 的 R1（字典归属）、R2（MQ）、R3（依赖/存储）、R7（受众展开）等事项。

### 11.2 文档状态与下一步

- 状态：V0.1 详细设计初稿，待评审；代码、迁移、接口、测试均未实现，不得把本文当作已完成交付。
- 评审建议按以下顺序拍板：① P0 范围与「只做站内信、不做 MQ」是否接受；② 字典/系统参数归属（R1）；③ BOM 新增依赖与对象存储方案（R3）；④ 公告受众组织/角色由 BFF 展开的边界（R7）；⑤ 默认容量/保留期（R9）；⑥ 编号格式冻结与跳号业务口径（R6）。
- 评审通过后进入实现：按 §10.4 阶段 1→2→3→4→5→6 推进；每个阶段完成后运行 `mvn -B test` 与 `scripts/verify-arch.sh`，并记录真实环境验收证据；同步更新本文修订记录、模块 README/配置说明、BOM/技术选型清单与缺口路线。
- 后续专项文档入口（待建立）：`数据字典与系统参数详细设计`（归属确认后）、`common 文件增强/打印模板与导出详细设计`、`通知外部通道与 MQ 中继详细设计`、`BFF/前端消息中心实现说明`。
