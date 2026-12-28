# Snail Platform 事件与事务性 Outbox

本模块提供事务性事件发布、本地订阅的 Outbox/Inbox 投递、失败重试与死信治理，以及可选的观测装配。它是模块化单体内部的事件基础设施，不直接发送外部 MQ 消息。

## 依赖与自动装配

- 编译与运行基线：Java 21、Spring Boot 4.1.3（由 `snail-platform-bom` 管理）；必需的模块依赖为 `framework-core`、`spring-boot-autoconfigure`、`spring-boot-starter-jdbc`。
- 可选依赖：`framework-data`、`framework-security`、`framework-i18n`、`spring-boot-starter-actuator`。缺省自动装配只建立编解码器、订阅注册表和 UTC 时钟；Outbox 发布器、中继、清理器及恢复服务需要 `framework-data` 提供按模块注册的 `ModuleDataAccess` 资源。
- `SnailEventAutoConfiguration` 在数据、安全和 i18n 自动装配之后加载；存在可选模块时分别适配模块数据源、当前租户/显式系统身份和当前 Locale。观测装配 `SnailEventObservabilityAutoConfiguration` 在事件装配之后加载，仅在 Actuator 健康接口和 Micrometer 都存在时生效。
- 应用关闭 `snail.event.enabled` 可停用模块；`snail.event.relay.enabled=false` 只停用内置轮询（仍可手工调用中继），`snail.event.cleanup.enabled=false` 停用清理。

## 接入方式

1. 在业务模块注册给 `framework-data`，并在 `snail.event.modules` 显式启用；声明了 `EventSubscription` Bean 的模块会自动加入启用集合，未注册的模块会在启动时被拒绝。
2. 在**每个启用模块自己的逻辑数据库**中通过模块迁移执行本模块提供的 `META-INF/snail-event/outbox-mysql.sql`；有本地订阅的消费模块还需执行 `META-INF/snail-event/inbox-mysql.sql`；使用默认死信审计出口时，持有 Outbox 的生产者模块还需执行 `META-INF/snail-event/recovery-audit-mysql.sql`。脚本权限、表名或必需列不正确时，启动校验会失败。脚本是 MySQL 8.4 目标的建表 DDL，本模块不自动执行迁移，也不会为历史表自动修改 collation 或加列。
3. 业务发布时从 `EventPublisherFactory.forModule(moduleId)` 取得发布器，在绑定**同一模块数据源**的读写事务中调用 `publish(EventEnvelope)`。Outbox 事件、匹配消费者的投递任务与业务数据同事务提交/回滚；没有本模块活动事务、只读事务或缺少可信租户上下文时拒绝发布。
4. 本地消费方声明 `EventSubscription<T>`，实现 `moduleId()`、稳定的 `consumerName()`、精确事件类型/主版本/载荷类型及 `onEvent`。处理器和 Inbox 幂等写入在同一模块事务中；抛出 `EventPermanentException` 直接把投递置为死信，其它普通异常按退避重试。发布不直接调用订阅者。
5. 需要人工处置死信时，应用提供 `EventRecoveryAuthorizer`；审计出口可由应用自定义 `EventRecoveryAuditSink` 覆盖，未提供时由自动配置注册 `JdbcEventRecoveryAuditSink`，在生产者模块当前事务内写入 `event_recovery_audit`。授权器或审计出口缺失时 `EventRecoveryService` 的 requeue/skip 失败关闭。恢复与跳过会写审计，审计失败时连同状态迁移一起回滚；非 DEAD 状态或并发下未命中的状态迁移会被拒绝。

## 主要契约

