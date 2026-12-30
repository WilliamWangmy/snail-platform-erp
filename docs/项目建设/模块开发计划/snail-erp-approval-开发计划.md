# snail-erp-approval 开发计划

> 输入：`docs/项目建设/模块详细设计/snail-erp-approval-详细设计.md`（V1.0）、已确认技术方案与 2026-12-30 用户指示。
> 交付口径：本期范围不缩水；本轮只做代码完成度检查、代码审核与编译/类型检查，不执行测试。

## 1. 目标与边界

- 基于 Flowable 8.0.0 实现审批模块，禁止自研流程引擎；审批自身领域与引擎隔离在 `infrastructure.flowable`。
- 单仓 `snail-erp-approval` 拆为 api / core / starter 三件套，可被任意宿主服务依赖（嵌入形态），同一套 REST 亦可供独立进程部署（独立形态）与远程客户端调用（远程形态）。
- 平台表 `erp_approval_*` 与 Flowable `ACT_*`/`FLW_*` 表落模块 schema `snail_erp_approval`，均由 Flyway 管理，禁止引擎自动建表/升级。

## 2. 工作包与任务清单

| 任务 | 工作包 | 交付 | 依赖 | 状态 |
| --- | --- | --- | --- | --- |
| T01 | 依赖与基线 | BOM 管理 Flowable 8.0.0 / commons-io 2.21.0；审批三模块依赖补齐 | 无 | 完成 |
| T02 | 引擎 DDL | `V1__init_flowable_engine.sql`（Flowable 8 运行时所需 36 张 `ACT_*`/`FLW_*` 表，来自已验证基线） | T01 | 完成 |
| T03 | 平台表 DDL | `V2__init_approval.sql` 14 张平台表、唯一索引与查询索引 | T01 | 完成 |
| T04 | API 合同 | `ApprovalFacade`、启动/撤回/终止/状态 DTO、结果事件/Outcome、六类 SPI 端口 | 无 | 完成 |
| T05 | 引擎接入 | `ApprovalEngineHolder` 延迟构建 `ProcessEngine`（schemaUpdate=false、history=AUDIT、async 执行器默认开启且可配置关闭、开启 safe XML），保证晚于模块 Flyway | T02 | 完成 |
| T06 | 安全基线 | `ApprovalVariablePolicy`（类型/键/敏感键/总大小）、`BpmnSecurityValidator`（XML 白名单/表达式/危险元素与属性） | T04 | 完成 |
| T07 | 模型与定义 | 模型列表/新建/详情/草稿乐观锁/校验/发布不可变版本/停用/新版本/版本历史/XML/导入导出/模板/简易配置/模拟 | T05,T06 | 完成 |
| T08 | 实例运行时 | 发起幂等与业务防重、撤回、终止、详情、轨迹、我发起的、催办、显式迁移（dryRun） | T07 | 完成 |
| T09 | 任务运行时 | 待办/已办/角标、签收/释放、通过/驳回/退回、转办/委托/归还、加签/减签、评论、批量、下一节点 | T08 | 完成 |
| T10 | 消息与抄送 | 抄送我的、消息中心、已读、全部已读、站内通知落库 | T08 | 完成 |
| T11 | Outbox 与事件 | 台账/实例/Outbox 同事务写入；本地中继领取、重试、失败/死信字段；管理端重试 | T08 | 完成 |
| T12 | 管理运维 | 管理实例/作业/死信/审计日志/Outbox 重试/租户配置/健康检查；管理员操作审计 | T10,T11 | 完成 |
| T13 | 集成与可插拔 | 目录用户/角色/组织负责人端点与身份端口；服务目录；starter 自动装配与配置属性 | T07,T12 | 完成 |
| T14 | admin 前端 | 审批 API 封装、路由、我的待办/已办/我发起/抄送/消息、审批详情、管理员列表页、BPMN 设计器与流程回放 | T07~T12 | 完成 |
| T15 | mobile 前端 | 移动端审批待办/详情/通过驳回（共享同一 REST 与权限模型） | T14 | 未完成：仓库 `snail-platform-frontends/erp-frontend-mobile` 只有 README，没有可接入的移动端工程，本期仅交付管理端页面 |
| T16 | 工程校验与自检 | 后端 Maven `-DskipTests compile`、前端 `npm run typecheck` / `build`、代码审核与完成度清单 | T13~T14 | 完成（仅静态编译/类型检查；未执行测试与运行时验证） |

