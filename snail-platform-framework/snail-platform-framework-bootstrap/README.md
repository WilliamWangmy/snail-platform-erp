# snail-platform-framework-bootstrap

![Java](https://img.shields.io/badge/Java-21-blue)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.3-6DB33F)
![License](https://img.shields.io/badge/License-MIT-green)

Snail Platform ERP 的框架启动期装配与校验模块。

`framework-bootstrap` 在应用启动时读取各服务 Starter 的模块元数据（`META-INF/snail-module.yml`），核对部署配置中声明的启用模块清单，校验依赖闭包、循环依赖、Schema 归属与运行模式配置，并生成部署装配报告；同时统一创建应用级 `ContextPropagator`，收集各能力模块提供的上下文快照提供者。它把“装错模块、漏依赖、重复占 Schema、配置写错”等问题从运行期提前到启动期暴露。

- 所属工程：`snail-platform-erp`
- Maven 坐标：`com.snail:snail-platform-framework-bootstrap:1.0.0-SNAPSHOT`
- 基础包名：`com.snail.platform.framework.bootstrap`
- 版本策略：继承 BOM 中的 `revision`
- License：[MIT](../../LICENSE)

## 目录

- [模块定位与作用](#模块定位与作用)
- [功能一览](#功能一览)
- [模块依赖关系](#模块依赖关系)
- [快速开始](#快速开始)
- [包结构](#包结构)
- [模块元数据格式](#模块元数据格式)
- [配置属性](#配置属性)
- [功能说明](#功能说明)
  - [元数据加载与校验](#元数据加载与校验)
  - [依赖闭包与循环依赖校验](#依赖闭包与循环依赖校验)
  - [Schema 独占校验](#schema-独占校验)
  - [部署装配与报告](#部署装配与报告)
  - [能力与降级信息](#能力与降级信息)
  - [启动失败与降级场景](#启动失败与降级场景)
  - [通用上下文传播装配](#通用上下文传播装配)
- [依赖说明](#依赖说明)
- [职责边界](#职责边界)
- [构建与验证](#构建与验证)
- [License](#license)

## 模块定位与作用

`framework-bootstrap` 是框架启动期的“装配检查员”：

- 读取所有服务 Starter 的模块元数据；
- 校验 `application.yml` 中启用的模块是否真实存在；
- 校验强依赖是否缺失、弱依赖是否降级、是否存在循环依赖；
- 校验多个模块是否重复占用同一个数据库 Schema；
- 校验调用模式、事件模式、网关形态等部署配置；
- 汇总模块能力与降级能力，输出启动装配报告；
- 校验失败时在启动阶段快速失败，避免带病运行。
- 收集容器内全部上下文快照提供者，创建应用唯一的通用上下文传播器。

它不承载业务逻辑，不创建业务 Bean，也不连接数据库或消息队列。

### 作用示例

| 场景 | 没有 bootstrap 时 | 有 bootstrap 时 |
| --- | --- | --- |
| 采购模块缺少强依赖 MDM | 应用可能正常启动，直到执行业务才报空指针或表不存在 | 启动直接失败，明确提示 `snail-erp-purchase -> snail-platform-mdm` |
| 采购模块缺少可选依赖审批 | 运行到审批功能时才发现不可用 | 启动成功并输出 WARN，报告标记能力降级 |
| 两个模块声明同一个 Schema | 数据表混用或互相覆盖 | 装配阶段检测 Schema 冲突并拒绝启动 |
| 调用模式拼写错误（如 `locl`） | 远程调用时才失败 | 启动阶段校验枚举并快速失败 |
| 需要确认本次部署装配内容 | 只能翻 POM 和配置文件核对 | 启动日志输出模块、Schema、依赖与能力摘要 |

## 功能一览

| 能力 | 说明 |
| --- | --- |
| 配置属性绑定 | `snail.deployment`、`snail.transport`、`snail.event`、`snail.gateway` |
| 配置属性校验 | 模式枚举、`direct` 必填 URL、服务发现必填项、模块列表重复项 |
| 元数据加载 | 扫描 `classpath*:META-INF/snail-module.yml` 并解析 YAML |
| 元数据注册 | 模块 id 唯一索引、重复/缺失 id 检测、扫描顺序保持 |
| 元数据合法性校验 | 模块 id、能力、强弱依赖、Schema、迁移路径校验 |
| 依赖闭包校验 | 强依赖缺失、弱依赖缺失、循环依赖检测 |
| Schema 独占校验 | 一服务一 Schema，冲突即启动失败 |
| 部署装配报告 | 启动摘要、模块 Schema 映射、未启用模块、能力与降级能力 |
| 能力注册表 | 汇总 `provides` 能力与降级能力，供 BFF/网关使用 |
| 启动快速失败 | 配置/元数据/依赖/Schema 非法时启动阶段直接失败 |
| 通用上下文传播装配 | 收集全部 `ContextSnapshotProvider`，创建唯一的 `ContextPropagator`；无提供者时可启动，应用自定义 Bean 时保留用户装配 |

## 模块依赖关系

```text
snail-platform-framework-bootstrap
        ├── framework-core
        ├── SnakeYAML
        ├── Spring Core
        ├── Spring Boot Autoconfigure
        └── SLF4J
```

所有装配模块（默认装配与预置组合）通过依赖本模块启用启动期装配校验：

```text
snail-platform-app / snail-erp-app / snail-hrm-app / snail-trade-app / snail-full-app
        └── snail-platform-framework-bootstrap
```

`framework-bootstrap` 只依赖 `framework-core` 中的通用上下文 SPI，不编译依赖任何具体提供者模块（例如 `framework-i18n`）。各能力模块将 `ContextSnapshotProvider` 声明为 Bean 后，由 bootstrap 在启动时自动收集。

## 快速开始

### Maven 依赖

```xml
<dependency>
    <groupId>com.snail</groupId>
    <artifactId>snail-platform-framework-bootstrap</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

在 Monorepo 内部模块中无需声明版本号，由 `snail-platform-bom` 统一管理。

### 装配应用配置示例

```yaml
server:
  port: 8083

spring:
  application:
    name: snail-trade-app

snail:
  deployment:
    name: snail-trade-app
    modules:
      - snail-platform-iam
      - snail-platform-mdm
      - snail-erp-purchase
      - snail-erp-inventory
      - snail-erp-common
      - snail-erp-bff-admin
  transport:
    default: local
  event:
    mode: outbox-local
  gateway:
    provider: nginx
```

应用启动时自动生效，无需手动调用装配 API。启动成功后会输出装配摘要日志：

```text
=== Snail Deployment Report ===
deployment        : snail-trade-app
transport mode    : local
event mode        : outbox-local
gateway provider  : nginx
modules(6)        : snail-platform-iam, snail-platform-mdm, snail-erp-purchase, ...
schemas           : snail_erp_purchase, snail_erp_inventory, ...
missing strong    : []
missing optional  : [snail-erp-purchase -> snail-erp-approval]
dependency cycles : []
unconfigured      : ...
capabilities      : purchase-order, purchase-invoice, ...
degraded          : ...
result            : VALID
```

## 包结构

```text
com.snail.platform.framework.bootstrap
├── deployment
│   ├── SnailDeploymentProperties      部署装配配置属性
│   ├── TransportMode                  服务调用模式枚举
│   ├── EventMode                      事件模式枚举
│   ├── GatewayProvider                网关形态枚举
│   ├── DeploymentPropertiesValidator  配置属性校验器
│   ├── ModuleMetadataRegistry         模块元数据扫描与索引
│   ├── DeploymentAssembler            部署装配器
│   ├── DeploymentReport               部署装配报告
│   └── DeploymentAutoConfiguration    Spring Boot 自动装配
├── context
│   └── ContextPropagationAutoConfiguration  通用上下文传播器自动装配
└── module
    ├── ModuleMetadata                 模块元数据模型
    ├── ModuleMetadataLoader           YAML 元数据解析器
    ├── ModuleMetadataValidator        模块元数据合法性校验器
    ├── DependencyClosureValidator     依赖闭包与循环依赖校验器
    ├── SchemaOwnershipValidator       Schema 独占校验器
    └── ModuleCapabilityRegistry       模块能力与降级能力注册表
```

## 模块元数据格式

每个服务 Starter 在 `src/main/resources/META-INF/snail-module.yml` 中声明模块身份、能力、依赖、Schema 与迁移位置：

```yaml
snail:
  module:
    id: snail-erp-purchase
    name: "采购管理系统"
    provides:
      - "purchase-order"
      - "purchase-invoice"
    requires:
      - "snail-platform-iam"
      - "snail-platform-mdm"
      - "snail-erp-common"
    optional-requires:
      - "snail-erp-approval"
    schemas:
      - "snail_erp_purchase"
    migrations: classpath:db/migration/snail_erp_purchase
```

字段说明：

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | 是 | 模块唯一标识，格式 `snail-<name>`，完整正则为 `^snail-[a-z0-9-]+$` |
| `name` | 否 | 模块展示名称 |
| `provides` | 否 | 对外提供的能力标识列表，不允许空白或重复 |
| `requires` | 否 | 强依赖模块 id 列表，缺失时启动失败 |
| `optional-requires` | 否 | 弱依赖模块 id 列表，缺失时告警并降级 |
| `schemas` | 否 | 模块占用的 Schema 列表，格式 `snail_*`，不允许重复 |
| `migrations` | 否 | Flyway 迁移脚本 classpath 位置，应与声明的 Schema 对应 |

校验约束：

- 模块 id 不允许为空、重复，且必须符合 `^snail-[a-z0-9-]+$`；
- `provides` 不允许空白或重复，强/弱依赖列表不允许空白项或重复项；
- `schemas` 必须符合 `^snail_[a-z0-9_]+$` 且不允许重复；
- 模块不能依赖自身；
- 同一依赖不能同时出现在 `requires` 与 `optional-requires` 中；
- 声明 `migrations` 时必须声明对应的 `schemas`；
- 多个模块不能声明相同 Schema（一服务一 Schema）。

模块元数据业务校验失败时，错误信息包含模块 id 与问题字段；资源路径保留在元数据加载阶段对缺少 id、重复 id 的错误中。`ModuleMetadataValidator.validate(metadata, source)` 可供调用方在已知来源时补充路径，批量装配当前调用不带来源的重载。

## 配置属性

### `snail.deployment`

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `snail.deployment.name` | String | 空字符串 | 部署单元名称 |
| `snail.deployment.modules` | List\<String> | 空列表 | 启用模块 id 列表，不允许重复，至少一个 |
| `snail.deployment.metadata-locations` | List\<String> | `classpath*:META-INF/snail-module.yml` | 模块元数据扫描位置 |

### `snail.transport`

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `snail.transport.default` | String | `local` | 默认调用模式：`local` / `direct` / `nacos` |
| `snail.transport.services.<service>.mode` | String | 继承默认模式 | 按依赖服务覆盖调用模式 |
| `snail.transport.services.<service>.url` | String | 空 | `direct` 模式地址，声明 `direct` 时必填 |
| `snail.transport.discovery.enabled` | Boolean | `false` | 是否启用服务发现 |
| `snail.transport.discovery.provider` | String | 空 | 服务发现提供者，当前支持 `nacos` |
| `snail.transport.discovery.server-addr` | String | 空 | 服务发现地址，启用发现时必填 |

### `snail.event` 与 `snail.gateway`

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `snail.event.mode` | String | `outbox-local` | 事件模式：`outbox-local` / `mq` |
| `snail.gateway.provider` | String | `none` | 网关形态：`nginx` / `apisix` / `none` |

配置中存在非法模式值、`direct` 缺少 URL、启用服务发现缺少必填项时，应用启动阶段直接失败。

## 功能说明

### 元数据加载与校验

- `ModuleMetadataLoader` 支持从 `InputStream`、文本与 ClassLoader 资源加载元数据，兼容 `snail.module` 与 `snail: module:` 两种 YAML 结构；
- `ModuleMetadataValidator` 校验模块 id、能力、依赖、Schema 与迁移路径合法性；
- `ModuleMetadataRegistry` 按 `metadata-locations` 扫描全部资源，使用 `LinkedHashMap` 保持扫描顺序，检测重复/缺失 id 并返回不可变映射。

### 依赖闭包与循环依赖校验

`DependencyClosureValidator` 检查启用模块的 `requires` 与 `optional-requires`：

- 强依赖缺失：记录 `模块 id -> 依赖 id`，启动失败；
- 弱依赖缺失：记录缺失条目并告警，不阻断启动，对应能力标记降级；
- 循环依赖：检测启用模块依赖图中的环，输出环路径并阻断启动。

### Schema 独占校验

`SchemaOwnershipValidator` 收集启用模块声明的 Schema，保证：

- 每个模块可声明自己的 Schema 列表；
- 多个模块不得声明同一个 Schema；
- 冲突时启动失败，并列出冲突模块与 Schema。

### 部署装配与报告

`DeploymentAssembler` 执行流程：

1. 校验部署配置属性；
2. 加载全部模块元数据并校验合法性；
3. 校验启用模块列表非空、模块存在且按配置顺序组装；
4. 执行依赖闭包与循环依赖校验；
5. 执行 Schema 独占校验，生成模块到 Schema 映射；
6. 计算已扫描但未在配置中启用的模块列表；
7. 汇总能力与降级能力；
8. 生成 `DeploymentReport`。

`DeploymentReport` 提供：

- `valid()`：无强依赖缺失且无循环依赖时返回 `true`；
- `requireValid()`：校验失败时抛出 `IllegalStateException` 快速失败；
- `summary()`：输出启动日志摘要；
- 模块清单、Schema 列表、模块 Schema 映射、强/弱依赖缺失、循环依赖、未启用模块、能力与降级能力等只读信息。

### 能力与降级信息

`ModuleCapabilityRegistry` 汇总启用模块的 `provides` 能力；当模块的 `optional-requires` 未满足时，将该模块提供的能力标记为降级能力，供 BFF/网关后续控制菜单与路由可见性。

### 启动失败与降级场景

| 场景 | 行为 |
| --- | --- |
| `deployment.modules` 为空 | 启动失败，提示部署名称 |
| 启用模块缺少元数据 | 启动失败，列出未知模块 id |
| 模块 id 重复/为空 | 启动失败，列出冲突资源 |
| 模块元数据字段非法 | 启动失败，定位模块与字段 |
| 强依赖缺失 | 输出报告后启动失败 |
| 弱依赖缺失 | 启动成功，输出 WARN 并标记降级能力 |
| 存在循环依赖 | 启动失败并输出环路径 |
| 多个模块声明相同 Schema | 启动失败并列出冲突 |
| 配置模式非法 / direct 缺 URL / discovery 缺必填项 | 启动失败并指出属性名 |
| 扫描到未启用模块 | 启动成功，输出 WARN 提示配置漂移 |

### 通用上下文传播装配

`ContextPropagationAutoConfiguration` 负责创建应用唯一的通用上下文传播器，并已登记到 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`，排在 `DeploymentAutoConfiguration` 之后。

- 从容器收集全部 `ContextSnapshotProvider` Bean，按容器顺序注册到新建的 `ContextPropagator`；
- 容器中没有提供者时仍创建可用的空传播器，应用可正常启动；
- 存在多个提供者时全部注册，不限制提供者数量；
- 使用 `@ConditionalOnMissingBean(ContextPropagator.class)`：应用自定义 `ContextPropagator` Bean 时保留用户实例与装配，默认传播器不创建；
- `framework-bootstrap` 不依赖 `framework-i18n` 或其他提供者实现；引入对应能力模块后，其提供者 Bean 会自动接入。

异步任务通过传播器获取快照并传播上下文：

```java
var snapshot = propagator.capture();
executor.submit(() -> {
    propagator.restore(snapshot);
    try {
        // 异步任务逻辑
    } finally {
        propagator.clear();
    }
});
```

提交任务线程负责 `capture()`，执行线程在任务开始时 `restore()`，并在 `finally` 中 `clear()`，避免线程复用造成上下文串用或残留。当前由 `framework-i18n` 提供 `locale` 快照提供者；后续 `framework-security`、`framework-event` 等模块可按同一 SPI 扩展，无需修改 bootstrap。

## 依赖说明

| 依赖 | 用途 |
| --- | --- |
| `framework-core` | 公共基础契约、错误码/异常类型与上下文传播 SPI |
| `snakeyaml` | 解析 `META-INF/snail-module.yml` |
| `spring-core` | 资源模式扫描 `PathMatchingResourcePatternResolver` |
| `spring-boot-autoconfigure` | Spring Boot 自动装配与配置属性绑定 |
| `slf4j-api` | 启动摘要与告警日志 |

所有第三方版本由 `snail-platform-bom` 统一管理。

## 职责边界

| 内容 | 归属 |
| --- | --- |
| 模块元数据、依赖闭包、Schema 归属校验、部署报告、能力/降级汇总 | `framework-bootstrap` |
| 通用上下文传播器的唯一装配、收集各能力模块的上下文快照提供者 | `framework-bootstrap` |
| 通用上下文快照 SPI 定义 | `framework-core` |
| Locale 上下文、语言匹配、消息解析与 Locale 快照提供 | `framework-i18n` |
| 统一响应/分页、异常与错误码、通用工具、上下文 | `framework-core` |
| Web 过滤器、统一异常处理、HTTP 响应 | `framework-web` |
| 数据源、Schema 创建、Flyway 迁移 | `framework-data` |
| 登录人/租户/法人上下文、权限校验 | `framework-security` |
| Feign/Nacos 远程调用实现 | `framework-remote` 及适配器 |
| Outbox、MQ 发布消费 | `framework-event` 及适配器 |

`framework-bootstrap` 不创建业务 Bean，不执行数据库迁移，也不连接消息队列或注册中心；除启动期的装配读取、校验与报告外，还为运行期异步任务提供通用上下文传播器的一次性装配。

## 构建与验证

在仓库根目录执行：

```bash
# 编译 bootstrap 及其依赖
mvn -B -DskipTests -pl snail-platform-framework/snail-platform-framework-bootstrap -am compile

# 执行 bootstrap 测试
mvn -B -pl snail-platform-framework/snail-platform-framework-bootstrap -am test

# 执行全量编译
mvn -B -DskipTests compile
```

## License

本项目采用 [MIT License](../../LICENSE)。