- 事件类型必须匹配 `snail.<service>.<aggregate>.<event>.v<major>`，主版本为正整数且与类型后缀一致；事件 ID 为 UUID，租户事件须带正数 `tenantId`，全局事件不得带租户；Locale 为可规范回读的 BCP 47 且拒绝 `und`/`root`。发布器只信当前可信上下文，用其 traceId、Locale 和租户覆盖调用方信封对应字段，序列化时冻结载荷并校验大小上限。
- Outbox 投递以 `(event_id, consumer_name)` 唯一定位。领取通过数据库条件更新和租约 owner/期限栅栏，多实例可竞争同一任务但同一时刻只有一个持有者生效；同消费者同聚合存在更早的未终结投递时不会越过，保证提交顺序。租约过期的 PROCESSING 任务可被重新领取。任务处理期间由后台续租线程按租约时长的三分之一周期续期（使用生产者模块独立短事务），避免长任务因租约过期被其他 worker 重领；续期同样受 owner/lease 栅栏校验，处理结束或中继关闭时取消并清理续租调度。续期失败不打断业务处理，状态回写仍由 owner 栅栏保护。
- 每次领取计入一次尝试；失败按指数退避写 `RETRY_WAIT`，达到最大尝试次数或永久错误进入 `DEAD`。事件消费端若抛出 JVM `Error`（包括经 `CompletableFuture` 包装的 `CompletionException` cause 链）会标记当前投递失败为死信并向上传播致命错误，不参与普通重试；流中断时保留中断标记。Inbox 以事件 ID 去重，重复投递不重复执行已成功处理的订阅。
- 清理只处理超过保留期的 `COMPLETED`/`SKIPPED` 投递及其事件，并在事务中先锁事件、确认所有投递均已终结且过期后按子行到父行删除；同时存在未终结或未过期的投递时保留父事件。Inbox 按保留期分批条件删除。新写入、重试和重新领取不会被已删除的终态记录误匹配；若事务锁定冲突则整批回滚等待下轮。清理是保守分批的，不承诺单轮清空全部过期数据。Inbox 保留期必须覆盖 Outbox 终态保留期加最坏重试窗口，确保 Outbox 事件被清理前幂等记录仍然存在；在保留期内重放同一事件 ID 仍被 Inbox 去重，Inbox 记录过期清理后同一事件 ID 不再具备去重能力（事件 ID 契约上为一次性 UUID，不应被重新发布）。
- 观测提供各模块积压/最老任务指标和健康状态；健康项包含中继启用、轮询状态、最近成功轮询时间、最老待处理年龄、DEAD 数及存储/领取错误。最近成功时间只在完整成功一轮后更新；领取失败会保留上次成功时间并直接使健康状态变为 DOWN。指标标签只包含有界的模块与状态值，不包含事件载荷或用户数据。

## 配置

前缀为 `snail.event`。时长使用 Spring Boot 的 Duration 语法；所有时长必须为正且不超过 3650 天，`relay.poll-interval` 不超过 1 小时。

| 配置 | 默认值 | 约束/说明 |
| --- | --- | --- |
| `enabled` | `true` | 是否启用本模块自动装配 |
| `modules` | 空 | 显式启用的模块 ID，非空且不超过 64 字符、不可重复 |
| `max-payload-bytes` | `262144` | 序列化后 UTF-8 载荷字节上限，范围 1 ~ 4194304 |
| `relay.enabled` | `true` | 是否启动内置轮询工作器 |
| `relay.poll-interval` | `1s` | 正时长且不超过 1 小时 |
| `relay.batch-size` | `50` | 单次候选领取上限，1 ~ 500 |
| `relay.worker-count` | `4` | 本实例并发分发线程数，1 ~ 32 |
| `relay.lease-duration` | `30s` | PROCESSING 租约时长，正时长且不超过 3650 天 |
| `retry.max-attempts` | `8` | 单投递总尝试次数，1 ~ 100 |
| `retry.initial-backoff` | `1s` | 首次失败后的等待基数，正时长且不超过 3650 天 |
| `retry.max-backoff` | `5m` | 退避上限，正时长且不超过 3650 天且不小于 initial-backoff |
| `retry.multiplier` | `2.0` | 有限数值且大于 1 |
| `cleanup.enabled` | `true` | 是否启用后台历史清理 |
| `cleanup.terminal-retention` | `7d` | 终态 Outbox 记录保留时长 |
| `cleanup.inbox-retention` | `30d` | 已完成 Inbox 幂等记录保留时长，必须不小于 `terminal-retention + (max-attempts - 1) × max-backoff` |
| `cleanup.batch-size` | `500` | 每模块单轮清理的行数上限，1 ~ 10000 |