## 3. 关键实现决策

1. **引擎装配**：采用 `flowable-spring` 手动构建，不用 boot starter 自动配置；引擎在首次业务调用时用模块 `DataSource` 与事务管理器初始化，避免自定义模块 Flyway（ApplicationRunner）尚未执行时引擎查表失败。
2. **数据访问**：审批平台表使用 `ModuleDataSourceRegistry` 的 `JdbcTemplate` 与模块事务管理器；所有 SQL 显式参数化，所有租户数据 SQL 显式携带 `tenant_id`；平台表时间与人员字段服务层显式写入。
3. **租户模板**：系统模板 `tenant_id=0`，列表查询显式放开系统模板并做只读保护；其余领域查询强校验当前租户。
4. **版本不可变**：发布时校验通过才部署，写入 definition 时记录 XML 校验和与引擎 definitionId；在途实例继续使用原 definition，新发布不影响；迁移接口显式调用 Flowable `createChangeActivityStateBuilder`。
5. **权限双层**：控制器权限码由 `@RequiresPermission` 声明，服务层校验任务办理人/发起人/参与人或管理员；禁止信任请求中的租户/操作人。
6. **不执行测试**：本环境不运行后端单测与前端测试；编译/类型检查通过不等同于运行时验证，最终汇报如实列出未验证项。

## 4. 验收映射（本轮）

> 完成口径说明：本计划“完成”表示对应代码已落地并通过编译/类型检查，不代表已做运行时验证；T15 未完成，因此不能表述为本期全量范围交付完毕。

### 4.1 本轮执行记录（2026-12-30）

| 项目 | 结果 | 说明 |
| --- | --- | --- |
| 后端编译 | 通过 | `mvn -pl snail-platform-modules/snail-platform-support/snail-erp-approval/snail-erp-approval-starter -am -DskipTests -o compile -q` 退出码 0 |
| 前端类型检查 | 通过 | `npm run typecheck`（`vue-tsc --noEmit`）退出码 0 |
| 前端构建 | 通过 | `npm run build` 产出 `dist`，包含审批页面与 BPMN 设计器分包；环境 Node 20.18.0 低于 Vite 声明要求，构建有版本告警 |
| 模块边界 | 通过（检索） | `org.flowable` 导入仅位于 `infrastructure/flowable` 网关包 |
| 表结构 | 通过（静态） | V1 含 36 张 Flowable 引擎表；V2 含 14 张平台表 |
| 测试与运行验证 | 未执行 | 按用户指示本轮不执行测试；迁移、引擎启动、权限菜单、通知投递与完整业务闭环均未在真实环境验证 |

### 4.2 遗留与风险

1. **移动端未实现**：`snail-platform-frontends/erp-frontend-mobile` 仅有 README，无移动端工程，T15 未完成。
2. **权限目录未播种**：审批权限码已在接口/服务层声明，但本期未新增 IAM 权限码初始化或角色授权数据；接入真实环境前需登记权限码与菜单/路由授权。
3. **外部适配默认降级**：未提供宿主自定义的目录/业务数据/事件适配器时，用户/角色目录回退同库 IAM 快照或空结果；远程服务注册与 HTTP 投递依赖部署侧配置/实现，本期仓库未新增实际业务方接入。
4. **运行时未验证**：本轮未执行测试或启动验证；Flowable 引擎懒初始化、SQL 与隔离规则、异步执行器、迁移与驳回/加签边界需后续按测试用例验证。

| 要求 | 校验方式 |
| --- | --- |
| 详设 API 已落地 | 控制器映射清单对照开发计划与详设 6.6.2 |
| 详设数据模型已落地 | 迁移脚本含 14 张平台表 + 引擎表 |
| 引擎与审批领域隔离 | 检索 `org.flowable` 导入仅在 `infrastructure.flowable` |
| 后端可编译 | `mvn -DskipTests compile`（审批三模块及依赖模块） |
| 前端可构建 | `npm run typecheck`、`npm run build` |
| 安全底线 | 审查 BPMN/变量校验、租户作用域、权限注解、SQL 参数化 |
