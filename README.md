# Snail Platform ERP

![License](https://img.shields.io/badge/License-MIT-green)
![Java](https://img.shields.io/badge/Java-21-blue)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.3-6DB33F)
![Spring Cloud](https://img.shields.io/badge/Spring%20Cloud-2025.1.3-6DB33F)
![Vue](https://img.shields.io/badge/Vue-3.5.47-42B883)
![Status](https://img.shields.io/badge/Status-M0%20%E6%A1%86%E6%9E%B6%E5%86%85%E6%A0%B8%E5%BB%BA%E8%AE%BE%E4%B8%AD-yellow)

Snail Platform ERP 是面向制造业的一体化 ERP 平台，目标是打通财务、采购、销售、库存、生产等核心业务环节，消除部门间数据孤岛，实现业务数据与财务数据的实时联动。

项目围绕「业财一体、流程规范、数据可视」三大目标建设：通过统一的主数据与业务流程规范采购到付款、销售到收款、生产到成本核算等端到端流程；通过库存与财务的实时对接提升成本核算准确性与库存周转效率；通过管理驾驶舱与报表体系为管理层提供及时、准确的经营决策依据。

项目采用**模块化单体（Modular Monolith）+ 领域驱动设计（DDD）+ 事件驱动架构（EDA）**的设计模式，遵循「逻辑边界固定、物理部署可变」原则：逻辑上划分为 19 个服务，物理上可按业务规模选择单体轻量、拆分直连或完整云原生部署，部署形态变化无需改动业务代码。

## 目录

- [核心特性](#核心特性)
- [技术栈](#技术栈)
- [总体架构](#总体架构)
- [项目结构](#项目结构)
- [模块说明](#模块说明)
- [快速开始](#快速开始)
- [部署档位](#部署档位)
- [版本管理](#版本管理)
- [文档](#文档)
- [当前状态与路线图](#当前状态与路线图)
- [贡献指南](#贡献指南)
- [许可证](#许可证)

## 核心特性

- **逻辑服务不变、物理部署可变**：19 个逻辑服务（6 个平台服务、8 个 ERP 核心服务、3 个 ERP 支撑服务、2 个 BFF）拥有固定的业务边界与数据所有权；部署单元由 Assembly 模块组合服务 Starter 决定，单体、拆分直连与云原生共用同一套业务模块。
- **契约先行、实现隔离**：每个逻辑服务采用 `-api / -core / -starter` 三段式模块模板。服务间只依赖其他服务的 `api` 契约（Facade、DTO、领域事件、错误码），禁止依赖其他服务的 `core`；同进程与远程调用使用同一契约接口。
- **一服务一 Schema**：每个逻辑服务拥有独立 Schema，禁止跨 Schema 联表与直接写表；数据迁移由 `framework-data` 统一注册 Flyway 迁移链，并支持 MyBatis-Plus 分页与安全排序、多租户 `tenant_id` 行级隔离、公共字段审计填充、逻辑删除与乐观锁。
- **启动期装配校验**：`framework-bootstrap` 读取各 Starter 的 `META-INF/snail-module.yml`，在应用启动时校验模块清单、强/弱依赖闭包、循环依赖、Schema 独占以及调用模式、事件模式、网关形态等部署配置，装错模块或漏依赖时快速失败。
- **统一契约与国际化**：`framework-core` 提供统一响应（`ApiResponse`）、分页契约（`PageResult`/`PageQuery`）、错误码与异常体系、traceId 与上下文传播 SPI；`framework-i18n` 与 `framework-web` 基于 BCP 47、`Accept-Language` 和 Spring `MessageSource` 提供中英文语言协商、本地化消息与统一异常出口。
- **基础设施可替换**：Nacos、RabbitMQ、RocketMQ、APISIX 等可选组件由消费方在显式的适配命名空间内按需引入并通过配置选择，不进入业务模块的编译期硬依赖；框架不保留独立适配壳模块，轻量部署不引入 Nacos。
- **版本统一收敛**：依赖版本、构建插件版本、Java 编译配置与模块版本统一由 `snail-platform-bom` 管理；项目版本与各业务服务版本支持独立迭代，禁止浮动版本区间。
- **文档先行与架构门禁**：模块实现以详细设计文档为统一契约；提供 ArchUnit 架构规则与校验脚本，约束 api 契约不得依赖实现层、业务模块不得直接引用可选基础设施 API。

## 技术栈

| 领域 | 组件 | 锁定版本 | 说明 |
| --- | --- | --- | --- |
| 基础运行时 | JDK（Temurin/OpenJDK） | 21 | Java 运行时与编译目标 |
| 基础运行时 | Spring Boot | 4.1.3 | 应用基座与自动装配 |
| 基础运行时 | Spring Cloud | 2025.1.3（Oakwood） | OpenFeign、LoadBalancer、Config |
| 基础运行时 | Spring Cloud Alibaba | 2025.1.0.0（仅 BOM 导入） | 规划用于 Nacos 注册配置与 Sentinel 集成；尚未验证 Spring Boot 4.1.3 兼容且未引入 starter |
| 基础运行时 | Spring Security | 7.1.3 | 认证鉴权、方法级权限、资源服务器（由 Spring Boot BOM 托管） |
| 数据访问 | MySQL | 8.4.13 | 数据库服务端镜像基线（8.x LTS）；JDBC 驱动版本由 Spring Boot BOM 托管 |
| 数据访问 | MyBatis-Plus | 3.5.19 | ORM、分页、逻辑删除、自动填充 |
| 数据访问 | Flyway | 12.4.0 | 数据库版本迁移（与 Spring Boot BOM 对齐） |
| 数据访问 | HikariCP | 7.0.2 | 数据库连接池（由 Spring Boot BOM 托管） |
| 数据访问 | Redis / Caffeine | 7.4.11 / 3.2.0 | 分布式缓存、分布式锁与本地二级缓存 |
| 数据访问 | Redisson | 4.9.0 | 分布式缓存客户端（由 framework-cache 使用） |
| 中间件 | RabbitMQ | 4.3.8 | 默认消息中间件：领域事件、通知路由、异步解耦 |
| 中间件 | RocketMQ | 5.3.1（规划） | 事务型/顺序消息（与 SCA BOM 对齐，未引入） |
| 中间件 | Nacos | 3.3.0（规划） | 可选服务发现与配置中心（未引入） |
| 中间件 | S3 兼容对象存储 | 按部署选型 | 云托管 S3/OSS 或受维护的自建 S3 兼容存储；MinIO 社区版已归档，不再作为新基线 |
| 前端 | Node.js / Vite | 26.15.1（LTS）/ 8.0.3 | 构建运行时与构建工具（engines 兼容下限 >=22.12.0） |
| 前端 | Vue / TypeScript | 3.5.47 / 5.9.3 | 前端框架与类型系统 |
| 前端 | Element Plus / Pinia | 2.14.9 / 4.1.0 | UI 组件库与状态管理 |
| 前端 | vue-i18n | 11.1.12 | 国际化（zh-CN / en-US） |
| 前端 | uni-app | 3.0.0 | 移动端跨端框架（H5 / 小程序 / App） |
| 安全与加密 | Bouncy Castle | 1.87 | 国密 SM2/SM3/SM4 与密码相关算法 |
| 质量与工程 | Maven / ArchUnit | 3.9.x / 1.5.1 | 构建与架构约束门禁 |
| 质量与工程 | Testcontainers | 2.0.5 | 集成测试容器化（testcontainers-* 2.x 坐标） |
| 部署运维 | Nginx / APISIX | 1.28.2 / 3.15.0 | 默认轻量网关与可选云原生网关 |
| 部署运维 | Kubernetes / Helm / Docker Compose | - | 容器编排、打包发布与本地依赖编排 |

> 完整版本清单与用途见 [`docs/项目建设/技术选型清单.md`](docs/项目建设/技术选型清单.md)。项目自有依赖、编译配置及模块版本统一由 [`snail-platform-bom/pom.xml`](snail-platform-bom/pom.xml) 管理；Spring Boot 导入其官方 BOM 托管其余第三方版本，表中带“由 Spring Boot BOM 托管”的版本随导入版本生效。

## 总体架构

```text
┌──────────────────────────────────────────────────────────────────────────────┐
│ 接入层       Nginx（默认） / APISIX（可选） / 无网关（开发或内网直连）           │
├──────────────────────────────────────────────────────────────────────────────┤
│ 部署装配层   Assembly 模块：snail-platform-app、snail-erp-app 及预置组合        │
│              只包含启动类、配置与所选服务 Starter 依赖                          │
├──────────────────────────────────────────────────────────────────────────────┤
│ 逻辑服务层   平台底座（6）  gateway / iam / hrm / mdm / ipaas / data            │
│              ERP 核心（8）  sales / purchase / inventory / manufacture /        │
│                            finance / scm / wms / mom                            │
│              ERP 支撑（3）  approval / common / integration-adapter             │
│              接入聚合（2）  bff-admin / bff-mobile                              │
├──────────────────────────────────────────────────────────────────────────────┤
│ 契约与事件层  xxx-api：Facade、DTO、领域事件、枚举、错误码                      │
├──────────────────────────────────────────────────────────────────────────────┤
│ 共享技术内核  snail-platform-framework-*（core / bootstrap / web / data /      │
│              security / i18n / event / cache / observability / excel /          │
│              archunit / test，共 12 个模块）                                    │
├──────────────────────────────────────────────────────────────────────────────┤
│ 数据与基础设施 一服务一 Schema（MySQL + Flyway）；Redis、MinIO、RabbitMQ/       │
│              RocketMQ、Nacos、APISIX 按模块与部署档位启用                       │
└──────────────────────────────────────────────────────────────────────────────┘
```

服务间协作遵循以下边界：

1. 一个逻辑服务只使用自己的 Schema，跨服务数据通过 Facade、领域事件或只读模型获取；
2. 跨服务写操作优先采用领域事件或幂等命令实现最终一致，即使合并部署也不开启跨服务本地事务；
3. 外部集成由 `snail-erp-integration-adapter`（防腐层，负责语义转换）与 `snail-platform-ipaas`（外部通道与协议适配）共同承担，内部服务流量不经过 iPaaS；
4. 报表与跨域查询通过 `snail-platform-data` 的 CDC 数据链路或各服务查询 Facade 获取，禁止在业务库建立跨服务视图。

## 项目结构

```text
snail-platform-erp/
├── pom.xml                                  # Monorepo 聚合父 POM：仅模块聚合与继承链
├── snail-platform-bom/                      # 独立统一 BOM：依赖、插件、Java 编译与模块版本
├── snail-platform-framework/                # 技术共享内核（与业务无关）
│   ├── snail-platform-framework-core/            # 统一响应/分页/异常/工具/traceId/上下文传播
│   ├── snail-platform-framework-bootstrap/       # 启动装配、模块元数据与依赖闭包校验
│   ├── snail-platform-framework-web/             # Servlet MVC HTTP 适配与统一异常出口
│   ├── snail-platform-framework-data/            # 模块数据源、Flyway、MyBatis-Plus、多租户
│   ├── snail-platform-framework-security/        # 无状态安全基础：多发行方 JWT、安全上下文、权限与数据/租户适配
│   ├── snail-platform-framework-i18n/            # 国际化配置、消息解析与 Locale 上下文
│   ├── snail-platform-framework-event/           # 事务性 Outbox/Inbox、本地投递、重试与恢复
│   ├── snail-platform-framework-cache/           # 应用级缓存抽象与本地/Redis 可选适配
│   ├── snail-platform-framework-observability/   # 可观测性约定与薄适配
│   ├── snail-platform-framework-excel/           # 流式 xlsx 导入导出与错误报告
│   ├── snail-platform-framework-archunit/        # 可复用 ArchUnit 架构规则
│   └── snail-platform-framework-test/            # 测试基座
├── snail-platform-modules/                  # 业务与平台服务模块
│   ├── snail-platform-base/                     # 平台底座：gateway/iam/hrm/mdm/ipaas/data
│   ├── snail-erp-modules/                       # ERP 核心：sales/purchase/inventory/manufacture/
│   │                                            #          finance/scm/wms/mom
│   ├── snail-platform-support/                  # ERP 支撑：approval/common/integration-adapter
│   └── snail-platform-bff/                      # 接入聚合：bff-admin/bff-mobile
├── snail-platform-assembly/                 # 部署装配壳
│   ├── snail-platform-app/                      # 默认平台底座装配
│   ├── snail-erp-app/                           # 默认 ERP 核心装配
│   └── snail-platform-assembly-presets/         # 预置组合：hrm/trade/full
├── snail-platform-frontends/                # 前端工作区（共享 SDK + 已实现的平台管理端；其余为占位目录）
├── deploy/                                  # nginx / apisix / docker-compose / helm / nacos
├── scripts/                                 # 装配构建、架构校验、网关配置生成与版本迭代脚本
└── docs/                                    # 项目建设文档与模块详细设计
```

每个业务服务目录展开为三个子模块：

```text
snail-erp-purchase/
├── snail-erp-purchase-api/       # 对外契约：facade / dto / event，保持轻依赖
├── snail-erp-purchase-core/      # DDD 分层：application / domain / infrastructure / config
└── snail-erp-purchase-starter/   # 自动装配、snail-module.yml、Flyway 迁移入口
```

## 模块说明

### 共享技术内核（snail-platform-framework）

| 模块 | 职责 | 当前状态 |
| --- | --- | --- |
| `framework-core` | 统一响应与分页契约、错误码与异常、常量、traceId 与上下文传播 SPI、通用工具、树结构、校验、时钟、加解密 | 已实现 |
| `framework-bootstrap` | 部署配置绑定与校验、模块元数据加载、依赖闭包/循环依赖/Schema 独占校验、部署报告、全局 `ContextPropagator` 自动装配 | 已实现 |
| `framework-i18n` | 语言配置与校验、统一 `MessageSource`、语言标签规范化与 Locale 匹配、消息解析、Locale 上下文与异步快照 | 已实现 |
| `framework-web` | `Accept-Language` 协商、`Content-Language`、MVC `LocaleResolver` 桥接、统一异常处理与错误响应、traceId 过滤器 | 已实现 |
| `framework-data` | 模块 Schema 解析、共享/独立数据源与本地事务、Flyway 迁移注册、MyBatis-Plus 持久化底座、分页与安全排序、多租户行级隔离、审计填充、运行观测 | 已实现（H2 自动化测试通过，真实 MySQL 集成验收待执行） |
| `framework-security` | 多发行方 JWT 资源服务器、不可变主体与只读安全上下文、功能权限与资源实例权限扩展、数据/审计/租户适配、数据权限扩展 SPI、异步与系统任务身份绑定 | 已实现（自动化测试通过，真实 Keycloak/JWKS 端到端验收待执行） |
| `framework-event` | 领域事件信封、事务性 Outbox/Inbox、本地订阅投递、重试与死信、恢复清理与运行观测 | 已实现（H2 自动化测试通过，真实 MySQL 多实例验收待执行；MQ 适配不在本期） |
| `framework-cache` | 应用级缓存抽象、本地 Caffeine 与可选 Redisson 适配、租户/版本隔离、受控编码与回源合并、事务提交后失效、可选指标与健康检查 | 已实现（无外部依赖的自动化测试通过，真实 Redis 集成待执行） |
| `framework-observability` | 稳定 MDC 字段、日志脱敏入口、traceId 读取与回退、上下文快照提供者、低基数 Micrometer 指标辅助与条件化健康检查 | 已实现（自动化测试通过，不引入日志/指标/追踪后端） |
| `framework-excel` | 显式列契约驱动的流式 xlsx 导入导出、类型转换、公式注入防护、资源限制、错误报告导出 | 已实现（自动化测试通过，仅支持 xlsx，真实业务验收待执行） |
| `framework-archunit` | 架构作用域、A-01～A-09 规则与统一测试基线入口 | 规则库与夹具自测已实现；尚未批量接入各服务构建门禁 |
| `framework-test` | 测试 Profile、集成测试注解、上下文测试辅助、元数据/装配报告测试构造器、可选 Testcontainers 生命周期封装 | 已实现（无 Docker 的自动化测试通过；真实容器分组因本机无 Docker 未执行，RabbitMQ 工厂未提供） |

各框架模块的详细用法、配置属性与设计约定见对应目录下的 `README.md`。

### 业务与平台服务（snail-platform-modules）

| 分类 | 服务 | 说明 | 数据库 Schema |
| --- | --- | --- | --- |
| 平台底座 | `snail-platform-gateway` | 统一接入网关（Nginx/APISIX 路由与鉴权配置） | - |
| 平台底座 | `snail-platform-iam` | 身份与访问管理：账号、SSO、角色权限、数据权限、统一审批门户 | `snail_platform_iam` |
| 平台底座 | `snail-platform-hrm` | 组织人事：集团/法人/组织/岗位/员工、入转调离、组织事件 | `snail_platform_hrm` |
| 平台底座 | `snail-platform-mdm` | 主数据与产品数据：物料、客商、仓库、计量单位、BOM、工艺路线 | `snail_platform_mdm` |
| 平台底座 | `snail-platform-ipaas` | 外部集成平台：第三方协议/报文适配、通道重试与接口台账 | `snail_platform_ipaas` |
| 平台底座 | `snail-platform-data` | 数据与洞察：CDC 采集、分层建模、指标与经营看板（只读） | `snail_platform_data` |
| ERP 核心 | `snail-erp-sales` | 销售与客户服务：报价、销售合同、订单、发货退货、信用校验 | `snail_erp_sales` |
| ERP 核心 | `snail-erp-purchase` | 采购管理：采购申请、询比价、订单、收货退货、三单匹配 | `snail_erp_purchase` |
| ERP 核心 | `snail-erp-inventory` | 库存管理：即时库存、出入库、调拨盘点、批次序列号、库存流水 | `snail_erp_inventory` |
| ERP 核心 | `snail-erp-manufacture` | 生产管理：生产订单、工单、领料退料、报工与完工入库 | `snail_erp_manufacture` |
| ERP 核心 | `snail-erp-finance` | 财务共享：应付应收、核算引擎、结算出纳、费控、税务、预算合并 | `snail_erp_finance` |
| ERP 核心 | `snail-erp-scm` | 供应商协同：准入资质、询源招投标、比价定价、VMI 协同 | `snail_erp_scm` |
| ERP 核心 | `snail-erp-wms` | 仓储物流：收货上架、拣货复核、库位策略、运输与运费对账 | `snail_erp_wms` |
| ERP 核心 | `snail-erp-mom` | 制造运营：MES / QMS / EAM / APS 子域 | `snail_erp_mom` |
| ERP 支撑 | `snail-erp-approval` | 审批工作流：流程定义、多级审批、会签加签、驳回催办 | `snail_erp_approval` |
| ERP 支撑 | `snail-erp-common` | 通用支撑：编号（Leaf）、文件（MinIO）、通知（RabbitMQ） | `snail_erp_common` |
| ERP 支撑 | `snail-erp-integration-adapter` | 集成适配防腐层：外部模型与领域模型语义转换、幂等重试 | `snail_erp_integration_adapter` |
| BFF | `snail-erp-bff-admin` | PC 管理端接口聚合、字段裁剪与权限过滤、导出打印接口 | - |
| BFF | `snail-erp-bff-mobile` | 移动端接口聚合、待办审批、扫码作业与弱网缓存 | - |

### 预置装配组合（snail-platform-assembly）

| 装配模块 | 包含服务 | 适用场景 |
| --- | --- | --- |
| `snail-platform-app` | iam、hrm、mdm、ipaas、data | 默认平台底座，作为业务系统的依赖源头 |
| `snail-erp-app` | iam、mdm、sales、purchase、inventory、manufacture、finance、scm、wms、mom、approval、common、integration-adapter、bff-admin | 默认 ERP 核心业务组合 |
| `snail-hrm-app` | iam、hrm、bff-admin | 组织人事最小产品，低运维成本交付 |
| `snail-trade-app` | iam、mdm、purchase、inventory、common、bff-admin | 简单进销存产品，适合中小贸易与轻量制造 |
| `snail-full-app` | gateway、iam、hrm、mdm、ipaas、data、sales、purchase、inventory、manufacture、finance、scm、wms、mom、approval、common、integration-adapter、bff-admin、bff-mobile | 大规模多服务、多法人、多工厂场景 |

装配模块是唯一包含 Spring Boot 启动类的部署模块，只声明所选 Starter 与运行配置，不包含业务代码。调整部署组合等价于调整一个装配模块的依赖，而非修改业务模块。

### 前端项目（snail-platform-frontends）

规划中的 PC 端按业务域划分为 11 个项目，统一经 `snail-erp-bff-admin` 聚合；移动端独立规划（经 `snail-erp-bff-mobile`），各前端共享 `shared/` 下的 SDK 与语言资源。当前工作区成员为 `shared` 与 `platform-frontend-admin`，仅 `platform-frontend-admin` 已实现并接入真实后端接口；其余目录只有占位 README：

| 分类 | 前端项目 |
| --- | --- |
| 平台端 | `platform-frontend-admin`、`platform-frontend-mdm`、`platform-frontend-data`、`platform-frontend-ipaas` |
| ERP 端 | `erp-frontend-portal`、`erp-frontend-sales`、`erp-frontend-purchase`、`erp-frontend-inventory`、`erp-frontend-manufacturing`、`erp-frontend-finance`、`erp-frontend-supplier` |
| 移动端 | `erp-frontend-mobile` |

> 当前仓库已完成框架内核以及 IAM、HRM 与 `platform-frontend-admin` 的纵向实现；其余业务服务模块主要为契约/元数据骨架，前端其余项目为占位目录，后续按专项详细设计推进。

## 快速开始

### 环境要求

- JDK 21（编译目标为 Java 21）
- Maven 3.9+（推荐 3.9.11）
- Bash（Windows 建议使用 Git Bash 执行 `scripts/` 下脚本）
- Node.js 26.15.1 LTS（仅前端开发需要；`engines.node` 兼容下限为 >=22.12.0）
- Python 3（仅演示数据与 QA 脚本需要）
- Docker（可选，用于本地依赖编排与 Testcontainers 集成测试）

### 克隆与构建

```bash
git clone <repository-url>
cd snail-platform-erp

# 编译全量模块
mvn -B -DskipTests compile

# 执行自动化测试
mvn -B test

# 执行架构校验（ArchUnit）
bash scripts/verify-arch.sh
```

### 构建并启动装配组合

```bash
# 构建单个装配组合（示例：简单进销存）
bash scripts/build-assembly.sh \
  snail-platform-assembly/snail-platform-assembly-presets/snail-trade-app \
  -DskipTests

# 另开终端启动本地 JWKS/OIDC 模拟签发服务（端口 18081，仅本地开发/演示使用；生产替换为真实身份提供方）
bash scripts/dev-jwks/start-dev-jwks.sh

# 启动应用
java -jar snail-platform-assembly/snail-platform-assembly-presets/snail-trade-app/target/snail-trade-app-1.0.0-SNAPSHOT.jar
```

应用启动时由 framework-data 接管各启用模块的 Flyway 迁移；需要演示数据时，在应用启动后执行 `python scripts/seed_demo_data.py` 初始化 DEMO 租户、管理员与示例账号（详见脚本文件头注释）。

各装配模块的默认端口与启用模块清单见其 `src/main/resources/application.yml`：

| 装配模块 | 默认端口 |
| --- | --- |
| `snail-platform-app` | 8080 |
| `snail-erp-app` | 8081 |
| `snail-hrm-app` | 8082 |
| `snail-trade-app` | 8083 |
| `snail-full-app` | 8084 |

### 启动本地开发依赖

```bash
docker compose -f deploy/docker-compose/docker-compose.yml up -d
```

当前 Compose 编排仅包含 MySQL 8.4.13（自动创建 `snail_platform_hrm` 库）与 Redis，用于本地开发；RabbitMQ、MinIO、Nacos 等按部署档位另行准备。

### 在业务模块中使用框架能力

在 Monorepo 内部模块中无需声明版本号，由 BOM 统一管理；引入所需 Starter 即可获得自动装配。

```xml
<dependency>
    <groupId>com.snail</groupId>
    <artifactId>snail-platform-framework-core</artifactId>
</dependency>
<dependency>
    <groupId>com.snail</groupId>
    <artifactId>snail-platform-framework-web</artifactId>
</dependency>
```

```java
@GetMapping("/order/{id}")
public ApiResponse<OrderDto> getOrder(@PathVariable Long id) {
    OrderDto order = orderService.require(id);
    return ApiResponse.success(order);
}
```

详细配置与扩展方式见各框架模块文档，例如 [`framework-core`](snail-platform-framework/snail-platform-framework-core/README.md)、[`framework-bootstrap`](snail-platform-framework/snail-platform-framework-bootstrap/README.md)、[`framework-i18n`](snail-platform-framework/snail-platform-framework-i18n/README.md)、[`framework-web`](snail-platform-framework/snail-platform-framework-web/README.md)、[`framework-data`](snail-platform-framework/snail-platform-framework-data/README.md)。

## 部署档位

| 档位 | 典型组合 | 接入网关 | 服务发现与调用 | 配置与事件 | 适用场景 |
| --- | --- | --- | --- | --- | --- |
| 单体轻量版 | iam + hrm 或 iam + mdm + purchase + inventory + common | Nginx 或无（开发） | 进程内本地 Facade | Spring Boot 配置/环境变量；本地事件 + Outbox | 小型组织、单一业务、快速交付、低运维成本 |
| 拆分直连版 | 多个独立服务 Assembly，按需拆分部分服务 | Nginx | Feign 按配置地址直连或 Kubernetes Service DNS | Spring Boot 配置/ConfigMap；跨服务事件使用 RabbitMQ 或 RocketMQ | 中等规模、部分服务独立扩容或发布 |
| 完整云原生版 | 全量模块自由拆分 | APISIX 或 Nginx | Nacos 服务发现 + Feign/LoadBalancer 或 Kubernetes DNS | Nacos 配置中心（可选）；RabbitMQ/RocketMQ 事件总线 | 大规模多团队、多法人、多工厂、多服务独立演进 |

部署资产位于 [`deploy/`](deploy/)：`nginx/` 默认轻量网关模板、`apisix/` 可选云原生网关配置、`docker-compose/` 本地依赖编排、`helm/` Kubernetes Chart 占位、`nacos/` 可选注册与配置中心目录。

## 版本管理

项目版本与各业务服务版本统一在 [`snail-platform-bom/pom.xml`](snail-platform-bom/pom.xml) 的 `properties` 中维护：

- 项目版本（`revision`）：作用于 BOM、框架模块与装配模块；
- 业务服务版本（`snail.<platform|erp>.<service>.version`）：同一服务的 `api / core / starter` 共用同一版本。

```bash
# 查看当前项目版本与所有业务服务版本
bash scripts/bump-version.sh list

# 迭代项目版本
bash scripts/bump-version.sh project 1.1.0-SNAPSHOT

# 迭代指定业务服务版本
bash scripts/bump-version.sh service snail-erp-purchase 1.2.0-SNAPSHOT
```

版本号格式为 `x.y.z` 或 `x.y.z-<suffix>`；禁止在子模块中书写版本区间或重复版本号。

## 文档

| 文档 | 内容 |
| --- | --- |
| [`项目结构与模块设计方案.md`](docs/项目建设/项目结构与模块设计方案.md) | 工程结构、模块分层、命名规范、装配模型与预置组合 |
| [`系统划分与服务建设方案.md`](docs/项目建设/系统划分与服务建设方案.md) | 服务划分、一服务一 Schema、建设批次与国际化职责 |
| [`技术选型清单.md`](docs/项目建设/技术选型清单.md) | 后端、中间件、数据层、前端、报表与部署运维锁定版本 |
| [`snail-platform-framework-详细设计.md`](docs/项目建设/模块详细设计/snail-platform-framework-详细设计.md) | 框架各子模块的职责边界、配置、接口契约与验收基线 |
| [框架模块 README](snail-platform-framework/) | 各框架模块的快速开始、包结构、配置属性与功能说明 |
| [前端说明](snail-platform-frontends/README.md) | 前端工作区环境要求、命令与共享 SDK 约定 |
| [平台管理端 README](snail-platform-frontends/platform-frontend-admin/README.md) | 平台管理端已接入页面、接口与开发构建说明 |
| [部署资产说明](deploy/) | 各部署目录用途说明 |

## 当前状态与路线图

本项目当前处于 **框架内核 + IAM/HRM 纵向切片实现阶段**：

- 已完成 Monorepo 工程骨架、BOM 版本治理、模块模板、模块元数据与装配组合配置；
- 已实现 `framework-core`、`framework-bootstrap`、`framework-i18n`、`framework-web`、`framework-data`、`framework-security`、`framework-event`、`framework-cache`、`framework-observability` 与 `framework-excel`，并提供自动化测试；`framework-data` 与 `framework-event` 的真实 MySQL 8.4 Testcontainers 验收、`framework-security` 的真实 Keycloak/JWKS 端到端验收、`framework-cache` 的真实 Redis 集成验收待执行；
- `framework-archunit` 的规则库、作用域、夹具自测与 `framework-test` 的测试基座已实现；真实 Docker/MySQL 8.4 测试分组尚未执行，RabbitMQ 测试工厂与各业务服务的架构门禁接入尚未实施；消息中间件与配置中心由业务应用按需引入官方客户端，框架不再保留独立适配占位模块；
- IAM（登录、SSO、租户策略、角色/菜单/数据权限、账号与审计）与 HRM（组织、岗位、员工）已实现并通过自动化测试，`platform-frontend-admin` 已接入对应真实接口；其余平台底座与 ERP 业务服务模块当前主要为契约/元数据骨架，业务功能待专项详细设计后实现。

后续建设按依赖驱动分批次推进（详见《系统划分与服务建设方案》）：

1. **第一批 · 底座先行**：platform-hrm → platform-iam → platform-mdm → platform-ipaas → platform-gateway
2. **第二批 · 业务主干**：erp-sales、erp-purchase、erp-inventory、erp-manufacture（含 erp-approval / erp-common 支撑）
3. **第三批 · 财务收口**：erp-finance（先应付/应收/核算，后费控/税务/预算合并）
4. **第四批 · 执行与协同**：erp-wms、erp-mom、erp-scm
5. **第五批 · 数据洞察**：platform-data（CDC 接入后建设指标与看板）

框架侧后续重点包括 `framework-security` 真实 Keycloak/JWKS 与跨租户验收、`framework-data` 与 `framework-event` 真实 MySQL 8.4 验收、在具备 Docker 的环境执行 `framework-test` 容器分组并补齐基准模块接入；当前不再提供跨服务同步调用 SDK 或独立中间件适配模块，如确有需求另行评审。

## 贡献指南

欢迎参与项目建设。提交贡献前请遵循以下约定：

1. **文档先行**：具体功能实现须先有专项详细设计或需求确认；实现与设计不一致时，应同步修正文档或代码，避免两套事实长期并存。
2. **遵守模块边界**：
   - 服务间只能依赖其他服务的 `api` 模块，禁止依赖其他服务的 `core`；
   - `api` 模块保持轻依赖，不得依赖持久化框架、Web 实现或数据库实体；
   - 禁止跨 Schema 联表、跨服务外键与直接写其他服务的表；
   - 基础设施客户端（Nacos、RabbitMQ、RocketMQ）不在框架模块内预设独立适配层；确需集成时由业务应用或独立适配层按需引入，框架核心与业务 `core` 不得形成对它们的必选依赖。
3. **保持分层结构**：`core` 模块按 `application / domain / infrastructure / config` 组织；Starter 只负责自动装配、配置属性与模块元数据。
4. **测试与门禁**：提交前请确保 `mvn -B test` 与 `bash scripts/verify-arch.sh` 通过；新增框架能力应补充对应单元测试或集成测试。
5. **国际化与契约**：错误响应使用稳定错误码与本地化消息；业务逻辑不得依赖中文文案进行判断；消息资源按 `zh-CN` / `en-US` 同步维护。
6. **提交变更**：请通过分支与 Pull Request 提交，说明变更背景、影响范围与验证结果；涉及共享契约、模块依赖或基础设施选型的改动，应同步更新设计文档与相关 README。

如发现缺陷或有功能建议，欢迎提交 Issue 参与讨论。

## 许可证

本项目基于 [MIT License](LICENSE) 开源。

Copyright (c) 2026 William.Wangmy