配置在启动绑定时校验，组合约束不满足时阻止启动。校验使用 `(maxAttempts - 1) × maxBackoff` 作为最坏重试窗口上界，实际退避受 initial-backoff、multiplier 和 max-backoff 共同限制。

## 数据库与兼容性

- 表脚本采用 MySQL 8.4 语法：时间为 UTC `DATETIME(6)`，载荷为 JSON；`outbox_delivery.consumer_name` 与 `event_inbox.consumer_name` 使用 `utf8mb4_0900_as_cs`，使数据库主键与 Java 注册表的区分大小写语义一致。MySQL 默认 `utf8mb4_0900_ai_ci` 会让仅大小写不同的消费者名在主键处冲突；已存在的旧表需由部署迁移显式转换该列，不能靠本模块启动校验修复。
- 清理使用单表条件删除，不采用 MySQL 不支持的“从同一张表子查询后删除”写法；修复旧实现可能触发的 MySQL ERROR 1093。其正确性依赖模块迁移提供的事件/投递外键约束，以及在同一事务中对父、子行的条件锁定删除。死信审计表 `event_recovery_audit` 同样由生产者模块迁移建立，默认 JDBC 审计出口只在生产者模块自己的读写事务内写入。
- 模块 SQL 针对 MySQL 8.4 编写，未在本仓库自动化测试中启动真实 MySQL 8.4。自动化验证使用内存 H2（MySQL 兼容模式、排除 Docker），只能证明 JDBC 行为、条件更新与 SQL 形态；不能替代 MySQL 对锁竞争、隔离级别、字符集排序、外键级联和 DDL 迁移的真实验收。

## 自动化验证与尚未验证项

在仓库根目录运行本模块及其依赖的测试（H2 内存数据库）：

```powershell
mvn -pl snail-platform-framework/snail-platform-framework-event -am `
  -Dtest=OutboxIntegrationTest,OutboxRepositoryCleanupSqlTest,EventSchemaCollationTest,EventObservabilityTest,EventCleanupWorkerTest,SnailEventAutoConfigurationTest `
  -Dsurefire.failIfNoSpecifiedTests=false test
```

覆盖内容包括：Outbox 与本地订阅/Inbox 的事务原子性、重复投递幂等、领取竞争与租约、长任务租约续期、同聚合顺序、退避和死信、永久错误、恢复/跳过及默认 JDBC 审计（含审计失败回滚与无事务拒绝）、致命 `Error`（含 `CompletionException` 包装）终止、清理 SQL 形态/终结保留行为、Inbox 保留期校验与清理后重放边界、消费者名排序规则 DDL、Locale 契约、自动装配配置校验与默认审计出口装配/覆盖、清理工作器生命周期与观测/健康。

**尚未完成/不得据此宣称生产验收通过的事项：**

- 未运行真实 MySQL 8.4 的建表、迁移、事务隔离、锁竞争、清理并发、字符集和错误码回归；未做真实多实例长时间竞争/故障恢复与性能压测。
- 未对存量数据库自动迁移表结构或 collation；上线前需确认各业务模块已正确应用对应迁移。
- 自动装配提供默认可观测指标/健康检查与默认 JDBC 审计出口，但指标后端、告警阈值、事件治理授权器及各模块审计表迁移由应用配置并验收；审计记录的应用层查询与留存策略不在本模块范围。
- 默认多实例领取、同聚合串行和清理正确性依赖数据库约束和事务语义；部署方不得绕开模块外键/主键/隔离级别要求自建表。
