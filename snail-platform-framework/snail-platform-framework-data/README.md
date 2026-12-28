# snail-platform-framework-data

![Java](https://img.shields.io/badge/Java-21-blue)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.3-6DB33F)
![MySQL](https://img.shields.io/badge/MySQL-8.4-4479A1)
![Flyway](https://img.shields.io/badge/Flyway-12.4.0-CC0202)
![MyBatis-Plus](https://img.shields.io/badge/MyBatis--Plus-3.5.19-2C2D72)
![License](https://img.shields.io/badge/License-MIT-green)

> 文档性质：详细设计与实现状态（V1.3，2026-12-23；对齐《snail-platform-framework 详细设计》V2.1 §7）。
>
> 当前实现状态：本文统一建设范围内的配置属性、Schema 注册、共享/独立模块数据源、本地事务、Flyway 迁移注册、MyBatis-Plus 持久化上下文与插件链、分页与安全排序、多租户行级隔离、表公共字段与审计填充、逻辑删除、乐观锁及运行观测均已有实现并登记自动装配。当前以 H2 完成 5 个测试类 17 项自动化测试并通过（`FrameworkDataIntegrationTest` 9 项、`DataObservabilityIntegrationTest` 3 项、`SortWhitelistTest` 2 项、`FlywayEmptySchemaIntegrationTest` 1 项、`SchemaBindingDataSourceGuardTest` 2 项）；真实 MySQL 8.4 Testcontainers 验收用例（包括并发迁移锁、执行计划与数据库权限隔离）因本地无 Docker 尚未执行，本文其余验收条目仍是待验基线，不代表已通过真实 MySQL 验收。Flyway 当前实现的两项残余限制见“Flyway 迁移治理 / 已知限制”。

Snail Platform ERP 的一服务一 Schema 数据访问基础设施。

`framework-data` 根据 `framework-bootstrap` 生成的 `DeploymentReport`，把各启用模块的逻辑 Schema 转成可用的模块级数据访问入口，负责模块数据源、事务管理器、Flyway 迁移、MyBatis-Plus 开发规范、表公共字段与审计填充、共享 Schema 的 `tenant_id` 行级隔离、连接池运行状态与真实 MySQL 集成验收。业务模块只面向自己的 Schema 编写实体、Mapper 与仓储，不自行创建迁移器，不切换其他模块的数据源。

- 所属工程：`snail-platform-erp`
- Maven 坐标：`com.snail:snail-platform-framework-data:1.0.0-SNAPSHOT`
- 基础包名：`com.snail.platform.framework.data`
- 版本策略：继承 BOM 的 `revision`
- License：[MIT](../../LICENSE)

## 目录

- [模块定位与作用](#模块定位与作用)
- [现状与统一建设范围](#现状与统一建设范围)
- [设计原则与职责边界](#设计原则与职责边界)
- [总体设计](#总体设计)
- [配置属性](#配置属性)
- [ModuleSchemaRegistry：Schema 解析](#moduleschemaregistryschema-解析)
- [模块数据源与本地事务](#模块数据源与本地事务)
- [Flyway 迁移治理](#flyway-迁移治理)
- [MyBatis-Plus 开发底座](#mybatis-plus-开发底座)
- [公共字段与审计填充](#公共字段与审计填充)
- [多租户数据隔离](#多租户数据隔离)
- [可观测性与运行治理](#可观测性与运行治理)
- [后续按需增强](#后续按需增强)
- [安全边界](#安全边界)
- [测试与验收标准](#测试与验收标准)
- [实施顺序与完成定义](#实施顺序与完成定义)
- [参考依据](#参考依据)

## 模块定位与作用

`framework-data` 不是业务 Repository，也不是一个通用 DAO 框架。它解决的是多模块单体或组合部署下最容易出错的“数据边界”问题：

| 场景 | 没有 framework-data 时 | 有 framework-data 时 |
| --- | --- | --- |
| 组合部署多个模块 | 每个模块自行配置 DataSource 与 Flyway，可能连错库、重复迁移 | 从 DeploymentReport 统一得到启用模块和 Schema，只处理启用模块 |
| 模块执行了未限定 Schema 的 SQL | 可能落到主库默认库或误操作其他模块的表 | 模块级数据源在借出连接时绑定自己的 Schema |
| 多个实例同时启动 | 同时执行同一模块的迁移，出现锁等待或失败 | 每个模块一条迁移链，按 Flyway 迁移锁串行，失败即停止启动 |
| 模块临时启用独立数据库 | 改业务代码或复制配置，容易漏改事务管理器 | 只增加部署配置，模块数据访问入口不变 |
| 分页、排序参数由前端传来 | 直接拼 `ORDER BY`、超大分页导致慢查询 | 统一归一化分页，排序字段来自白名单，插件限制单页条数 |
| 多租户共享同一 Schema | 业务依靠手写 `tenant_id` 条件，漏写即可能串租户 | `framework-security` 提供可信租户身份，`framework-data` 在 Mapper 层统一按 `tenant_id` 行过滤 |
| 连接泄漏、数据库不可用 | 只有业务报错，缺少池级指标与健康状态 | 连接池、迁移、事务与健康状态纳入统一观测 |

模块应提供的能力：

1. 模块配置与启动校验；
2. 从部署装配报告解析模块到 Schema 的映射；
3. 每模块逻辑数据源、JDBC 模板与事务管理器；
4. 每模块独立 Flyway 迁移执行与迁移治理；
5. MyBatis-Plus 插件、分页装配、自动填充、逻辑删除和类型约定；
6. 共享 Schema 多租户的 `tenant_id` 行级隔离与受控跨租户访问边界；
7. 连接池、迁移与健康状态的运行观测；
8. 统一公共字段、审计可信填充与受控回填；
9. 面向真实 MySQL 的集成测试基线和验收用例。

## 现状与统一建设范围

### 已有代码

| 项目 | 当前内容 |
| --- | --- |
| 依赖 | `framework-core`、`framework-bootstrap`、Spring Boot Autoconfigure、Spring JDBC、Spring Boot Flyway、Flyway Core、Flyway MySQL、MyBatis-Plus 3.5.19 及官方 JSqlParser 适配模块；观测可选依赖独立启停 |
| 自动装配 | 已登记并实现 `DataAutoConfiguration`（排在部署装配之后）、`SnailMybatisAutoConfiguration` 与按类路径/配置条件启用的 `SnailDataObservabilityAutoConfiguration` |
| 配置属性 | 已实现 `SnailDataProperties` 分层绑定与启动校验，覆盖 `snail.data.*`、模块覆盖/独立数据源、多租户和观测配置 |
| 业务能力 | 已有 Schema 注册、模块数据源与本地事务、Flyway 迁移注册、MyBatis-Plus 持久化上下文/插件链、分页与排序白名单、多租户行级隔离与受控跨租户入口、公共字段审计填充与受控回填、逻辑删除、乐观锁、类型处理及运行观测；具体业务 Mapper 与表仍归业务模块 |
| 自动化验证 | `FrameworkDataIntegrationTest` 9 项、`DataObservabilityIntegrationTest` 3 项、`SortWhitelistTest` 2 项、`FlywayEmptySchemaIntegrationTest` 1 项、`SchemaBindingDataSourceGuardTest` 2 项，共 5 个测试类 17 项 H2 测试通过；真实 MySQL 8.4 Testcontainers 用例尚未执行 |

### 统一建设范围

本次对第 7 章的建设内容统一设计、统一实现、统一验收，不再拆分交付批次。数据源与迁移底座、MyBatis-Plus 持久化、分页排序、多租户行级隔离、表公共字段与审计填充、逻辑删除、类型处理及运行观测均纳入本次范围，当前代码已完成主体能力并通过 H2 自动化验证；Flyway 的迁移执行时机与全局自动装配仍有已知限制（见“Flyway 迁移治理 / 已知限制”），不能视为已完全达到设计目标。在真实 MySQL 8.4 验收完成前，业务接入仍须按待验基线控制风险，不得把 H2 结果当成真实数据库验收结论。

| 建设方向 | 主要内容 |
| --- | --- |
| 数据源与迁移底座 | 配置属性、`ModuleSchemaRegistry`、模块数据源、本地事务管理器、Flyway 注册、启动失败定位、共享/独立数据源与真实 MySQL 8.4 集成验证 |
| 持久化与开发规范 | MyBatis-Plus 3.5.19 及官方 JSqlParser 适配模块、每模块 `SqlSessionFactory`、插件链、分页与安全排序、表公共字段与审计填充、逻辑删除、乐观锁、防全表更新、类型处理与主键约定 |
| 多租户与运行治理 | 可信 `TenantProvider` 与行级隔离、平台表白名单、受控跨租户访问、连接池可观测、健康检查、迁移与审计验证 |

以下内容经评估不纳入本次建设：

- 不引入 `dynamic-datasource` 的 `@DS` 任意切库与 `@DSTransactional` 跨模块本地事务；
- 不引入 ShardingSphere、Seata 作为本次依赖；
- 不启用 MyBatis-Plus 已弃用的 `IllegalSQLInnerInterceptor`、数据变动记录插件；
- 不提供 Flyway `clean`、自动 `repair`、自动 Undo 或跨库回滚；
- 不建设第二套 ORM、分页模型或通用 Repository 继承体系；
- 每租户独立 Schema/数据源路由、多子域 Schema 便捷入口、游标分页、批量/流式读写、独立运行账号与迁移账号、SQL 审计增强、按需分库分表等规模化能力，待有明确业务量或合规需求后按需立项，不作为本次建设的隐性待办。

## 设计原则与职责边界

### 设计原则

1. **装配报告是唯一事实源**：启用模块、Schema、迁移位置来自 `DeploymentReport` 及其启用模块的 `ModuleMetadata`，`framework-data` 不重新扫描 `snail-module.yml`，不复制依赖闭包与 Schema 独占校验。
2. **一个模块只使用自己的 Schema**：禁止跨 Schema 联表、跨服务外键、跨服务视图；需要跨模块数据时由业务经 Facade、领域事件或只读模型获取。
3. **默认共享、按需独立、绝不隐式切换**：默认复用主数据源连接池但强制模块 Schema；配置了独立数据源的模块使用自己的连接池与事务管理器。业务代码不得在运行期随机切换目标库。
4. **启动期快速失败**：配置错误、缺少数据源、Schema 冲突、迁移失败都在启动阶段暴露；不在请求期静默回退到默认库。
5. **本地事务边界清晰**：一个模块的写入及其 Outbox 可在同一个本地事务中提交；跨服务一致性使用领域事件、Outbox 或补偿，不提供跨模块 XA/本地事务。
6. **约定优先且可覆盖**：默认装配提供安全约定，应用可通过明确的 Bean 覆盖点替换分页装配器或审计主体提供者；不允许覆盖安全默认值的配置必须拒绝启动。
7. **只采用官方支持的能力**：优先使用 Spring、Flyway、MyBatis-Plus、HikariCP 的公开扩展点，不依赖已弃用插件或内部反射。
8. **租户隔离在数据访问层统一执行**：`framework-data` 只消费认证域提供的可信租户身份，在模块 Mapper 的持久化插件链中统一追加租户条件；不信任请求头、请求参数、业务 DTO 或线程名，不以业务手写条件代替统一过滤。

### 职责边界

| 模块 | 负责 | 不负责 |
| --- | --- | --- |
| framework-data | 模块 Schema 解析、数据源与事务管理、Flyway 注册、MyBatis-Plus 插件与分页装配、多租户 `tenant_id` 行过滤、数据访问观测 | 业务表、业务 SQL、领域校验、跨服务事务、登录认证、租户授权与更细粒度的数据权限策略 |
| framework-bootstrap | 模块元数据、依赖闭包、Schema 唯一性、DeploymentReport | 创建数据源、执行迁移 |
| framework-core | `PageQuery`、`PageResult`、`PageLimits`、`SnailClock`、通用枚举与异常契约 | MyBatis-Plus 类型、Spring JDBC、Flyway |
| framework-event | Outbox 表结构、事件发布、发布失败重试 | 模块业务数据源与迁移执行器 |
| framework-security | 认证、授权、用户与租户身份上下文、可信租户身份提供、细粒度数据权限 | 数据库连接、SQL 分页执行与租户行条件注入 |
| 业务模块 | 本模块表结构、迁移脚本、实体、Mapper、仓储、查询白名单、事务边界 | 其他模块 Schema、全局 Flyway 配置、跨模块数据源切换 |

## 总体设计

### 组件与职责

| 组件 | 主要职责 |
| --- | --- |
| `SnailDataProperties` | 绑定 `snail.data.*`；校验模块标识、Schema 覆盖、独立数据源完整性、连接池参数与多租户白名单 |
| `ModuleSchemaRegistry` | 从部署报告和配置生成不可变的模块到 Schema 映射；提供主 Schema 与全部 Schema 查询 |
| `ModuleDataSourceRegistry` | 创建并管理每模块的逻辑数据访问入口；管理共享模式包装与独立连接池生命周期 |
| `ModuleDataAccess` | 模块数据访问门面，暴露该模块的 `DataSource`、`JdbcTemplate` 与事务管理器 |
| `FlywayMigrationRegistrar` | 仅对启用的、有 Schema 且 migrations 非空的模块执行迁移；输出可定位结果 |
| `SnailMybatisAutoConfiguration` 等 ORM 组件 | 每模块 `SqlSessionFactory`/`SqlSessionTemplate`、插件链、Mapper 注册约定 |
| `PageAssembler` 与排序白名单 | 将 core 的 `PageQuery` 转为 MyBatis-Plus 分页对象，将结果转回 core 的 `PageResult`；只接受已声明的固定字段与方向 |
| `SnailTenantLineHandler`、`TenantTablePolicy`、`TenantProvider` | `TenantProvider` 提供当前可信租户身份；表策略维护平台表精确白名单；处理器为受保护表生成参数化 `tenant_id` 条件并交由租户拦截器改写 SQL |
| 审计填充组件与审计主体 SPI | 统一维护公共字段；从可信主体获取操作者 ID 与显示名，拒绝匿名或非法值，并对非实体写入要求受控审计入口 |
| 逻辑删除、类型处理、健康检查与指标组件 | 统一开发约定、扩展点及模块连接池、迁移、审计与应用数据访问健康状态 |

建议的包结构如下，实际类可按实现需要合并，但包职责不得交叉：

```text
com.snail.platform.framework.data
├── DataAutoConfiguration
├── config          # SnailDataProperties、配置校验
├── schema          # ModuleSchemaRegistry
├── datasource      # ModuleDataSourceRegistry、ModuleDataAccess、共享与独立数据源
├── migration       # FlywayMigrationRegistrar、迁移报告
├── mybatis         # MyBatis-Plus 集成、插件、分页装配、表公共字段与审计填充、类型处理
├── tenant          # TenantProvider、TenantTablePolicy、SnailTenantLineHandler
└── observability   # 健康检查、指标
```

### 启动时序

1. `framework-bootstrap` 完成模块元数据、依赖闭包与 Schema 独占校验，发布 `DeploymentReport`。
2. `DataAutoConfiguration` 在 `DeploymentAutoConfiguration` 之后装配，绑定并校验 `SnailDataProperties`。
3. `ModuleSchemaRegistry` 以 `DeploymentReport` 的启用模块顺序和 `moduleSchemas` 为基础，应用合法的部署级 Schema 覆盖，生成不可变映射。
4. `ModuleDataSourceRegistry` 创建各模块逻辑数据源与独立事务管理器；此阶段不执行任意业务 SQL。
5. `FlywayMigrationRegistrar` 在启用迁移时按启用模块顺序逐模块迁移；任一模块失败都会终止应用启动。
6. MyBatis-Plus 装配基于同一批模块数据访问入口创建模块级 `SqlSessionFactory`，不直接使用未限定 Schema 的主连接。
7. 启用多租户时，在模块持久化插件链前部装配 `TenantLineInnerInterceptor` 与 `SnailTenantLineHandler`；租户上下文缺失、无效或 SQL 解析失败时拒绝执行受保护表 SQL，不静默放行。
8. 应用就绪；健康检查、指标与日志反映各模块连接池和迁移结果。

> 说明：以上为设计目标时序。当前 `FlywayMigrationRunner` 为 `ApplicationRunner`，迁移实际在上下文 refresh 完成后执行，因此不能保证早于业务单例初始化或对外发布；具体差距及全局 Flyway 自动装配限制见下文“Flyway 迁移治理 / 已知限制”。

### 自动装配约束

- `DataAutoConfiguration` 必须排在 `DeploymentAutoConfiguration` 之后，当前已通过 `@AutoConfiguration(after = DeploymentAutoConfiguration.class)` 声明。
- 默认 Bean 使用 `@ConditionalOnMissingBean` 或明确的扩展点，允许应用替换分页装配器、审计主体提供者等安全扩展；数据源、事务管理器和迁移执行器不允许业务模块私自替换为其他模块的连接。
- MyBatis-Plus、监控等依赖相关装配必须带类路径条件与公开配置开关，缺少可选库时不导致基础 Schema/Flyway 能力失效。
- 应用已有主 `DataSource` 时共享模式复用该 Bean，不重新创建同名主数据源；模块独立数据源由本模块注册表持有，不注册为可直接按类型注入、可能被误当作主数据源的裸 Bean。

## 配置属性

### 属性清单

前缀为 `snail.data`。下列属性已由 `SnailDataProperties` 绑定并经启动校验；当前模块自动配置已消费其中的 Schema、数据源、迁移、多租户与观测配置。

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `snail.data.flyway-enabled` | boolean | `true` | 是否在启动时执行启用模块的迁移。关闭只跳过迁移，不关闭 Schema 注册与数据源能力 |
| `snail.data.tenant.enabled` | boolean | `false` | 是否启用共享 Schema 的 `tenant_id` 行级隔离；承载租户数据的部署必须显式开启，关闭仅用于尚未启用多租户的部署 |
| `snail.data.tenant.platform-tables` | `List<String>` | 空 | 不参与行级租户过滤的全局平台表精确白名单；不接受通配符、正则、重复项或 SQL 片段，普通业务表不得加入 |
| `snail.data.modules.<moduleId>.schema` | string | 空 | 部署级 Schema 覆盖；仅允许模块元数据恰好声明一个 Schema 时使用 |
| `snail.data.modules.<moduleId>.datasource.url` | string | 空 | 配置后该模块使用独立数据源；必须与账号、密码同时提供 |
| `snail.data.modules.<moduleId>.datasource.username` | string | 空 | 独立数据源账号 |
| `snail.data.modules.<moduleId>.datasource.password` | string | 空 | 独立数据源密码，必须由环境变量或密钥注入，不得明文提交 |
| `snail.data.modules.<moduleId>.datasource.driver-class-name` | string | MySQL 驱动 | 可选，本次只验证 MySQL 8.4 |
| `snail.data.modules.<moduleId>.datasource.pool.*` | Hikari 参数 | 仅独立数据源生效 | 包含最大连接数、连接超时、空闲超时、最大生命周期、泄漏检测阈值等；共享模式继承主数据源池配置 |
| `snail.data.migration.lock-retry-count` | int | 沿用 Flyway 默认值 | 多实例启动时的迁移锁重试次数，必须为非负数 |

`flyway-enabled` 存在但当前为 `false` 时，只表示“本次不迁移”；Schema 注册仍会校验。已发布版本脚本的校验和变化不能通过关闭开关来规避，重新开启迁移时仍必须通过 Flyway 校验。

### 配置示例

```yaml
snail:
  data:
    tenant:
      # 示例表名仅作说明，默认白名单为空；只列明无租户归属的平台表
      enabled: true
      platform-tables:
        - sys_dict
        - sys_config
    flyway-enabled: true
    modules:
      # 单 Schema 模块可在部署时覆盖元数据声明的 Schema 名
      snail-platform-hrm:
        schema: snail_hrm

      # 配置完整独立数据源：只影响该模块，业务代码无需改数据访问入口
      snail-erp-finance:
        datasource:
          url: jdbc:mysql://mysql:3306/snail_erp_finance?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC
          username: ${FINANCE_DB_USER}
          password: ${FINANCE_DB_PASSWORD}
          pool:
            maximum-pool-size: 20
            leak-detection-threshold: 30000
```

共享模式的 JDBC URL、账号与密码沿用应用主数据源配置，例如 `spring.datasource.*`；模块配置只声明必要的 Schema 覆盖，不重复维护主库凭据。`platform-tables` 示例仅表示无租户归属的全局平台表，实际部署必须按开启租户隔离的准确表名配置，不能把普通业务表或租户表加入白名单。

### 启动校验规则

- `modules` 中的键必须是 `DeploymentReport` 中已启用的模块 id；未知 id、拼写错误、已停用模块仍保留的配置都必须启动失败。
- `schema` 覆盖只允许存在于元数据恰好只有一个 Schema 的模块；多 Schema 模块、无 Schema 模块声明覆盖必须失败。覆盖名必须通过与 bootstrap 元数据相同的 Schema 命名校验。
- 应用覆盖后的有效 Schema 列表不得与其他启用模块重复。即使 bootstrap 基于元数据通过，data 仍要校验覆盖后是否产生新的重复。
- 一个模块的数据源配置必须是完整的独立数据源或完全没有数据源配置；只配置 URL、只配置账号或只配置密码均失败，不能与主数据源凭据“半拼接”。
- `modules.<id>.datasource.pool.*` 只能用于独立数据源；共享模式声明模块级池参数会被视为配置歧义并失败。
- 独立数据源池参数必须为正数，超时与生命周期关系要满足 HikariCP 约束；非法时抛出的错误必须包含模块 id 与属性名，不包含密码。
- 启用迁移但没有任何可用主数据源、且某模块没有完整独立数据源时，启动失败；没有可用主数据源但所有需要数据的模块都配置了独立数据源的情况必须通过测试，不能强制依赖主库。
- 多租户配置：`snail.data.tenant.enabled` 默认为 `false`，承载租户数据的部署必须显式开启；`snail.data.tenant.platform-tables` 默认为空，只允许精确的全局平台表名，拒绝通配符、正则、SQL 片段和重复项。开关与白名单在启动时固定，普通业务表和租户表不得加入白名单；详细隔离规则见“多租户数据隔离”。

## ModuleSchemaRegistry：Schema 解析

### 数据来源与覆盖规则

`ModuleSchemaRegistry` 只读，构建后被并发共享。数据来源按以下优先级合并：

1. 模块启用且配置了 `snail.data.modules.<id>.schema`，且该模块元数据只有一个 Schema：使用配置覆盖值；
2. 否则使用 `DeploymentReport.moduleSchemas()` 中该模块的原始 Schema 列表；
3. 多 Schema 模块的“主 Schema”取元数据声明的第一个 Schema，其他 Schema 仍可通过全部 Schema 查询获得；
4. 没有声明 Schema 的模块不拥有逻辑数据源，查询返回不存在。

Schema 覆盖不修改 `ModuleMetadata` 与 `DeploymentReport`，只影响 `framework-data` 的实际连接与迁移目标；因此覆盖逻辑必须在本模块单独完成重复校验，并在迁移日志中输出生效后的 Schema。

### 对外接口

| 方法 | 语义 |
| --- | --- |
| `boolean hasSchema(String moduleId)` | 模块已启用且有效 Schema 非空返回 `true`；未知、未启用、无 Schema 返回 `false`，不抛异常 |
| `String requirePrimarySchema(String moduleId)` | 返回模块主 Schema；模块未知、未启用或无 Schema 时抛出带 moduleId 的明确异常 |
| `List<String> requireSchemas(String moduleId)` | 返回模块全部有效 Schema 的不可变列表；用于多子域迁移和连接入口构造 |

约束：

- 返回的 Schema 顺序必须与部署配置的模块顺序、元数据声明顺序确定且稳定，不能依赖 `HashMap` 遍历顺序。
- `requirePrimarySchema` 不返回空串或 `null`，不能静默选择其他模块的 Schema。
- 业务模块只应使用自己的 moduleId 调用；架构测试应防止一个业务模块引用另一个业务模块的 `ModuleDataAccess`。

## 模块数据源与本地事务

### 两种部署模式

| 模式 | 触发条件 | 连接来源 | 隔离方式 | 生命周期归属 |
| --- | --- | --- | --- | --- |
| 共享主数据源模式 | 模块未配置独立数据源 | 应用主 `DataSource`，生产基线为 HikariCP | 每次借出连接后把连接设置为该模块的有效 Schema；模块连接包装器负责恢复后归还 | 不拥有主连接池，不关闭主数据源 |
| 独立数据源模式 | 配置完整 `datasource.url/username/password` | 由本模块为该模块创建的 HikariCP 连接池 | 独立连接池、独立凭据、独立事务管理器；建池时不设置 catalog，运行期连接由 `SchemaBindingDataSource` 在借出时切换到该模块 schema（空库首次启动迁移使用未绑定 Schema 的原始迁移连接） | 由 `ModuleDataSourceRegistry` 持有，应用关闭时优雅关闭 |

独立数据源模式的典型价值是强账号隔离、单独扩缩容或拆分到不同实例。没有这些需求时不要求每模块一个物理连接池。

### ModuleDataAccess

每个拥有有效 Schema 的启用模块对应一个 `ModuleDataAccess`，由 `ModuleDataSourceRegistry` 提供。它至少包含：

- `String moduleId()`：模块 id；
- `DataSource dataSource()`：只绑定该模块 Schema 的逻辑数据源；
- `JdbcTemplate jdbcTemplate()`：使用该模块逻辑数据源的模板；
- `PlatformTransactionManager transactionManager()`：只管理该模块数据源的 `DataSourceTransactionManager`。

业务模块不得通过类型注入拿到裸主 `DataSource` 后执行 SQL，也不得通过注册表取到本模块以外的访问入口。平台通过模块配置只引用自身 moduleId、架构规则与代码评审保证边界；`framework-data` 不尝试用 SQL 解析器猜测或阻止任意跨 Schema 引用。

### 共享模式的连接语义

1. 包装器在每次 `getConnection()` 后、交给 Spring JDBC、MyBatis 或事务管理器之前，将连接切换到该模块的有效 Schema。MySQL 使用 JDBC catalog 切库语义，不通过拼接用户输入 SQL。
2. 从底层共享池借出时记录原始 catalog/schema；包装连接的 `close()` 必须先恢复原始值，再归还底层连接，不能只依赖连接池碰巧重置。复用的连接下一次仍要重新设置，不能假设上次留下的 Schema。
3. 发生异常、连接已不可恢复或恢复 catalog 失败时，不得把一个 Schema 状态不明的连接健康归还池中；应驱逐/销毁该连接并保留原始异常信息。
4. `JdbcTemplate`、MyBatis `SqlSession` 与业务事务必须使用同一个模块级 `DataSource` 包装对象。事务开始后 Spring 绑定的连接由该事务管理器持有，事务内所有 Mapper 复用同一连接与 Schema。
5. 模块级连接已绑定目标 Schema，禁止通过连接执行顶层 `USE` / `SET SCHEMA|CATALOG|SEARCH_PATH|CURRENT_SCHEMA` 等切库 SQL（含多语句和注释绕过形式），并拒绝通过 `unwrap` 取出底层未受包装的 `Connection` / `Statement`；业务应只使用模块 `ModuleDataAccess` 暴露的数据源与模板。

### 事务约束

- 每个模块使用自己的 `DataSourceTransactionManager`；禁止使用仅指向主数据源的单全局事务管理器承载所有模块的数据访问。
- 模块 Service 的 `@Transactional` 必须绑定本模块的事务管理器；业务模块通过清晰命名的限界上下文配置和方法规范使用，不能依赖 Bean 注册顺序。
- 默认是单模块本地事务，传播行为保持 Spring 默认语义；不允许以 `@DSTransactional`、多数据源链式事务或 XA 模拟跨模块原子提交。
- 一个事务内调用另一个模块的数据访问不属于支持场景。代码审查与架构测试禁止业务模块在同一个写事务中直接调用其他模块 Mapper；跨模块写用本地消息表/Outbox 与领域事件保持一致。
- `framework-event` 的 Outbox 写入使用业务模块的同一事务管理器与数据源；事件模块通过 Spring 事务同步在提交成功后发布，提交失败或回滚时不得对外发布。Outbox 表仍由事件模块定义和迁移。
- 读多写少的只读场景可以使用同一模块入口并声明只读事务；本次不引入读写分离路由。

### 初始化与关闭

- 独立连接池在启动阶段按配置创建并使 Flyway 可使用；配置错误或连接池关键参数非法时尽早失败。
- 不主动关闭、重置或替换主数据源；共享包装器不拥有主池。
- 模块注册表实现应用上下文关闭回调，按确定的逆序关闭自己创建的独立连接池，等待活动连接归还并释放线程与资源；主数据源仍归 Spring Boot 管理。

## Flyway 迁移治理

### 执行流程

`FlywayMigrationRegistrar` 只在 `snail.data.flyway-enabled=true` 时执行，流程如下：

1. 应用在装配模块中关闭 Spring Boot 全局 Flyway 自动配置（`spring.flyway.enabled=false`），由本模块统一接管，避免主数据源被再次迁移。
2. 按 `DeploymentReport.enabledModuleIds()` 顺序遍历启用模块，仅选择同时满足“Schema 非空”和“migrations 非空”的模块。
3. 为每个选中模块创建独立 Flyway 实例：使用 `ModuleDataSourceRegistry.migrationDataSource(moduleId)` 返回的、未绑定目标 Schema 的迁移原始数据源，配合 `createSchemas(true)` 在空库首次启动时先创建 Schema 再执行迁移（运行期读写仍使用绑定 Schema 的模块逻辑数据源）；迁移位置取 `ModuleMetadata.migrations()`，Schema 列表取有效 Schema，默认 Schema 取主 Schema。
4. 校验迁移位置存在并执行迁移；历史表固定名为 `flyway_schema_history`，只位于该模块的主 Schema，不能使用公共默认 Schema 中的共享历史表。
5. 迁移成功后记录模块、Schema、脚本数量和耗时摘要；再处理下一模块。任何模块校验失败、脚本错误或权限不足立即中止整个启动。

对于多 Schema 模块，有效 Schema 全部参与建 Schema/迁移上下文，主 Schema 承载历史表；模块不得在迁移脚本中写死其他模块的库名。

### 已知限制（当前实现）

以下边界与《详细设计》第 7 章、12.1 的启动时序及自动装配目标仍有差距，当前代码未消除这些限制：

- **迁移执行时机**：`FlywayMigrationRunner` 当前实现为 `ApplicationRunner`（`Ordered.HIGHEST_PRECEDENCE`），在 `run()` 中调用 `FlywayMigrationRegistrar.migrate()`。`ApplicationRunner` 在 Spring 上下文 refresh 完成后才执行，因此迁移不能保证早于依赖数据库的业务单例初始化或对外发布；迁移强校验失败发生在 refresh 之后的启动回调阶段，而不是 refresh 阶段。迁移失败仍会使应用启动失败，但业务 Bean 若已在初始化阶段访问数据库，可能早于迁移完成。
- **全局 Flyway 自动装配**：Spring Boot 4.1.3 的 `FlywayAutoConfiguration` 默认启用（`spring.flyway.enabled` 缺省为 `true`），且不会因本模块提供 `FlywayMigrationRegistrar` 或 `FlywayMigrationRunner` 而自动退让。应用存在普通主 `DataSource` 且未显式关闭时，Boot 仍可能创建全局 `Flyway` 与 `FlywayMigrationInitializer`，造成重复默认迁移。当前要求消费应用显式配置 `spring.flyway.enabled=false`，由本模块接管；本模块未在自动装配中强制退让，也未代应用改写该配置。

### 迁移策略

| 项目 | 设计 |
| --- | --- |
| Schema 创建 | `.createSchemas(true)`；仅在有迁移的模块启动时创建缺失 Schema，不删除已有 Schema |
| 历史表 | 每模块在自身主 Schema 下使用 `flyway_schema_history`，禁止跨模块共用历史表 |
| 校验 | `validateOnMigrate=true`，已发布迁移脚本的校验和变化必须使启动失败 |
| 顺序 | 禁止 out-of-order，版本号按模块内递增；只允许有序向前迁移 |
| 缺失位置 | 配置了迁移位置但资源不存在时启动失败，不能把路径拼错当作“无迁移” |
| 破坏性操作 | 强制关闭 `clean`；不自动执行 `repair`；不向应用暴露清库 API |
| 多实例并发 | 使用 Flyway 自身迁移锁；通过 `lock-retry-count` 有界重试，锁竞争耗尽后使该实例启动失败，由编排系统重试，不允许跳过迁移继续提供服务 |
| baseline | 默认 `false`；存量数据库接管只能由明确的运维步骤或单独审批配置执行一次，不能在普通启动中自动 baseline 掩盖未执行的历史 |
| 空迁移 | 不创建 Flyway 实例、不自动建立空 Schema；若模块声明 Schema 却没有迁移且数据库不存在，首次访问失败。该规则需在模块元数据审查中保持明确 |
| 失败处理 | 任一模块失败即终止启动；日志和异常包含 moduleId、Schema、迁移位置/版本和原始原因，不包含数据库密码 |

### 脚本与变更规范

- 版本化脚本命名遵循 Flyway：`V<版本>__<描述>.sql`，放在模块元数据声明的 `classpath:db/migration/<schema>` 下；可重复脚本只在明确需要视图/函数刷新时使用。
- 已发布脚本不可修改，修正必须新增更高版本迁移；禁止直接编辑生产历史表或手工删改校验和。
- 变更要兼容滚动发布：先加可空列/新表/索引，再部署兼容写入与读取，最后清理旧列；删除或重命名不能与旧实例并存使用。
- 迁移账号与运行账号分离属于后续按需增强；本次使用模块数据源账号时必须保证其具备该 Schema 的 DDL 权限且没有其他模块 Schema 的权限。
- 开源 Flyway 的 Undo 不是默认可用的回滚能力。回滚以新版本补偿迁移、备份恢复和发布流程为主，不能设计为“自动执行反向脚本”。
- 迁移回调仅作为后续按需扩展点考虑，优先只做日志、审计或前置校验；不内置会清表、修改历史记录或绕过校验和的回调。具体回调使用 Flyway 公开回调接口，不自研替代迁移引擎。

## MyBatis-Plus 开发底座

本次统一建设已落地，MyBatis-Plus 由 BOM 管理为 3.5.19，并已引入分页、多租户拦截器所需的官方 JSqlParser 适配模块（版本同样由 BOM 管理）；模块自动配置已按类路径条件装配每模块 `SqlSessionFactory`、Mapper 注册及插件链，观测相关依赖仍为可选启停。

### 每模块独立的持久化上下文

- 每个有 Schema 的模块使用绑定自己 `ModuleDataAccess` 的 `SqlSessionFactory` 与 `SqlSessionTemplate`，禁止所有业务 Mapper 共享一个直接连主库的全局 `SqlSessionFactory`。
- Mapper 的扫描范围由业务模块显式声明，不通过模块 id 猜包名。业务模块的自动装配注册其 Mapper 基础包与 XML 位置，本模块校验其 moduleId 已启用且拥有 Schema 后创建对应的 Mapper 代理与模板。
- 单模块内的事务使用该模块事务管理器；MyBatis 会话参与 Spring 事务，`SqlSessionTemplate` 不自行提交或关闭属于事务的连接。
- 同一业务模块的 Mapper、XML、实体与仓储归业务模块所有；`framework-data` 只提供配置、插件与通用转换，不提供具体表操作。

### 插件链

按 MyBatis-Plus 官方建议顺序注册，租户拦截器位于乐观锁、防全表与分页之前，分页拦截器必须放在最后：

1. `TenantLineInnerInterceptor`（仅启用多租户时）：通过 `SnailTenantLineHandler` 按当前可信租户构造 `tenant_id` 参数化行条件；
2. `OptimisticLockerInnerInterceptor`：对使用版本字段的更新检查旧版本并在成功后递增；
3. `BlockAttackInnerInterceptor`：拒绝无条件全表更新与删除；
4. `PaginationInnerInterceptor`：方言为 MySQL，`maxLimit=200` 与 core 的 `PageLimits.MAX_PAGE_SIZE` 保持一致，最后注册。

多租户 `tenant_id` 行过滤由本模块的持久化插件链负责执行；`framework-security` 只提供可信租户身份，不重复注册数据层拦截器，更细粒度的数据权限仍由安全域与业务扩展。SQL 合法性、数据变动记录的两个官方已弃用插件不引入。业务若使用批量语句仍应遵守同样的租户、乐观锁、审计与边界规则，不能以绕过 Mapper 批量 API 为由跳过。

### 分页与排序

- **入口与契约**：分页查询参数实现 core 的 `PageQuery`，返回 core 的 `PageResult`。`PageAssembler` 是二者与 MyBatis-Plus `Page`/`IPage` 之间的唯一转换入口和出口；Controller 与业务服务不得暴露 `IPage`、`Page` 内部结构或可写 orders，分页归一化只复用 `PageLimits`，不新增第二套默认值或上限。
- **归一化与边界**：空 `PageQuery` 归一为第 1 页、每页 20 条；`pageNum` 为空或小于 1 重置为 1，`pageSize` 为空或小于 1 重置为 20，超过 200 截断为 200。`PaginationInnerInterceptor` 固定 MySQL 方言并显式 `maxLimit=200`、`overflow=false`：超过末页返回空 items 和真实 total，保留请求的归一化页码与页大小，不回退末页；`MAX_PAGE_SIZE` 不允许配置放大。
- **查询与回填**：分页先按归一化参数生成分页对象并执行 count 与列表；两者使用同一模块数据源、Schema、业务过滤、租户过滤和与排序无关的查询范围，不允许 count 漏条件。回填时以归一化值和 MyBatis-Plus 返回的 total 构造 `PageResult`；items 为空时返回不可变空列表，不返回 `null`；业务查询对象、实体与返回 DTO 不得泄漏 MyBatis-Plus 分页对象。
- **排序白名单**：每个分页查询显式声明逻辑排序字段到固定表别名/数据库列名的白名单映射及默认排序，`PageAssembler` 通过专用解析器产生 MyBatis-Plus `OrderItem`。只接受白名单中的固定列和 `asc`/`desc` 方向，字段与方向均需校验；未知字段、表达式、函数、原生 SQL 片段在查询前抛出参数异常；禁止将前端字符串、`OrderItem.column`、`QueryWrapper.last()` 拼入 SQL。
- **稳定顺序与多表**：排序白名单生成的 `ORDER BY` 末尾必须追加非空唯一主键作为终态排序键；业务排序已含唯一键时不重复追加，确保任意两条记录全序且翻页不重复、不遗漏。多表查询字段必须带固定别名，不能使用歧义列名；无法建立稳定唯一排序的查询不得开放页码分页。
- **适用范围**：自动分页只覆盖模块 `SqlSessionFactory` 下由 MyBatis-Plus 执行的 Mapper 查询；`JdbcTemplate`、原生 JDBC、批量、流式和导出不自动套用分页，必须显式限行、分批或有界写出，且不得以 `PageResult` 返回无界结果。后续按需的游标分页另立契约，不混入本期页码分页。

### 逻辑删除、主键与类型约定

- 全局逻辑删除字段基线为 `deleted`（0 未删除、1 已删除）；不删除权限、唯一索引与逻辑删除冲突由业务表设计明确处理，框架不自动物理删除恢复数据。
- 默认主键为数据库自增 `BIGINT`（`IdType.AUTO`），本次不引入 Snowflake workerId 运维；长整型主键在 HTTP JSON 边界按字符串输出由 web 协议约定统一处理。后续如引入分库分表需重新评审主键方案，业务不得自行混用主键策略。
- 提供 core `EnumValue` 到数据库值的 TypeHandler、UTC 时间类型与 JSON 字段 TypeHandler。字段级加密只在确有合规需求时以独立 TypeHandler 与密钥提供者 SPI 提供，必须说明密文无法直接范围/模糊查询，不能默认全字段加密拖慢普通检索。
- 业务审计事件不由已弃用的数据变动记录插件承担；需要留痕的业务变更走领域事件/Outbox 或明确的审计模型。

## 公共字段与审计填充

`framework-data` 统一规定业务表的公共审计字段，由 MyBatis-Plus 自动填充在持久化前维护。字段与列名固定如下，业务模块不得另建 `creator`、`create_by`、`created_at` 等同义列；时间统一使用 `SnailClock` 的 UTC 语义，人员统一取可信审计主体 SPI，禁止从请求头、请求参数或业务 DTO 获取审计身份。

| 字段 | 列名 | 类型（MySQL / Java） | 语义与写入规则 |
| --- | --- | --- | --- |
| 创建人 ID | `creator_id` | `BIGINT NOT NULL` / `Long` | 新增时写入当前可信操作者 ID；创建后不可变 |
| 创建人姓名 | `creator_name` | `VARCHAR(64) NOT NULL` / `String` | 新增时写入操作者显示名快照；创建后不可变，不随用户后续改名回写 |
| 创建时间 | `create_time` | `DATETIME(3) NOT NULL` / `Instant` | 新增时取 `SnailClock` 当前 UTC 时刻；创建后不可变 |
| 更新人 ID | `updater_id` | `BIGINT NOT NULL` / `Long` | 新增时等于 `creator_id`；每次更新写入最后一次操作的可信操作者 ID |
| 更新时间 | `update_time` | `DATETIME(3) NOT NULL` / `Instant` | 新增时等于 `create_time`；每次更新取 `SnailClock` 当前 UTC 时刻 |

- **适用范围**：所有模块的业务主表、子表、关联表与审计表必须包含五列；主键、租户键 `tenant_id`、乐观锁版本与逻辑删除标记按各自规则设计，不与五列混同。纯框架技术表（如 Flyway 历史表）不强制套用；系统任务生成的数据也须由显式系统主体填充，不得写入 `null`、匿名或占位用户。公共字段基线固定为上述五列，不要求 `updater_name`；业务确有直出更新人姓名等需要时可在自身表结构扩展，但不得替代或混用框架审计列。
- **新增填充**：普通模块 Mapper 新增时，`MetaObjectHandler` 在 SQL 执行前以同一次 `SnailClock` 快照写入五列：`creator_id=updater_id=当前可信操作者 ID`，`creator_name=该主体去除首尾空白后的显示名快照`，`create_time=update_time=当前 UTC 时刻`。主体 ID 必须有效，显示名必须非空且不超过 64 字符，不合法时在写入前失败，不得截断或写入匿名值。
- **更新填充**：每次更新强制将 `updater_id`、`update_time` 刷新为当前可信操作者与当前 `SnailClock` UTC 时刻；`creator_id`、`creator_name`、`create_time` 不进入可更新列，任何更新均不得改写。业务 DTO 不提供上述审计字段的可写入口，外部输入或实体上预置的审计值不得替代、阻止或覆盖框架写入的可信值。
- **绕过与受控回填**：仅经过实体填充的 MyBatis-Plus 写入受自动审计保护；仅 Wrapper 不经过实体的更新、自定义 SQL、批量脚本与原生 JDBC 不会自动获得填充，必须走框架提供的受控审计入口或显式传入可信主体与时刻，不能假定数据库自动维护。历史数据迁移、导入或修复需保留原始创建信息的，只能经受控维护入口并明确操作主体、用途与原因；存量表加列应先允许 `NULL`、完整回填后再设 `NOT NULL`，不得以 0、空串、匿名、任意默认时间或数据库默认用户冒充有效审计值。
- **时间与验证**：`create_time`、`update_time` 统一为 UTC 的 `DATETIME(3)`/`Instant` 语义，JDBC 连接、应用时钟与序列化按同一 UTC 约定解释，不用数据库当前时区作为业务时间来源。自动化测试固定 `SnailClock` 与审计主体，覆盖五列新增值、更新只刷新更新人/更新时间、创建信息不可变、外部审计值不得生效、系统任务显式主体、批量写入以及租户隔离下审计值仍归属当前租户。

## 多租户数据隔离

多租户数据隔离属于本次统一建设范围：`framework-data` 在共享 Schema 的业务表上以 `tenant_id` 做行级隔离，并将可信租户条件自动加入模块 Mapper 的数据访问 SQL。它不负责登录、令牌解析或租户授权；独立数据库或独立 Schema 的租户路由（每租户独立数据源）不在本次范围，留待后续按需单独立项。

- **身份与上下文**：`framework-data` 定义窄接口 `TenantProvider`，由 `framework-security` 或接入认证的适配层提供，唯一职责是返回已认证请求或受控任务绑定的当前租户 ID。本模块不读取请求头、请求参数、MDC、业务 DTO 或线程名作为租户来源；租户上下文缺失、为空、非正整数或未通过认证域的租户归属校验时，拒绝执行受保护表的 SQL，平台表白名单操作除外。认证、租户识别、登录人/法人等身份上下文仍归 `framework-security`，本模块只消费可信结果并执行数据隔离。
- **数据模型**：租户业务表统一使用 `tenant_id BIGINT NOT NULL` 保存租户归属，Java 侧映射为 `Long`，租户 ID 为正整数并由认证/租户域签发；审计表、关联表、子表与自建业务表不能例外。`tenant_id` 由框架从可信上下文填充，禁止普通业务 DTO 改写或跨租户转移。唯一约束必须包含 `tenant_id`（如 `UNIQUE(tenant_id, code)`），常用查询、关联与更新路径应建立以 `tenant_id` 为前导或可有效利用的复合索引；需在真实 MySQL 8.4 验证约束、执行计划和跨租户访问代价。
- **拦截与 CRUD**：启用多租户后，`SnailTenantLineHandler` 与 `TenantLineInnerInterceptor` 按插件链顺序位于乐观锁、防全表与分页之前，`getTenantId` 返回当前可信租户的参数化 `LongValue`，租户列固定为 `tenant_id`。SELECT、UPDATE、DELETE 自动追加当前 `tenant_id`，JOIN 与子查询中的每张受保护表分别追加；INSERT 的 `tenant_id` 由受控填充在持久化前写入，处理器必须保证即使实体或自定义 SQL 自带 `tenant_id` 也不能写入其他租户；更新语句不得修改 `tenant_id`。业务代码不得以手写租户条件作为唯一隔离手段。
- **绕过与访问边界**：开启后受保护租户表的业务读写只允许经模块 `SqlSessionFactory` 的 Mapper；业务不得使用 `@InterceptorIgnore`、`InterceptorIgnoreHelper`、原生 `SqlSession`、自建 JDBC/连接池、`QueryWrapper.last()`、字符串拼接或存储过程绕过拦截。`JdbcTemplate` 仅可用于平台表白名单表或框架内部运维，且不得访问租户业务表；审计、报表、导出等非 Mapper 通道须经受控执行入口或使用具备同等租户过滤的只读视图。SQL 解析失败、动态表名归属不可判定或疑似绕过时必须使查询失败，不得退化为无过滤执行；原生 JDBC 不能仅靠约定约束，须辅以 ArchUnit、代码评审与最小权限数据库账号。
- **平台表白名单**：`snail.data.tenant.enabled` 默认 `false`，仅用于尚未启用多租户的部署；承载租户数据的部署必须显式开启，默认关闭不代表可以免除隔离。`snail.data.tenant.platform-tables` 默认为空，只允许列明无租户归属的全局平台字典、系统配置或技术表的精确表名，不接受通配符、正则、SQL 片段，重复项启动失败；混合 SQL 只忽略白名单表，其他表仍追加过滤。白名单启动后固定且只读，不能由请求覆盖或动态扩大，其变更须经代码评审与受控配置发布；普通业务表、租户业务表及混合归属表不得加入。
- **后台任务与受控跨租户**：异步任务和事件消费不继承请求线程的租户上下文，必须从可信任务元数据恢复所属租户并显式绑定，执行结束或异常时在 `finally` 清理并恢复原上下文；无租户归属的全局任务只允许访问平台表，禁止以 `InheritableThreadLocal` 隐式传播。普通业务 API 不提供跨租户开关；运维、报表等确需跨租户时，操作者须经 `framework-security` 授权目标租户集合，通过 `framework-data` 的受控执行入口逐租户绑定可信上下文后调用普通 Mapper，不关闭拦截器，并记录操作者、目标租户、用途与结果审计；异常立即终止且不串租户。本次不启用 MyBatis 二级缓存；如后续启用，缓存键必须包含 `tenant_id`。
- **安全边界与验收**：`tenant_id` 行过滤是应用层逻辑隔离，不宣称数据库物理或权限隔离；DBA、迁移工具、备份恢复、导出同步等绕开应用 SQL 的通道需独立的最小权限账号、审批与审计，要求强隔离时使用独立 Schema 或数据源。更细粒度的法人、部门、客户或数据权限仍由 `framework-security` 的扩展点及业务实现，不混入 `tenant_id` 规则；业务不得以 Mapper 批量 API、自定义 SQL 或底层 `JdbcTemplate` 规避。日志、异常、审计和指标不得打印或返回其他租户敏感数据；多租户正确性须在真实 MySQL 8.4 上验证，不以 H2 或纯 Mock 代替 SQL 改写与约束测试。

## 可观测性与运行治理

### 连接池

- 共享模式继承 Spring Boot 主 HikariCP 配置；独立模式可为每个模块单独配置池大小、连接超时、空闲超时、最大生命周期与泄漏检测阈值。
- 开启 `leakDetectionThreshold` 时遵循 HikariCP 最低值约束（启用值不得低于 2000 毫秒），开发/测试可按需设置适合阈值，不能默认设为 0 后宣称具备泄漏检测。
- 逐池采集活跃连接、空闲连接、等待线程、连接获取耗时和获取超时等 Micrometer 指标；按模块标识池名，禁止所有独立池使用无法区分的默认名称。
- 为模块独立连接池和共享连接池提供健康检查。数据库不可达或必需迁移失败时标记为 `DOWN` 并影响 readiness，不以此使进程 liveness 反复重启陷入死循环；错误详情不能在公开健康端点泄露凭据。
- 上下文关闭时先停止接收新事务，等待归还并关闭独立连接池；关闭日志按模块输出结果。

### 日志与 SQL 观测

- 启动日志按模块输出：是否拥有 Schema、共享或独立数据源、有效 Schema、迁移启用状态、迁移脚本数量、耗时与结果。密码、完整 JDBC URL 中的凭据、SQL 绑定参数和敏感字段一律不输出。
- 慢 SQL、绑定参数与 SQL 审计默认不在生产常开；如后续需要 SQL 跟踪，优先使用可控的采样/低频开关并脱敏，不把完整请求参数、手机号、证件号或密文写入日志。
- 观测复用 Spring Boot Actuator 与 Micrometer 既有能力，不自研监控平台或分布式链路追踪；业务事件审计与运行日志分离。

## 后续按需增强

以下能力有明确规模或合规需求后单独立项，不作为本次统一建设的隐性待办：

- **多子域 Schema 便捷入口**：`ModuleSchemaRegistry.requireSchemas` 已保留一个模块多个 Schema 的表达能力；当一个服务确有财务、MOM 等子域分别使用独立 Schema 的需求时，再为模块内部按子域选择数据访问入口提供显式解析，禁止无约束地跨子域联表。
- **游标分页**：对大数据量深翻页提供基于稳定排序字段与唯一键游标的查询契约，避免大 offset 性能下降；页码分页继续服务后台小数据量列表，二者不互相伪装。
- **批量与流式读写**：统一批量插入/更新的分批大小、超时与回滚边界；大查询使用受控流式读取或结果处理器，设置资源上限，不在单个事务中无界逐行处理或导出。
- **账号分离**：为独立数据源增加仅用于迁移的 DDL 账号与运行期 DML 账号配置，密钥同样外部注入；共享模式不宣称具备账号隔离，若合规要求必须切到独立模式。
- **SQL 审计增强**：对高敏操作提供低频、脱敏的审计事件或受控 SQL 采样，并评估是否引入成熟观测库；不得恢复 MyBatis-Plus 已弃用的数据变动记录插件作为默认审计方案。
- **分库分表与分布式事务**：只有数据量、隔离等级或跨服务强一致场景达到评审门槛时才分别评估 ShardingSphere 与 Seata；引入前必须重新验证主键策略、迁移方式、测试和回滚方案，不能在本模块默默预埋。

## 安全边界

- Schema 隔离是应用层逻辑边界，不等于数据库账号的强制隔离。需要强隔离、不同连接池凭据或独立扩缩容时，使用独立数据源模式并给每模块最小权限账号。
- 共享模式下所有模块继承主数据源凭据，不能宣称“一个模块的账号无法访问其他模块 Schema”；部署文档必须明确该取舍，生产高隔离要求优先独立账号。
- 独立数据源密码只从环境变量或密钥管理注入，不写入 Git、文档示例或启动日志；配置属性输出时要掩码。
- 后续按需启用迁移账号/运行账号分离时使用最小 DDL 权限，迁移账号只拥有所需模块 Schema 权限；不得用超级账号作为默认生产配置。
- 共享 Schema 的 `tenant_id` 行过滤由 `framework-data` 在 MyBatis-Plus 持久化链路内执行，`framework-security` 提供可信租户身份并负责租户授权，更细粒度的数据权限与列级脱敏仍由安全域和业务负责。`framework-data` 不提供登录认证，也不把行过滤宣称为数据库物理隔离或可绕过的普通约定；业务必须遵守受保护的 Mapper 访问边界。

## 测试与验收标准

### 当前验证结果

- 已执行 `mvn -q -pl snail-platform-framework/snail-platform-framework-data -am test`，5 个测试类共 17 项通过，0 失败/错误/跳过：`FrameworkDataIntegrationTest` 9 项、`DataObservabilityIntegrationTest` 3 项、`SortWhitelistTest` 2 项、`FlywayEmptySchemaIntegrationTest` 1 项（空 Schema 库自动建 Schema 并迁移）、`SchemaBindingDataSourceGuardTest` 2 项（绑定连接拒绝切 Schema SQL 与 unwrap）。
- 租户与审计新增覆盖：平台表白名单仅放行当前有效 Schema 的未限定平台表，`other_schema.sys_dict`、带引号或库名限定的同名表仍按租户过滤，普通业务表不被误放行；实体缺少审计属性或创建审计属性只读时在写库前失败，数据库默认值不生效，公共父类继承的审计属性仍可正常新增、刷新更新人/更新时间且创建信息不可变。
- 排序与观测：`SortWhitelistTest` 覆盖唯一键限定名/非限定名及大小写判重、缺唯一键时仍追加终态排序键；连接池 gauge 在模块或连接池状态不可读时返回 `NaN`，不再误报为 `0`，真实可读值仍返回实际值。Hikari 可读值及观测自动装配由 `DataObservabilityIntegrationTest` 覆盖，未知值 `NaN` 尚无独立专门单测。
- 已覆盖正常 CRUD/乐观锁/逻辑删除、租户行过滤、受控跨租户切换与审计、受控审计维护、连接池观测/健康状态、空库建 Schema 迁移、绑定连接切库/解包守卫及运行时配置校验等 H2 自动化路径；这些结果不等同于下方全部验收标准通过。
- 未执行项：真实 MySQL 8.4 Testcontainers 建库/迁移/多实例锁、真实执行计划与权限隔离、连接泄漏阈值实测等。本地无 Docker CLI，须在具备容器环境后按下方真实数据库验收用例继续验证。

### 测试分层

- 纯单元测试：配置校验、Schema 覆盖与枚举映射、分页归一化与安全排序、租户条件构造与平台表白名单、审计填充、插件注册顺序。
- Spring 自动装配测试：`DataAutoConfiguration` 排在部署装配之后；无主数据源但所有模块独立时可用；主数据源存在时保留用户 Bean；不存在重复注册默认数据源；多租户开关默认关闭、开启时装配 `TenantLineInnerInterceptor` 且顺序正确。
- MySQL 8.4 Testcontainers 集成测试：不允许只用 H2 或 mock DataSource 验收 DDL、Schema 切换、Flyway、锁行为与多租户 SQL 改写。容器测试复用 `framework-test` 的 MySQL 生命周期设施；该设施未完成前测试自身提供最小容器配置，不复制业务规则。

### 验收标准：数据源、事务与迁移

1. `snail.data.flyway-enabled=true` 且启用 hrm、purchase、common 时，各自 Schema 创建成功，`flyway_schema_history` 只分别位于各自主 Schema，反复启动不重复迁移。
2. 未启用模块不创建 Schema、不执行迁移；启用但 migrations 为空的模块被跳过且不报错；有 Schema 但无迁移不会自动建空库。
3. 两个模块声明同一 Schema 或覆盖后产生重复，启动失败；配置未知/未启用模块、非法 Schema 名、非法多 Schema 覆盖也启动失败。
4. 一个模块配置独立 MySQL 数据源后，仅该模块的连接、迁移和历史表位于独立实例/库，其余模块仍使用共享主数据源和原 Schema；独立池关闭时不影响主数据源。
5. 共享模式下交替使用多个模块的数据源，每次 Mapper/JDBC 访问都落在自己 Schema；`close()` 后主数据源原始 catalog 被恢复，不把上一模块 Schema 泄漏给下一个借出者，包括查询异常路径。
6. 事务提交、回滚后连接正确归还；回滚不会残留未提交数据；事务内多次 Mapper 调用使用同一 Schema 和同一连接。
7. 多实例并发迁移同一模块时只有一个执行迁移，其余等待后识别已应用；等待超时或迁移脚本错误导致对应实例启动失败，并能在日志中定位模块与 Schema。
8. 修改已执行脚本的校验和在下次启动失败；禁用迁移后重新启用仍会失败，不因 `flyway-enabled=false` 被静默修复。
9. 无主数据源但所有需要数据的启用模块均配置独立数据源时可启动；某模块既无独立数据源又无主数据源时启动失败并指明模块。
10. 启动失败信息不复述数据库密码；配置 Tomcat/连接池默认日志时也不输出凭据。

### 验收标准：持久化、多租户、审计与观测

1. 每个启用模块的 Mapper 经自己的 `SqlSessionTemplate` 访问对应 Schema，未配置独立数据源的模块不会被误连主库默认 Schema。
2. 分页参数按 core 规则归一化，单页不超过 200；空查询、空/非法页码与页大小、超上限和超末页均符合设计，越界返回空 items 与真实 total；返回 `PageResult.items` 不可变且不泄漏 `IPage` 类型；count 与列表使用相同业务、租户与排序无关的过滤范围。
3. 排序仅接受查询声明的白名单字段与 `asc`/`desc`；非法字段、方向、表达式、函数或原生 SQL 在查询前失败；稳定排序末尾追加非空唯一主键，多表字段固定别名，无法稳定唯一排序的查询不开放页码分页。分页自动装配仅作用于 MyBatis-Plus Mapper，其他通道不自动分页。
4. 插件只包含已选插件，顺序为租户（启用时）、乐观锁、防全表、分页最后；版本字段更新成功后递增、旧版本更新受影响行数不符预期；无条件全表更新/删除被拦截。
5. 启用多租户后，同一 Mapper 的 SELECT、UPDATE、DELETE、JOIN、子查询、批量与分页 count/列表均只作用于当前租户；INSERT 的 `tenant_id` 由可信上下文填充，实体或自定义 SQL 不能写入其他租户，UPDATE 不能修改 `tenant_id`；租户过滤在分页前生效。
6. 多租户上下文缺失、空、非正整数、SQL 解析失败或试图绕过受保护表时执行失败；`@InterceptorIgnore`、原生 `SqlSession`、自建连接池、`QueryWrapper.last()`、字符串拼接等绕过路径不得被当作合法租户条件。`JdbcTemplate` 不得用于受保护租户业务表。
7. 平台表白名单仅忽略列明的全局平台表，混合 SQL 中的其他表仍追加租户过滤；非法白名单、通配符、重复项或普通业务表进入白名单时启动失败；异步任务与线程复用场景不串租户，受控跨租户访问逐租户绑定并完整审计，日志、异常与指标不泄漏其他租户数据。
8. 所有业务表具备 `creator_id`、`creator_name`、`create_time`、`updater_id`、`update_time` 五列；新增以同一 `SnailClock` 快照填充五列，更新只刷新更新人 ID 与更新时间，创建人 ID、创建人姓名、创建时间不可变；外部输入或实体预置审计值不得替代可信值，系统任务使用显式可信主体，显示名非法时写入前失败；仅 Wrapper 更新、自定义 SQL、批量脚本与原生 JDBC 须经受控审计入口或显式可信值，历史回填不得冒充有效审计信息。
9. 逻辑删除记录在普通查询不可见；唯一索引/恢复策略的示例测试与业务约定一致。
10. 开启泄漏检测时测试能观察到超阈值未归还连接的告警；连接池指标可按模块区分；数据库不可用时健康检查为 `DOWN` 而不泄漏密码。
11. 多租户唯一约束、执行计划、SQL 改写与跨租户访问代价在真实 MySQL 8.4 上验证，不以 H2 或纯 Mock 替代；应用退出时所有独立连接池完成关闭，无新增活动线程泄漏，共享主池由 Spring 关闭且不被重复关闭。

## 实施顺序与完成定义

1. **配置与 Schema**：实现 `SnailDataProperties` 的分层绑定与启动校验、`ModuleSchemaRegistry`；以不连接数据库的单元测试和自动装配测试锁定 Schema 映射、覆盖、重复与错误路径。
2. **数据源与事务**：实现共享模式连接包装与连接恢复、独立 HikariCP 数据源、`ModuleDataAccess`、每模块事务管理器与关闭生命周期，并验证共享主池不被关闭。
3. **Flyway**：实现 `FlywayMigrationRegistrar`，关闭 Boot 全局 Flyway 自动配置，用真实 MySQL 8.4 Testcontainers 验证每模块建库、历史表隔离、重复启动、并发迁移与失败定位。
4. **ORM 与分页**：实现每模块独立的 MyBatis-Plus 持久化上下文、显式 Mapper 注册、完整插件链、`PageAssembler`、排序白名单、逻辑删除、乐观锁、防全表更新、类型处理及相应集成测试。
5. **表公共字段与数据规则**：落地公共字段的五列审计字段、可信审计主体 SPI、`MetaObjectHandler` 新增/更新填充、创建字段不可变、UTC 时间与系统主体约定，并覆盖批量写入与受控回填的审计测试。
6. **多租户数据隔离**：实现可信 `TenantProvider`、`TenantTablePolicy` 与 `SnailTenantLineHandler`，将租户拦截器按序接入模块插件链；覆盖插入、查询、更新、删除、关联与分页的租户过滤、平台表白名单、受控跨租户执行与上下文恢复，并用真实 MySQL 8.4 完成集成与负向测试。

本次统一建设不按阶段拆分完成定义：代码、自动配置登记、单元/自动装配/真实 MySQL 集成测试、敏感配置掩码与文档一致必须全部完成；只有接口、单个纯逻辑单测或部分能力通过均不算完成。

## 参考依据

### 项目内依据

- 《snail-platform-framework 详细设计》V2.1 §7（framework-data 模块定位与统一建设范围、Schema 解析、模块数据源与本地事务、Flyway 迁移治理、MyBatis-Plus 开发底座、公共字段与审计填充、分页与排序、多租户数据隔离、运行治理与统一验收基线）：[snail-platform-framework-详细设计.md](../../docs/项目建设/模块详细设计/snail-platform-framework-详细设计.md)
- 模块元数据校验、`DeploymentReport`、Schema 独占校验：`snail-platform-framework-bootstrap` 源码及其 [README](../snail-platform-framework-bootstrap/README.md)
- 分页契约与边界：`framework-core` 的 `PageQuery`、`PageResult`、`PageLimits`
- 版本管理：[snail-platform-bom/pom.xml](../../snail-platform-bom/pom.xml) 中 Java 21、Spring Boot 4.1.3、MyBatis-Plus 3.5.19、Flyway 12.4.0、Testcontainers 2.0.5

### 外部依据（查阅日期 2026-12-23）

- MyBatis-Plus 官方：[插件主体](https://baomidou.com/plugins/)、[分页插件](https://baomidou.com/plugins/pagination/)、[多租户插件](https://baomidou.com/plugins/tenant/)、[自动填充字段](https://baomidou.com/guides/auto-fill-field/)
- [HikariCP 官方仓库与配置说明](https://github.com/brettwooldridge/HikariCP)
- [Flyway Callback Events](https://documentation.red-gate.com/flyway/reference/callback-events)
- [Testcontainers for Java：MySQL Module](https://java.testcontainers.org/modules/databases/mysql/)
- [baomidou/dynamic-datasource](https://github.com/baomidou/dynamic-datasource)：仅用于评估数据源上下文、连接释放与事务绑定机制；本模块不引入其任意切库或跨模块事务能力

## License

[MIT](../../LICENSE)
