# 全域 ERP snail-platform-framework 详细设计

> 文档版本：V2.8
>
> 编制：ERP 架构设计组
>
> 日期：2026 年 12 月
>
> Snail Platform ERP 内部技术文档

---

## 目录

- [1 概述](#1-概述)
  - [1.1 编制目的](#11-编制目的)
  - [1.2 设计依据](#12-设计依据)
  - [1.3 适用范围与边界](#13-适用范围与边界)
  - [1.4 当前代码基线与实施状态](#14-当前代码基线与实施状态)
- [2 总体设计](#2-总体设计)
  - [2.1 模块清单与依赖关系](#21-模块清单与依赖关系)
  - [2.2 依赖边界与约束](#22-依赖边界与约束)
  - [2.3 包结构与命名规范](#23-包结构与命名规范)
  - [2.4 自动装配规范](#24-自动装配规范)
  - [2.5 配置属性规范](#25-配置属性规范)
  - [2.6 错误码与消息规范](#26-错误码与消息规范)
  - [2.7 版本与兼容性](#27-版本与兼容性)
- [3 snail-platform-framework-core 详细设计](#3-snail-platform-framework-core-详细设计)
  - [3.1 模块定位与职责](#31-模块定位与职责)
  - [3.2 统一响应与分页](#32-统一响应与分页)
    - [3.2.1 统一响应模型](#321-统一响应模型)
    - [3.2.2 分页查询契约](#322-分页查询契约)
  - [3.3 统一异常与错误码](#33-统一异常与错误码)
  - [3.4 公共常量与上下文](#34-公共常量与上下文)
    - [3.4.1 公共常量](#341-公共常量)
    - [3.4.2 traceId 与上下文传播](#342-traceid-与上下文传播)
  - [3.5 通用工具与树结构](#35-通用工具与树结构)
    - [3.5.1 通用工具](#351-通用工具)
    - [3.5.2 树结构工具](#352-树结构工具)
  - [3.6 时钟、校验与加密扩展](#36-时钟校验与加密扩展)
    - [3.6.1 时钟抽象](#361-时钟抽象)
    - [3.6.2 通用校验](#362-通用校验)
    - [3.6.3 加密工具（可选阶段）](#363-加密工具可选阶段)
  - [3.7 Maven 依赖与包结构](#37-maven-依赖与包结构)
  - [3.8 与其他模块的职责边界](#38-与其他模块的职责边界)
  - [3.9 实施优先级与验收标准](#39-实施优先级与验收标准)
- [4 snail-platform-framework-bootstrap 详细设计](#4-snail-platform-framework-bootstrap-详细设计)
  - [4.1 模块定位与作用](#41-模块定位与作用)
  - [4.2 Maven 依赖与包结构](#42-maven-依赖与包结构)
  - [4.3 配置属性（SnailDeploymentProperties）](#43-配置属性snaildeploymentproperties)
  - [4.4 模块元数据模型](#44-模块元数据模型)
  - [4.5 元数据加载、校验与注册](#45-元数据加载校验与注册)
  - [4.6 依赖闭包与 Schema 校验](#46-依赖闭包与-schema-校验)
  - [4.7 部署装配流程与能力信息](#47-部署装配流程与能力信息)
  - [4.8 启动报告、日志与失败场景](#48-启动报告日志与失败场景)
  - [4.9 自动装配顺序与模块协作](#49-自动装配顺序与模块协作)
  - [4.10 通用上下文传播器装配](#410-通用上下文传播器装配)
  - [4.11 测试与验收标准](#411-测试与验收标准)
- [5 snail-platform-framework-i18n 详细设计](#5-snail-platform-framework-i18n-详细设计)
  - [5.1 模块定位](#51-模块定位)
  - [5.2 依赖与包结构](#52-依赖与包结构)
  - [5.3 配置属性与启动校验](#53-配置属性与启动校验)
  - [5.4 MessageSource 与消息解析](#54-messagesource-与消息解析)
  - [5.5 Locale 上下文、异步传播与跨进程约定](#55-locale-上下文异步传播与跨进程约定)
  - [5.6 语言标签规范化与 Locale 匹配](#56-语言标签规范化与-locale-匹配)
  - [5.7 消息资源组织与完整性](#57-消息资源组织与完整性)
  - [5.8 当前实现差距与实施顺序](#58-当前实现差距与实施顺序)
  - [5.9 验收标准](#59-验收标准)
- [6 snail-platform-framework-web 详细设计](#6-snail-platform-framework-web-详细设计)
  - [6.1 模块定位与作用](#61-模块定位与作用)
  - [6.2 依赖与包结构](#62-依赖与包结构)
  - [6.3 语言协商与 Locale 上下文](#63-语言协商与-locale-上下文)
  - [6.4 Web 异常处理与错误响应](#64-web-异常处理与错误响应)
  - [6.5 请求链路追踪与上下文传播](#65-请求链路追踪与上下文传播)
  - [6.6 自动装配与扩展约束](#66-自动装配与扩展约束)
  - [6.7 当前实现状态](#67-当前实现状态)
  - [6.8 验收标准](#68-验收标准)
  - [6.9 后续增强（P1）](#69-后续增强p1)
- [7 snail-platform-framework-data 详细设计](#7-snail-platform-framework-data-详细设计)
  - [7.1 模块定位与作用](#71-模块定位与作用)
  - [7.2 依赖与包结构](#72-依赖与包结构)
  - [7.3 配置属性](#73-配置属性)
  - [7.4 数据源与 Schema 注册设计](#74-数据源与-schema-注册设计)
  - [7.5 Flyway 迁移注册设计](#75-flyway-迁移注册设计)
  - [7.6 MyBatis-Plus 持久化底座](#76-mybatis-plus-持久化底座)
  - [7.7 表公共字段与审计填充](#77-表公共字段与审计填充)
  - [7.8 分页与排序设计](#78-分页与排序设计)
  - [7.9 多租户数据隔离设计](#79-多租户数据隔离设计)
  - [7.10 运行观测与安全边界](#710-运行观测与安全边界)
  - [7.11 当前实现状态与实施顺序](#711-当前实现状态与实施顺序)
  - [7.12 验收标准](#712-验收标准)
- [8 snail-platform-framework-security 详细设计](#8-snail-platform-framework-security-详细设计)
  - [8.1 模块定位与作用](#81-模块定位与作用)
  - [8.2 依赖与包结构](#82-依赖与包结构)
  - [8.3 配置属性](#83-配置属性)
  - [8.4 IAM 安全契约与令牌声明](#84-iam-安全契约与令牌声明)
  - [8.5 多发行方 JWT 校验与默认安全链](#85-多发行方-jwt-校验与默认安全链)
  - [8.6 可信主体、安全上下文与功能权限](#86-可信主体安全上下文与功能权限)
  - [8.7 与数据层、审计和租户的集成](#87-与数据层审计和租户的集成)
  - [8.8 数据权限扩展契约](#88-数据权限扩展契约)
  - [8.9 异步任务与系统任务身份绑定](#89-异步任务与系统任务身份绑定)
  - [8.10 当前实现状态与实施顺序](#810-当前实现状态与实施顺序)
  - [8.11 验收标准](#811-验收标准)
- [9 snail-platform-framework-event 详细设计](#9-snail-platform-framework-event-详细设计)
  - [9.1 模块定位与作用](#91-模块定位与作用)
  - [9.2 依赖与包结构](#92-依赖与包结构)
  - [9.3 配置属性](#93-配置属性)
  - [9.4 事件契约、命名与版本](#94-事件契约命名与版本)
  - [9.5 事务性发布、Outbox 与中继](#95-事务性发布outbox-与中继)
  - [9.6 本地订阅、幂等消费与失败治理](#96-本地订阅幂等消费与失败治理)
  - [9.7 上下文传播与多租户隔离](#97-上下文传播与多租户隔离)
  - [9.8 多数据源与模块接入边界](#98-多数据源与模块接入边界)
  - [9.9 可观测性、清理与运行约束](#99-可观测性清理与运行约束)
  - [9.10 当前实现状态与实施顺序](#910-当前实现状态与实施顺序)
  - [9.11 验收标准](#911-验收标准)
- [10 snail-platform-framework-cache 详细设计](#10-snail-platform-framework-cache-详细设计)
  - [10.1 模块定位与作用](#101-模块定位与作用)
  - [10.2 依赖与包结构](#102-依赖与包结构)
  - [10.3 配置属性与条件装配](#103-配置属性与条件装配)
  - [10.4 核心抽象与调用契约](#104-核心抽象与调用契约)
  - [10.5 本地缓存与 Redis 适配规则](#105-本地缓存与-redis-适配规则)
  - [10.6 事务一致性、失效与故障降级](#106-事务一致性失效与故障降级)
  - [10.7 度量、健康与职责边界](#107-度量健康与职责边界)
  - [10.8 当前实现状态与实施顺序](#108-当前实现状态与实施顺序)
  - [10.9 验收标准](#109-验收标准)
- [11 snail-platform-framework-observability 详细设计](#11-snail-platform-framework-observability-详细设计)
  - [11.1 模块定位与作用](#111-模块定位与作用)
  - [11.2 依赖与包结构](#112-依赖与包结构)
  - [11.3 配置属性与条件装配](#113-配置属性与条件装配)
  - [11.4 traceId 与追踪上下文桥接](#114-traceid-与追踪上下文桥接)
  - [11.5 日志字段、结构化输出与脱敏](#115-日志字段结构化输出与脱敏)
  - [11.6 指标、健康与归口规则](#116-指标健康与归口规则)
  - [11.7 职责边界与独立模块准入门槛](#117-职责边界与独立模块准入门槛)
  - [11.8 当前实现状态与实施顺序](#118-当前实现状态与实施顺序)
  - [11.9 验收标准](#119-验收标准)
- [12 snail-platform-framework-excel 详细设计](#12-snail-platform-framework-excel-详细设计)
  - [12.1 模块定位与作用](#121-模块定位与作用)
  - [12.2 依赖与包结构](#122-依赖与包结构)
  - [12.3 导出设计](#123-导出设计)
  - [12.4 导入设计](#124-导入设计)
  - [12.5 资源限制与安全基线](#125-资源限制与安全基线)
  - [12.6 上游引擎风险与选型门禁](#126-上游引擎风险与选型门禁)
  - [12.7 职责边界](#127-职责边界)
  - [12.8 当前实现状态与实施顺序](#128-当前实现状态与实施顺序)
  - [12.9 验收标准](#129-验收标准)
- [13 snail-platform-framework-archunit 详细设计](#13-snail-platform-framework-archunit-详细设计)
  - [13.1 模块定位与作用](#131-模块定位与作用)
  - [13.2 依赖与包结构](#132-依赖与包结构)
  - [13.3 规则契约与作用域](#133-规则契约与作用域)
  - [13.4 规则目录与判定边界](#134-规则目录与判定边界)
  - [13.5 使用方式、例外治理与演进](#135-使用方式例外治理与演进)
  - [13.6 当前实现状态与实施顺序](#136-当前实现状态与实施顺序)
  - [13.7 验收标准](#137-验收标准)
- [14 snail-platform-framework-test 详细设计](#14-snail-platform-framework-test-详细设计)
  - [14.1 模块定位与作用](#141-模块定位与作用)
  - [14.2 依赖与包结构](#142-依赖与包结构)
  - [14.3 使用边界与执行约定](#143-使用边界与执行约定)
  - [14.4 测试 Profile 约定](#144-测试-profile-约定)
  - [14.5 集成测试标记与应用上下文测试辅助](#145-集成测试标记与应用上下文测试辅助)
  - [14.6 模块元数据与装配报告测试构造器](#146-模块元数据与装配报告测试构造器)
  - [14.7 Testcontainers 生命周期支持](#147-testcontainers-生命周期支持)
  - [14.8 当前实现状态与实施顺序](#148-当前实现状态与实施顺序)
  - [14.9 验收标准](#149-验收标准)
- [15 跨模块装配顺序与配置汇总](#15-跨模块装配顺序与配置汇总)
  - [15.1 自动装配顺序](#151-自动装配顺序)
  - [15.2 配置示例](#152-配置示例)
  - [15.3 框架整体验收基线](#153-框架整体验收基线)

---

## 1 概述

### 1.1 编制目的

本文件是 snail-platform-framework 的模块级详细设计，用于明确各共享技术子模块的职责边界、Maven 模块与包结构、配置属性、接口契约、自动装配方式、验证与错误处理规则以及验收基线，作为框架实现和各业务服务接入的统一设计依据。

本设计遵循“文档先行、接口先行、骨架先行”的原则：框架及业务实现须先有明确详细设计再编码，并以本设计为统一契约。实现与设计不一致时，应评估实现行为是否比文档约定更具业务或工程价值：价值更高的实现回写更新设计，否则修正实现；不得让文档与代码长期并存两套事实。

### 1.2 设计依据

- 《项目结构与模块设计方案》：模块分层、目录结构、命名规范、包结构与装配模型。
- 《系统划分与服务建设方案》：逻辑服务边界、一服务一 Schema、国际化横切能力要求。
- 《技术选型清单》：框架与第三方组件的锁定版本、国际化技术约定与编码约束。
- 当前仓库 snail-platform-framework 源码与各模块 README：作为本设计的实现基线与验证依据，与本设计同步维护。

### 1.3 适用范围与边界

本设计覆盖 snail-platform-framework 父模块及其下 12 个子模块：core、bootstrap、web、data、security、i18n、event、cache、observability、excel、archunit、test。12 个子模块均已创建 Maven 子模块、接入父 POM 与 BOM，具备源码、自动装配、使用说明与自动化测试；cache 的真实 Redis 集成、observability 的真实外部观测后端端到端、以及各模块真实基础设施验收仍未执行。

本设计不包含以下内容：平台底座与 ERP 各业务服务的领域模型、业务接口与表设计；BFF 接口聚合逻辑；前端页面与 SDK 实现；Kubernetes/Helm 等部署运维脚本细节。上述内容由对应模块或专项详细设计文档定义。

框架模块不得包含任何业务领域模型，不得依赖具体业务服务模块；业务模块只能依赖框架公开接口，不得绕过框架直接引入可选基础设施客户端实现。

### 1.4 当前代码基线与实施状态

V2.9 同步实现状态：framework-cache、framework-observability、framework-excel 已创建 Maven 子模块、加入父 POM 与 BOM，具备源码、自动装配、README 与自动化测试（本次实测 cache 56 项、observability 74 例、excel 30 项通过），框架子模块由 9 个调整为 12 个；真实 Redis 集成、真实观测后端端到端、真实业务 Excel 场景与大文件基准仍待执行。V2.8 在现有 9 个已落地子模块基础上新增 framework-cache、framework-observability、framework-excel 的建设设计。V2.7 同步框架实现状态：framework-security、framework-event、framework-archunit 与 framework-test 的本期能力已落地并配有自动化测试；真实 MySQL 8.4、真实 Keycloak/JWKS 以及需要 Docker 的容器验收仍未执行，RabbitMQ 容器工厂与各业务服务的架构门禁批量接入仍为后续项。V2.5 移除 framework-remote 模块及配套的服务调用配置、校验、测试与设计章节。当前框架不再提供服务间同步调用能力；后续如确有跨服务同步调用场景，应独立评审并优先复用官方客户端能力，不保留无明确使用需求的框架模块。framework-data 已实现统一建设与 H2 自动化测试，真实 MySQL 8.4 Testcontainers 等验收仍待执行。

| 子模块 | 当前代码状态 | 目标与验收基线 |
| --- | --- | --- |
| snail-platform-framework-core | 已实现统一响应/分页查询、异常/错误码、常量/traceId/上下文传播、通用工具/树/校验/时钟与加密工具；已有 ContextPropagator、DateUtils、HttpUtils 共 3 个测试类 9 项回归测试，其余公共基础类单测待补 | 作为全框架与业务共享的公共基础内核；持续补齐公共基础类单元测试，保持公共契约与空值安全 |
| snail-platform-framework-bootstrap | 已实现配置属性绑定与校验、模块元数据加载与业务校验、依赖闭包/循环检测、Schema 独占、能力与降级汇总、部署报告及全局 ContextPropagator 自动装配；已有 3 个测试类 9 项测试 | 启动装配主链路已落地；按 4.11 补齐元数据、依赖、Schema、报告、配置校验等其他自动化测试 |
| snail-platform-framework-i18n | 已实现配置校验、统一 MessageSource 与 I18nMessageResolver、SupportedLocaleMatcher、基于 LocaleContextHolder 的 SnailLocaleContext、LocaleContextSnapshotProvider 及资源完整性测试 | 本期国际化基础能力已落地；事件、安全等跨进程/跨线程接入按各自模块设计推进 |
| snail-platform-framework-web | 已实现 Accept-Language q 权重解析、Locale 与 MVC 桥接、统一异常/校验错误响应、TraceFilter/LocaleFilter、自动装配及单元/MockMvc 集成测试 | P0 HTTP 适配已落地；按需推进 6.8 的响应适配、文件导出辅助、OpenAPI 与观测能力 |
| snail-platform-framework-data | 统一建设代码与 H2 自动化测试已落地，真实 MySQL 8.4 验收待执行 | 按第7章本次统一建设模块数据源与事务、Schema 解析、Flyway 迁移注册、MyBatis-Plus 持久化底座、分页与排序、多租户行级隔离、表公共字段与审计填充及数据访问观测 |
| snail-platform-framework-security | 已实现多发行方 JWT 资源服务器、不可变主体与安全上下文、权限与数据/租户适配、系统任务身份绑定及自动化测试 | 本期安全基础能力已落地；真实 Keycloak/JWKS 端到端与跨租户验收待执行 |
| snail-platform-framework-event | 已实现事件信封与事务性发布、Outbox/Inbox、租约中继、本地订阅投递、重试死信、恢复清理与观测，H2 自动化测试通过 | 本期本地事务性事件能力已落地；真实 MySQL 8.4 多实例、租约与清理验收待执行；MQ 适配不在本期 |
| snail-platform-framework-cache | 已实现缓存抽象、本地 Caffeine 与可选 Redisson 条件适配、租户/版本隔离、事务提交后失效及可选观测，56 项自动化测试通过 | 按第10章验收；真实 Redis 连接、TTL、超时与故障恢复集成验收待执行 |
| snail-platform-framework-observability | 已实现稳定 MDC 字段、日志脱敏入口、traceId 读取与回退、上下文快照、低基数指标辅助与条件化健康项，74 例自动化测试通过 | 按第11章验收；真实 OpenTelemetry/Micrometer Tracing 后端与导出未验证，模块不引入后端 |
| snail-platform-framework-excel | 已基于 FastExcel 1.3.0 实现流式 xlsx 导入导出、类型转换、公式注入防护、资源限制与错误报告，30 项自动化测试通过 | 按第12章验收；真实业务场景与大文件基准待执行 |
| snail-platform-framework-archunit | 已实现 ArchitectureScope、A-01 至 A-09 规则、兼容常量与正反夹具自测；尚未接入各业务服务构建门禁 | 持续补齐规则与夹具；业务代码落地后在独立架构测试模块接入并纳入默认构建 |
| snail-platform-framework-test | 已实现 Profile 规范化、@SnailIntegrationTest、上下文测试辅助、两类测试构造器与可选 MySQL 容器工厂；无 Docker 自动化测试通过，真实容器分组未执行 | 在具备 Docker 的 CI 执行并保留真实容器验收证据；按需推进各模块测试接入，RabbitMQ 工厂待 BOM 引入后另行评估 |

## 2 总体设计

### 2.1 模块清单与依赖关系

| Maven 模块 | 核心职责 | 允许依赖 | 可选/外部依赖 |
| --- | --- | --- | --- |
| snail-platform-framework | 框架父模块，仅负责子模块聚合与统一构建 | snail-platform-bom | 无 |
| framework-core | 全模块共享公共基础内核：统一响应/分页、异常与错误码、常量/上下文、通用工具/树/校验/时钟 | Hutool、Jackson、Jakarta Validation API、SLF4J、Bouncy Castle（bcprov-jdk18on，版本由 BOM 管理） | 无 |
| framework-bootstrap | 框架启动装配：部署配置、模块元数据、依赖闭包校验、部署报告；统一装配全局 ContextPropagator | framework-core、Spring Core、Spring Boot Autoconfigure、SnakeYAML、SLF4J | 无 |
| framework-i18n | 统一 MessageSource 与消息解析、Locale 上下文与快照提供者、语言匹配与国际化配置 | framework-core、Spring Context、Spring Boot Autoconfigure | 无 |
| framework-web | Servlet MVC 通用 HTTP 适配：Locale 协商与响应头、统一错误响应、请求追踪与自动装配 | framework-core、framework-i18n、Spring Web | 按需可选：Springdoc（接口文档）、Micrometer Tracing/OpenTelemetry（观测） |
| framework-data | 模块 Schema 解析、数据源与事务、Flyway 迁移、MyBatis-Plus 持久化、表公共字段与审计填充、分页与安全排序、多租户行级隔离与数据访问观测 | framework-core、framework-bootstrap、Spring JDBC、Flyway、MyBatis-Plus 及 JSqlParser 适配 | HikariCP、Actuator/Micrometer，版本由 BOM 管理 |
| framework-security | JWT 资源服务器、权限点与数据权限扩展点 | framework-core、Spring Boot Autoconfigure、Spring Security 资源服务器/JOSE/Config；framework-web、framework-data 为 optional | Keycloak/OIDC 作为外部认证源；framework-web/data 按需集成 |
| framework-event | 领域事件信封、事务性 Outbox/Inbox、本地订阅投递、租约中继、重试死信、恢复清理与观测 | framework-core、Spring Boot Autoconfigure、Spring JDBC；framework-data/security/i18n 为 optional | framework-data/security/i18n、Actuator（可选集成） |
| framework-cache | 统一缓存抽象与治理：缓存策略、租户/key、TTL/容量、空值、单飞回源、事务后失效与观测；本地 Caffeine，Redis 可选适配 | framework-core、Spring Boot Autoconfigure、SLF4J；本地实现所需 Caffeine 由 BOM 管理 | Redisson 仅在 provider=redis 时按需引入并由应用提供客户端；不配置 Redis 连接，不封装基础设施客户端 |
| framework-observability | 可观测性约定与薄适配：traceId/官方 Span 桥接、MDC 与脱敏辅助、低基数指标/健康归口；不重建日志、指标、追踪 SDK | framework-core、Spring Boot Autoconfigure、SLF4J；以独立制品必要性评估通过为前提 | Actuator、Micrometer、Micrometer Tracing、OpenTelemetry API 及对应官方桥接仅 optional；不引入 Agent/Collector/SDK 强制依赖 |
| framework-excel | 通用流式 xlsx 导出、导入、列映射、类型转换、逐行错误与安全限额；首期仅 .xlsx，不含业务规则与落库 | framework-core、最终选定的 Excel 流式引擎（仅实现层依赖，选型待门禁并由 BOM 管理） | framework-i18n 可选用于表头与错误本地化；不依赖 web/data/security/bootstrap，不提供 Starter |
| framework-archunit | 可复用 ArchUnit 架构约束规则集 | ArchUnit（版本由 BOM 管理）；JUnit Jupiter 仅用于规则库自测 | 无 |
| framework-test | 统一测试 Profile、集成测试入口、上下文测试辅助、元数据/装配报告测试构造器、可选 MySQL 容器工厂 | spring-boot-starter-test（内含 Spring Boot Test、JUnit 5、AssertJ、Mockito） | framework-bootstrap、framework-web、Testcontainers 2.x `testcontainers-junit-jupiter`/`testcontainers-mysql` 为 optional；MySQL Connector/J 仅用于自身容器测试 |

### 2.2 依赖边界与约束

1. 框架模块只依赖标准库、Spring 基础模块和框架自身子模块，禁止依赖任何具体业务服务模块（包括其 api/core）。
2. framework-core 可使用与具体基础设施无关的通用库（Hutool、Jackson、Jakarta Validation API、SLF4J 等，版本由 BOM 管理），但不得依赖任何其他框架模块或 Spring Boot 自动装配、Web/Servlet、数据、安全、事件模块，不得依赖 Nacos、RocketMQ、RabbitMQ、APISIX、MyBatis、Redis 等基础设施实现。
3. framework-bootstrap 可依赖 framework-core，不得依赖 Web、数据、安全、事件、国际化等运行时实现；它通过 Spring 注入收集 ContextSnapshotProvider，装配模块必须显式依赖 framework-bootstrap 以启用启动装配与依赖闭包校验。
4. framework-i18n 不依赖 Web，依赖 framework-core 实现 ContextSnapshotProvider；framework-core 不反向依赖 i18n。framework-bootstrap 统一装配全局 ContextPropagator，但不编译依赖 i18n 或其他 provider 实现模块。framework-web 依赖 i18n 与 core；framework-data 依赖 core 与 bootstrap，并使用 Spring JDBC、Flyway、MyBatis-Plus 及 JSqlParser 适配。framework-security 依赖 core 与 Spring Security 资源服务器相关模块，framework-web、framework-data 为 optional，按需接入安全错误响应与数据/租户适配。framework-event 依赖 core、Spring JDBC 与 Boot Autoconfigure，framework-data、framework-security、framework-i18n 与 Actuator 为 optional，按类与配置条件装配。framework-archunit 仅依赖 ArchUnit，JUnit Jupiter 仅用于自身测试；framework-test 只在测试类路径使用，framework-bootstrap、framework-web 与 Testcontainers 2.x `testcontainers-junit-jupiter`/`testcontainers-mysql` 为 optional，MySQL Connector/J 仅用于自身容器测试。
5. 业务服务 core 只能依赖框架公开模块与其他服务 api，禁止依赖其他服务 core；api 模块保持轻量，不得依赖持久化框架或 Web 实现。
6. 可选基础设施依赖不得出现在框架核心模块或业务 core 的必选依赖中。Nacos Discovery、Spring Cloud LoadBalancer、RabbitMQ/RocketMQ 客户端等由需要对应能力的应用显式引入，未引入时不参与装配。

### 2.3 包结构与命名规范

框架子模块统一使用 Maven 坐标 snail-platform-framework-<capability>，打包方式为 jar，版本继承项目属性 revision。Java 包统一使用 com.snail.platform.framework.<capability>，能力分组使用下一级包。

| 子模块 | Java 包结构 | 说明 |
| --- | --- | --- |
| framework-core | com.snail.platform.framework.core.response / com.snail.platform.framework.core.query / com.snail.platform.framework.core.error / com.snail.platform.framework.core.constant / com.snail.platform.framework.core.context / com.snail.platform.framework.core.clock / com.snail.platform.framework.core.util / com.snail.platform.framework.core.tree / com.snail.platform.framework.core.validation / com.snail.platform.framework.core.crypto | response 放统一响应/分页结果；query 放分页查询契约；error 放错误码与统一异常；constant 放协议头/MDC/日期格式常量；context 放 traceId 与上下文传播 SPI；clock 放时间抽象；util 放通用工具；tree 放树结构工具；validation 放通用校验；crypto 放通用加解密工具 |
| framework-bootstrap | com.snail.platform.framework.bootstrap.deployment / com.snail.platform.framework.bootstrap.module / com.snail.platform.framework.bootstrap.context | deployment 放配置、装配报告与自动装配；module 放元数据模型、加载、注册与闭包校验；context 放全局上下文传播器自动装配 |
| framework-i18n | com.snail.platform.framework.i18n | 配置属性、单源 Locale 上下文与快照提供者、语言匹配、统一消息解析、MessageSource 自动装配 |
| framework-web | com.snail.platform.framework.web.i18n / com.snail.platform.framework.web.error / com.snail.platform.framework.web.trace | i18n 放 LocaleFilter、AcceptLanguageParser、MVC Locale 桥接与 Web 自动装配；error 放统一异常处理、错误响应与错误写出；trace 放请求链路追踪过滤器 |
| framework-data | com.snail.platform.framework.data | config/schema/datasource/migration/mybatis/tenant/observability 分责：config 放 SnailDataProperties；schema 放 ModuleSchemaRegistry；datasource 放 ModuleDataSourceRegistry、ModuleDataAccess；migration 放 FlywayMigrationRegistrar；mybatis 放 ORM、PageAssembler、排序白名单与审计；tenant 放 TenantProvider、TenantTablePolicy 与 SnailTenantLineHandler；observability 放连接池与迁移观测 |
| framework-security | com.snail.platform.framework.security | 安全配置属性、Resource Server 自动装配、权限与数据权限扩展接口 |
| framework-event | com.snail.platform.framework.event | 事件信封、发布端口、本地/Outbox 扩展接口 |
| framework-cache | com.snail.platform.framework.cache  
com.snail.platform.framework.cache.local / redis / autoconfigure（规划） | cache 放核心抽象与策略；local 封装 Caffeine；redis 为条件适配；属性绑定、指标与健康按能力分放，不外泄实现类型 |
| framework-observability | com.snail.platform.framework.observability  
com.snail.platform.framework.observability.config / trace / logging / metrics / health / autoconfigure（规划） | config 放属性与开关；trace 复用 core TraceContext 并桥接官方上下文；logging/metrics/health 放可选适配；不建立第二套线程上下文 |
| framework-excel | com.snail.platform.framework.excel  
com.snail.platform.framework.excel.export / importing / convert / template / limits / i18n（规划） | export/importing 放流式导出与读取契约及实现，convert 放类型转换，template 放表头映射，limits 放资源与安全检查，i18n 放可选本地化；底层引擎仅在实现内部 |
| framework-archunit | com.snail.platform.framework.archunit | 架构规则常量与规则工厂 |
| framework-test | com.snail.platform.framework.test | 测试基座、Profile 与测试辅助类 |

### 2.4 自动装配规范

1. 需要注册 Bean 的框架模块必须在 src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports 中登记自动装配类，类使用 @AutoConfiguration 标注，不得依赖业务应用的组件扫描路径。
2. 自动装配类中的 Bean 方法必须使用 @ConditionalOnMissingBean 允许业务侧或装配侧覆盖；使用 @EnableConfigurationProperties 注册配置属性类，属性类使用 @ConfigurationProperties 并保持无副作用。
3. 依赖其他框架模块的自动装配通过 @AutoConfiguration(after = ...) 或 afterName 明确顺序，不得依赖类路径扫描顺序；例如 DataAutoConfiguration（framework-data）必须排在 DeploymentAutoConfiguration（framework-bootstrap）之后。
4. 可选适配器的自动装配必须同时使用 @ConditionalOnClass 与配置条件（如 provider 匹配），确保未引入对应依赖时不会加载任何相关类。
5. 配置不合法时在启动阶段快速失败并给出可定位的错误信息，不允许带病运行或静默降级为错误默认值。

### 2.5 配置属性规范

所有框架配置属性统一使用 snail 前缀，按能力域分组，使用 kebab-case 命名；业务代码和框架实现不得引用 Nacos 专属注解，统一通过 Spring 配置属性读取。

| 属性前缀 | 所属模块 | 用途 |
| --- | --- | --- |
| snail.deployment.* | framework-bootstrap | 部署单元名称、启用模块清单、模块元数据扫描位置 |
| snail.event.* | framework-bootstrap / framework-event 适配器 | 事件发布模式与适配器配置 |
| snail.gateway.* | framework-bootstrap | 网关形态声明（nginx / apisix / none） |
| snail.i18n.* | framework-i18n | 默认语言、支持语言、回退语言、消息资源 basename |
| snail.data.* | framework-data | 模块 Schema 覆盖、独立数据源与连接池、迁移锁重试、MyBatis-Plus 分页排序，以及多租户开关与平台表白名单（已绑定并校验） |
| snail.security.* | framework-security | JWT 资源服务器与权限配置 |
| snail.cache.* | framework-cache（规划） | 缓存开关、provider=local / redis、key 前缀、默认 TTL、容量与统计；不配置 Redis 地址、密码和连接池 |
| snail.observability.* | framework-observability（规划） | 可观测性总开关、服务名、日志脱敏与指标/健康薄层开关；导出端点、采样与连接由官方组件配置决定 |

### 2.6 错误码与消息规范

framework-core 的 error 包定义统一 ErrorCode 接口、通用错误码与基础异常；framework-web 的异常处理器负责捕获异常、映射 HTTP 状态并调用 framework-i18n 的 MessageSource 解析本地化消息。错误码使用稳定字符串标识，消息 key 与错误码保持一致，禁止在代码中直接输出中文或英文提示文案。

错误码建议格式：snail.framework.<module>.<scene>，例如 snail.framework.bootstrap.no-modules-enabled；公共消息资源由 framework-i18n 统一维护，业务模块按服务独立维护消息资源。异常日志记录错误码与关键参数，不记录密钥、令牌等敏感信息。

### 2.7 版本与兼容性

框架模块版本统一继承 BOM 中的 revision；第三方依赖版本统一由 BOM 管理，不得在框架模块重复声明版本号。框架公开接口遵循向后兼容原则：新增能力优先新增方法或扩展接口，破坏性变更必须升级主版本并同步更新所有依赖方。

## 3 snail-platform-framework-core 详细设计

### 3.1 模块定位与职责

framework-core 是所有框架模块与业务模块共享的公共基础内核，不承载任何业务领域模型，也不依赖具体业务服务模块。core 的目标是沉淀所有模块可能复用的无业务语义基础能力：统一响应与分页、统一异常与错误码、公共常量与上下文、通用工具、树结构、通用校验与时间抽象等。

core 不强制“纯 JDK”，允许引入与具体基础设施无关的通用基础库（Hutool、Jackson、Jakarta Validation API、SLF4J，以及按需的 BouncyCastle），版本统一由 BOM 管理；但不得引入 Spring Web/Servlet、Spring Security、JDBC/MyBatis/Flyway、Nacos/MQ/Redis 等基础设施实现。

core 只定义协议无关的模型和契约；Web 相关的 Controller 适配、异常捕获、HTTP 状态映射、Locale 解析与 MessageSource 消息填充由 framework-web 完成；登录人、租户、法人、权限与数据权限等身份授权上下文由 framework-security 负责；framework-data 在可信租户上下文下执行共享 Schema 的 tenant_id 行级隔离，并提供持久化与分页排序装配。

设计参考 Alibaba COLA、yudao/ruoyi-vue-pro、RuoYi 及同级 snail-platform 的响应/异常/工具分层思路，仅借鉴设计模式与 API 风格，不照搬其依赖布局、整型错误码和具体包名。

### 3.2 统一响应与分页

#### 3.2.1 统一响应模型

在 com.snail.platform.framework.core.response 包中定义统一响应模型，所有 REST Controller 的返回体统一包装，禁止直接返回原始对象、Map 或异常字符串；core 不依赖 MessageSource，错误 message 由 framework-web 结合错误码与 Locale 解析填充。

| 模型 | 字段与类型 | 说明 |
| --- | --- | --- |
| ApiResponse<T> | code: String  
message: String  
data: T  
traceId: String  
timestamp: Instant | 统一响应信封：code 为 String 类型稳定业务码/错误码，成功码常量 "0"；message 为本地化提示，成功时可为空，错误由 framework-web 解析填充；data 为业务数据；traceId 可选；timestamp 使用 UTC Instant |
| PageResult<T> | items: List<T>  
total: long  
page: int  
size: int | 统一分页结果模型，字段固定为 items、total、page、size；构造时 items 归一化为不可变列表 |

ApiResponse 提供 success()、success(data)、failure(code, message) 等静态工厂；成功响应固定 code="0"、失败响应 data 为空；失败 message 只保存可解析的展示文案，不返回异常堆栈。

PageResult 提供 of(items, total, page, size) 与 empty(page, size) 工厂；空列表归一化为 List.of()，避免调用方重复判空。

#### 3.2.2 分页查询契约

| 类型 | 定义 | 说明 |
| --- | --- | --- |
| PageQuery（接口） | Integer pageNum()、Integer pageSize() | 分页查询入参契约，各业务 Query record 实现接口并自行定义默认值与校验；接口不绑定具体 ORM |
| PageLimits（工具类） | DEFAULT_PAGE_NUM=1、DEFAULT_PAGE_SIZE=20、MAX_PAGE_SIZE=200；归一化与上限校验方法 | 统一分页默认值与上限，业务 Query 与 framework-data 的 PageAssembler 共用同一口径 |

分页查询入参使用 PageQuery 接口而非基类，避免占用业务 record 的单继承；MyBatis-Plus 分页对象装配由 framework-data 的 PageAssembler 根据 PageQuery 统一完成，core 不依赖持久化框架。

### 3.3 统一异常与错误码

在 com.snail.platform.framework.core.error 包中定义 ErrorCode 接口、通用错误码枚举 CommonErrorCode、基础异常 SnailException 及 BizException、SystemException。业务模块按需定义自己的 ErrorCode 枚举并复用异常类型，错误码全局唯一，messageKey 与国际化资源 key 保持一致。

| 类型 | 定义 | 说明 |
| --- | --- | --- |
| ErrorCode（接口） | String code()、String messageKey()、int defaultHttpStatus() | 错误码、消息 key 与默认 HTTP 状态；core 只定义契约，不硬编码文案 |
| CommonErrorCode（枚举） | BAD_REQUEST、VALIDATION_ERROR、UNAUTHORIZED、FORBIDDEN、NOT_FOUND、CONFLICT、TOO_MANY_REQUESTS、INTERNAL_ERROR、SERVICE_UNAVAILABLE | 通用错误码，code/messageKey 使用 snail.common.error.* 命名空间，默认状态依次映射 400/400/401/403/404/409/429/500/503 |
| SnailException | errorCode: ErrorCode、args: Object[]、httpStatus: int（可选覆盖） | 统一运行时异常基类，支持占位参数；由 framework-web 统一捕获、解析消息并映射 HTTP 状态 |
| BizException | 继承 SnailException | 业务拒绝异常，提供 badRequest/unauthorized/forbidden/notFound/conflict 等快捷工厂；业务预期拒绝使用本类 |
| SystemException | 继承 SnailException | 系统级/基础设施故障，HTTP 状态取错误码默认值，也可在构造时通过 SnailException 显式覆盖；Web 层对状态码 ≥ 500 记 ERROR，其余记 WARN，不伪装为业务拒绝 |

错误码统一为 String 类型：成功码固定 "0"，错误码采用 snail.<domain>.<scene> 稳定字符串，禁止使用会被业务复用的裸数字；业务代码不得抛出裸 IllegalArgumentException/IllegalStateException 作为对外业务错误，不得自行拼接错误文案。core 中不包含中文/英文错误提示字面量。

### 3.4 公共常量与上下文

#### 3.4.1 公共常量

| 类 | 内容 | 说明 |
| --- | --- | --- |
| SnailHeaders | X-Trace-Id 等通用协议头常量 | traceId 等跨模块通用头；租户/法人/内部身份头由 framework-security 定义 |
| SnailMdcKeys | traceId、logicalService、module、tenantId、legalEntityId | 日志 MDC 键统一口径，供日志配置、Web/安全/事件模块引用 |
| SnailDateFormats | yyyyMMdd、yyyyMM、yyyy-MM-dd HH:mm:ss、yyyyMMddHHmmss、ISO 时间等 DateTimeFormatter 常量 | 线程安全的时间格式常量，避免各模块重复 ofPattern |
| SnailConstants | UTF-8、UTC、默认分页值、空值/分隔符等技术常量 | 仅放无业务语义的技术常量 |

#### 3.4.2 traceId 与上下文传播

| 类型 | 定义 | 说明 |
| --- | --- | --- |
| TraceContext | get()、set(traceId)、clear()、capture()、restore(traceId) | 当前线程 traceId 持有与清理，同步写入/清理日志 MDC；异步线程通过 capture/restore 显式传递 |
| TraceIdGenerator | generate()、isValid(traceId) | 生成技术 traceId 并校验传入格式（建议 [A-Za-z0-9-]{8,64}），防止伪造日志/控制字符注入 |
| ContextSnapshotProvider（接口） | name()、capture()、restore(snapshot)、clear() | 通用上下文快照扩展 SPI：core 不关心登录人/租户/语言字段，由 security、i18n 等模块实现 |
| ContextPropagator | 捕获/恢复/清理全部已注册 ContextSnapshotProvider 的上下文 | 供异步线程池、定时任务、事件消费等场景统一做上下文传播；由 framework-bootstrap 统一注册唯一 Bean 并收集全部 provider |

登录人快照、租户/法人上下文、权限点与数据权限上下文全部归属 framework-security，core 不定义这些业务语义上下文；core 只提供 traceId 与通用传播 SPI。Locale 上下文归属 framework-i18n，并由其实现 LocaleContextSnapshotProvider；全局 ContextPropagator 由 framework-bootstrap 统一注册并收集各模块贡献的 provider。

### 3.5 通用工具与树结构

#### 3.5.1 通用工具

在 com.snail.platform.framework.core.util 中收集团队通用的无业务语义工具，统一封装第三方库，避免各模块自行选择不同工具库或散落重复实现。

| 类 | 职责 | 依赖/说明 |
| --- | --- | --- |
| JsonUtils | JSON 序列化/反序列化、集合/对象转换 | 统一 Jackson 配置：支持 Java Time、UTC 时间格式；不引入 BeanUtils 反射拷贝 |
| DateUtils | UTC/指定时区转换、格式化、解析、起止时间计算 | 基于 java.time 与 SnailDateFormats，时区由调用方显式传入 |
| StringUtils | 判空、拼接、去空白、命名转换等字符串工具统一出口 | 封装 Hutool 字符串能力，保持 API 稳定 |
| Asserts / Validate | notNull、notBlank、isTrue、state 等参数/状态断言 | 失败抛出带 ErrorCode 与参数的 BizException，替代散落 if + IllegalArgumentException |
| FileUtils | 文件名清洗、扩展名提取、路径穿越检查、字节大小格式化 | 纯 JDK，无业务文件类型规则 |
| MaskUtils | 邮箱、手机号、身份证号、银行卡号等形态保留式脱敏 | 空值安全，供日志/审计/接口脱敏复用 |
| HttpUtils | Basic Auth 头拼装、URL 去尾斜杠、路径拼接 | 纯 JDK，不含具体第三方 API 逻辑 |
| IdUtils | UUID/短 ID 等技术型标识生成与校验 | 不负责业务单据编号，单据编号走 Leaf/common 服务 |

#### 3.5.2 树结构工具

| 类型 | 职责 | 说明 |
| --- | --- | --- |
| TreeNode<T>（接口） | 约定节点 ID、父 ID 与子节点访问/构建；实际类型签名为 TreeNode<ID, T> | 通用树节点模型，适用于组织树、部门树、菜单树、科目树、分类树等 |
| TreeUtils | 扁平列表转树（build）、树前序展平（flatten） | 空列表/空值安全；build 保持输入顺序并检测重复 ID；parentId 为 null、父节点不存在或等于自身时按根节点处理；无法从根节点归集的循环/孤儿节点抛出 IllegalArgumentException；不包含业务权限过滤、查找、排序、剪枝或节点路径 API |

### 3.6 时钟、校验与加密扩展

#### 3.6.1 时钟抽象

| 类型 | 职责 | 说明 |
| --- | --- | --- |
| SnailClock（接口） | Instant now()、LocalDate today(ZoneId)、ZoneId zone() | 统一时间来源；默认系统 UTC，支持测试固定时间与租户时区换算 |
| SystemSnailClock | 基于系统时钟的默认实现 | 业务模块通过注入/显式传入使用，避免直接调用 LocalDateTime.now() |

#### 3.6.2 通用校验

| 类型 | 职责 | 说明 |
| --- | --- | --- |
| ValidationGroups | Create、Update、Query、Delete 等通用校验分组接口 | 统一各模块 DTO 的创建/更新/查询校验分组 |
| @EnumValue + EnumValueValidator | 校验 String/Integer 编码是否为指定枚举的合法值 | 基于 Jakarta Validation API，避免各模块重复实现枚举编码校验 |
| 扩展约束（按需） | 手机号、日期范围、安全文本等通用约束注解 | 仅收通用约束，业务规则校验留在业务模块 |

校验注解依赖 jakarta.validation-api，运行时校验实现由应用侧 Spring Boot Validation Starter 提供；校验错误统一被 framework-web 转为 ApiResponse 错误响应。

#### 3.6.3 加密工具（可选阶段）

| 类型 | 职责 | 说明 |
| --- | --- | --- |
| CryptoUtils | SM2/SM3/SM4、AES 等通用加解密与摘要封装 | 基于 BouncyCastle，供安全与外部集成适配等模块复用；密码哈希、JWT 与密钥管理仍归 framework-security |

### 3.7 Maven 依赖与包结构

| 项目 | 内容 |
| --- | --- |
| 允许依赖 | JDK 21 标准库、Hutool（版本由 BOM 管理）、Jackson（Jackson Databind/JavaTime，版本由 BOM 管理）、jakarta.validation-api、slf4j-api、BouncyCastle（仅实现 crypto 时引入，版本由 BOM 管理）；测试作用域 JUnit 5/AssertJ |
| 禁止依赖 | framework-bootstrap、framework-web、framework-data、framework-security、framework-event 等其他框架子模块；Spring Web/Servlet、Spring Security、JDBC/Flyway/MyBatis、Nacos/APISIX/RocketMQ/RabbitMQ/Redis、业务模块 |
| 包结构 | com.snail.platform.framework.core.response：ApiResponse、PageResult  
com.snail.platform.framework.core.query：PageQuery、PageLimits  
com.snail.platform.framework.core.error：ErrorCode、CommonErrorCode、SnailException、BizException、SystemException  
com.snail.platform.framework.core.constant：SnailHeaders、SnailMdcKeys、SnailDateFormats、SnailConstants  
com.snail.platform.framework.core.context：TraceContext、TraceIdGenerator、ContextSnapshotProvider、ContextPropagator  
com.snail.platform.framework.core.clock：SnailClock、SystemSnailClock  
com.snail.platform.framework.core.util：JsonUtils、DateUtils、StringUtils、Asserts/Validate、FileUtils、MaskUtils、HttpUtils、IdUtils  
com.snail.platform.framework.core.tree：TreeNode、TreeUtils  
com.snail.platform.framework.core.validation：ValidationGroups、EnumValue、EnumValueValidator  
com.snail.platform.framework.core.crypto：CryptoUtils（可选） |
| 当前状态 | 上述响应、异常、常量、上下文、工具、树、校验、时钟及加密类均已实现并通过编译；core 已有 ContextPropagator、DateUtils、HttpUtils 共 3 个测试类 9 项测试，其余公共基础类自动化测试待补 |

### 3.8 与其他模块的职责边界

| 内容 | 归属模块 | 说明 |
| --- | --- | --- |
| 统一响应/分页模型、异常与错误码、traceId、通用工具/树/校验/时钟/加密 | framework-core | 全模块共享公共基础，无 Web/安全/持久化实现依赖 |
| 登录人 LoginUser、登录人上下文、租户/法人上下文、权限点、数据权限、JWT/认证 | framework-security | 与登录身份相关，依赖 Spring Security；不放入 core |
| Locale 上下文、MessageSource、国际化资源与语言解析 | framework-i18n | core 只提供错误码 messageKey，不解析文案 |
| GlobalExceptionHandler、TraceFilter、LocaleFilter、Content-Language、ClientIpResolver 等 Servlet/HTTP 处理 | framework-web | 负责协议适配与异常消息解析；core 只定义模型和错误契约 |
| MyBatis-Plus、数据源、Flyway、审计实体基类、PageAssembler 分页与排序装配、tenant_id 行级租户隔离 | framework-data | 持久化实现、分页排序与多租户隔离执行，不入 core |
| 事件信封、Outbox 与后续 MQ 传输扩展边界 | framework-event | 事件传输与基础设施适配不入 core；本期不引入外部 MQ 客户端。 |
| 订单状态、单据类型、金额/数量等业务枚举与值对象 | 业务服务 api / 领域模块 | 具有业务语义，不入 core |

### 3.9 实施优先级与验收标准

按“先契约、后工具、再扩展”的顺序分三批实现，实现前先复核本设计与 BOM 版本约束：

1. 第一批（基础契约）：ApiResponse、PageResult、PageQuery、PageLimits、ErrorCode、CommonErrorCode、SnailException、BizException、SystemException、公共常量、TraceContext、TraceIdGenerator。
2. 第二批（通用工具）：JsonUtils、DateUtils、StringUtils、Asserts/Validate、FileUtils、MaskUtils、HttpUtils、IdUtils、TreeNode、TreeUtils、SnailClock。
3. 第三批（扩展能力）：ContextSnapshotProvider/ContextPropagator、ValidationGroups、@EnumValue、CryptoUtils（按需）。

验收标准：core 编译通过且不依赖 Web、Security、Data 或基础设施模块；所有响应、异常、错误码不含硬编码中文或英文提示；核心模型不可变、工具线程安全与空值安全；公共基础类提供并持续补充单元测试（当前已覆盖 ContextPropagator，其余待补）；业务模块只需依赖 framework-core 即可使用统一响应、错误码与通用工具。

## 4 snail-platform-framework-bootstrap 详细设计

### 4.1 模块定位与作用

framework-bootstrap 是框架启动期的“装配检查员”与通用基础设施装配层：应用启动时读取各服务 Starter 的模块元数据，核对 application.yml 中声明的启用模块清单，校验强/弱依赖闭包、Schema 归属、部署模式配置，输出一份完整的部署装配报告，并统一创建全局 ContextPropagator 以收集各模块贡献的上下文快照提供者。它不承载业务逻辑，不创建业务 Bean，也不连接数据库、消息队列或安全组件。

它的核心价值是把“装错模块、漏依赖、重复占 Schema、配置写错”等问题从运行期提前到启动期暴露：校验通过则应用继续启动并输出装配摘要；校验失败则启动阶段直接失败，并给出可定位的模块、依赖或 Schema 信息。

作用示例：

| 场景 | 没有 bootstrap 时 | 有 bootstrap 时 |
| --- | --- | --- |
| 采购模块缺少强依赖 MDM | 应用可能正常启动，直到新建采购单才因主数据缺失或表不存在报错 | 启动直接失败，明确提示 snail-erp-purchase -> snail-platform-mdm 缺失 |
| 采购模块缺少可选依赖审批 | 运行期审批能力不可用，问题不易发现 | 启动成功并输出 WARN，报告标记弱依赖缺失与能力降级 |
| 两个模块声明同一个 Schema | 表被混用或相互覆盖，数据边界被破坏 | 装配阶段检测 Schema 冲突并拒绝启动 |
| 需要确认本次部署装了什么 | 只能翻 POM 与配置文件逐个核对 | 启动日志输出部署名称、模式、启用模块、Schema 与依赖校验结果 |

framework-bootstrap 通过 Spring Boot 自动装配生效，业务应用不需要手动调用其 API；装配模块通过依赖本模块启用启动校验。framework-core 是供各模块日常使用的公共工具箱，framework-bootstrap 专门负责启动前的装配检查，两者职责不同。

### 4.2 Maven 依赖与包结构

| 项目 | 内容 |
| --- | --- |
| 允许依赖 | framework-core（含上下文传播 SPI）、snakeyaml、spring-core、spring-boot-autoconfigure、slf4j-api；测试作用域 JUnit 5、AssertJ、Spring Boot Test |
| 禁止依赖 | framework-web、framework-data、framework-security、framework-event、framework-i18n、业务模块；Nacos/RocketMQ/RabbitMQ/Redis/MyBatis/Flyway 等基础设施实现 |
| 当前包结构 | deployment：SnailDeploymentProperties、DeploymentPropertiesValidator、EventMode/GatewayProvider、ModuleMetadataRegistry、DeploymentAssembler、DeploymentReport、DeploymentAutoConfiguration；module：ModuleMetadata、ModuleMetadataLoader、ModuleMetadataValidator、DependencyClosureValidator、SchemaOwnershipValidator、ModuleCapabilityRegistry；context：ContextPropagationAutoConfiguration |
| 规划包结构 | 未实现扩展：bootstrap.error（可选）的 BootstrapErrorCode 尚未实现，当前装配错误使用 IllegalArgumentException 或 IllegalStateException 并携带明确上下文；其余本节所列实现均已落地 |
| 自动装配入口 | META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports 登记 com.snail.platform.framework.bootstrap.deployment.DeploymentAutoConfiguration 与 com.snail.platform.framework.bootstrap.context.ContextPropagationAutoConfiguration |
| 装配依赖要求 | snail-platform-app、snail-erp-app、预置装配模块以及后续独立服务启动模块必须依赖 snail-platform-framework-bootstrap |

### 4.3 配置属性（SnailDeploymentProperties）

配置属性前缀为 snail，用于声明部署单元身份、启用模块清单与运行模式；启动阶段必须校验枚举合法性与必填组合。

| 属性 | 类型 | 默认值 | 说明与校验 |
| --- | --- | --- | --- |
| snail.deployment.name | String | 空字符串 | 部署单元名称，用于启动日志与报告标识 |
| snail.deployment.modules | List<String> | 空列表 | 启用模块 id 列表；启动校验要求至少一个且无重复 |
| snail.deployment.metadata-locations | List<String> | classpath*:META-INF/snail-module.yml | 模块元数据扫描位置，支持 Spring 资源通配符 |
| snail.event.mode | String | outbox-local | 事件模式：outbox-local / mq，非法值启动失败 |
| snail.gateway.provider | String | none | 网关形态：nginx / apisix / none，非法值启动失败 |

当前已实现 snail.deployment、snail.event、snail.gateway 配置属性的绑定与校验；错误信息包含属性名与非法值。

### 4.4 模块元数据模型

每个服务 Starter 在 META-INF/snail-module.yml 中声明模块元数据。元数据模型 ModuleMetadata 包含以下字段，所有列表字段在构造时做不可变拷贝。

| 字段 | 类型 | 必填 | 约束说明 |
| --- | --- | --- | --- |
| id | String | 是 | 模块唯一标识，需与业务模块目录/上下文一致，如 snail-erp-purchase；必须匹配 ^snail-[a-z0-9-]+$，非空且全局唯一 |
| name | String | 否 | 模块展示名称 |
| provides | List<String> | 否 | 模块对外提供的能力标识列表；去重且非空白 |
| requires | List<String> | 否 | 强依赖模块 id 列表；缺失时启动失败；不允许自依赖、重复或与 optional-requires 重叠 |
| optional-requires | List<String> | 否 | 弱依赖模块 id 列表；缺失时告警并降级 |
| schemas | List<String> | 否 | 模块占用的数据库 Schema 列表；一服务一 Schema，命名符合 snail_* 规范 |
| migrations | String | 否 | Flyway 迁移脚本 classpath 位置，如 classpath:db/migration/snail_erp_purchase；与声明的 Schema 对应 |

```yaml
snail:
  module:
    id: snail-erp-purchase
    name: "采购管理系统"
    provides:
      - "purchase-order"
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

### 4.5 元数据加载、校验与注册

ModuleMetadataLoader 支持从 InputStream、文本和 ClassLoader 资源加载元数据；YAML 根节点必须包含 snail.module 段（兼容 snail 下 module 的嵌套写法），缺失或解析为空时抛出 IllegalArgumentException，读取失败时抛出 IllegalStateException。

ModuleMetadataValidator 负责校验单个模块元数据的业务合法性：id 符合命名规范、provides 去重、requires/optional-requires 无重复无自依赖且不重叠、Schema 命名合法且不重复、migrations 与 Schema 对应；报错包含模块 id 与问题字段。批量装配当前调用不带来源的重载；validate(metadata, source) 可供已知资源来源的调用方附加路径。资源路径当前保留在注册表的缺少 id、重复 id 错误中。

ModuleMetadataRegistry 按配置的 metadata-locations 逐个展开资源，使用 LinkedHashMap 保持首次扫描顺序；元数据 id 为空或重复时立即抛出 IllegalStateException，异常信息包含资源 URL 便于定位。返回给调用方的映射为不可修改视图；当前每次调用 loadAll 都重新扫描解析，不缓存结果（启动装配仅调用一次）。

### 4.6 依赖闭包与 Schema 校验

DependencyClosureValidator 对启用模块集合建立 enabledIds 集合，逐个检查每个模块的 requires 与 optional-requires：引用不存在的模块 id 不进行隐式解析，直接记为缺失条目，条目格式为“模块 id -> 依赖 id”。

| 校验类型 | 判定条件 | 校验结果 | 启动行为 |
| --- | --- | --- | --- |
| 强依赖缺失 | requires 中存在未启用 id | 写入 missingStrongDependencies | 应用启动失败，异常列出全部缺失条目 |
| 弱依赖缺失 | optional-requires 中存在未启用 id | 写入 missingOptionalDependencies | 启动成功，逐条输出 WARN 日志并标记降级 |
| 依赖声明非法 | 重复、自依赖、requires 与 optional-requires 重叠 | 元数据校验阶段失败 | 列出模块 id 与冲突依赖 |
| 循环依赖 | 启用模块依赖图存在环 | 闭包校验结果标记错误 | 启动失败并输出环路径 |
| Schema 冲突 | 两个启用模块声明相同 Schema | Schema 校验失败 | 启动失败并列出冲突模块与 Schema |
| Schema 非法 | Schema 名称不符合约定 | 元数据校验失败 | 启动失败并指出非法 Schema |

SchemaOwnershipValidator 单独负责一服务一 Schema 校验：收集启用模块声明 Schema 的归属关系，发现重复立即失败，并输出模块 id 到 Schema 列表的映射供 framework-data 与报告使用。

### 4.7 部署装配流程与能力信息

DeploymentAssembler 执行以下装配流程（按当前实现顺序）：

1. 调用 DeploymentPropertiesValidator 校验部署、调用、事件与网关配置；
2. 通过 ModuleMetadataRegistry 加载全部模块元数据并建立 id 索引；
3. 对全部已加载元数据执行 ModuleMetadataValidator 业务校验；
4. 校验配置的启用模块列表非空且无重复；
5. 检查每个启用模块是否在注册表中存在，缺失则列出未知模块 id；
6. 按配置顺序构建启用模块列表，执行依赖闭包校验与循环依赖检测；
7. 执行 Schema 独占校验并汇总 Schema 列表，再计算已扫描但未启用模块列表（unconfiguredModuleIds）；
8. 汇总模块能力与降级能力信息，生成 DeploymentReport。

DeploymentReport 记录部署名称、event/gateway 模式、启用模块清单与顺序、模块元数据、Schema 列表与模块 Schema 映射、强/弱依赖缺失项、未启用模块列表、能力清单与降级能力，并提供 valid()、requireValid()、summary()，供启动日志与运维诊断使用。

ModuleCapabilityRegistry 汇总启用模块 provides 能力，结合弱依赖缺失情况输出降级能力信息，供 BFF/网关后续向前端暴露启用能力清单，控制菜单与路由可见性。

### 4.8 启动报告、日志与失败场景

DeploymentAutoConfiguration 注册 ModuleMetadataLoader、ModuleMetadataRegistry、DeploymentPropertiesValidator、ModuleMetadataValidator、SchemaOwnershipValidator、DeploymentAssembler、DeploymentReport、ModuleCapabilityRegistry 等已实现 Bean，均使用 @ConditionalOnMissingBean 允许覆盖。DeploymentReport Bean 创建阶段输出 INFO 摘要、逐条 WARN 弱依赖与未启用模块日志，并调用 requireValid() 完成快速失败。

启动摘要必须至少包含以下字段：deployment、event mode、gateway provider、modules（数量与清单）、schemas、missing strong、missing optional、unconfigured modules、capabilities、result（VALID/INVALID）。日志输出用于运维定位装配组合问题，格式变更需同步更新运维文档与验收用例。

| 失败/告警场景 | 处理方式 |
| --- | --- |
| snail.deployment.modules 为空 | 抛出 IllegalStateException，提示部署名称与启用模块要求 |
| 启用模块缺少元数据（Starter 或文件缺失） | 抛出 IllegalStateException，列出未知模块 id 与部署名称 |
| 元数据 id 为空或重复 | 注册阶段抛出 IllegalStateException，列出资源 URL |
| YAML 缺少 snail.module 或解析为空 | 模块加载阶段抛出 IllegalArgumentException |
| 模块 id/Schema/迁移路径/依赖声明非法 | 元数据校验阶段抛出 IllegalArgumentException，定位模块、问题字段与冲突值；资源路径定位范围见 4.5 |
| 强依赖缺失或循环依赖 | 输出完整装配报告后，requireValid() 抛出 IllegalStateException |
| 弱依赖缺失 | 保留报告条目并输出 WARN 日志，不阻断启动，能力清单标记降级 |
| 多个模块声明相同 Schema | Schema 独占校验失败，列出冲突模块与 Schema |
| 事件/网关模式非法或缺失事件、网关配置必填项 | DeploymentPropertiesValidator 启动早期失败，指出属性名与非法值 |

### 4.9 自动装配顺序与模块协作

framework-bootstrap 的自动装配需排在所有依赖部署装配结果的模块之前：framework-data 在 DeploymentAutoConfiguration 之后读取 DeploymentReport，校验数据配置，注册模块 Schema、数据源与 Flyway 迁移，并以其为唯一事实源；framework-web、安全和事件模块可读取运行模式、启用能力与降级信息。bootstrap 不直接创建业务 Bean，也不执行数据库迁移或连接中间件，仅输出校验结果与报告 Bean。

新增逻辑服务时，业务侧只需新增服务 Starter、提供合规的 META-INF/snail-module.yml、在自动装配 imports 登记自动装配类，并在装配模块的 application.yml 中声明启用模块列表，不需要修改 framework-bootstrap 代码。

### 4.10 通用上下文传播器装配

framework-bootstrap 通过 ContextPropagationAutoConfiguration 创建唯一的全局 ContextPropagator Bean，并从 Spring 容器收集全部 ContextSnapshotProvider Bean 作为提供者。各能力模块只贡献自己的 provider，不得各自以 @ConditionalOnMissingBean 重复创建 ContextPropagator。

framework-i18n 贡献 LocaleContextSnapshotProvider；后续 framework-security、framework-event 等模块按同一 SPI 扩展即可，bootstrap 不编译依赖这些实现模块。没有 provider 时仍能正常创建空的传播器；应用自定义 ContextPropagator Bean 时允许覆盖默认装配。

通用约定：任务提交线程在提交任务时调用 capture 获取不可变快照并随任务传递；执行线程在任务开始时 restore，在 finally 中 clear。恢复 null 快照必须清理执行线程原有的上下文，防止线程池复用污染；不得用 InheritableThreadLocal 作为线程池传播机制。

### 4.11 测试与验收标准

当前自动化测试已有 3 个测试类 9 项，覆盖 ContextPropagationAutoConfiguration 的全局传播器装配（无/单/多 provider、自定义 Bean 覆盖与缺少 i18n 时仍可启动）、模块能力注册顺序/不可变返回以及 migrations 迁移路径校验；下列其余条目为后续补齐的测试验收目标。

- 元数据加载：覆盖 snail.module 嵌套/扁平写法、空文件、缺失段、非列表值、IO 异常。
- 元数据校验：覆盖非法 id、非法 Schema、重复/自依赖/重叠依赖、migrations 与 Schema 不匹配。
- 归档注册：覆盖重复 id、缺失 id、多资源 location 扫描顺序与不可变返回。
- 依赖校验：覆盖强依赖缺失、弱依赖缺失、全部满足、循环依赖、多个缺失条目顺序。
- Schema 校验：覆盖一服务一 Schema、重复 Schema、非法 Schema 命名。
- 装配报告：覆盖模块配置顺序、Schema 汇总、未启用模块、能力清单、摘要文本、requireValid 抛错。
- 配置属性：覆盖模式枚举校验、services/discovery 绑定、direct 缺 url 失败、discovery 必填项校验。
- 自动装配：使用 ApplicationContextRunner 验证 Bean 创建、条件覆盖、启动失败与日志摘要输出；验证 5 个预置装配均依赖 framework-bootstrap。
- 上下文传播装配：使用 ApplicationContextRunner 验证无 provider、单 provider、多 provider 时均创建唯一 ContextPropagator，应用自定义 Bean 不被覆盖，缺少 i18n 时仍可启动；并验证 framework-bootstrap 不依赖 framework-i18n。

## 5 snail-platform-framework-i18n 详细设计

### 5.1 模块定位

framework-i18n 提供与业务无关的国际化基础设施：统一 MessageSource 与消息解析入口、Locale 上下文、语言配置校验与匹配、基础消息资源及异步上下文快照。模块提供 SnailLocaleContext 作为 Spring LocaleContextHolder 的统一门面，不维护第二套 Locale 状态；不依赖 Web，不负责 HTTP 头解析。HTTP 协商由 framework-web 完成，事件等跨进程载体以规范化 BCP 47 字符串携带 Locale，接收端复用本模块的校验与匹配规则。

### 5.2 依赖与包结构

| 项目 | 内容 |
| --- | --- |
| 允许依赖 | framework-core、Spring Context、Spring Boot Autoconfigure |
| 包结构 | com.snail.platform.framework.i18n：I18nProperties、I18nAutoConfiguration、SnailLocaleContext、LocaleContextSnapshotProvider、SupportedLocaleMatcher、I18nMessageResolver |
| 资源文件 | src/main/resources/i18n/messages.properties、messages_zh_CN.properties、messages_en_US.properties（UTF-8） |
| 自动装配入口 | META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports 登记 I18nAutoConfiguration |

framework-i18n 依赖 framework-core，以实现 core 定义的 ContextSnapshotProvider SPI 并贡献 LocaleContextSnapshotProvider；core 不反向依赖 i18n。全局 ContextPropagator 由 framework-bootstrap 统一装配，i18n 不自行创建全局传播器。

模块内职责划分：I18nProperties 负责配置绑定与合法性校验；SnailLocaleContext 负责单源 Locale 上下文的读写清理；SupportedLocaleMatcher 负责语言标签规范化与候选匹配；I18nMessageResolver 负责消息解析；LocaleContextSnapshotProvider 负责异步快照；I18nAutoConfiguration 负责装配以上 Bean 与 MessageSource。

### 5.3 配置属性与启动校验

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| snail.i18n.default-locale | Locale | zh-CN | 没有任何显式语言输入时使用的 Locale；必须包含在 supported-locales 中 |
| snail.i18n.supported-locales | List<String> | zh-CN, en-US | 支持的语言列表；非空、无重复，按 BCP 47 规范化校验，配置顺序用于同语言匹配 |
| snail.i18n.fallback-locale | Locale | zh-CN | 存在显式语言候选但均不受支持时的回退 Locale；必须包含在 supported-locales 中 |
| snail.i18n.message-basename | String | classpath:i18n/messages | 消息资源 basename，多个用逗号分隔；各项必须有 classpath: 前缀，去重后非空 |

配置校验在创建国际化 Bean 前完成，任何非法配置必须导致启动失败，并在异常中给出属性名与非法值，不得带着错误配置运行：

- supported-locales 必须非空；逐项去除首尾空白后按 BCP 47 规范化，再回读校验；拒绝空值、und、root 及规范化后的重复项，配置顺序作为同语言多地区时的稳定匹配顺序。
- default-locale 与 fallback-locale 都必须包含在 supported-locales 中；default-locale 表示没有任何显式语言输入时使用的语言，fallback-locale 表示存在显式语言候选但均不受支持时的回退语言。
- message-basename 按逗号拆分并逐项去除空白，各项必须以 classpath: 开头并指向非空 basename；拒绝空项、重复项和非 classpath: 前缀。
- 不得调用 Locale.setDefault 修改 JVM 默认 Locale，也不得将 JVM 默认 Locale 作为请求回退来源。

### 5.4 MessageSource 与消息解析

I18nAutoConfiguration 使用 ResourceBundleMessageSource 注册 MessageSource，编码统一 UTF-8，fallbackToSystemLocale=false，defaultLocale 取 fallback-locale；message-basename 去除 classpath: 前缀后注册，支持逗号分隔多资源。容器已有用户自定义 MessageSource 时必须保留用户 Bean，不得覆盖。

需要处理 Spring Boot MessageSourceAutoConfiguration 的先占问题：I18nAutoConfiguration 必须显式排在 Boot 的 MessageSourceAutoConfiguration 之前，并在没有用户自定义 MessageSource 时先按 snail.i18n.* 创建；即使存在 spring.messages.basename 或根级 messages.properties，也不得绕开项目配置。该竞争关系必须由自动装配测试覆盖，不能只测试手动创建的对象。

新增统一消息解析入口 I18nMessageResolver，集中封装 MessageSource，业务代码、异常处理器与校验错误适配统一经由该入口取文案。解析时传入当前 Locale 与参数数组：有默认消息时原样交给 MessageSource，找不到 key 时返回默认消息；无默认消息时记录 WARN 并返回 messageKey 本身，禁止将 NoSuchMessageException 抛给调用方变成 500 错误。错误码与 messageKey 相同，语言只改变 message，不改变响应结构、错误码或 HTTP 状态。

消息采用 MessageFormat 位置参数 {0}、{1} 等，参数数组直接透传，不把已拼接的结果再次交给 MessageFormat。首期只使用 Spring 内置能力，不引入 ICU4J；后续需要复数、性别、选择等复杂语法时再按需接入 ICU4J，业务 messageKey 契约保持不变。

### 5.5 Locale 上下文、异步传播与跨进程约定

SnailLocaleContext 是 Spring LocaleContextHolder 的统一门面，不再维护独立 ThreadLocal。get() 从 LocaleContextHolder.getLocaleContext() 读取，未设置时返回 null；getOrDefault(defaultLocale) 在无值时返回入参；set(locale) 写入 Spring LocaleContext；clear() 调用 resetLocaleContext 清理。MessageSource、业务读取与 Spring MVC/Validation 均以同一份上下文为准，禁止另写第二套 Locale 状态。

线程生命周期约定：请求线程在入口 set，并在 finally clear；异步任务在提交线程调用 ContextPropagator.capture 获取快照，在执行线程开始时 restore，在 finally 中 clear。任务执行时不得再次 capture；禁止使用 InheritableThreadLocal 作为线程池传播机制。

在 framework-i18n 新增 LocaleContextSnapshotProvider 实现 framework-core 的 ContextSnapshotProvider：name() 返回 locale；capture() 返回当前 Locale（无上下文时为 null）；restore(snapshot) 对 Locale 类型写入上下文，对 null 清理目标线程原有 Locale，其他类型抛出 IllegalArgumentException；clear() 调用 SnailLocaleContext.clear()。全局 ContextPropagator 由 framework-bootstrap 统一创建并收集全部 provider，见 4.10。

跨进程载体只在边界传递 canonical BCP 47 字符串，进程内统一使用 Locale。HTTP 由 Accept-Language 请求、Content-Language 响应；事件信封 locale 字段传递发送方 Locale。接收端不得直接信任传入标签：应按 5.6 规范化并匹配 supported-locales，缺失时使用 default-locale，非法或不支持时使用 fallback-locale，处理结束后清理上下文。

范围边界：本期语言来源只有 HTTP Accept-Language 及显式上下文设置；用户偏好、租户/法人默认语言属于后续能力。后续接入时由调用方按“用户偏好 → 租户/法人默认”顺序构造候选 Locale 列表，再交给同一个 SupportedLocaleMatcher；当前实现不得宣称已完成偏好存储或租户/法人默认语言链路。

### 5.6 语言标签规范化与 Locale 匹配

SupportedLocaleMatcher 只依赖规范化后的 supported-locales 与 fallback-locale，不解析 HTTP。配置与入参字符串通过 Locale.forLanguageTag 转换后必须可规范化回读并匹配原始语义，拒绝空串、und、root 等无效结果；对 en_US、not a tag 等不能被 forLanguageTag 正确解析的写法不得静默接受。输出给响应头、事件信封时统一使用规范化 Locale 的 canonical BCP 47 标签（如 zh-CN、en-US）。

匹配入参是按优先级排列的候选 Locale 列表。对每个候选依次执行：精确匹配 → 同语言同脚本按 supported-locales 配置顺序匹配 → 同语言按配置顺序匹配第一个；本轮无结果再尝试下一个候选，全部候选均无匹配时返回 fallback-locale。匹配结果必须来自 supported-locales，不能直接把请求标签透传为当前 Locale。

Web 层负责解析 Accept-Language 的 q 权重（规则见 6.3），再由本匹配器匹配；事件信封等字符串载体同样先规范化，再复用本匹配器。规范化和匹配逻辑集中在本模块，不允许 Web 或事件各自复制匹配规则。

### 5.7 消息资源组织与完整性

消息 key 统一使用 snail.<domain>.<scene> 格式，并与 ErrorCode.messageKey 保持一致。框架公共消息资源为 classpath:i18n/messages 下的 messages.properties、messages_zh_CN.properties、messages_en_US.properties（UTF-8）；基础 messages.properties 按默认语言（基线 zh-CN）维护同键同义内容，调整默认语言时须同步基础资源。

CommonErrorCode 全部错误码对应的消息已维护在框架资源中，base、zh_CN、en_US 均覆盖 INTERNAL_ERROR、BAD_REQUEST、VALIDATION_ERROR、UNAUTHORIZED、FORBIDDEN、NOT_FOUND、CONFLICT、TOO_MANY_REQUESTS、SERVICE_UNAVAILABLE，并以“错误码枚举 messageKey ↔ 资源键”自动检查防止遗漏。

业务模块使用独立资源路径 classpath:i18n/<module>/messages（例如 finance 使用 classpath:i18n/finance/messages），消息 key 使用自身业务域前缀，并在应用配置的 snail.i18n.message-basename 中追加自己的 basename。多个模块不得共用同一个 i18n/messages 路径，避免类路径资源冲突；业务消息随对应功能一起提交各支持语言文案。

完整性测试要求：基础资源与每个受支持语言的资源文件 key 集合完全一致、值非空；某语言缺少 key 会静默回退到基础资源，不能依赖该行为掩盖漏翻。测试同时核对 CommonErrorCode 全部 key 在 base、zh_CN、en_US 中均可解析，以及业务模块声明的 basename 同样满足完整性约束。

### 5.8 当前实现差距与实施顺序

当前已实现 I18nProperties 配置校验、基于 LocaleContextHolder 的 SnailLocaleContext、SupportedLocaleMatcher、I18nMessageResolver、LocaleContextSnapshotProvider、I18nAutoConfiguration 装配及全部 CommonErrorCode 资源；8 个测试类覆盖配置校验、消息解析、语言匹配、Locale 单源、空快照清理、资源完整性与全局传播器集成。事件与安全模块的跨进程或跨线程接入仍按各自章节推进。

本模块已按以下顺序落地：配置校验与 SupportedLocaleMatcher → I18nMessageResolver 与资源补齐 → SnailLocaleContext 改为 LocaleContextHolder 门面 → LocaleContextSnapshotProvider → 自动装配与资源完整性测试。framework-bootstrap 已同步落地 ContextPropagationAutoConfiguration；framework-web 已实现 q 权重解析、Content-Language 与统一异常处理；事件和后续安全上下文传播仍按各自模块设计推进。

### 5.9 验收标准

- 非法配置在启动阶段失败并给出属性名与非法值；base、zh_CN、en_US 资源键集合完全一致，CommonErrorCode 全部可解析，消息 key 缺失时不抛 500 且按默认消息或 messageKey 兜底。
- zh-CN 与 en-US 下同一错误的结构、错误码和 HTTP 状态一致，仅 message 本地化；带 {0}、{1} 参数的消息正确替换，参数原样透传。
- Accept-Language 的 q 权重降序、同权重保持顺序、q=0 不作为候选、通配符、非法项忽略、同语言不同地区按配置顺序回退、缺失请求头使用 default-locale、显式不支持使用 fallback-locale。
- 固定线程池交替执行中英文任务，正常及异常路径结束后均无 Locale 残留；恢复 null 快照会清理执行线程旧 Locale；SnailLocaleContext 与 Spring LocaleContextHolder 读写一致。
- 容器中用户自定义 MessageSource 不被覆盖；存在 spring.messages.basename 或根级 messages.properties 时仍按 snail.i18n.* 创建项目 MessageSource，自动装配回归通过。
- LocaleFilter 的 Content-Language 与解析 Locale 的 canonical BCP 47 标签一致并在 finally 清理；事件信封的跨进程传播另做端到端验证，至少覆盖缺失、非法、不支持与受支持 Locale。

## 6 snail-platform-framework-web 详细设计

### 6.1 模块定位与作用

framework-web 是所有 Servlet MVC 应用、平台服务与 BFF 共用的 HTTP 适配层，不是网关、鉴权中心或 BFF。它把 framework-core 的响应、错误与追踪契约及 framework-i18n 的语言匹配、消息解析能力映射为统一 HTTP 行为：请求 Locale 解析与上下文绑定、响应 Content-Language、统一异常处理与错误响应、请求链路追踪及受控的响应扩展。

Locale 解析结果通过 SnailLocaleContext 单次写入，并与 Spring MVC、Bean Validation 共用 LocaleContextHolder 作为唯一事实源。模块不包含业务 Controller，不负责认证、鉴权或权限判断，也不混入 WebFlux、Gateway、RPC、消息队列或持久化实现。

### 6.2 依赖与包结构

| 项目 | 内容 |
| --- | --- |
| 允许依赖 | framework-core、framework-i18n、spring-boot-starter-web；测试使用 spring-boot-starter-test、spring-boot-webmvc-test、spring-boot-starter-validation，均为 test scope，不进入生产依赖闭包。Springdoc、Micrometer Tracing/OpenTelemetry 仅在后续按需引入，版本由 BOM 管理 |
| 包结构 | com.snail.platform.framework.web：WebFilterOrder；i18n（AcceptLanguageParser、LocaleFilter、SnailLocaleContextResolver、WebAutoConfiguration、WebMessageBasenameContributor）；error（GlobalWebExceptionHandler、SnailErrorWriter、WebErrorCode、ValidationErrorDetails、FieldErrorItem）；trace（TraceFilter） |
| 自动装配入口 | META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports 登记 WebAutoConfiguration，仅在 Servlet Web 应用条件下生效 |
| 依赖约束 | 复用 framework-core、framework-i18n 的响应与错误契约、语言匹配、消息解析和 Locale 门面，不复制匹配规则、不维护第二套 Locale 状态；不反向依赖 framework-security 或业务模块，framework-bootstrap 也不依赖 framework-web |

### 6.3 语言协商与 Locale 上下文

模块自身无独立配置前缀，语言协商与消息资源由 framework-i18n 的 snail.i18n.* 配置控制；本期 HTTP 语言来源唯一为 Accept-Language，framework-web 复用 framework-i18n 的 SupportedLocaleMatcher，不复制语言匹配规则。

- 解析 Accept-Language：按逗号拆项并解析语言标签与 q 权重，缺省 q=1；按 q 从高到低稳定排序，同 q 保持原顺序；q=0 表示明确不接受，不作为候选；通配符 * 表示接受默认语言，不产生候选；畸形标签、非法或重复 q 值所在项忽略，合法标签规范化为 canonical BCP 47 Locale。
- 默认与回退：没有 Accept-Language、请求头为空白或没有有效显式候选时使用 snail.i18n.default-locale；存在显式候选但均无法匹配 supported-locales 时使用 snail.i18n.fallback-locale。非法项不得被当成显式不支持的语言。
- 语言匹配：将按权重排序的候选列表交给 SupportedLocaleMatcher，按 framework-i18n 的精确匹配 → 同语言同脚本 → 同语言顺序匹配（见 5.6），返回的 Locale 必须来自 supported-locales。
- 上下文写入：调用 SnailLocaleContext.set(locale) 写入当前 Locale 一次，该方法委托 Spring LocaleContextHolder；MessageSource、参数校验与业务读取均获取同一 Locale，不再单独双写第二套 ThreadLocal。
- 响应与清理：响应头 Content-Language 写入最终 Locale 的 canonical BCP 47 标签（如 zh-CN），错误响应沿用同一值；过滤链正常或异常结束时均在 finally 调用 SnailLocaleContext.clear()，避免线程复用污染。
- MVC 桥接：SnailLocaleContextResolver 以 bean 名 localeResolver 注册，使 DispatcherServlet 沿用 LocaleFilter 已选定的 Locale，避免默认解析器重新解析并覆盖上下文；静态资源等过滤器未执行场景回退 default-locale。

### 6.4 Web 异常处理与错误响应

统一响应模型 ApiResponse、ErrorCode 与 SnailException 由 framework-core 定义；framework-web 通过 @RestControllerAdvice 统一捕获异常，将 SnailException 携带的 HTTP 状态（错误码默认值或构造时显式覆盖）映射为响应状态，并通过 framework-i18n 的 I18nMessageResolver 按当前 Locale 解析 message。业务模块应抛出携带错误码及占位参数的异常接入统一处理，不得自行拼接错误响应体。

异常场景与响应要求如下：

| 异常场景 | HTTP 状态 | 错误码/消息要求 |
| --- | --- | --- |
| 请求参数校验失败（@Valid/@Validated） | 400 | 返回稳定参数错误码与本地化消息；字段明细见 data.errors[] |
| 参数缺失、类型不匹配、请求体无法解析 | 400 | 返回稳定请求格式错误码与本地化消息 |
| 业务异常（由业务模块定义） | 按异常定义 | 使用业务错误码与消息 key 解析；状态取错误码默认值或显式覆盖 |
| 资源不存在（无处理器/静态资源） | 404 | 返回本地化 not-found 消息 |
| 请求方法不支持 | 405 | 返回稳定错误码与本地化消息 |
| 无法产生可接受的响应 | 406 | 返回稳定错误码与本地化消息 |
| 上传内容超过大小限制 | 413 | 返回稳定错误码与本地化消息 |
| 媒体类型不支持 | 415 | 返回稳定错误码与本地化消息 |
| 状态冲突或重复操作（业务场景） | 409 | 返回稳定冲突错误码与本地化消息 |
| 未处理异常 | 500 | 统一返回 snail.common.error.internal；日志记录 traceId 与异常堆栈 |

- 响应一致性：响应体统一为 core 的 ApiResponse，message 按当前 Locale 本地化，traceId 与响应头 X-Trace-Id 同源，Content-Language 与 LocaleFilter 解析结果及 canonical BCP 47 标签一致；业务模块不得自行拼接错误响应体。
- 字段校验明细置于 data.errors[]（ValidationErrorDetails/FieldErrorItem），仅包含字段路径、稳定错误码与本地化消息，不回传敏感的被拒绝值。稳定错误码优先取注解消息 key（如 snail.validation.enum-value），否则取约束短名（如 NotBlank、EnumValue）。
- 消息按两层解析：优先使用项目 MessageSource；项目资源缺 key 时回退约束注解的本地化默认文案（如 Hibernate Validator 内置文案）；仍未命中或模板无法解析时以稳定错误码兜底。禁止返回原始模板、异常原始 message、堆栈、SQL、类名、内部路径或被拒绝的敏感值。
- 日志级别：4xx 业务拒绝记录 WARN；5xx 系统故障记录 ERROR，并记录 traceId 与异常堆栈。缺消息 key 不得中断错误响应，也不得升级为 500。
- 安全入口：认证与授权失败发生在 Security 过滤链中，@RestControllerAdvice 无法捕获；framework-security 的 AuthenticationEntryPoint 与 AccessDeniedHandler 须复用 framework-web 提供的 SnailErrorWriter 错误构造与写出能力，保持 ApiResponse、稳定错误码、本地化 message、traceId 与 Content-Language 一致。framework-web 只提供错误输出能力，不负责认证、鉴权或权限判断。

### 6.5 请求链路追踪与上下文传播

framework-core 已提供 TraceContext、SnailHeaders.TRACE_ID 与 SnailMdcKeys，framework-bootstrap 已提供全局 ContextPropagator；framework-web 实现 TraceFilter 并接入 Servlet 请求生命周期，与 LocaleFilter 协同完成响应头/响应体 traceId 同源、错误与异步派发处理及上下文清理。framework-web 只负责 HTTP 入口适配，不重写分布式追踪平台。

- 入口解析：从受信任上游接收并校验 traceId，缺失或非法时生成新值；限制长度与字符集，不无条件信任客户端传入的任意输入。
- 写入与同源：将 traceId 写入 TraceContext 与日志 MDC，并同步写入响应头 X-Trace-Id；ApiResponse.traceId 与响应头同源，成功、失败与异常响应均须携带可追踪标识。
- 清理与派发：在 finally 中清理入口上下文，并处理 ERROR/ASYNC 派发；SSE、异步导出等跨线程场景通过 ContextPropagator 在提交线程 capture、执行线程 restore、finally clear，禁止以 InheritableThreadLocal 代替上下文传播。
- 职责边界：跨进程 Locale 与 traceId 的载体、恢复规则由 framework-event 按设计实现；framework-web 只负责 HTTP 入口，保证入口建立的当前上下文可被下游读取并避免线程复用残留。

### 6.6 自动装配与扩展约束

WebAutoConfiguration 由 META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports 登记，在 I18nAutoConfiguration 之后且满足 Servlet Web 应用条件时生效。应用同时引入 framework-bootstrap 时，先完成模块装配校验，再由 web 注册过滤器与异常出口。

- 默认装配：注册 TraceFilter 与 LocaleFilter 的 FilterRegistrationBean、bean 名为 localeResolver 的 SnailLocaleContextResolver、SnailErrorWriter 与 GlobalWebExceptionHandler；默认 Bean 使用 @ConditionalOnMissingBean，应用可声明同类型 Bean 覆盖，不覆盖应用自定义的 MessageSource、LocaleResolver、Filter、ControllerAdvice 或错误写出器。
- 过滤器顺序：至少满足 Trace → Locale → Security → MVC；LocaleFilter 必须早于 Security 过滤链，保证 401/403 错误响应可按请求 Locale 本地化，并晚于 Boot 内置 RequestContextFilter（-105）以覆盖其默认解析。顺序通过 FilterRegistrationBean 或显式 Ordered 固定，不依赖 Bean 注册顺序；两个过滤器注册 REQUEST、ERROR、ASYNC 派发，OPTIONS 预检与静态资源可按需跳过语言解析但仍须清理上下文。
- 消息资源：错误文案由模块自带 classpath:i18n/web/messages 提供，WebMessageBasenameContributor 在 Bean 定义阶段将其追加到 snail.i18n.message-basename，并复用 framework-i18n 的唯一 MessageSource。应用已配置 basename 时保持其优先顺序，可在自己的资源包覆盖框架文案；未配置时使用 classpath:i18n/messages,classpath:i18n/web/messages；已包含 web basename 时不重复追加，且仅在 Servlet Web 环境生效。
- 资源命名与测试：模块资源 key 使用 snail.web.error.*，公共文案仍由 framework-i18n 资源包承载，不占用业务模块消息路径。首期不引入新框架或网关能力；测试须覆盖真实自动装配、Bean 覆盖、装配顺序、过滤器异常路径、DispatcherServlet Locale 解析与 LocaleContextHolder 清理。

### 6.7 当前实现状态

当前源码已实现 Accept-Language q 权重解析、LocaleFilter、SnailLocaleContextResolver、TraceFilter、GlobalWebExceptionHandler、SnailErrorWriter、统一错误 DTO/错误码与消息 basename 贡献器，并提供 9 个测试类（含 MockMvc 集成测试与 TraceLocaleIntegrationTest）。Web 复用 framework-core、framework-i18n、framework-bootstrap 的响应与错误契约、消息解析、Locale 单源与全局传播器，未复制匹配规则或恢复第二套 Locale 状态。

以上能力属于已落地实现，不是待建设计项；后续按 6.8 逐项验收和回归。6.9 所列统一成功响应适配、下载导出辅助、OpenAPI 与可观测等仍属于后续按需增强，不在本期已完成范围。

### 6.8 验收标准

以下条目作为 framework-web 的验收基线；当前源码已实现的部分仍应以测试结果逐项确认，不以设计描述替代验证。

- Accept-Language 包含多语言与 q 权重时按权重返回正确 Locale；同权重保持原顺序，q=0 不作候选，通配符、非法项与畸形语言标签均按 6.3 处理。
- 响应头 Content-Language 与解析 Locale 的 canonical BCP 47 标签一致；请求结束或异常后线程上下文已清理，SnailLocaleContext 与 Spring LocaleContextHolder 保持一致。
- zh-CN 与 en-US 下同一异常返回结构相同、错误码与 HTTP 状态相同、消息本地化；带 {0}、{1} 参数的消息正确替换。
- 缺少或空白 Accept-Language、无有效显式候选时使用 default-locale；显式候选均不受支持时使用 fallback-locale，非法候选不得误判为显式不支持。
- 用户自定义 MessageSource 不被覆盖，存在 spring.messages.basename 时项目配置仍生效；缺 key 不抛 500，按默认消息或 messageKey 返回。
- 统一错误响应须覆盖业务异常、参数与框架异常、未处理异常以及安全入口的 401/403；不得泄漏异常堆栈、SQL、内部类名或被拒绝的敏感值。
- 请求入口建立或接收受控的 traceId，并写入响应头与响应体；异常路径、错误派发、异步执行和线程复用后均无上下文残留。
- 自动装配不得覆盖应用自定义的 MessageSource、LocaleResolver、Filter 或 ControllerAdvice；默认 Bean 的条件覆盖与注册顺序必须正确。
- 提供解析器单元测试与基于 MockMvc 的真实 MVC 链路集成测试，覆盖 Filter、LocaleResolver、MessageSource、校验器、异常处理器及自动装配条件，不得只测试手工创建的对象。

### 6.9 后续增强（P1）

以下能力按业务节奏交付，不阻塞首期语言协商、统一错误响应与链路追踪；首期不得为预留这些能力引入重型依赖。

- 统一成功响应适配：明确 Controller 显式返回 ApiResponse<T>，或由 ResponseBodyAdvice 统一包装，二选一且不同时启用。若自动包装，必须排除 ApiResponse、ResponseEntity、文件流/byte[]、SSE、Actuator 与 OpenAPI 文档，防止二次包装或将下载内容序列化为 JSON。
- 文件下载与导出辅助：提供流式写出、Content-Disposition 文件名的规范编码、超时与截断处理等通用能力；页面聚合与业务导出接口仍归 BFF/业务模块，分页结果复用 framework-core 的 PageResult，不重复定义协议。
- OpenAPI 与可观测：基于 BOM 已管理的 Springdoc 3.x 提供可选集成，统一错误响应、分页、请求头与安全方案说明，Swagger UI 与 api-docs 默认在生产关闭；按需接入 Micrometer Tracing/OpenTelemetry 指标与 span，不在 framework-web 自研分布式追踪，也不重复打印完整请求体访问日志。
- 治理边界：面向外部入站流量的限流、灰度、路由与 WAF 由 APISIX/Nginx/网关承担。当前框架不提供服务间同步调用客户端，也没有内置的统一超时、重试或熔断策略；业务如确有跨服务同步调用需求，应单独评审并优先复用官方客户端能力，不与入站网关策略重复叠加。CORS 优先在统一接入层/BFF 治理，应用内仅作可选兜底；API 版本与废弃策略按实际多版本需求建设。

## 7 snail-platform-framework-data 详细设计

### 7.1 模块定位与作用

framework-data 不是业务 Repository，也不是通用 DAO 框架。它以 DeploymentReport 为唯一事实源，为已启用模块提供“一服务一 Schema”的模块级数据访问底座：每个有 Schema 的模块只使用自己的逻辑数据源、JDBC 模板与事务管理器；共享主库时在借出连接上绑定模块 Schema，独立数据库时使用模块专属连接池。

本模块本次统一建设：配置校验、Schema 注册、模块数据源与本地事务、Flyway 迁移治理、MyBatis-Plus 持久化、分页与排序、多租户数据隔离、表公共字段与审计填充、逻辑删除、乐观锁、防全表更新、类型处理、连接池与迁移观测全部纳入同一次交付范围。各能力按本章实施顺序连续落地并统一交付、统一验收。独立租户数据源路由、游标分页、批量/流式读写、账号分离、分库分表等规模化增强仍作为后续按需项，不纳入本次交付。

### 7.2 依赖与包结构

framework-data 只承载数据访问基础设施，不含具体业务表操作。业务模块的 Mapper、XML、实体与仓储归业务模块所有。多租户的行级 SQL 过滤由本模块提供，但租户身份、认证、授权与更细粒度数据权限归 framework-security 及业务安全实现。

| 项目 | 内容 |
| --- | --- |
| 允许依赖 | framework-core、framework-bootstrap、Spring Boot Autoconfigure、Spring JDBC、Spring Boot Flyway、Flyway Core、Flyway MySQL；本次统一建设引入 MyBatis-Plus 3.5.19 及分页、多租户所需的官方 JSqlParser 适配模块，版本由 BOM 管理 |
| 规划包结构 | com.snail.platform.framework.data：DataAutoConfiguration；config（SnailDataProperties）、schema（ModuleSchemaRegistry）、datasource（ModuleDataSourceRegistry、ModuleDataAccess）、migration（FlywayMigrationRegistrar）、mybatis（ORM、表公共字段与审计填充、PageAssembler、排序白名单）、tenant（TenantProvider、TenantTablePolicy、SnailTenantLineHandler）、observability（连接池与迁移观测） |
| 自动装配 | DataAutoConfiguration 登记于 framework-bootstrap 自动装配清单，排在 DeploymentAutoConfiguration 之后；独立数据源不暴露为可注入的主 DataSource，JDBC、Flyway、MyBatis 集成按 classpath 条件启用 |
| 禁止依赖 | 业务模块、具体业务 Repository；不得以框架名义跨模块访问数据源，业务 Mapper 与 SQL 不得反向进入 framework-data |

当前 POM 已声明 framework-core、framework-bootstrap、Spring Boot Autoconfigure、Spring JDBC、Spring Boot Flyway、Flyway Core、Flyway MySQL，以及由 BOM 管理的 MyBatis-Plus 3.5.19 和分页、多租户所需的官方 JSqlParser 适配模块。DataAutoConfiguration 已排在部署装配之后，统一建设的配置与 Schema 注册、数据源、迁移、持久化、分页排序、多租户、表公共字段与审计填充及运行观测均已落地；H2 自动化测试 5 个测试类 17 项通过，真实 MySQL 8.4 验收项尚未执行，仍为待验基线。

### 7.3 配置属性

配置前缀为 snail.data.*，当前已由 SnailDataProperties 完成绑定并在启动阶段校验。配置校验失败必须阻止应用启动，错误信息应包含模块 id 与属性名，但不得输出密码或连接串凭据。

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| snail.data.flyway-enabled | boolean | true | 是否在启动时执行已启用模块的 Flyway 迁移；关闭只跳过迁移，不影响 Schema 注册与数据源装配 |
| snail.data.tenant.enabled | boolean | false | 是否启用共享 Schema 的 tenant_id 行级隔离；承载租户数据的部署必须显式开启，关闭仅用于尚未启用多租户的部署 |
| snail.data.tenant.platform-tables | List<String> | 空 | 不参与行级租户过滤的全局平台表精确白名单；不接受通配符、正则、重复项或 SQL 片段，普通业务表不得加入 |
| snail.data.modules.<module-id>.schema | string | 模块元数据的首个 Schema | 仅允许单 Schema 模块声明部署级覆盖；覆盖后的有效 Schema 仍须通过命名与全局重复校验 |
| snail.data.modules.<module-id>.datasource.url | string | 空 | 独立数据源 JDBC URL；必须与 username、password 同时提供 |
| snail.data.modules.<module-id>.datasource.username | string | 空 | 独立数据源账号；须能访问该模块的 Schema，迁移账号在需要 DDL 时具备相应权限 |
| snail.data.modules.<module-id>.datasource.password | string | 空 | 独立数据源密码；只能由环境变量或密钥注入，不得明文提交 |
| snail.data.modules.<module-id>.datasource.driver-class-name | string | MySQL 驱动 | 可选；本次只验证 MySQL 8.4 |
| snail.data.modules.<module-id>.datasource.pool.* | Hikari 参数 | 独立数据源使用 HikariCP 默认值，共享模式继承主池 | 仅独立数据源可配置，包含最大连接数、连接超时、空闲超时、最大生命周期、泄漏检测阈值；非正数或违反 HikariCP 约束须失败 |
| snail.data.migration.lock-retry-count | int | 沿用 Flyway 默认值 | 迁移锁重试次数，必须为非负整数 |

模块配置与启动校验遵循以下规则：

- modules 中的键必须是 DeploymentReport 已启用的模块 id；未知、拼写错误或已停用模块仍保留的配置均须启动失败。schema 覆盖只允许单 Schema 模块，多 Schema 或无 Schema 模块声明覆盖必须失败。
- 模块的数据源配置必须完整：url、username、password 同时提供才为独立数据源，或完全不配置而使用主数据源。只配置一部分，以及 pool.* 出现在共享模式，均视为配置歧义并失败。
- 覆盖后的有效 Schema 须全局唯一，存储式校验错误同样使启动失败。共享模式继承 spring.datasource.* 的主数据源，模块只声明自己的 Schema 覆盖，不重复维护主库凭据。
- 启用迁移但没有任何可用主数据源，且某启用模块没有完整独立数据源时启动失败；若所有需要数据的启用模块都有完整独立数据源，则必须支持无主数据源启动，不能强制依赖主库。
- flyway-enabled 存在但为 false 时只表示本次不迁移；Schema 注册仍会校验。已发布脚本的校验和与迁移历史不会因关闭开关而被绕过，重新开启后仍须通过 Flyway 校验。
- 多租户配置：snail.data.tenant.enabled 默认为 false，承载租户数据的部署必须显式开启；snail.data.tenant.platform-tables 默认为空，只允许精确的全局平台表名，拒绝通配符、正则、SQL 片段和重复项。开关与白名单在启动时固定，普通业务表和租户表不得加入白名单；详细隔离规则见 7.9。

### 7.4 数据源与 Schema 注册设计

应用启动时按以下顺序装配：DeploymentReport 就绪 → SnailDataProperties 绑定并校验 → ModuleSchemaRegistry 生成有效的只读 Schema 映射 → ModuleDataSourceRegistry 创建共享包装或独立连接池及各模块 ModuleDataAccess → FlywayMigrationRegistrar 对已启用模块执行迁移。任一步失败均终止启动，不创建依赖未就绪数据源的业务 Bean。MyBatis-Plus 复用同一 ModuleDataAccess 与其事务管理器。

ModuleSchemaRegistry 从 DeploymentReport 的模块元数据读取已启用且有 Schema 的模块。单 Schema 模块的部署覆盖优先于元数据；多 Schema 模块取元数据的首个 Schema 为主 Schema，其余 Schema 仍可通过全量查询获取；未声明 Schema 的模块查询返回不存在。有效 Schema 覆盖后不得与其他启用模块重复。注册表构建后只读并全局共享，只提供模块到 Schema 的查询、全量 Schema 与覆盖校验结果，不持有数据源或执行迁移。

- 每个有 Schema 的模块使用自己的 ModuleDataAccess，对外提供模块 id、逻辑 DataSource、JdbcTemplate 与 DataSourceTransactionManager。业务必须通过 JdbcTemplate、MyBatis Mapper 或该事务管理器访问数据，不得注入裸 DataSource 越过模块边界。启用多租户后，受保护租户表的业务访问按 7.9 仅允许经该模块的 Mapper 完成；JdbcTemplate 只用于平台表白名单表或框架内部操作，不能绕过租户过滤。
- 共享模式使用主 DataSource 的连接包装：每次 getConnection() 后按模块有效 Schema 执行 MySQL JDBC catalog 切库，并记录借出时的原始 catalog/schema；close() 必须先恢复原值再归还底层连接。恢复失败时必须注销该连接，不得把 Schema 不明的连接放回健康池；下一次借出重新设置，不能假设上一次留下的 Schema。
- 独立数据源为模块创建专属 HikariCP 池，连接校验绑定模块 Schema，不依赖主数据源。ModuleDataSourceRegistry 负责创建、路由和生命周期，应用上下文关闭时仅优雅关闭自有池，不重复关闭共享主池。若所有有 Schema 的模块都配置了独立数据源，应用可在无主数据源时启动；否则主数据源缺失须启动失败并指出受影响模块。
- 事务以模块为单位：每个模块使用独立的 DataSourceTransactionManager，JdbcTemplate 与 MyBatis SqlSessionTemplate 参与该模块事务，事务内复用同一连接与 Schema。只支持单模块本地事务，不支持 @DSTransactional、多数据源 XA 或跨模块原子提交；跨模块一致性使用业务 Facade、领域事件或 Outbox，Outbox 与业务写入共用同一模块事务与数据源。

### 7.5 Flyway 迁移注册设计

framework-data 接管迁移后，应用关闭 Spring Boot 全局 Flyway 自动配置，由 FlywayMigrationRegistrar 按启用模块统一调度，避免每个数据源重复扫描、重复迁移或误迁其他模块的表。注册器只为已启用、已声明有效 Schema 且有迁移脚本的模块创建 Flyway 实例；无脚本模块不创建 Flyway、历史表或空 Schema。snail.data.flyway-enabled=false 只表示本次跳过迁移，不关闭 Schema 校验与数据源能力。

配置示例（迁移配置及启用多租户时的平台表白名单，示例表名仅作说明）：

```yaml
snail:
  data:
    tenant:
      enabled: true
      platform-tables:
        - sys_dict
        - sys_config
    flyway-enabled: true
    modules:
      snail-platform-hrm:
        schema: snail_hrm
      snail-erp-finance:
        datasource:
          url: jdbc:mysql://mysql:3306/snail_erp_finance
          username: ${FINANCE_DB_USER}
          password: ${FINANCE_DB_PASSWORD}
```

迁移设计遵循以下固定约束：

| 项目 | 设计 |
| --- | --- |
| 脚本位置 | 位于业务模块 classpath:db/migration/<schema>/，由模块元数据声明；各模块只扫描自己的迁移路径，不扫描全局共享路径 |
| 版本与命名 | V<版本>__<描述>.sql，例如 V1__create_org.sql；可重复脚本只在明确需要刷新视图或函数时使用，不得修改已发布脚本 |
| 历史隔离 | 每个模块使用自身主 Schema 中的历史表（默认 flyway_schema_history 或显式配置 table）；多 Schema 模块以首个 Schema 为迁移主 Schema，模块间不共享版本 |
| 执行策略 | validateOnMigrate=true、outOfOrder=false、baselineOnMigrate=false、cleanDisabled=true；不自动 repair、不执行 clean，不向应用暴露清库 API；需要基线时仅在发布流程中显式一次性执行 |
| 多实例并发 | 依赖 Flyway 的数据库锁串行迁移；每个模块自己的 lock-retry-count 进行有界重试，竞争超时或迁移失败使该实例启动失败，由编排系统重试，不得跳过迁移继续服务 |
| 失败处理 | 校验和不一致、版本乱序、脚本错误或迁移失败均终止启动；日志与异常包含模块 id、Schema、迁移位置、版本和原始原因，但不包含数据库密码 |
| 连接与恢复 | Flyway 使用模块 ModuleDataAccess 对应的数据源或连接包装，与业务保持同一 Schema 边界。空迁移不创建 Flyway 实例；回滚以补偿脚本、备份恢复与发布流程为主，不默认启用 Flyway undo |

迁移完成后才发布需要数据库就绪的业务 Bean。若某模块失败，不能忽略异常继续注册其他模块的迁移并对外提供服务；启动失败日志应能按模块和脚本定位到唯一根因。

### 7.6 MyBatis-Plus 持久化底座

本次统一建设引入 MyBatis-Plus 3.5.19，以及分页、多租户拦截器所需的官方 JSqlParser 适配模块（版本由 BOM 管理），只作为模块级持久化基础设施，不提供具体业务 CRUD 约定或具体 Mapper；业务模块自行声明 Mapper 包与 XML 位置。

- 每个有 Schema 的模块创建绑定其 ModuleDataAccess 的 SqlSessionFactory 与 SqlSessionTemplate，Mapper 通过显式扫描注册；不注册连向主数据源的全局 SqlSessionFactory，避免业务 Mapper 误连其他 Schema。Mapper 参与该模块事务，SqlSessionTemplate 不自行提交或关闭 Spring 管理的连接。
- 按 MyBatis-Plus 官方建议顺序注册模块插件链：TenantLineInnerInterceptor（启用多租户时） → OptimisticLockerInnerInterceptor → BlockAttackInnerInterceptor → PaginationInnerInterceptor（MySQL，maxLimit=200，最后）。多租户过滤在本模块的持久化插件链内完成，不交给安全模块重复注册；更细粒度的业务数据权限仍由安全域扩展，已废弃的 SQL 合法性校验与数据变动记录插件不再引入；业务写路径也不能以批量 API 绕过约束。内部分页与租户隔离规则分别见 7.8、7.9。
- 表公共字段统一采用 7.7 规定的 creator_id、creator_name、create_time、updater_id、update_time；由 framework-data 的审计填充在持久化前统一维护，业务模块不得自行定义同义列，也不得通过普通业务写入改写或绕过可信审计值。
- 逻辑删除统一使用删除标志（0 正常、1 删除），查询与更新自动过滤并支持必要的业务恢复。主键默认使用数据库自增 BIGINT，业务需要的其他键策略显式配置。EnumValue、时间与 JSON 等类型转换由统一 TypeHandler 或策略提供，字段加密按业务需要扩展；操作审计与数据变动记录通过事件模块 Outbox 持久化，不依赖已废弃的数据变动插件。

### 7.7 表公共字段与审计填充

framework-data 统一规定业务表的公共审计字段，由 MyBatis-Plus 自动填充在持久化前维护。字段与列名固定如下，业务模块不得另建 creator、create_by、created_at 等同义列；时间统一使用 SnailClock 的 UTC 语义，人员统一取可信审计主体 SPI，禁止从请求头、请求参数或业务 DTO 获取审计身份。

| 字段 | 列名 | 类型（MySQL / Java） | 语义与写入规则 |
| --- | --- | --- | --- |
| 创建人 ID | creator_id | BIGINT NOT NULL / Long | 新增时写入当前可信操作者 ID；创建后不可变 |
| 创建人姓名 | creator_name | VARCHAR(64) NOT NULL / String | 新增时写入操作者显示名快照；创建后不可变，不随用户后续改名回写 |
| 创建时间 | create_time | DATETIME(3) NOT NULL / Instant | 新增时取 SnailClock 当前 UTC 时刻；创建后不可变 |
| 更新人 ID | updater_id | BIGINT NOT NULL / Long | 新增时等于 creator_id；每次更新写入最后一次操作的可信操作者 ID |
| 更新时间 | update_time | DATETIME(3) NOT NULL / Instant | 新增时等于 create_time；每次更新取 SnailClock 当前 UTC 时刻 |

- 适用范围：所有模块的业务主表、子表、关联表与审计表必须包含五列；主键、租户键 tenant_id、乐观锁版本与逻辑删除标记按各自规则设计，不与五列混同。纯框架技术表（如 Flyway 历史表）不强制套用；系统任务生成的数据也须由显式系统主体填充，不得写入 null、匿名或占位用户。公共字段基线固定为上述五列，不要求 updater_name；业务确有直出更新人姓名等需要时可在自身表结构扩展，但不得替代或混用框架审计列。
- 新增填充：普通模块 Mapper 新增时，MetaObjectHandler 在 SQL 执行前以同一次 SnailClock 快照写入五列：creator_id=updater_id=当前可信操作者 ID，creator_name=该主体去除首尾空白后的显示名快照，create_time=update_time=当前 UTC 时刻。主体 ID 必须有效，显示名必须非空且不超过 64 字符，不合法时在写入前失败，不得截断或写入匿名值。
- 更新填充：每次更新强制将 updater_id、update_time 刷新为当前可信操作者与当前 SnailClock UTC 时刻；creator_id、creator_name、create_time 不进入可更新列，任何更新均不得改写。业务 DTO 不提供上述审计字段的可写入口，外部输入或实体上预置的审计值不得替代、阻止或覆盖框架写入的可信值。
- 绕过与受控回填：仅经过实体填充的 MyBatis-Plus 写入受自动审计保护；仅 Wrapper 不经过实体的更新、自定义 SQL、批量脚本与原生 JDBC 不会自动获得填充，必须走框架提供的受控审计入口或显式传入可信主体与时刻，不能假定数据库自动维护。历史数据迁移、导入或修复需保留原始创建信息的，只能经受控维护入口并明确操作主体、用途与原因；存量表加列应先允许 NULL、完整回填后再设 NOT NULL，不得以 0、空串、匿名、任意默认时间或数据库默认用户冒充有效审计值。
- 时间与验证：create_time、update_time 统一为 UTC 的 DATETIME(3)/Instant 语义，JDBC 连接、应用时钟与序列化按同一 UTC 约定解释，不用数据库当前时区作为业务时间来源。自动化测试固定 SnailClock 与审计主体，覆盖五列新增值、更新只刷新更新人/更新时间、创建信息不可变、外部审计值不得生效、系统任务显式主体、批量写入以及租户隔离下审计值仍归属当前租户。

### 7.8 分页与排序设计

分页与排序由 framework-data 统一装配到模块级 MyBatis-Plus 持久化链路，复用 framework-core 的 PageQuery、PageResult 与 PageLimits 契约，不新增第二套分页模型。该能力属于本次统一建设范围；JdbcTemplate、原生 JDBC、批量、导出与流式读写不自动获得分页能力。设计约束如下：

- 入口与契约：分页查询参数实现 core 的 PageQuery，返回 core 的 PageResult；PageAssembler 是二者与 MyBatis-Plus Page/IPage 之间的唯一转换入口和出口。Controller 与业务服务不得暴露 IPage、Page 内部结构或可写 orders，分页归一化只复用 PageLimits，不新增第二套默认值或上限。
- 归一化与边界：空 PageQuery 归一为第 1 页、每页 20 条；pageNum 为空或小于 1 重置为 1，pageSize 为空或小于 1 重置为 20，超过 200 截断为 200。PaginationInnerInterceptor 固定 MySQL 方言并显式 maxLimit=200、overflow=false：超过末页返回空 items 和真实 total，保留请求的归一化页码与页大小，不回退末页；MAX_PAGE_SIZE 不允许配置放大。
- 查询与回填：分页先按归一化参数生成分页对象并执行 count 与列表；两者使用同一模块数据源、Schema、业务过滤、租户过滤和与排序无关的查询范围，不允许 count 漏条件。回填时以归一化值和 MyBatis-Plus 返回的 total 构造 PageResult；items 为空时返回不可变空列表，不返回 null；业务查询对象、实体与返回 DTO 不得泄漏 MyBatis-Plus 分页对象。
- 排序白名单：每个分页查询显式声明逻辑排序字段到固定表别名/数据库列名的白名单映射及默认排序，PageAssembler 通过专用解析器产生 MyBatis-Plus OrderItem。只接受白名单中的固定列和 asc/desc 方向，字段与方向均需校验；未知字段、表达式、函数、原生 SQL 片段在查询前抛出参数异常；禁止将前端字符串、OrderItem.column、QueryWrapper.last 拼入 SQL。
- 稳定顺序与多表：排序白名单生成的 ORDER BY 末尾必须追加非空唯一主键作为终态排序键；业务排序已含唯一键时不重复追加，确保任意两条记录全序且翻页不重复、不遗漏。多表查询字段必须带固定别名，不能使用歧义列名；无法建立稳定唯一排序的查询不得开放页码分页。
- 适用范围：自动分页只覆盖模块 SqlSessionFactory 下由 MyBatis-Plus 执行的 Mapper 查询；JdbcTemplate、原生 JDBC、批量、流式和导出不自动套用分页，必须显式限行、分批或有界写出，且不得以 PageResult 返回无界结果。后续按需的游标分页另立契约，不混入本期页码分页。

### 7.9 多租户数据隔离设计

多租户数据隔离属于本次统一建设范围：framework-data 在共享 Schema 的业务表上以 tenant_id 做行级隔离，并将可信租户条件自动加入模块 Mapper 的数据访问 SQL。它不负责登录、令牌解析或租户授权；独立数据库或独立 Schema 的租户路由（每租户独立数据源）不在本次范围，留待后续按需单独立项。

- 身份与上下文：framework-data 定义窄接口 TenantProvider，由 framework-security 或接入认证的适配层提供，唯一职责是返回已认证请求或受控任务绑定的当前租户 ID；data 不读取请求头、请求参数、MDC、业务 DTO 或线程名作为租户来源。租户上下文缺失、为空、非正整数或未通过认证域的租户归属校验时，拒绝执行受保护表的 SQL；平台表白名单操作除外。认证、租户识别、登录人/法人等身份上下文仍归 framework-security，本模块只消费可信结果并执行数据隔离。
- 数据模型：租户业务表统一使用 tenant_id BIGINT NOT NULL 保存租户归属，Java 侧映射为 Long，租户 ID 为正整数并由认证/租户域签发；审计表、关联表、子表与自建业务表不能例外。tenant_id 由框架从可信上下文填充，禁止普通业务 DTO 改写或跨租户转移。唯一约束必须包含 tenant_id（如 UNIQUE(tenant_id, code)），常用查询、关联与更新路径应建立以 tenant_id 为前导或可有效利用的复合索引；需在真实 MySQL 8.4 验证约束、执行计划和跨租户访问代价。
- 拦截与 CRUD：启用多租户后，SnailTenantLineHandler 与 TenantLineInnerInterceptor 按 7.6 的顺序位于乐观锁、防全表与分页之前，getTenantId 返回当前可信租户的参数化 LongValue，租户列固定为 tenant_id。SELECT、UPDATE、DELETE 自动追加当前 tenant_id，JOIN 与子查询中的每张受保护表分别追加；INSERT 的 tenant_id 由受控填充在持久化前写入，处理器必须保证即使实体或自定义 SQL 自带 tenant_id 也不能写入其他租户；更新语句不得修改 tenant_id。业务代码不得以手写租户条件作为唯一隔离手段。
- 绕过与访问边界：开启后受保护租户表的业务读写只允许经模块 SqlSessionFactory 的 Mapper；业务不得使用 @InterceptorIgnore、InterceptorIgnoreHelper、原生 SqlSession、自建 JDBC/连接池、QueryWrapper.last、字符串拼接或存储过程绕过拦截。JdbcTemplate 仅可用于平台表白名单表或框架内部运维，且不得访问租户业务表；审计、报表、导出等非 Mapper 通道须经受控执行入口或使用具备同等租户过滤的只读视图。SQL 解析失败、动态表名归属不可判定或疑似绕过时必须使查询失败，不得退化为无过滤执行；原生 JDBC 不能仅靠约定约束，须辅以 ArchUnit、代码评审与最小权限数据库账号。
- 平台表白名单：snail.data.tenant.enabled 默认 false，仅用于尚未启用多租户的部署；承载租户数据的部署必须显式开启，默认关闭不代表可以免除隔离。snail.data.tenant.platform-tables 默认为空，只允许列明无租户归属的全局平台字典、系统配置或技术表的精确表名，不接受通配符、正则、SQL 片段，重复项启动失败；混合 SQL 只忽略白名单表，其他表仍追加过滤。白名单启动后固定且只读，不能由请求覆盖或动态扩大，其变更须经代码评审与受控配置发布；普通业务表、租户业务表及混合归属表不得加入。
- 后台任务与受控跨租户：异步任务和事件消费不继承请求线程的租户上下文，必须从可信任务元数据恢复所属租户并显式绑定，执行结束或异常时在 finally 清理并恢复原上下文；无租户归属的全局任务只允许访问平台表，禁止以 InheritableThreadLocal 隐式传播。普通业务 API 不提供跨租户开关；运维、报表等确需跨租户时，操作者须经 framework-security 授权目标租户集合，通过 framework-data 的受控执行入口逐租户绑定可信上下文后调用普通 Mapper，不关闭拦截器，并记录操作者、目标租户、用途与结果审计；异常立即终止且不串租户。本期不启用 MyBatis 二级缓存；如后续启用，缓存键必须包含 tenant_id。
- 安全边界与验收：tenant_id 行过滤是应用层逻辑隔离，不宣称数据库物理或权限隔离；DBA、迁移工具、备份恢复、导出同步等绕开应用 SQL 的通道需独立的最小权限账号、审批与审计，要求强隔离时使用独立 Schema 或数据源。更细粒度的法人、部门、客户或数据权限仍由 framework-security 的扩展点及业务实现，不混入 tenant_id 规则；业务不得以 Mapper 批量 API、自定义 SQL 或底层 JdbcTemplate 规避。日志、异常、审计和指标不得打印或返回其他租户敏感数据；多租户正确性须在真实 MySQL 8.4 上验证，不以 H2 或纯 Mock 代替 SQL 改写与约束测试。

### 7.10 运行观测与安全边界

本模块以最小侵入提供数据访问运行观测；本次统一建设引入 Actuator、Micrometer 并按模块维度暴露，不在业务代码中埋点。

- 启动日志记录启用模块数、每个模块的有效 Schema、共享或独立模式、迁移脚本数量、耗时与结果；运行期按模块输出连接池使用量、获取连接等待、超时数、迁移锁与错误计数，不记录密码、绑定参数或敏感数据。
- HikariCP 泄漏检测阈值不得低于其最小约束并须符合业务可接受范围；连接池耗尽、数据库不可达等数据源健康状态为 DOWN，但健康检查不使进程退出；迁移脚本失败属于启动失败。
- 应用上下文关闭时，独立数据源优雅关闭，不新增活动连接、线程或连接泄漏，等待中的业务线程在关闭前得到有界收尾；共享主库由 Spring 管理，模块包装器不越权关闭主池。
- Schema 隔离是应用层逻辑边界：共享模式复用主池账号，不能宣称物理或权限隔离；需要强隔离的业务必须配置独立数据源与最小权限账号。迁移账号与运行账号分离、密钥管理及字段加密属于部署与安全域，本模块只消费配置、环境变量或密钥注入。
- 模块不得绕过 ModuleDataAccess 自行建池或访问其他模块的数据源。多租户过滤由本模块按 7.9 在持久化插件链内统一执行；SQL 合法性、更细粒度的业务数据权限与操作审计仍由安全域负责，本模块不复制其规则，业务也不得以 Mapper 批量 API 或底层 JdbcTemplate 规避租户过滤。

### 7.11 当前实现状态与实施顺序

当前代码已按本章统一建设范围实现配置与 Schema 注册、共享/独立模块数据源与本地事务、Flyway 迁移注册、每模块 MyBatis-Plus 持久化上下文与插件链、分页排序与白名单、多租户行级隔离及受控入口、表公共字段与审计填充、逻辑删除、乐观锁、类型处理和运行观测；模块具备 H2 自动化测试与观测测试。真实 MySQL 8.4 Testcontainers 下的建库/迁移/并发锁、执行计划与数据库权限隔离验收尚未执行，不能被 H2 结果替代。

1. 配置与 Schema：已实现 SnailDataProperties 的分层绑定与启动校验、ModuleSchemaRegistry；并以不连接数据库的单元/自动装配测试覆盖 Schema 映射、覆盖、重复与错误路径。
2. 数据源与事务：已实现共享模式连接包装与连接恢复、独立 HikariCP 数据源、ModuleDataAccess、每模块事务管理器与关闭生命周期，并在 H2 集成测试中验证事务与连接语义。
3. Flyway：已实现 FlywayMigrationRegistrar 的单模块迁移与失败定位路径；真实 MySQL 8.4 Testcontainers 下的每模块建库、历史表隔离、重复启动、并发迁移与失败恢复验收仍待执行。
4. ORM 与分页：已实现每模块独立的 MyBatis-Plus 持久化上下文、显式 Mapper 注册、完整插件链、PageAssembler、排序白名单、逻辑删除、乐观锁、防全表更新与类型处理，并具备相应 H2 自动化验证。
5. 表公共字段与数据规则：已实现五列公共字段 creator_id、creator_name、create_time、updater_id、update_time，以及可信审计主体 SPI、MetaObjectHandler 新增/更新填充、创建字段不可变和受控维护入口，并有 H2 集成验证。
6. 多租户数据隔离：已实现 TenantProvider、TenantTablePolicy 与租户行级处理器，按序接入模块插件链；已覆盖 H2 下的查询/写入行过滤、平台表白名单、受控跨租户执行与上下文恢复；真实 MySQL 8.4 执行计划、权限隔离与完整负向验收仍待执行。

本次统一建设不按阶段拆分完成定义：代码、自动配置登记、单元/自动装配/真实 MySQL 集成测试、敏感配置掩码与文档一致必须全部完成；当前 H2 自动化验证通过仅代表已执行的自动化路径通过，尚不能替代真实 MySQL 8.4 验收，也不得将未执行条目称为已通过测试。

### 7.12 验收标准

以下为本次 framework-data 整体建设完成后的统一验收基线。代码已落地并通过 H2 自动化验证，但真实 MySQL 8.4 的建库/迁移、并发锁、执行计划与数据库权限隔离等条目尚未执行，仍为待验基线；不得将 H2 结果或未执行条目称为已通过全部验收。

- 配置与启动：启用 hrm、purchase、common 时，有 Schema 的启用模块创建对应 Schema 与独立历史表；重复启动不重复建表，未启用模块不创建 Schema，启用但无迁移脚本的模块不创建历史表或空 Schema。未知或未启用模块 id、重复有效 Schema、多 Schema 或无 Schema 模块的覆盖、数据源三要素不完整、共享模式声明 pool.*、非法池参数均须启动失败，错误含模块 id 与属性名而不含密码。
- 数据源：独立数据源模块只连自己的库，其他模块继续共享主池；独立池关闭不影响主池，且不重复关闭共享主池。所有有 Schema 模块均有独立源而无主 DataSource 时可启动；存在无可用数据源的启用模块时启动失败并定位模块。
- 连接与事务：共享模式交替访问不同 Schema 的模块，每次借出的连接只落在当前模块的有效 Schema；提交、回滚或业务异常后，归还前必须恢复借出时的 catalog/schema，恢复失败时连接被注销。每模块事务边界独立；事务内多次 JdbcTemplate 或 Mapper 调用复用同一连接与 Schema，不回落到默认库，也不支持跨库原子事务。
- Flyway：版本化迁移只作用于启用模块的独立历史表；任一模块迁移失败会使启动失败并定位模块、Schema 与版本，不继续提供半成品服务。并发启动只有一个实例执行同一模块脚本，其余等待后识别成功或超时失败；重复启动不重复执行；已发布脚本被修改后校验和失败，关闭再开启迁移不能绕过校验。
- 验收环境：使用真实 MySQL 8.4 Testcontainers 覆盖共享与独立模式、迁移路径、并发及失败分支；自动化测试须覆盖配置错误、连接恢复与敏感信息不落日志，不以 H2 或纯 Mock 代替数据库语义验收。
- 持久化：每个模块的 Mapper 只通过绑定该模块的 SqlSessionFactory 与 SqlSessionTemplate 执行，不误连主数据源默认 Schema；模块事务内 Mapper 与 JdbcTemplate 使用同一连接与 Schema；插件链为租户（启用时）、乐观锁、防全表拦截、分页且分页最后。
- 分页与排序：空查询、空值或非法页码/页大小按核心规则归一化，页大小上限为 200；超过末页返回空 items 与真实 total，不静默回退末页。PageResult.items 必为不可变列表且不暴露 IPage；count 与列表使用相同过滤、租户条件和与排序无关的查询范围；非法排序字段、方向或非白名单表达式在查询前失败，合法白名单字段仅以 asc/desc 排序并追加非空唯一主键作为稳定性终态，前端字符串和 SQL 片段不能进入排序语句；租户过滤在分页前执行。
- 多租户过滤：启用多租户后，同一 Mapper 的 SELECT、UPDATE、DELETE、JOIN、子查询、批量与分页 count 只作用于当前租户；INSERT 只写当前可信租户，拒绝业务携带其他 tenant_id；跨租户更新或删除不能影响目标行；缺少或非法租户上下文、SQL 解析失败或试图绕过受保护表时在执行前失败；租户过滤在分页前生效，count 与列表范围一致。
- 多租户边界：平台表白名单只忽略列明表，混合 SQL 不遗漏其他表的过滤；非法白名单配置启动失败且不能被请求修改；异步与线程复用场景不串租户；受控跨租户需授权、逐租户绑定、异常恢复并完整审计；tenant_id 非空、含租户的唯一约束与索引在真实 MySQL 8.4 下由正反向测试覆盖；日志与错误不泄露其他租户数据。
- 表公共字段与数据规则：乐观锁更新检查旧版本并在成功后递增，防全表拦截命中无条件更新与删除；逻辑删除默认过滤生效，必要恢复场景可用；所有模块业务表具有 creator_id、creator_name、create_time、updater_id、update_time 五列并符合 7.7 的类型与非空约定；新增由框架写入当前可信主体与同一 UTC 时刻，updater_id=creator_id、update_time=create_time；更新只刷新 updater_id、update_time，创建人 ID、创建人姓名与创建时间不可改写；普通业务写入不能通过显式传入审计字段绕过可信填充，无登录用户的系统任务使用显式系统主体；类型转换与主键策略按约定生效。
- 运行观测与安全：连接池使用、借出、等待、超时与迁移结果可按模块区分；泄漏检测达到阈值产生告警，数据源不可用健康状态为 DOWN；关闭应用后独立池无活动连接或线程泄漏；日志、指标、健康详情与异常不包含密码，共享模式的逻辑边界与独立数据源的强隔离边界在验收中分别验证。

## 8 snail-platform-framework-security 详细设计

### 8.1 模块定位与作用

framework-security 是平台服务侧共用的无状态安全基础模块，不是 IAM、登录服务或通用权限管理系统。它以可信 IAM 签发的 OAuth2/OIDC 访问令牌为输入，在资源服务器侧完成发行方校验、默认认证、不可变主体与安全上下文构建、功能权限判断，并向 framework-data 提供审计主体、租户身份、受控跨租户授权和数据权限决策所需的窄接口。IAM 负责登录、令牌签发与刷新、账号和角色管理；服务端不得信任调用方自报的用户、租户、法人或权限信息。

本次统一建设必须覆盖：IAM 安全契约、配置与自动装配、多发行方 JWT 校验与 JWK 生命周期、默认认证与统一 401/403、不可变主体模型与只读安全上下文、权限点检查、数据/审计/租户集成、数据权限扩展契约、异步及系统任务身份绑定、完整自动化测试和接入说明。SSO 与登录流程、BFF 会话、令牌签发与刷新、账号角色管理、MFA、Keycloak 管理 SDK、网关限流和具体业务权限规则不纳入本模块；租户行级 SQL 过滤及 MyBatis 插件仍由 framework-data 负责。DPoP、实时 introspection、Step-up、服务间身份传播和外部策略引擎在出现明确需求前不作为本次必建内容。

### 8.2 依赖与包结构

框架安全核心只承载认证、主体上下文和授权契约，不承载业务规则、不签发令牌、不保存会话。安全模块只在应用显式引入依赖并启用时生效，不向未引入的应用施加任何安全约束。

| 项目 | 内容 |
| --- | --- |
| 核心依赖 | framework-core、Spring Boot Autoconfigure、Spring Security OAuth2 Resource Server 与 OAuth2 JOSE（Nimbus）；Spring Security 在实际实现阶段引入，第三方版本统一由 BOM 管理，不得在模块内重复声明版本号。 |
| 可选集成依赖 | framework-web 与 framework-data 只用于对应集成适配，并按可选依赖参与编译、以类路径条件装配隔离；未引入 Web 或 Data 的应用不得被迫解析或加载其类。非 Web 应用可不带 Web/Data 依赖启动；Servlet Web 应用启用安全时必须引入 framework-web 以复用统一错误出口，缺失该集成时启动失败，不得复制错误响应或退化为静默放行。 |
| 规划包结构 | com.snail.platform.framework.security 下按 config、jwt、principal、context、permission、web、data、task 分组：config 放 SnailSecurityProperties 与自动装配；jwt 放发行方注册、JWT 解码与 JWK 管理；principal/context 放主体模型、声明转换与只读 SecurityContextFacade；permission 放权限注解、检查器与资源实例扩展；web 放基于 SnailErrorWriter 的认证与拒权入口；data 放 framework-data 的窄接口适配和 DataPermissionProvider 契约；task 放显式身份绑定作用域。 |
| 禁止依赖 | 业务模块、网关代码、IAM 实现类、Keycloak 管理端 SDK、MyBatis-Plus 或 JSqlParser；不得在安全模块内注册租户拦截器、解析或改写 SQL、创建应用会话或保存令牌。 |

### 8.3 配置属性

配置前缀为 snail.security.*，由 SnailSecurityProperties 绑定并在启动阶段校验。启用安全后至少配置一个可信发行方；配置校验失败必须阻止应用启动，错误信息应包含完整属性路径与发行方逻辑名，但不得输出令牌、密钥或证书内容。

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| snail.security.enabled | Boolean | true | 是否启用安全自动装配；false 只能由应用显式配置，表示不注册 Snail 安全过滤链并记录风险告警；若应用仍保留 Spring Boot 安全自动装配，Boot 默认安全链可能继续生效，需要无安全约束时须在应用侧显式排除 |
| snail.security.permit-paths | List<String> | 空列表 | 免认证请求的精确路径；必须以 / 开头，拒绝空元素、重复项、通配符和正则；框架不提供默认业务放行项 |
| snail.security.issuers | Map<String, IssuerProperties> | 无（启用时必填） | 可信发行方集合，键为稳定逻辑名；至少配置一项，未知发行方不得动态接纳 |
| snail.security.issuers.<name>.issuer-uri | String | 无（必填） | 该发行方的可信 iss 精确值，必须是绝对 URI；令牌的 iss 必须与之完全相等，逻辑名不能代替 iss |
| snail.security.issuers.<name>.jwk-set-uri | String | 无（必填） | 该发行方 JWK Set 的可信地址，必须是绝对 URI；只能取自已配置属性，不得由令牌 iss、jku 或 x5u 动态拼接 |
| snail.security.issuers.<name>.audiences | List<String> | 无（必填，非空） | 本资源服务接受的 aud 值集合；令牌的 aud 必须包含其中至少一个精确值 |
| snail.security.issuers.<name>.algorithms | List<String> | 无（必填，非空） | 签名算法白名单；仅接受配置明确的非对称算法（如 RS256、PS256、ES256），拒绝 none、HS* 及未列出算法 |
| snail.security.issuers.<name>.clock-skew | Duration | 30s | 校验 exp、nbf、iat 时允许的时钟偏差；必须为非负有限值并受上限校验 |
| snail.security.jwk.connect-timeout | Duration | 2s | 获取 JWKS 的连接超时；必须为正有限值并受上限校验 |
| snail.security.jwk.read-timeout | Duration | 5s | 获取 JWKS 的读取超时；必须为正有限值并受上限校验 |
| snail.security.jwk.cache-ttl | Duration | 5m | 成功获取公钥的最长缓存时长；用于密钥轮换，过期后必须重新校验，不得无限期沿用旧公钥 |
| snail.security.jwk.min-refresh-interval | Duration | 30s | 未知 kid 触发刷新及失败后重试的最小间隔；防止可伪造令牌放大 JWKS 请求；必须为正有限值、受上限校验且严格小于 jwk.cache-ttl |
| snail.security.allow-insecure-localhost | Boolean | false | 仅测试配置可显式设为 true，允许 http://localhost 或 http://127.0.0.1 作为 issuer-uri / jwk-set-uri；生产配置必须保持 false 并使用 HTTPS |
| snail.security.system-principal.operator-id | Long | 无（配置系统主体时必填） | 无用户系统任务的系统主体操作者 ID，必须为正整数；未配置系统主体时相关任务在运行期拒绝 |
| snail.security.system-principal.display-name | String | 无（配置系统主体时必填） | 系统主体显示名；去除首尾空白后必须非空且不超过 64 字符 |
| snail.security.system-principal.all-tenants | Boolean | false | 是否允许系统主体在受信任范围内绑定任意正整数租户；为 true 时不得同时配置 tenant-ids |
| snail.security.system-principal.tenant-ids | List<Long> | 空列表 | 未开启 all-tenants 时必须至少配置一个可信租户，元素均为正整数且去重 |

配置校验除逐项检查必填、类型和范围外，还必须满足以下约束：

- 不同发行方逻辑名不得配置重复的 issuer-uri（比较前去除首尾空白）；每个发行方的 audiences 与 algorithms 相互独立，禁止把一个发行方的受众或算法规则套用到另一个发行方。
- 发行方逻辑名只作本地索引和日志定位，不得出现在信任判定中；issuer-uri 与 jwk-set-uri 的生产配置必须使用 HTTPS，测试环境的例外必须由显式测试配置 snail.security.allow-insecure-localhost=true 提供。
- Duration 与列表必须完成非空、重复、上下限校验，其中 jwk.cache-ttl 必须严格大于 jwk.min-refresh-interval；禁止通配 permit-paths 或把业务接口写入默认放行集合。

### 8.4 IAM 安全契约与令牌声明

IAM 与平台资源服务必须共同冻结访问令牌声明契约。下表为资源服务接受的最小契约；令牌采用非对称签名，调用服务在 IAM 中登记为资源受众。任何缺失、类型不符、取值非法或不在契约内的信任扩展，都不得被静默忽略后继续认证。

| 声明 | 类型与必需性 | 契约与校验 |
| --- | --- | --- |
| iss | String，必填 | 令牌签发者标识；必须与某个已配置 issuer-uri 完全相等，并据此选定算法白名单、受众规则和 JWK Set |
| sub | String，必填 | 非空且稳定的主体标识；只作主体索引，不得用作平台的数值用户 ID |
| aud | String 或 String[]，必填 | 令牌受众；至少包含对应发行方 audiences 中一个精确值 |
| exp | Number（NumericDate），必填 | 过期时间；必填，缺失直接拒绝；当前时间超过 exp 加允许时钟偏差后必须拒绝 |
| nbf | Number（NumericDate），必填 | 生效时间；必填，缺失直接拒绝；当前时间加允许时钟偏差仍早于 nbf 时必须拒绝 |
| iat | Number（NumericDate），必填 | 签发时间；必填，缺失或非法直接拒绝；晚于当前时间加允许时钟偏差或晚于 exp 时必须拒绝，较早但未过期的 iat 不单独拒绝 |
| principal_type | String，必填 | 主体类型；只接受 user 或 client，其他取值（含 system）拒绝；SYSTEM 主体只能由本地受信任系统主体配置产生 |
| uid | Number，user 必填 | 平台用户 ID，user 必填，必须为正整数并满足 framework-data 对 AuditActor.id 的约束；client token 携带 uid 直接拒绝，不得用它冒充用户 |
| display_name | String，user 必填 | 显示名；去掉首尾空白后必须非空且长度不超过 64 字符，直接用于可信审计主体 |
| tenant_id | Number，必填 | 当前租户 ID，必须为正整数；一个请求只能绑定一个当前租户 |
| legal_entity_id | Number，必填 | 当前法人 ID，必须为正整数 |
| client_id | String，必填 | 令牌所属客户端标识，必须非空；user 令牌记录发起访问的客户端，client 令牌标识客户端主体 |
| permissions | String[]，可选 | IAM 下发的功能权限码列表；缺省为空集，不得包含空白元素；本期只做精确匹配，不支持通配码 |
| authorized_tenant_ids | Number[]，可选 | IAM 签发的受控跨租户授权集合，元素均为正整数且去重；缺省为空集，仅用于受控运维等显式跨租户场景，不能由请求参数扩展 |

JWT 保护头中的 kid 必须存在并能解析到选定发行方 JWK Set 中的可信公钥；alg 必须命中该发行方的算法白名单。令牌头中的 jku、x5u 或内嵌 jwk 不作为密钥来源，不得根据令牌内容访问任意网络地址。权限码由业务 API 契约定义并由 IAM 写入 permissions；角色名不是权限码，管理角色不产生隐式放行。权限或受控租户授权发生变化时由 IAM 重新签发令牌；本期不建设在线权限查询或权限缓存，后续如引入必须另行明确缓存有效期、刷新、失效和查询失败时拒绝的策略。

### 8.5 多发行方 JWT 校验与默认安全链

SecurityAutoConfiguration 继续在 META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports 中登记，使用 @AutoConfiguration 和条件装配：认证核心仅在存在 Spring Security 且 snail.security.enabled=true 时生效；Servlet 安全链与 Web/Data 集成适配按对应类路径和 Bean 条件加载；对外 Bean 使用 @ConditionalOnMissingBean 允许应用显式覆盖。配置不合法或启用安全却缺少必需集成时必须启动失败，不得默默关闭认证或退化为无权限校验。

JWT 校验按以下顺序执行：

- 发行方选择：先从未验签令牌的 iss 在本地可信发行方注册表中查找，只允许已配置的 issuer-uri；未登记发行方直接拒绝。iss 只用于选择本地规则，不能用于拼接或拉取 JWK 地址。
- 签名与算法：使用选定发行方的独立解码器校验签名；kid 缺失、未知或与算法不匹配时拒绝。仅接受该发行方 algorithms 白名单中的非对称算法，none、HS*、弱摘要或未列出算法一律拒绝。
- 声明校验：签名通过后仍须校验 exp、nbf、iat、aud、iss、sub 及 8.4 节全部必需声明的类型和取值；关键声明缺失或非法、令牌类型不符或时钟检查失败均不得建立认证。
- JWK 生命周期：只从已配置 jwk-set-uri 获取公钥，按 cache-ttl 缓存并受 connect/read timeout 约束；遇到未知 kid 可按 min-refresh-interval 限频并合并刷新请求以支持密钥轮换。刷新失败或 JWKS 不可用时必须拒绝认证，不得降级为不验签、信任未验证声明或无限期沿用已过期公钥。

默认 HTTP 安全链遵循以下固定约束：

- 只接受 Bearer 访问令牌；禁用表单登录、HTTP Basic、默认用户和基于应用 Session 的认证，不创建会话或写会话 Cookie。认证成功后仅在当前请求范围内持有安全上下文，请求结束后清除。
- 除配置的精确 permit-paths 外，所有请求默认必须认证；没有隐式业务白名单。未认证、令牌无效或过期返回 401，已认证但功能权限不足返回 403。401/403 复用 framework-web 的 SnailErrorWriter、ApiResponse、稳定错误码（UNAUTHORIZED 或 FORBIDDEN）、Locale、traceId 和 Content-Language，不另写一套错误结构。
- 对客户端只返回稳定错误码与本地化消息，不返回令牌内容、验签过程、异常堆栈、IdP 原始错误或内部 JWK 响应。安全日志记录错误类型、发行方逻辑名和请求 traceId，不得记录完整令牌、私钥或密钥材料。

### 8.6 可信主体、安全上下文与功能权限

认证通过后，只能由已验签令牌的声明构造不可变的平台主体 PlatformPrincipal，至少包含主体类型、用户 ID、sub、发行方、显示名、当前租户 ID、当前法人 ID、客户端标识、令牌过期时间、权限码集合以及受控跨租户授权集合。业务代码通过平台模型和门面读取身份，不直接依赖 Spring Security 的 Authentication 或内部上下文对象。

- 身份来源与唯一当前租户：登录人、租户和法人只能来自已验证令牌或受控绑定上下文，不能读取请求头、查询参数、MDC 或线程名作为身份来源。一个请求只绑定一个当前租户；切换租户必须重新取得可信令牌，或由数据层受控跨租户入口逐租户绑定，普通业务 API 不提供切换租户开关。
- 只读上下文：SecurityContextFacade 只提供读取当前主体、当前租户、当前法人及权限判断结果的方法，不暴露可修改的SecurityContext、认证集合或租户字段。上下文缺失时返回明确的空结果或抛出受控异常，由调用方失败关闭。
- 功能权限：提供统一的权限码注解与编程式 PermissionChecker，业务接口必须声明所需权限码，由检查器精确匹配已认证主体的 permissions；权限码由业务 API 契约定义并经 IAM 下发，业务代码不得硬编码角色名代替权限码。不设隐式超级管理员，不支持通配授权或从角色名推导权限；权限集合为空、缺少所需权限、显式空权限声明或判断失败时拒绝。未声明权限校验的接口不能被当作已授权，仍须独立满足认证和业务访问控制要求。
- 资源实例级权限：预留资源实例授权检查扩展接口，定义 ResourceInstancePermissionRequest、ResourceInstancePermissionDecision、ResourceInstancePermissionChecker 与默认拒绝组合器 ResourceInstancePermissionService；具体对象归属与规则由业务实现，无匹配检查器、多个检查器冲突、返回空结果/拒绝或执行异常时均拒绝；资源实例权限不能绕过租户边界和功能权限校验。
- 上下文清理：认证结束后必须清理当前请求的主体、租户和权限上下文；有异常时也不能残留。线程池复用、异步任务和嵌套调用不得出现上一请求身份串入下一请求的情况。

### 8.7 与数据层、审计和租户的集成

当应用同时引入 framework-data 时，安全模块必须为数据层已定义的窄接口提供实现或适配，并用条件装配隔离。接口签名与语义以 framework-data 源码为准；安全模块不反向要求所有使用认证的应用引入数据模块，也不在数据层之外维护第二套租户绑定或数据访问规则。

- AuditActorProvider：从当前已认证的用户主体或受信任绑定的系统主体生成 AuditActor，用户主体的 id 必须等于令牌中的正整数 uid，displayName 必须来自去除首尾空白后的非空 display_name 且不超过 64 字符。缺少可信主体、ID 非正、显示名为空或超长时不得伪造审计操作者，必须返回缺失状态并使需要审计的写入失败。
- TenantProvider：优先返回数据层受控执行入口显式绑定的当前租户（framework-data 通过 SnailTenantLineHandler 当前受控绑定向安全适配层暴露），否则返回当前已验证主体绑定的正整数 tenant_id 或显式身份作用域绑定的当前租户；不得读取请求头、请求参数、MDC 或任意线程局部变量作为补充来源。缺失或非正数时由数据层拒绝受保护表的访问。
- TenantAccessAuthorizer：受控跨租户访问默认拒绝，用户主体只有目标租户等于当前租户，或目标租户包含在 IAM 签发的 authorized_tenant_ids 集合中时才允许；受信任系统主体按其显式配置的可信租户集合或允许的全局范围判定。授权集合缺失、解析失败、与当前主体不匹配或越权时均拒绝；角色名、接口参数、请求头、超级管理员标识不能绕过该判断。安全模块不实现跨租户执行器或自动切换租户，跨租户的实际绑定、逐租户执行与恢复仍由 framework-data 的受控入口完成。
- 跨租户审计：受控跨租户事件使用 framework-data 定义的 CrossTenantAuditEvent 和 CrossTenantAuditSink 出口，记录操作者、目标租户、用途、原因、时间、成功标志与失败类型，不包含 SQL、业务明细或异常原文。应用必须接入真实审计存储或与业务事务一致的 Outbox 实现；不得注册空操作 Sink、丢弃异常或默认放行，审计写入失败必须向上传播并使操作失败。
- 隔离职责边界：tenant_id 行级过滤、SnailTenantLineHandler、平台表白名单、MyBatis 插件链和 SQL 解析全部归 framework-data。安全模块不重复注册租户插件、不解析或改写 SQL、不提供关闭租户过滤的开关；租户身份校验通过也不能绕过数据层的行级隔离。

### 8.8 数据权限扩展契约

安全模块定义 DataPermissionProvider 及其请求、决策模型，只负责把可信主体和业务查询语义转换为授权范围；不依赖 MyBatis-Plus，不生成 SQL 或 MyBatis 查询包装器，不保存具体业务规则。

- 输入模型：DataPermissionRequest 至少包含不可变的可信主体、当前租户 ID、当前法人 ID、资源标识和动作；资源与动作使用稳定的业务契约编码，参数由可信查询层从当前上下文构造，不能直接采用前端提交的过滤条件作为授权依据。
- 输出模型：DataPermissionDecision 只有显式允许且至少包含一个合法范围时才可放行。范围使用结构化类型表达，包括全部、本人、本部门、本部门及子部门、指定组织集合、指定客户集合等；集合类范围必须携带非空、去重且已校验的 ID 集合，禁止返回 SQL 片段、布尔表达式、表名或 ORM 对象。ALL 只能由提供者显式返回，不能作为缺省值。
- 默认拒绝：无匹配提供者、无规则、空结果、资源或动作不支持、规则冲突、范围非法、提供者异常或超时均拒绝。多个提供者同时受理同一请求即视为规则冲突并拒绝，不得静默取并集放宽；提供者异常（含其自身超时异常）按拒绝处理，提供者实现须快速返回且不得阻塞查询链路，本期安全模块不另起线程强制中断。
- 执行边界：数据权限范围只能在当前租户内进一步缩小可访问数据，必须与 framework-data 的 tenant_id 行级条件共同生效，不能覆盖、放宽或替代租户隔离。查询条件由 framework-data 或业务查询层以参数化方式应用；安全模块只交付 SPI、模型与默认拒绝规则，没有提供者时所有需要数据权限的访问均被拒绝。

### 8.9 异步任务与系统任务身份绑定

安全上下文只在当前调用线程内有效。异步线程、线程池、事件消费者和定时任务不会自动继承请求线程的登录人、租户或权限；bootstrap 的通用 ContextPropagator 只传播 traceId、Locale 等非授权上下文，不传播安全身份。

- 显式作用域 API：安全模块必须提供可 try-with-resources 或回调模板使用的身份作用域，打开时显式传入已认证主体及当前租户，关闭时在 finally 中恢复进入前的完整上下文。正常返回、异常退出、嵌套打开和线程复用都必须正确恢复；作用域对象不得跨线程传递或在错误线程关闭。
- 用户请求：Servlet 安全链仅在当前请求内绑定已验证的 PlatformPrincipal；请求结束即清理，不把登录人、租户或权限自动复制到业务自建线程池、CompletableFuture、MQ 消费线程或调度任务。
- 受控跨租户任务：只能通过 framework-data 的受控入口按目标租户逐次执行，使用安全模块提供的 AuditActorProvider、TenantAccessAuthorizer 和真实审计出口；每次目标租户绑定与恢复由数据层完成，任务失败立即终止，不把授权扩大到后续请求。
- 无用户系统任务：必须使用应用通过 snail.security.system-principal.* 显式配置并装配的系统主体，具有独立主体类型、正整数操作者 ID 和非空且不超过 64 字符的显示名；系统主体不得冒用任意用户，只能绑定任务所属的可信租户或允许的全局范围。未配置系统主体或缺少任务租户元数据时，不得以匿名身份执行需要登录审计或受保护租户数据的任务。
- 数据访问租户绑定与日志追踪字段分开管理；禁止通过 InheritableThreadLocal 或通用上下文快照自动传播安全上下文，防止线程池复用、嵌套绑定和异常退出造成身份或租户串用。

### 8.10 当前实现状态与实施顺序

framework-security 已实现安全配置属性与启动校验、多发行方 JWT 校验与 JWK 生命周期、默认无状态安全链与统一 401/403、不可变主体与只读安全上下文、功能权限检查（默认拒绝：带 `@RequiresPermission` 的接口按权限码校验，未标注且未声明 `@NoPermissionRequired` 的受保护接口拒绝访问）、资源实例权限扩展 SPI、数据/审计/租户窄接口适配、显式身份作用域与系统主体、数据权限模型及默认拒绝服务，并具备安全模块与 framework-data 的自动化测试。令牌吊销通过可选 `TokenRevocationChecker` 扩展接入，已接入时按吊销状态 fail-closed；业务模块未接入时仅按签发校验。真实 Keycloak 与真实 JWKS 端到端验收、真实跨租户审计出口与数据权限查询层联调以及接入说明仍待完成；上述未完成项完成前不得宣称 8.11 节全部验收通过。

1. 契约先行：与 IAM 冻结 8.4 节全部声明、用户与客户端令牌样例、权限码命名、JWK 发布与轮换流程；以真实样例令牌作为后续转换器和集成测试的共同输入，不接受字段含义未确认的临时约定。
2. 配置与装配：实现 SnailSecurityProperties、发行方与 JWK 配置绑定、启动校验、条件自动装配和 BOM 依赖；同时覆盖启用/关闭、缺失 Web/Data、重复 issuer-uri、非法算法和敏感信息不入日志等场景。
3. 令牌校验：实现多发行方 JWT 解码器、算法白名单、声明映射与校验，以及 JWK 获取、超时、缓存、限频刷新、失败关闭和密钥轮换；不得以纯字符串解析代替签名验证。
4. 默认安全链与错误出口：装配无状态 SecurityFilterChain、精确放行规则、认证入口和拒权处理器，复用 framework-web 的 SnailErrorWriter，验证 401/403 响应结构与本地化、traceId、Content-Language 一致。
5. 主体与功能权限：实现 PlatformPrincipal 转换、只读 SecurityContextFacade、权限注解与 PermissionChecker、资源实例扩展和上下文清理；验证缺失/非法声明、无权限、空权限和线程复用等负向场景。
6. 数据与任务集成：实现 AuditActorProvider、TenantProvider、TenantAccessAuthorizer 及受信任系统主体支持，接入真实跨租户审计出口；提供显式身份绑定作用域并覆盖受控跨租户任务和无用户系统任务。
7. 数据权限：定义 DataPermissionProvider、DataPermissionRequest 与结构化决策范围，验证默认拒绝、冲突与异常拒绝，并与 framework-data 或业务查询层完成参数化消费联调，确保范围叠加在 tenant_id 过滤之上。
8. 验证与交付说明：完成 8.11 节自动化测试、真实 Keycloak 端到端验证和接入说明，说明必须覆盖配置样例、Claim 契约、功能权限声明、数据层接入、异步绑定、数据权限扩展及本模块不负责的边界。

### 8.11 验收标准

以下为 framework-security 本次统一建设完成后的整体验收基线。当前主体能力已由代码实现并通过安全模块自动化测试；真实 Keycloak 与真实 JWKS 端到端验收、与 framework-data 查询层的实际联调以及接入说明仍待完成，未完成前不得宣称全部验收通过。纯单元测试或 Spring Mock 令牌不能替代真实 Keycloak 与真实 JWKS 端到端验收。

- 配置与自动装配：未引入 framework-security 的应用不加载安全配置；引入且 enabled=true 时至少一个合法发行方生效，缺失必填项、非法 URI、重复 issuer-uri、空 audiences、非法算法、非法 Duration、cache-ttl 不大于 min-refresh-interval、未显式开启测试例外时使用 HTTP、通配 permit-paths 均启动失败，错误包含属性路径但不泄露令牌、密钥或证书；enabled=false 不注册 Snail 过滤链并告警，若应用保留 Spring Boot 安全自动装配则 Boot 默认安全链可能继续生效并需应用侧显式排除；条件 Bean 可由应用覆盖；无 Web/Data 依赖的非 Web 上下文可启动，Servlet Web 应用缺少 framework-web 错误出口时启动失败。
- 令牌校验：每个发行方的合法令牌可通过且只按其 issuer-uri、audiences、algorithms 与 JWK Set 校验，跨发行方错配、issuer 不匹配、audience 不匹配、错误签名、alg=none、HS*、未列出算法、kid 缺失或未知、exp 过期或缺失、nbf 未生效或缺失、iat 缺失/非法/超出未来时钟偏差/晚于 exp、principal_type 非 user/client（含 system）、client token 携带 uid 以及关键声明类型错误均被拒绝，不得建立认证；签发较早但未过期的合法令牌应通过。
- JWK 与轮换：JWKS 获取受连接/读取超时约束，成功结果按 cache-ttl 使用；未知 kid 可触发合并且限频的刷新，新公钥生效后合法新令牌通过，旧公钥轮换后不再接受相应令牌；JWKS 不可用、非法响应或刷新失败时认证失败关闭，不得使用未验证声明、延长过期缓存或回退到令牌内嵌密钥。
- 默认安全与错误处理：除精确 permit-paths 外未认证访问一律 401；已认证但缺少所需权限返回 403，两类响应均通过 framework-web 统一出口包含稳定错误码、本地化消息、traceId、Content-Language 与一致 JSON 结构，不包含令牌、验签细节或异常堆栈；访问受保护接口后不创建或依赖应用 Session，不启用默认用户、表单登录或 HTTP Basic。
- 主体、上下文与功能权限：合法令牌按 8.4 节映射为不可变主体和只读上下文，非法或缺失声明不能通过；权限码仅按 IAM 签发的 permissions 精确匹配，角色名、通配符、空权限和未授权管理员均不放行；请求头、查询参数、MDC、线程名不能伪造身份或租户；异常退出、线程复用和嵌套调用后不残留上一请求的登录人、租户或权限。
- 数据、审计与租户：AuditActor 的 id 与 displayName 必须满足数据层约束并来自可信主体；TenantProvider 只返回已验证当前租户、显式身份作用域绑定租户或数据层受控执行入口绑定的目标租户，缺失/非正数被数据层拒绝；TenantAccessAuthorizer 对普通跨租户与未签发授权集合默认拒绝，只接受 IAM 签发并属于当前主体的目标租户集合，系统主体按显式配置的可信租户或全局范围判定；跨租户操作接入真实审计出口，审计写入失败不会被吞掉；安全模块不重复注册租户插件或改写 SQL。
- 异步与系统任务：显式身份作用域在正常、异常、嵌套和线程复用场景均正确恢复；请求线程身份不会自动传播到业务线程池、事件消费者或调度任务；系统任务使用独立显式系统主体和可信任务元数据，未配置系统主体或缺少租户元数据时拒绝执行受保护任务；受控跨租户逐租户绑定并在失败时立即终止，不扩大后续授权。
- 数据权限：DataPermissionProvider 请求必须含可信主体、租户、法人、资源与动作，输出仅为结构化允许范围；无规则、空结果、多提供者冲突、非法范围、提供者异常或超时均默认拒绝；规则只能在当前租户内进一步约束数据，与 tenant_id 过滤共同生效；安全模块不引入 MyBatis-Plus 或 JSqlParser、不生成 SQL，也不能以返回范围绕过租户隔离。
- 集成测试与交付：单元、自动装配、MockMvc/真实 Servlet 链、线程上下文隔离、与 framework-web/framework-data 集成测试通过；真实 Keycloak 端到端验证令牌签发、资源服务器验签、401/403、权限不足和 JWKS 密钥轮换；接入说明完整覆盖配置、Claim 契约、权限声明、数据与任务绑定、数据权限 SPI 以及 SSO、令牌签发、租户 SQL 过滤等非本模块职责。

## 9 snail-platform-framework-event 详细设计

### 9.1 模块定位与作用

framework-event 是平台服务侧共用的领域事件基础设施，不是消息中间件、RPC 框架或分布式事务协调器。它解决业务提交与事件发布的一致性、事件投递失败后的重试恢复、消费幂等和事件契约演进，为业务模块提供事务性发布、可靠投递、订阅分发与生命周期治理能力。

在整体模块化单体中，各逻辑服务先通过本模块完成跨模块业务事件的可靠交换。第一版采用事务 Outbox 与本地订阅方式：事件和业务数据在同一模块的本地事务内落库，提交后由中继异步投递，消费端按稳定订阅关系处理并以本地事务保证幂等。事件只表达已经提交的业务事实，不用于替代需要即时响应的同步查询或命令，也不作为跨服务强一致的默认方案。

本次统一建设必须覆盖：稳定事件信封与版本契约、配置与自动装配、事务性发布、Outbox 存储与中继、本地订阅、消费幂等、分级重试、死信重放、可信上下文传递、可观测与清理、多数据源适配和真实 MySQL 8.4 验证。RabbitMQ、RocketMQ 等 MQ 传输适配器、Debezium/Kafka CDC、分布式事务、跨服务全局有序和事件溯源属于后续能力，不作为本期必建，也不以引入外部 MQ 作为启用可靠事件的前提。

### 9.2 依赖与包结构

事件核心只依赖 framework-core、Spring Boot Autoconfigure 及 JDK/Jackson 等基础能力，不依赖 Servlet、MyBatis、安全或任何 MQ 客户端；持久化通过 JDBC 与 Spring 事务抽象完成，数据库方言限定在独立存储适配包。

| 项目 | 内容 |
| --- | --- |
| 核心依赖 | framework-core、Spring Boot Autoconfigure、Spring JDBC/Transaction、Jackson；所需第三方版本统一由 BOM 管理，不得在模块内重复声明版本号。 |
| 可选集成依赖 | framework-data 用于 ModuleDataSourceRegistry、ModuleDataAccess 与事务集成；framework-security 用于 SystemIdentityManager 和系统身份作用域；framework-i18n 用于 Locale 规范化与恢复。三者均按可选依赖编译、按类条件适配，未引入对应模块时事件核心不得被强制加载其类。 |
| 规划包结构 | com.snail.platform.framework.event 下按 config、contract、publish、store、relay、subscribe、consume、retry、context、observe 分组：config 放 SnailEventProperties 与自动装配；contract 放信封、事件类型、版本与序列化；publish 放发布端口与事务挂钩；store 放 Outbox、投递、Inbox 持久化端口及 JDBC 适配；relay 放领取、租约、发送与恢复；subscribe/consume 放订阅注册、分发与幂等模板；retry 放失败分类、退避和受控重放；context 放安全、Locale、traceId 适配；observe 放指标、日志与健康信息。 |
| 禁止依赖 | MQ 客户端、Spring Modulith、Debezium、分布式事务/XA、MyBatis-Plus、业务模块或 HTTP/RPC 服务端；不得在事件模块内依赖业务表、业务 DTO，也不得用 Spring 进程内事件广播冒充可靠投递。 |

事件模块不被其他基础模块反向依赖；业务模块只面向契约、发布和订阅端口编程。后续 MQ 适配器只能作为独立适配模块依赖事件核心，不得把客户端类型泄漏到契约或业务代码。

### 9.3 配置属性

配置前缀为 snail.event.*，由 SnailEventProperties 绑定并在启动阶段校验。事件模块由应用显式引入且启用后生效；属性缺失使用默认值，非法值必须阻止启动。错误信息包含完整属性路径，但不得输出载荷、令牌、密钥或连接凭据。

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| snail.event.enabled | Boolean | true | 是否启用事件自动装配。false 时不注册发布器、中继、订阅器和清理任务，不自行建表；显式手工装配的底层端口不受此开关隐式改变。 |
| snail.event.max-payload-bytes | Integer | 262144 | 完整事件载荷序列化后的最大 UTF-8 字节数，默认 256 KiB；必须为正且不超过 4 MiB。超限使发布失败并回滚业务事务。 |
| snail.event.relay.enabled | Boolean | true | 是否启动内置中继。多实例可同时开启，通过数据库租约竞争任务；关闭仅停止本实例领取，不改变已持久化任务。 |
| snail.event.relay.poll-interval | Duration | 1s | 无任务时的轮询间隔；必须为正有限值，不得忙等或无延迟高频繁扫描。 |
| snail.event.relay.batch-size | Integer | 50 | 单次领取任务数上限，范围 1～500；批次大小不得成为破坏同聚合顺序或无限扩大内存的理由。 |
| snail.event.relay.worker-count | Integer | 4 | 本实例并发分发线程数，范围 1～32；线程池和工作队列必须有界，队列满时停止领取而不是丢弃任务。 |
| snail.event.relay.lease-duration | Duration | 30s | PROCESSING 任务的租约时长；必须为正且大于一次正常本地分发的预算。租约过期后可被其他实例回收，因此重复投递是允许发生的。 |
| snail.event.retry.max-attempts | Integer | 8 | 单个投递任务的总尝试次数（含首次），范围 1～100；达到上限进入 DEAD，不再自动重试。 |
| snail.event.retry.initial-backoff | Duration | 1s | 首次失败后的等待基数；必须为正。退避按指数增长并加入有界抖动，禁止失败后立即热重试。 |
| snail.event.retry.max-backoff | Duration | 5m | 退避等待上限；必须大于等于 initial-backoff，计算结果超过上限时截断。 |
| snail.event.retry.multiplier | Double | 2.0 | 退避倍率；必须为大于 1 的有限数，不得为 NaN 或无穷大。 |
| snail.event.cleanup.enabled | Boolean | true | 是否启用历史清理；只清理已达到保留期且不存在未完成投递的事件及相关投递记录。 |
| snail.event.cleanup.terminal-retention | Duration | 7d | COMPLETED、SKIPPED 事件及其投递记录的保留时长；必须为正。 |
| snail.event.cleanup.inbox-retention | Duration | 30d | 已完成消费幂等记录的保留时长；必须为正且覆盖事件终态保留期与最大自动重试窗口之和，不能在事件仍可能重投时提前删除。 |
| snail.event.cleanup.batch-size | Integer | 500 | 单批清理行数上限，范围 1～10000；必须分批提交，避免长事务和锁表。 |

配置校验除逐项检查类型、必填性和范围外，还必须满足以下约束：

- relay.lease-duration 必须为正且不超过配置允许的租约上限，中继没有无限租约；retry.initial-backoff 不得大于 max-backoff；枚举/映射类扩展属性必须校验空键、重复键和受支持值。
- 同一部署环境内各实例的租约、重试、批大小、保留期和开关必须一致，避免不同策略竞争同一任务。配置变更不得热改正在运行任务的租约或状态；新策略在受控重启并完成旧租约回收后生效。
- max-payload-bytes 按实际序列化后的完整载荷字节数计算，不能只计字符串长度；拒绝时记录事件类型和大小，不记录载荷内容。Duration 必须为非负有限且受上限校验，防止永久等待、无限重试或永久租约。
- enabled=false 表示本应用不启用事件能力，不得隐式启动中继或消费任务，也不得以业务代码直接调用底层 Processor 绕过开关；若宿主保留手工端口，必须自行承担完整可靠性契约。

### 9.4 事件契约、命名与版本

事件信封是生产者、Outbox、订阅者及后续传输适配器共享的稳定契约。每个事件由唯一 eventId、稳定类型、主版本、发生时刻、适用范围和业务载荷组成；字段一经发布不得原地修改，只能兼容追加、弃用或升级主版本。

| 字段 | 类型 | 必填性 | 语义与约束 |
| --- | --- | --- | --- |
| eventId | String（UUID） | 必填 | 事件全局唯一标识，使用小写规范 UUID 字符串；同一业务事实只生成一次。它是消费幂等与去重的唯一种子，不得在重试时重新生成，也不能用聚合 ID 或业务单号代替。 |
| eventType | String | 必填 | 稳定事件类型，格式为 snail.<service>.<aggregate>.<event>.v<major>，各段仅允许小写字母、数字和连字符，并以小写字母开头；service 是逻辑服务/模块编码而非主机名，aggregate 是聚合名，event 是已发生事实的过去式。例如 snail.iam.user.created.v1。 |
| version | Integer | 必填 | 主版本号，从 1 开始的正整数；必须与 eventType 尾部 .v<major> 完全一致，两者不一致或非正数时拒绝发布和消费。 |
| occurredAt | Instant | 必填 | 业务事实在生产者侧发生的 UTC 时刻，不是持久化、重试或消费时间；以带时区的 ISO-8601 UTC 表达，不得依赖服务器本地时区或无时区字符串。 |
| aggregateId | String | 必填 | 业务聚合根的稳定标识（如订单 ID 的字符串形式），非空且长度受限；同一消费者对同一聚合值按事件发布顺序投递，它不承担租户隔离职责。 |
| scope | String | 必填 | GLOBAL 或 TENANT，声明事件适用全局还是租户范围；TENANT 必须同时具有正整数 tenantId，GLOBAL 的 tenantId 必须为空，不得使用 0 或 -1 等哨兵值。 |
| tenantId | Long | 条件必填 | 仅 TENANT 事件填写正整数租户 ID，必须来自可信租户上下文而不是业务请求参数；GLOBAL 必须为空。事件载荷中的任何 tenant 字段都不能替代该受信元数据。 |
| traceId | String | 可选 | 发布时从可信追踪上下文捕获的受控标识，仅用于观测串联，不参与鉴权、权限或幂等判断；按框架 traceId 约束校验，缺失允许，非法不得静默透传。 |
| locale | String | 可选 | 发布时捕获的 BCP 47 规范化界面语言标记，只能来自受支持 Locale 的规范化结果；不能用未校验的客户端字符串直接绑定消费线程。缺失时按 framework-i18n 的默认与回退规则处理。 |
| payload | Object<T> | 必填 | 已提交业务事实的最小数据快照，必须是可确定性序列化的业务 DTO；不得放 JPA 实体或代理、懒加载对象、数据库凭据、令牌、密钥或其他模块隐私。发布事务提交前必须完成序列化校验。 |

事件命名与载荷遵循以下规则：

- 事件类型及版本在模块对外事件契约清单中登记并评审。同一事件不得通过改大小写、改事件名或复用旧版本表达不同语义；不得发布含义不确定的“记录已更新”类事件，应表达已提交的业务结果或提供消费所需的最小快照。
- 同一主版本内的兼容变更只允许新增可选字段、追加不改变原语义的可选枚举值且消费者对未知枚举值安全处理；禁止删除或重命名字段、改变类型/单位/精度、把可选改为必填、缩小取值范围、改变缺省语义或改变幂等与顺序含义。消费者必须容忍未知字段。
- 不兼容变更必须升主版本并发布新的完整 eventType（尾部版本同步变化），新旧事件并行发布和消费；不得把同一事件原地改成 v2 后只部署新消费者。旧版本至少在新版本全量切换并越过发布回滚窗口后再下线，事件模块不提供隐式版本翻译。
- 发布与消费都必须校验必填字段、类型、版本匹配、命名格式、scope 与 tenantId 组合及事件类型是否受支持；未知字段可容忍，未知主版本、类型不符、非法值或缺少必填字段一律拒绝，不得部分绑定或以零值/空集合继续处理。

当前 EventEnvelope 仅有 eventId、eventType、version、occurredAt、traceId、aggregateId、payload 七个字段；本章要求的 scope、tenantId、locale 属于共享契约新增，必须与 framework-security、framework-i18n 及现有生产/消费方同步评审和回填，不能只在事件模块内部私有实现中读取。

### 9.5 事务性发布、Outbox 与中继

业务通过 EventPublisher 发布事件时，事件信封与对应业务数据由同一模块本地事务提交或回滚。发布器只做契约验证、序列化与 Outbox 写入，不在业务线程直接发送 MQ/HTTP、调用订阅者或开启独立新事务；任何一步失败都必须抛出异常并回滚业务事务，不能吞掉异常后尝试“尽量补发”。

现有 EventPublisher.publish(EventEnvelope<?> event) 必须明确为事务性可靠发布语义：调用线程须已有可写本地事务并与业务写使用同一事务管理器；无事务、只读事务或仅依赖 Spring ApplicationEventPublisher 不能静默退化为替代路径。同一事务内可发布多条事件，按发布先后记录；重复 eventId 必须由唯一约束拒绝，不得覆盖已有记录。

Outbox 使用两张同库表：outbox_event 是追加式事件日志，业务事务内只插入、不更新、不删除；outbox_delivery 记录每个本地订阅者的独立投递状态。载荷在发布时冻结为不可变 JSON，后续业务聚合修改不得改变已持久化内容。

outbox_event 逻辑结构如下：

| 列名 | 类型 | 可空性 | 语义与约束 |
| --- | --- | --- | --- |
| event_id | CHAR(36) | 非空 | 主键；规范 UUID 事件标识，写入后不可修改。 |
| producer_module | VARCHAR(64) | 非空 | 所属启用模块 ID，用于绑定该模块数据源和中继审计；不能由客户端或事件载荷指定。 |
| event_type | VARCHAR(160) | 非空 | 稳定事件类型全称（含主版本后缀）。 |
| event_version | INT | 非空 | 主版本号，必须大于 0 并与 event_type 尾部一致。 |
| aggregate_id | VARCHAR(128) | 非空 | 聚合 ID，作为同一消费者内保序的第一排序键。 |
| scope | VARCHAR(16) | 非空 | GLOBAL 或 TENANT。 |
| tenant_id | BIGINT | 可空 | TENANT 必填且为正整数，GLOBAL 必须为空。 |
| trace_id | VARCHAR(64) | 可空 | 受控追踪标识，只供观测使用。 |
| locale | VARCHAR(35) | 可空 | 规范化语言标记；缺失允许。 |
| occurred_at | DATETIME(6) | 非空 | 业务发生时刻，统一以 UTC 写入。 |
| payload | JSON | 非空 | 冻结的业务载荷 JSON，写入前校验可序列化和大小上限。 |
| created_at | DATETIME(6) | 非空 | 事件持久化 UTC 时刻，不得与 occurred_at 混用。 |

outbox_delivery 逻辑结构如下：

| 列名 | 类型 | 可空性 | 语义与约束 |
| --- | --- | --- | --- |
| event_id | CHAR(36) | 非空 | 所属事件，复合主键之一；同一生产者模块库内引用 outbox_event。 |
| consumer_name | VARCHAR(128) | 非空 | 稳定且部署内唯一的订阅者名称，复合主键之一。 |
| aggregate_id | VARCHAR(128) | 非空 | 从事件复制的保序键，用于按消费者和聚合选择最早未完成任务。 |
| status | VARCHAR(16) | 非空 | PENDING、PROCESSING、RETRY_WAIT、COMPLETED、DEAD、SKIPPED 之一；仅由中继状态机或受控运维入口修改。 |
| attempt_count | INT | 非空 | 已领取的尝试次数，领取时递增；用于自动重试上限，默认 0。 |
| next_attempt_at | DATETIME(6) | 非空 | 下一次可领取的 UTC 时刻；新任务为当前时刻。 |
| lease_owner | VARCHAR(128) | 可空 | 当前 PROCESSING 的实例与领取令牌，不可写用户身份；非 PROCESSING 时为空。 |
| lease_until | DATETIME(6) | 可空 | 当前租约到期的 UTC 时刻；过期后可被回收，仅持有有效租约的 owner 可提交结果。 |
| last_error | VARCHAR(1024) | 可空 | 最近一次失败的受控摘要或异常类别，不得含事件载荷、令牌、SQL 参数或完整堆栈。 |
| created_at | DATETIME(6) | 非空 | 投递任务创建 UTC 时刻。 |
| updated_at | DATETIME(6) | 非空 | 最近一次状态变更 UTC 时刻。 |
| completed_at | DATETIME(6) | 可空 | 变为 COMPLETED 或 SKIPPED 的 UTC 时刻，用于清理；其他状态为空。 |

两张表至少具备以下约束和索引：outbox_delivery 以 (event_id, consumer_name) 为主键；按 (status, next_attempt_at) 支持到期领取；按 (consumer_name, aggregate_id, event_id) 支持同聚合顺序检查；按 lease_until 支持租约回收，按 completed_at 支持终态清理。outbox_event 按 (occurred_at, event_id) 支持保留期扫描。scope、status 等枚举值及 scope 与 tenant_id 的组合必须有 CHECK 约束或等价的持久化校验，不得只依赖调用方约定。所有时间列统一以 UTC 处理，不使用数据库本地时区或客户端时间。

发布事务的可见性与任务生成规则如下：

- 业务提交时 outbox_event 和 outbox_delivery 一并可见，业务回滚时一并消失；中继永远看不到未提交事件，也不存在业务已提交但事件还未落库的窗口。
- 发布时按当前已注册且精确匹配 eventType 与主版本的本地订阅者生成投递任务；一个事件可有多个消费者，各自独立状态、重试和失败隔离。没有匹配订阅者时仍可保留事件日志用于观测或后续接入，但不生成投递任务、不得因此回滚业务。
- 订阅关系在应用启动时冻结；后来新增订阅者不自动补消费历史事件。需要回放历史必须使用后续章节的受控运维能力显式生成或重放投递，不能靠全表扫描偷偷补消费。

中继只扫描 outbox_delivery，不扫描业务表，也不依赖 Spring 事务事件监听器。中继必须遵循以下不变量：

- 短事务领取：以条件更新、行锁或租约在短数据库事务内领取 PENDING 或到期 RETRY_WAIT；置 PROCESSING、attempt_count 加一、写 lease_owner 与 lease_until 后立即提交，再在事务外调用订阅者。不得在整个业务处理期间持有领取行锁或数据库事务。MySQL 8.4 可使用 SKIP LOCKED 等机制提升并发领取效率，但不得以数据库方言破坏存储端口语义。
- 过期回收与 fencing：PROCESSING 且租约已过期的任务允许其他实例重新领取；原 owner 的迟到成功或失败回写必须因 owner 令牌或状态不匹配而无效。租约过期可能带来重复投递，由消费幂等保证业务效果不重复；不能通过无限延长租约或假死任务不出队来规避。
- 同聚合顺序：对同一 consumer_name 与 aggregate_id，只允许领取最早未完成事件；前序处于 PENDING、PROCESSING、RETRY_WAIT、DEAD 时后续必须等待，前序为 COMPLETED 或经授权 SKIPPED 后才可继续。不同聚合以及不同消费者可并行，不以全局单线程换取顺序。
- 处理与终结：每个 worker 每次只分发已领取的任务，处理器返回后以带 owner 校验和版本条件的独立短更新写 COMPLETED；失败按第 9.6 节写 RETRY_WAIT 或 DEAD，不能把任务永久停留在 PROCESSING。状态回写失败时任务将在租约到期后重投，消费幂等必须兜底。
- 失败隔离：某个消费者的异常不回滚生产者的已提交业务、不使同事件的其他消费者失败，也不阻塞其他聚合；只让同一消费者同一聚合的后续任务保持顺序等待。

严禁使用 JVM 内存队列、进程内调度表或业务提交后直接调用订阅者作为 Outbox 的替代；这些做法在重启、多实例或异常时会丢事件、乱序或重复。本期不把外部 MQ 客户端纳入中继实现，Outbox 与投递状态机必须先在本模块内闭环。

### 9.6 本地订阅、幂等消费与失败治理

事件模块提供本地订阅 SPI 与消费者注册表，业务模块以 Spring Bean 声明订阅者。最小订阅契约应声明稳定的 consumerName、精确匹配的 eventType 与主版本、载荷类型以及 onEvent(EventEnvelope<T>) 处理器；容器启动时完成注册与重名检查，consumerName 在同一部署内必须唯一且不能随实例编号、线程或类名重构变化。订阅者只接收所声明的事件类型与主版本，未知主版本不得自动降级为旧版本处理。

处理器正常返回表示消费成功，抛出异常表示失败；处理器不得捕获异常后吞掉并返回成功。订阅者必须对至少一次投递设计为幂等，并能处理同一事件被并发重投；不得依赖“绝对不会重复”的假设，也不得在处理器中执行无限等待、人工确认、长时间休眠或不可控外部网络调用。

本地数据库消费使用消费端模块自己的事务和 event_inbox 记录：

- 幂等记录表 event_inbox 至少包含 (consumer_name, event_id) 联合主键、processed_at 时间及必要的消费者审计字段；它建在消费者模块的数据源中，字段与约束由该模块迁移统一管理，事件模块不另建跨库幂等总表。
- 分发订阅者时，在消费者模块的同一本地业务事务中先尝试插入 (consumer_name, event_id)，再执行业务处理器。插入成功才允许业务写；业务写和该记录一起提交。唯一键冲突表示该消费已成功，必须按成功返回并跳过业务处理，而不是再次执行。
- 若处理器抛异常，业务写和 event_inbox 记录必须一起回滚，使任务可按策略重试；不能先单独提交幂等记录再执行业务，否则失败后会被错误跳过。处理器成功但中继回写 COMPLETED 前崩溃时，重投被 event_inbox 主键拦截并确认成功，最终收敛为业务效果一次。

上述同事务保证只覆盖消费者本地数据库事务内的业务写。发送邮件、调用第三方 HTTP、写缓存、发送 MQ 等外部副作用不受本地事务保护：必须使用 eventId 或业务幂等键实现外部幂等，或先写本地事件/任务在提交后由适配器投递；不得宣称全链路恰好一次。

失败按可重试与永久失败分类，所有状态以数据库为准：

- 契约错误、无法反序列化、必填或版本不合法、缺少对应订阅者、明确的业务永久拒绝等应归类为永久失败，直接进入 DEAD 并保留受控原因；其余运行时异常、租约冲突、数据库或临时资源不可用默认可重试，受 max-attempts 限制。编程错误不得无限重试掩盖，达到上限同样进入 DEAD。
- 可重试失败的 next_attempt_at 由持久化策略计算：从 initial-backoff 起按 multiplier 指数增长，加入有界随机抖动并截断至 max-backoff；使用数据库时间或统一 UTC 时钟，不能让各实例各自随机立即重试。等待中的任务不得被其他实例提前领取。
- 领取时 attempt_count 已递增；失败时若 attempt_count 已达到 max-attempts 则进入 DEAD，否则写 RETRY_WAIT 与 next_attempt_at 并释放租约。消费者缺失或装配不匹配不得被当作成功或静默丢弃，应记录明确错误并按策略处置直到 DEAD。
- DEAD 是持久化失败终态，不另建只存在于内存的补偿队列；其 event_id、consumer_name、attempt_count、最近受控错误必须可查询。DEAD 任务仍使同一消费者同一聚合的后续任务等待，防止跳过失败事实继续执行产生业务偏差。

事件模块提供仅受权运维调用的重放/跳过操作：可重试或永久失败的 DEAD 任务在修复后可由授权入口置回 PENDING、清零 attempt_count、重置租约并将 next_attempt_at 设为当前时刻，保留原事件与消费幂等记录；确认不再需要处理时可由更高权限显式记录原因后置为 SKIPPED。重放与跳过必须校验调用者权限、记录操作审计且不能绕过状态机；禁止提供默认公开 HTTP 端点或仅靠改库把 DEAD 改成 COMPLETED。

### 9.7 上下文传播与多租户隔离

事件跨越事务提交、线程、时间或服务边界后，原始请求的线程上下文已经失效。框架只传播可验证的任务元数据（适用范围、租户、Locale、traceId），在消费执行时显式重建必要的系统上下文；不传播生产者的登录用户、客户端令牌、权限集合或安全会话。

上下文与隔离必须满足以下约束：

- 受信元数据：发布时 scope、tenantId、locale、traceId 由当前可信上下文写入信封，不从事件业务载荷自报。TENANT 必须有正整数 tenantId，缺失、非正或与安全绑定不一致时拒绝发布；GLOBAL 的 tenantId 必须为空。消费仅以持久化信封为起点，不得读取消费者请求头、MDC、线程名或参数补造租户。
- 消费系统身份：本地订阅按系统任务语义执行，不继承生产者的用户或客户端权限。消费需要访问受租户保护数据时，应用必须显式装配 framework-security 适配器，使用 SystemIdentityManager 在消费者当前线程打开系统主体及事件租户的 IdentityScope（openForTenant）；只绑定事件所属租户，不自动获得其他租户。GLOBAL 扫描必须显式使用 openGlobal 且已配置全部租户许可。系统主体缺失、租户不允许、scope 与 tenantId 不匹配或绑定失败时拒绝执行，不得匿名访问或改用生产者身份。
- Locale 与 traceId：locale 经 framework-i18n 的规范化与受支持集合校验后按默认/回退规则绑定，不能直接使用原始字符串或修改 JVM 全局 default locale；traceId 仅用于日志、指标和追踪关联，缺失或非法不伪造，也不得作为安全主体依据。
- 作用域恢复：每个订阅者以 try-with-resources、模板回调或等价结构打开上下文，在 finally 中恢复进入前的完整身份、租户、Locale 与 MDC；正常返回、异常退出、嵌套调用和线程复用均不得残留。打开失败不得执行处理器，作用域对象不得跨线程传递或在错误线程关闭。
- 禁止自动传播：不得使用 InheritableThreadLocal、通用 ContextPropagator 或静态线程本地变量把安全身份复制给业务线程池、CompletableFuture、事件消费者线程或定时任务。处理器内部若自建异步线程，必须重新显式绑定任务需要的系统主体和租户，并独立清理。

中继工作线程处理不同租户、不同聚合前必须清理上一个任务的全部 ThreadLocal；并发请求线程之间上下文互不可见。安全适配器和 i18n 适配器仅通过可选依赖按类条件接入，缺失时事件核心不得自行创建伪造的主体、Locale 或绕过数据层租户隔离。

### 9.8 多数据源与模块接入边界

事件核心不自行创建数据源，也不以 Spring Boot 默认主数据源作为兜底。每个启用可靠事件的业务模块使用 framework-data 提供的 ModuleDataAccess（模块 ID、逻辑 DataSource、JdbcTemplate、DataSourceTransactionManager），Outbox 事件、投递任务和 Inbox 都在其所属模块的数据源内持久化，并遵守模块独立数据源与共享主数据源的逻辑隔离边界。

模块接入和事务边界如下：

- 生产者绑定：发布器必须显式绑定调用模块，写入该模块的 outbox_event 与 outbox_delivery；事件模块不得按线程名、表名或请求参数猜模块，也不得把多个模块的事件混写入默认连接。中继按业务模块使用其 ModuleDataAccess 和事务管理器扫描和更新该模块的投递任务。
- 迁移与启动：outbox_event、outbox_delivery、event_inbox 的 DDL 必须作为版本化、可审计的 SQL 脚本，由启用事件的业务模块通过既有 FlywayMigrationRegistrar 与模块迁移位置执行；事件模块不在运行时自动建表或改表。配置启用持久化事件但缺少所需脚本或表版本不匹配时，启动校验失败并给出模块与迁移信息，不能到首次发布才暴露或静默退回主数据源。
- 本地事务：Outbox 与生产者业务写共用生产者模块事务管理器；Inbox 与消费者业务写共用消费者模块事务管理器；中继领取与状态回写使用自己的短事务并与处理器事务分离。禁止 REQUIRES_NEW 把 Outbox 行独立于业务提交，禁止用跨模块数据库长事务包住业务和外部调用，禁止以 XA/Seata 等分布式事务作为默认方案。
- 跨模块最终一致：订阅者可位于另一业务模块，使用消费者模块数据源处理事件并提交业务与 event_inbox；中继随后回写生产者侧投递状态。消费失败回滚消费者业务但不会回滚生产者已提交业务，两模块通过重试与幂等最终收敛，不宣称强一致。
- 扩展与边界：后续 RabbitMQ、RocketMQ 适配器只能复用 outbox_event 与投递状态作为传输目标扩展，不得绕开事务性发布直接发 MQ；本期不实现外部 MQ 客户端、Debezium CDC 或 Kafka，不把同步命令/查询改为事件。未引入 framework-data 的自定义存储适配也必须保持同库原子写入、隔离领取、租约 fencing 与幂等语义，不能降低可靠性基线。

### 9.9 可观测性、清理与运行约束

可靠事件必须具备可观测状态、安全的日志指标和受控清理策略；日志、指标、异常和健康详情不得泄露完整载荷、令牌、密钥或数据库凭据。

- 结构化日志：发布、中继、消费和清理日志至少包含发生时间、eventId、eventType、version、aggregateId、producerModule、consumerName、attempt、结果、耗时与 traceId；只记录受控摘要，不打印完整 payload、连接串、SQL 参数、令牌或带敏感数据的原始异常堆栈。
- 指标：按模块和消费者维度暴露待处理数（PENDING、RETRY_WAIT）、PROCESSING 数、最老待处理年龄、发布/投递成功失败数、重试按失败类别数、DEAD 与 SKIPPED 数、租约过期回收数、重复消费跳过数、清理删除数和配置/发布拒绝数。eventId、aggregateId、tenantId 等高基数字段不作指标标签，只在受控日志中按脱敏要求记录。
- 健康与告警：健康信息至少显示中继启用状态、最近成功轮询时间、最老待处理年龄、DEAD 数量和存储/领取错误；长期无进展、待处理持续增长、租约反复过期或 DEAD 超阈值必须可告警。健康检查不得每次请求全表扫描或触发业务处理，必要时应采样或缓存。
- 清理不变量：只删除 COMPLETED 或 SKIPPED 且超过 terminal-retention 的事件及其投递；没有任何投递记录的事件在超过 terminal-retention 后可单独清理；存在任一 PENDING、PROCESSING、RETRY_WAIT、DEAD 投递的事件一律不得删除。event_inbox 超过 inbox-retention 才分批删除，且保留期不得短于完成态事件可能重投的窗口；清理遇到并发领取或状态更新必须使用行锁、条件更新或安全批次，不能删除新状态或破坏租约 fencing。
- 运行控制：中继支持多实例并行，使用数据库租约和唯一约束而不是 JVM 锁保证安全；实例崩溃后由租约到期接管。中继不承诺严格实时，投递延迟由轮询、批次和负载决定；优雅停机停止新领取、等待有界在途任务或让其租约到期回收，不得丢任务或留下活动线程和连接。
- 失败关闭：Outbox/Inbox 存储不可用、租约更新失败或无法确认事务提交时必须失败关闭，发布回滚、消费保持可重试或 DEAD；不得自动降级为同步直发、内存队列、跳过事件或默认成功。

### 9.10 当前实现状态与实施顺序

截至本设计更新时，framework-event 已实现事件信封与事务性发布契约、Outbox/Inbox 持久化、本地订阅投递、基于租约的中继、重试/死信与恢复清理，以及上下文适配、配置校验和运行观测，并配有 H2 自动化测试。真实 MySQL 8.4 下的事务、多实例并发领取、租约回收与清理验收尚未执行；RabbitMQ/RocketMQ 适配、Debezium/Kafka CDC 与分布式事务仍不属于本期交付。9.1 至 9.11 是统一设计与验收基线，未取得真实环境证据的能力不得宣称已完成生产验收。

实施必须按以下顺序推进，前一步的可验证契约为后一步输入，不得先以内存队列或直接发 MQ 作为临时方案上线：

1. 契约与命名冻结：扩展 EventEnvelope，补齐 scope、tenantId、locale 及类型/版本/范围校验；登记事件类型和载荷 DTO，明确兼容与主版本规则、序列化配置和大小限制；同步安全、i18n 和生产消费方的共享契约变更。
2. 存储模型与迁移：设计并落地 outbox_event、outbox_delivery、event_inbox 的 DDL、主键、唯一约束和查询索引；对接各启用模块的 Migration 位置与 FlywayMigrationRegistrar，在真实 MySQL 8.4 验证 UTC 时间、JSON、行锁、租约和清理语句。
3. 配置与事务性发布：实现 SnailEventProperties、按模块限定的事件发布器、启动校验和条件自动装配；发布时完成契约校验、冻结序列化、同事务写 Outbox 与匹配投递任务，失败回滚业务。
4. 中继与租约状态机：实现多实例领取、同聚合保序、租约过期回收、owner fencing、成功/失败终结、优雅关停和恢复；不得持有跨处理器的事务或内存锁，真实数据库并发验证不重复并发领取。
5. 订阅与幂等消费：实现订阅注册、consumerName 校验、类型/版本路由、载荷反序列化、event_inbox 同事务幂等和处理器失败回滚；覆盖重复投递、提交后状态回写失败和缺失订阅者。
6. 失败治理与重放：实现失败分类、持久化退避、最大尝试、DEAD 与 SKIPPED、同聚合阻塞规则和受权重放/跳过审计；确保不热重试、不丢队列、不通过改库绕过状态机。
7. 上下文与多租户：以可选适配器接入 framework-security 的 SystemIdentityManager/IdentityScope 和 framework-i18n 的 Locale 处理；实现 TENANT 系统身份绑定、GLOBAL 显式许可、失败关闭及异常/线程复用后的完整恢复，不继承用户权限。
8. 观测、清理与交付验证：实现结构化日志、指标、健康、分批安全清理、受控线程池和存储不可用失败关闭；补充接口使用说明，并按第 9.11 节执行真实 MySQL、多实例、模块隔离与安全/i18n 集成验收。

### 9.11 验收标准

以下为 framework-event 本次统一建设完成后的整体验收基线。当前代码与 H2 自动化测试已覆盖主要契约、状态机与观测路径；真实 MySQL 8.4 的事务、多实例、租约和清理验证尚未执行，仍为待验基线，单元测试、全部 Mock 或 H2 替代不能作为已通过真实环境验收的依据。

- 契约、配置与装配：EventEnvelope 扩展后的所有必填、类型、UUID、事件类型命名、version 与尾部主版本一致、scope 与 tenantId 组合、traceId/locale 规范化、载荷大小和可序列化校验均生效；非法事件被拒绝且不落库。属性缺失用默认值，非法 Duration/倍率/范围/保留期组合阻止启动，错误含属性路径但不泄露载荷和凭据；未引入事件模块或关闭 enabled 的应用不加载/不执行事件自动装配，无 data/security/i18n 时核心按条件运行。
- 发布原子性：业务成功提交后事件及匹配投递必可见；业务回滚、只读/无事务、序列化失败、载荷超限或 Outbox 写入失败时业务和事件一并回滚；同一事务多条事件不丢失，重复 eventId 不覆盖；重试不重新生成 eventId/occurredAt，发布后修改业务聚合不改变已冻结载荷。
- Outbox 与中继多实例：真实 MySQL 8.4 下多实例、多 worker 并发领取符合租约规则，无过期租约时同一任务不会同时被多个 worker 有效处理；领取行锁不跨处理器，过期回收、owner fencing、崩溃重启和优雅停机均不丢任务；同一 consumer 与 aggregate 严格按发布时间顺序完成，不同聚合或消费者可并行，一个消费者失败不影响其他消费者和生产者已提交业务。
- 订阅与幂等：处理器业务写与 event_inbox 记录同事务成功或回滚；重复投递、提交后中继回写失败、租约回收和并发重投时本地业务效果只生效一次；eventId/consumerName 主键与受控状态流转能拒绝脏写；缺失订阅者、非法载荷、未知版本不默认为成功；外部副作用采用显式幂等键或本地可靠任务，不宣称全链路恰好一次。
- 失败治理与重放：可重试异常按持久化 next_attempt_at 指数退避加有界抖动并受上限约束，不立即热重试；达到 max-attempts 或永久失败进入 DEAD 不再自动重试；DEAD 对同聚合后续任务的阻塞成立，合法重放或受权 SKIPPED 后可继续；重放/跳过有权限校验与审计，重复重放和非法状态转换被拒绝，不存在内存死信队列或绕过状态机的数据库改值。
- 上下文与多租户：TENANT 事件在安全适配器下以系统主体绑定事件租户执行，GLOBAL 不自动获得租户数据访问权；系统主体缺失、租户不允许或 scope/tenantId 非法时失败关闭；Locale 按规范化、受支持集合与回退规则绑定，traceId 仅用于观测。正常、异常、嵌套、线程复用、并发与定时异步任务后身份、租户、Locale 和 MDC 均恢复无残留；不继承生产者用户/客户端权限，不跨线程自动传播安全上下文。
- 多数据源与模块边界：生产者 Outbox 与其业务写使用同一模块 ModuleDataAccess 和事务，消费者 Inbox 与其业务写使用消费者模块事务；没有默认主数据源兜底，模块可在独立数据源或共享主数据源下运行；没有跨模块长事务或默认 XA。Flyway 由启用模块按迁移位置执行，缺脚本/版本不匹配能快速失败，运行时不自动 DDL；跨模块消费在失败重试后最终收敛。
- 观测、清理与运行：指标和结构化日志覆盖待处理、最老年龄、成功失败、重试分类、DEAD、重复跳过、租约回收与清理，且不输出完整载荷/令牌/密钥；清理仅删除已完成或跳过且超过保留期的事件及其投递，或无投递记录且超过保留期的事件，存在未完成任务不删，Inbox 保留期满足最小窗口；清理与领取并发安全、分批可控。线程池与队列有界，停机无活动线程/连接泄漏；存储不可用或租约/事务提交不确定时失败关闭，不自动退化内存直发或默认成功。
- 验证范围与后续边界：须有单元、自动装配条件、配置校验、真实 MySQL 迁移与多实例并发、租约回收、失败重放、数据源隔离及安全/i18n 可选适配的自动化或端到端测试，并记录可复现证据；RabbitMQ/RocketMQ 适配器、Debezium/Kafka CDC、分布式事务、跨服务全局有序和事件溯源不属于本期必交，但实现不得封死扩展点，也不得宣称这些能力已实现。

## 10 snail-platform-framework-cache 详细设计

### 10.1 模块定位与作用

framework-cache 是规划中的共享缓存基础设施模块，统一进程内缓存与外部缓存提供者的访问方式，沉淀缓存作用域、key、TTL、容量、空值、并发回源、事务提交后失效及观测等通用规则。它不实现任何业务缓存策略，不替代业务模块决定缓存哪些数据、缓存多久以及能否容忍短时陈旧。

本章采用“本地为默认、Redis 为可选”的建设方向：进程内实现基于 Caffeine，Redis 实现通过可选的 Redisson 适配接入；两者均只负责数据缓存，不是 Redis 客户端替代品，也不承担分布式锁、分布式信号量、消息发布订阅、限流或会话管理。业务与框架模块只在确有缓存需求时显式依赖，不因总框架存在而自动引入。

缓存是性能与资源优化手段，不改变业务事实来源。数据库或其他权威存储仍承担持久化与最终一致性责任；本章不承诺缓存与权威存储强一致，也不默认开启二级缓存、ORM 查询缓存或授权数据缓存。需要在同一实例内消除重复回源的规则见 10.4 与 10.6，跨实例强一致场景应直接访问权威存储或由业务另行论证。

### 10.2 依赖与包结构

本模块为 V2.8 新增的规划模块，当前尚未创建 Maven 子模块，以下依赖与包结构为目标设计，不代表已有实现或已进入构建。

| 项目 | 内容 |
| --- | --- |
| 依赖 | 编译期依赖 framework-core、Spring Boot Autoconfigure 与 SLF4J；本地实现使用 Caffeine；Redis 适配仅按需使用 Redisson。Caffeine、Redisson 的版本须在正式落地前由 snail-platform-bom 统一管理，业务模块不得直接依赖框架内部实现类型。 |
| 包结构 | 基础包为 com.snail.platform.framework.cache。cache 放公开缓存抽象、key、作用域与策略；cache.local 放 Caffeine 实现；cache.redis 放 Redisson 条件适配；config 与 autoconfigure 放属性绑定、条件装配及自动配置。具体实现类不出现在公共契约的签名中。 |
| 对外形态 | 仅公开 SnailCacheManager、SnailCache、CacheSpec、CacheScope、CacheKey 与失败策略等少量稳定类型，以及 enabled、provider、key 前缀、默认 TTL、容量和观测相关配置；不提供 Starter 制品，不注册独立模块元数据，不拥有业务 Schema 或 Flyway 迁移。 |
| 职责边界 | 不自动缓存业务方法返回值，不接管 MyBatis-Plus 二级缓存、Spring Security 认证结果或事件 Outbox；不扫描 keyspace、不执行 KEYS/FLUSHDB/FLUSHALL，不暴露 Redisson 原生对象。framework-core 与既有九个模块不反向依赖本模块。 |

### 10.3 配置属性与条件装配

本模块拟统一使用 snail.cache 前缀，配置属性由 Spring Boot 配置属性机制绑定并在启动阶段校验。以下为设计基线默认值；正式实现时应使绑定模型、错误定位与 README 示例保持一致。

| 属性 | 默认值 | 约束与含义 |
| --- | --- | --- |
| enabled | true | 总开关。为 false 时不注册 SnailCacheManager 及相关基础设施，不探测 Redis。需要软依赖的调用方使用 ObjectProvider，不把未注入伪装成可用缓存。 |
| provider | local | enabled=true 时取 local 或 redis；仅 local 不加载 Redis 实现类。未知值、空值或缺少对应实现依赖均视为配置错误并启动失败。 |
| key-prefix | snail:cache | 全局 key 前缀，非空且只允许小写字母、数字及 :、-、_；不得含空白或通配符。最终 key 还必须包含模块、缓存名与租户隔离段，见 10.4。 |
| default-ttl | 30m | 未在 CacheSpec 单独指定时的默认 TTL，必须为正时长。禁止通过默认值创建永不过期缓存；特殊长期缓存须显式评审并在 CacheSpec 中声明。 |
| maximum-size | 10000 | 进程内单个缓存最多的条目数，正整数；也可由 CacheSpec 覆盖。Redis 的淘汰策略由 Redis 运维配置决定，框架不修改服务端全局内存策略。 |
| statistics | false | 是否开启框架自身统计开关；命中、回源、失败等基础指标由可选观测适配提供，不因统计开关关闭而丢失基础质量信号。 |

自动装配须使用条件装配并允许用户覆盖：enabled=false 不创建任何缓存 Bean；provider=local 时仅加载本地实现；provider=redis 时要求应用已显式引入 Redisson 并存在 RedissonClient Bean，缺少类或 Bean 必须给出明确诊断并启动失败，不得静默退化为本地缓存。

Redis 的地址、认证、TLS、超时与连接池只由官方 Redisson 配置或其 Starter 提供，snail.cache.* 不复制连接参数，也不提供第二套连接工厂。属性不合法、缓存名为空或期望的提供者不可用时遵循快速失败原则，不允许带病运行。

### 10.4 核心抽象与调用契约

对外 API 以可替换、可测试和防止实现泄漏为设计目标，拟包含以下核心类型；名称在编码阶段可做兼容性评审，但职责与隔离语义不得削弱。

| 类型 | 职责 | 关键约定 |
| --- | --- | --- |
| SnailCacheManager | 按模块与 CacheSpec 取得或创建 SnailCache，并管理生命周期。 | 相同模块、缓存名和版本复用同一实例；模块标识必填并规范化；缓存对象及相关资源随 ApplicationContext 关闭释放。 |
| SnailCache | 提供类型化的读取、写入、失效及回源入口，是业务使用缓存的主契约。 | 不暴露 Caffeine、Redisson 或 Spring Cache 类型；读取命中与未命中可区分；回源异常原样传播，不写入失败结果。 |
| CacheScope | 声明缓存归属：模块、命名空间及可选的租户上下文。 | 模块与命名空间共同限定所有权；声明需要租户隔离的缓存缺少租户上下文时拒绝访问，不得落到共享租户桶。 |
| CacheSpec | 声明缓存名、版本、TTL、最大条目、是否允许空值、失效抖动与失败策略。 | 创建后不可变；名称与版本非空；TTL 必须为正；安全敏感数据不得声明为普通可降级缓存。 |
| CacheKey | 由规范化字符串分段构造的完整逻辑 key。 | 各段非空且不含控制字符；由框架统一拼接全局前缀、模块、租户、缓存名与版本，不允许调用方传完整 Redis key 绕过隔离。 |
| CacheFailurePolicy | 声明缓存读、写或失效不可用时的处理策略。 | 至少提供 BEST_EFFORT 与 STRICT；默认 BEST_EFFORT 只适用于可回源的普通性能缓存，STRICT 用于不能绕过缓存的场景。 |

默认使用 Cache-Aside 语义：读取先查缓存，未命中或按策略绕过时调用回源函数，成功后按 TTL 写入；写入方完成权威存储变更后再显式失效，或通过 10.6 的事务提交后回调失效。提供 getOrLoad 便利入口时仍必须遵守相同语义。

- 并发回源：同一进程内对同一完整 key 的并发未命中合并为一次回源，其他等待者共享成功结果；这是进程内 single-flight，不宣称跨实例互斥。等待有界，回源超时或失败时等待者收到同一失败，不重复击穿数据库。
- 空值：默认不缓存 null；CacheSpec 显式 allowNullValues=true 时使用独立哨兵与较短空值 TTL 区分“已缓存空结果”和“不存在”。未找到与缓存故障不得混用同一哨兵或伪造业务默认值。
- TTL 与抖动：每个值必须有正 TTL；允许按 CacheSpec 在写入时加入有上限的随机抖动以降低同时过期，抖动不得超过该 TTL 的 10%，且不改变键的租户隔离和失效语义。
- 可变对象：本地缓存不得让调用方通过共享可变对象意外污染缓存；约定存放不可变值，或在边界进行防御性复制。Redisson 路径走受控序列化，不依赖 JVM 原生 Java 反序列化。
- 清理：只允许按完整 scoped key 失效，或由管理入口清理声明归属的单个模块/缓存命名空间。禁止 keys、正则扫描全库与跨租户清理；清理失败不能伪装成功。

### 10.5 本地缓存与 Redis 适配规则

- 本地实现：使用 Caffeine 按 SnailCache 实例隔离条目计数与淘汰，不建立进程级静态 Map。maximum-size、TTL 与统计策略在构建时固化；缓存实例与模块生命周期一致，不向其他模块私有的命名空间写入。
- Redis 实现：仅通过注入的 RedissonClient 执行读写失效，键由 10.4 的完整前缀规则编码；读、写、删除均须设置明确超时边界。批量操作必须有上限，不提供无界 mget/大 key 扫描入口。
- 编码与兼容：Redis 值采用显式版本化编码，默认选择受限的 JSON 或框架定义的二进制结构；只允许白名单类型与字段，升级需向后兼容或提升缓存版本。禁止默认 JDK 序列化、任意类名反序列化与超大值写入。
- 序列与版本：CacheSpec.version 参与完整 key 构造，可用于灰度期间切换数据结构与安全轮换；版本变化视为新命名空间，旧数据依靠 TTL 自然淘汰，框架不执行全量 keyspace 清理。
- 多实例边界：Redis 提供共享读取与精确失效，但本地缓存条目不会因其他节点失效而自动同步；本地缓存只允许接受有界短时陈旧的数据，TTL 应受到约束。要求强一致的数据不得使用本地缓存，也不得宣称提交后立即全集群一致。
- 敏感数据：不得默认缓存密码、密钥、令牌、完整证件号或支付凭据；业务确需缓存敏感数据时自行完成加密、脱敏、访问控制与审计，框架不把 Redis 视为可信明文存储。

### 10.6 事务一致性、失效与故障降级

事务一致性遵循“先提交权威存储，再失效缓存”。框架提供事务同步回调：存在有效本地事务时在 afterCommit 阶段失效；事务回滚时不失效、不写入派生结果。没有活动事务时不得凭空创建事务，由调用方在写入成功后显式失效。

afterCommit 阶段事务已经提交，失效失败不能反向回滚业务事务，也不得向上抛出使调用方误判提交失败；应记录不含值的结构化日志与失败指标，并可按有界重试或后续人工补偿。写缓存与写数据库不纳入同一本地事务，框架不提供跨系统分布式事务。

- BEST_EFFORT：普通性能缓存的读路径在提供者不可用时按未命中回源，写或失效不可用时只记失败并保持业务已提交结果；回源本身失败必须原样抛出，不得回退过期值或返回空值。
- STRICT：调用方明确声明缓存能力不可降级时，缓存不可用、超时或编码失败应抛出可识别的框架异常并停止本次操作；不得静默绕过。认证、授权、权限等安全决策不得采用 BEST_EFFORT 或默认 fail-open。
- 失败隔离：单个 key 或单个缓存故障不得拖垮整个管理器。禁止缓存的数据或转换失败不得缓存失败值；加载器抛异常时不能写入空哨兵，熔断与重试由调用方策略控制，框架只保证失败可观测、资源有界。
- 并发与一致性风险：回源期间的并发更新可能造成回填旧值；本地 L1 与 Redis L2 组合仅在未来明确设计时提供，首期不同时开启两级缓存。业务对关键读敏感时应使用版本比较、提交后延迟二次失效或直接读权威存储。

### 10.7 度量、健康与职责边界

- 度量：在 Micrometer 类型可用时提供低基数指标，至少覆盖命中、未命中、回源成功/失败/合并等待、写入、失效、失败、本地条目数与容量淘汰。标签仅使用 provider、cacheName、result 等有限集合，禁止以租户、用户、业务 key 或缓存值作为标签。
- 健康：仅在 Actuator 与实现提供者可用时贡献独立健康项；Redis 探活使用有界超时的只读命令，报告状态不包含连接凭据、完整 key 或值。健康项属于运行观测，不代替 10.6 的运行时失败策略与启动校验。
- 日志：日志只记录模块、缓存名、提供者、操作、耗时与异常类别；不得输出缓存值、完整 key、租户标识明文或序列化载荷。常规命中不打 INFO 日志，避免日志反压放大故障。
- 职责边界：本模块是缓存抽象与治理层，不做 Redis 官方客户端、分布式锁、发布订阅消息、限流、会话复制、搜索引擎或业务数据访问层；这些能力需要时由应用选择官方组件独立建设，不纳入 framework-cache。

### 10.8 当前实现状态与实施顺序

截至 V2.8 更新，framework-cache 仅处于规划与详细设计阶段：尚未创建 Maven 子模块，尚未编写任何 Java 源码、自动装配或迁移脚本，尚未加入 framework 父 POM、snail-platform-bom 依赖管理或任何应用依赖，也没有可执行测试与验收证据。下文顺序为目标实施路线，不是当前进度。

实施按以下顺序推进，每阶段先完成契约与可复现自动化验证，再进入下一阶段：

1. 契约与本地实现：冻结 SnailCacheManager、SnailCache、CacheSpec、CacheScope、CacheKey 与异常模型；实现属性绑定、enabled/provider 条件装配和基于 Caffeine 的本地缓存；覆盖 TTL、容量、空值与基础并发行为。
2. 作用域与并发：实现模块/命名空间/租户 key 隔离、租户上下文缺失拒绝、single-flight 回源与失败不缓存；补充多租户、多缓存并发与可变值防护测试。
3. 事务后失效：接入事务同步并在 afterCommit 失效、回滚不变更；覆盖无事务显式失效、失效失败不回滚已提交事务与有界处理，完成失败策略测试。
4. Redis 适配：引入经评审并由 BOM 锁定的 Redisson 版本，实现 provider=redis 的条件装配、缺客户端快速失败、受控编码与超时保护；禁止 Redis 不可用时静默回退本地。
5. 观测与文档：补齐低基数指标、健康项、脱敏日志和白名单配置诊断；编写使用说明，明确进程内一致性、本地陈旧窗口、业务不得缓存敏感数据和不执行全局清库。
6. 验收回写：以独立 Docker 测试组运行真实 Redis 的连接、读写、TTL、失效、超时与故障降级验证，本地 Caffeine 单测与真实 Redis 证据分别记录；全部通过后回写实现状态、构建与模块文档。

### 10.9 验收标准

以下为规划模块正式落地后的验收基线，当前均未实现、未执行，不得将本章设计目标当作已经具备的缓存能力。

- 依赖与装配：仅依赖 framework-core 与框架允许的自动装配基础，未启用时不加载 Redis/Caffeine 实现或探测连接；provider=redis 缺少依赖或 RedissonClient 时启动失败且诊断可定位；framework-core 与既有模块不反向依赖本模块。
- 隔离与 key：不同模块、租户、缓存名或版本的 key 不可互读互删；需要租户隔离却缺少上下文时拒绝访问；不接受调用方直接传入完整 Redis key 绕过约束；不存在 keys/FLUSHALL 等全库操作。
- 并发与空值：同一 key 的并发未命中只触发一次回源，失败向等待者一致传播且不缓存；回源成功按 TTL 写入，空结果仅在显式允许时以独立哨兵和较短 TTL 缓存；加载器异常不被伪装为命中或空值。
- 容量与时间：TTL 必须为正，抖动不超过声明上限；本地最大条目生效并有淘汰，不出现无界增长；时钟相关测试使用可控时钟，不依赖真实 sleep 的长测试。Redis 淘汰策略不被框架擅自修改。
- 一致性：存在事务时只在 afterCommit 失效，回滚不失效；失效失败不把已提交业务误报为提交失败，同时有日志与指标；BEST_EFFORT 与 STRICT 行为可分别验证，安全敏感场景无 fail-open。
- 真实 Redis 与观测：具备 Docker 的独立测试组验证连接、读、写、TTL、失效、超时、Redis 不可用及恢复行为，不以 H2、嵌入式伪 Redis 或纯 Mock 代替真实 Redis 验收；指标标签低基数，日志、健康项与异常均不泄漏缓存值、密钥和完整 key。

## 11 snail-platform-framework-observability 详细设计

### 11.1 模块定位与作用

framework-observability 是 V2.8 拟新增的可观测性薄适配层，目标是在现有 framework-core 的 traceId/上下文基础设施以及官方日志、指标、追踪组件之间统一约定，减少各模块重复编写上下文桥接、低基数指标和脱敏逻辑。它不是新的日志框架、指标引擎、链路追踪 SDK、采集器、告警平台或 APM 产品。

模块必须坚持可选与无侵入：没有引入 Actuator、Micrometer、OpenTelemetry 或 Micrometer Tracing 时，不因本模块而强制下载或初始化这些组件；已有应用配置、MeterRegistry、Tracer 与日志 appender 不被覆盖。首期只提供约定、上下文桥接与条件适配，不内嵌代理、不实现导出协议，也不改变既有框架模块的默认运行行为。

引入前须先完成 11.7 的独立模块准入评估。若最小验证证明仅靠官方组件与现有 core/web/data/event 适配即可满足需要、独立模块只会形成薄壳，则记录评估结论并取消或合并拟新增模块，不为了模块数量而建立空制品；在评估通过前，本章均为规划目标。

### 11.2 依赖与包结构

本模块当前未创建 Maven 子模块，拟采用的依赖与包结构如下；是否最终形成独立制品以 11.7 的门禁结论为准。

| 项目 | 内容 |
| --- | --- |
| 依赖 | 基础依赖为 framework-core、Spring Boot Autoconfigure 与 SLF4J。Spring Boot Actuator、Micrometer Core、Micrometer Tracing 与 OpenTelemetry API 仅作为 optional 或编译期隔离的适配依赖，按 classpath 条件生效；不引入或强制 OpenTelemetry SDK、Collector、日志 appender 实现与任何商业 APM Agent。 |
| 包结构 | 基础包为 com.snail.platform.framework.observability，拟设 config（属性与开关）、trace（与 core TraceContext、官方 Span 的桥接）、logging（MDC 字段约定与脱敏辅助）、metrics（低基数指标与注册表辅助）、health（条件健康项）、autoconfigure（条件装配）。各子包实现细节不进入业务公共契约。 |
| 对外形态 | 对外仅暴露少量稳定约定，例如观测属性、MDC 字段常量、上下文辅助与脱敏入口；不暴露 Actuator、Micrometer 或 OpenTelemetry 的替代接口。若产生自动装配，使用标准 AutoConfiguration.imports 并全部条件化；不提供 Starter，不注册独立模块元数据，不拥有 Schema。 |
| 不承担 | 不复制日志、指标、追踪 SDK；不定义新的线程上下文容器；不提供 Collector、Prometheus、Jaeger、Loki、ELK 或告警规则；不记录业务审计日志，不改变日志级别、采样率、导出端点或凭据。 |

### 11.3 配置属性与条件装配

若评估通过并形成模块，拟统一使用 snail.observability 前缀。该前缀只控制框架薄层的开关与命名，不重新定义官方组件的 exporter、endpoint、采样或连接配置。

| 属性 | 默认值 | 约束与含义 |
| --- | --- | --- |
| enabled | true | 薄层总开关。为 false 时本模块不注册任何 Bean，不修改 MDC、指标或健康项；既有 core/web/data/event 的行为保持原样。 |
| service-name | (空) | 可选的逻辑服务名；为空时优先取 spring.application.name，仍为空则使用 application。用作低基数指标常量标签或日志字段，不拼接主机名、端口、实例 ID 等高基数信息。 |
| logging.mask-enabled | true | 结构化日志与异常辅助是否启用敏感字段脱敏。只提供辅助约定与可复用脱敏入口，不拦截第三方库日志或替换原 appender。 |
| metrics.enabled | true | 在 Micrometer 类型可用且有可用注册表时注册框架指标辅助；Micrometer 不存在时不加载相关适配类，不使启动失败。 |
| health.enabled | true | 在 Actuator 健康类型存在时允许贡献只读健康信息；无 Actuator 时忽略，不自行暴露 HTTP 端点。 |

条件装配遵守按类路径隔离的原则：Micrometer、Actuator、OpenTelemetry 等依赖的引用只出现在条件保护的配置或独立适配类中，缺失时不得触发 NoClassDefFoundError。对用户已有 MeterRegistry、Tracer、HealthContributor 等 Bean 采用补缺或观察方式，不覆盖用户自定义配置。

Tracing 与导出协议完全交由官方组件或其 Spring Boot Starter 配置；本模块不新增 snail.observability.exporter、采样率、endpoint、token 或密码字段，也不保存任何采集凭据。

### 11.4 traceId 与追踪上下文桥接

- 唯一来源：沿用 framework-core 的 TraceContext 与 framework-bootstrap 的 ContextPropagator。HTTP 观测使用 OpenTelemetry/Micrometer Tracing 时，有效 traceId 取当前官方 Span 的 traceId，并作为响应 X-Trace-Id 与日志字段的统一值；未被官方追踪接管时继续使用既有 TraceIdGenerator，不并行生成两个互不一致的“链路 ID”。
- 入站协议：继续由 framework-web 的 TraceFilter 管理 X-Trace-Id 的生成、格式校验与 MDC 清理；启用官方 Server 观测时由官方组件解析 W3C traceparent/tracestate，框架只负责把最终有效 traceId 暴露给 core TraceContext。请求中的不安全、超长或不合法值不得直接进入日志、响应或下游，是否信任上游头仍由既有 Web/网关边界策略决定。
- 线程与异步：跨线程传递统一复用启动装配的全局 ContextPropagator，并遵守 SnailLocaleContext 的不可变快照约定；不新增第二套 ThreadLocal，不使用 InheritableThreadLocal 传播请求状态。普通线程池、任务提交与事件发布通过现有上下文快照恢复并在结束时清理，虚拟线程下同样不能依赖线程继承。
- 出站与中间件：框架当前不提供服务间同步调用 SDK，出站 HTTP、数据库、消息客户端的自动埋点由对应的官方 Micrometer/OpenTelemetry 插桩或 Agent 能力负责，本模块不伪造覆盖声明；framework-event 的 Outbox 信封已包含 traceId，应沿用既有字段与上下文恢复，不在中继线程生成割裂的新 trace。
- 降级：未引入官方追踪组件时保留既有纯 traceId 能力；官方上下文不可用或已损坏时不得影响业务主流程，也不得为补全链路而增加阻塞式远程调用。traceId 是关联标识，不是身份认证凭据或访问权限依据。

### 11.5 日志字段、结构化输出与脱敏

- 字段约定：MDC 建议只使用有限稳定键，例如 traceId、spanId、module、tenantId（如经授权可记录）与业务阶段标识；没有对应上下文时省略而非填造。traceId 与响应头、Outbox 信封保持一致，上下文恢复与清理沿用既有 TraceFilter/ContextPropagator 生命周期。
- 输出方式：日志仅通过 SLF4J 写入，具体 appender、编码器与结构化 JSON 布局由应用或部署侧选择官方配置；本模块可提供兼容的示例片段，但不修改全局 Logback 配置、不动态增删 appender、不引入第二套日志实现。
- 脱敏：默认对常见的 password、passwd、secret、token、access_token、refresh_token、authorization、cookie、set-cookie 等键名与典型卡号、证件号模式做掩码或省略；业务可扩展禁止键集合。不得记录请求/响应完整 body、SQL 参数值、缓存值、密钥、私钥、会话标识与完整个人敏感信息。
- 异常：异常日志保留异常类型、必要栈与可关联的错误码，但不把原始 SQL、连接串、用户输入或凭据拼入消息；framework-web 错误响应继续遵循“不向客户端泄漏内部异常”。本模块提供辅助，不承诺拦截所有第三方日志输出。

### 11.6 指标、健康与归口规则

- 命名：复用 Micrometer 官方抽象；新增框架指标采用 snail.<domain>.<metric> 形式，已有 framework-data、framework-event 的指标名与语义保持稳定，新模块不得重命名或重复注册同义指标。业务指标由相应业务模块定义并对其标签基数负责。
- 低基数：标签值只能来自有限枚举，如 module、operation、result、provider；禁止把 traceId、spanId、租户、用户、订单号、原始 URI 或异常 message 作为标签。URL 指标使用路由模板；异常用类型或稳定错误码区分，不把可变文本打成标签。
- 核心指标：框架提供约定覆盖请求结果与耗时、上下文传播或恢复失败、异步清理失败、可用时的缓存/事件已有指标归口；HTTP 服务端通用指标与数据库连接池指标优先使用 Actuator、Micrometer 或 HikariCP 官方指标，不重复自研计时器或重复计数。
- 健康与信息：仅在 Actuator 可用时以条件健康贡献者暴露必要的只读状态，不自行新增端点；模块存在性与版本可通过官方 info/模块元数据查询，不把完整环境变量、配置值或依赖清单中的凭据写入健康或 info 响应。
- 导出与告警：指标注册表、Prometheus endpoint、OTLP exporter 与告警规则由应用和运维平台用官方组件负责；本模块只约定命名、标签与最小共同语义。导出失败不得阻塞业务或导致请求失败。

### 11.7 职责边界与独立模块准入门槛

本模块的职责仅限共享约定、上下文桥接与条件化薄适配。可观测性团队负责日志/指标/追踪后端、采集与告警，业务模块负责自身关键业务事件与领域指标，Spring Boot/官方组件负责自动配置与导出；framework-observability 不替代这些责任，也不应成为所有服务必须引入的重依赖。

- 先验证再立项：正式新增独立 Maven 子模块前，必须以最小验证确认（1）至少两个消费方存在重复桥接或条件适配代码，独立封装能减少真实重复；（2）不引入官方组件即可无侵入运行，引入 Actuator/Micrometer/OTel 时现有 Web/Data/Event 上下文能统一；（3）薄层 API 稳定、不会沦为对官方库的简单改名包装。
- 合并或取消条件：若验证表明仅需文档规范和少量工具函数，应放入既有合适模块或仅保留约定，不新增空 Maven 子模块；若独立模块无法给出清晰职责或会强迫引入第二套上下文/日志/指标实现，则应取消本章模块规划并回写详细设计与模块划分文档。
- 禁止事项：不自研或嵌入 Agent、Collector、exporter；不实现 APM 服务端、日志检索、采样决策引擎、告警通知、审计留痕、业务埋点平台；不收集请求或响应正文，不以可观测性名义跨租户汇总敏感业务数据。

### 11.8 当前实现状态与实施顺序

截至 V2.8 更新，framework-observability 是拟新增的规划模块：尚未创建 Maven 子模块，尚无任何源码、自动装配、配置元数据或测试，未加入父 POM、BOM 或模块元数据。是否形成独立制品尚未通过 11.7 门禁，其它模块现有日志、指标、追踪能力不因本章新增而发生改变。

若门禁通过，按以下顺序推进：

1. 准入与契约：梳理 core/web/data/event 的现有 traceId、MDC、ContextPropagator、指标与健康实现，记录重复与缺口；明确使用方、薄层核心 API 和不做什么，形成独立模块必要性结论。
2. 最小条件装配：仅依赖 core/autoconfigure/SLF4J 起飞，验证无 Actuator/Micrometer/OTel 时正常启动且不加载缺失类型；引入用户自定义 MeterRegistry/Tracer 时不覆盖。
3. 上下文统一：在现有 TraceFilter、ContextPropagator 和 Outbox traceId 之上做桥接，覆盖同步、异步线程池、Locale 快照与清理；验证官方追踪启用和未启用两种模式下的单一 traceId。
4. 日志与指标：实现 MDC 字段常量、脱敏辅助及低基数指标辅助；补充敏感键、异常、属性绑定、关闭开关和缺失可选依赖的自动化测试，不改变既有指标名。
5. 文档与回写：形成使用说明与官方配置示例，列明不覆盖的第三方日志与不提供的导出能力；评估结论若为不独立建模块，则取消相应构建规划；若通过则完成实现、测试和验收后回写状态。

### 11.9 验收标准

以下为拟新增可观测性模块通过准入并落地后的验收基线。当前尚未实现、未验证，不构成已具备的框架能力。

- 准入与依赖：完成 11.7 最小验证并记录独立制品必要性；未引入 Actuator、Micrometer、Micrometer Tracing、OpenTelemetry 时应用可正常启动，不出现缺失类异常，不自动添加或下载官方 SDK/Agent，不破坏既有模块测试与默认行为。
- 条件与可覆盖：enabled=false 时不产生任何 Bean 或副作用；用户自定义 MeterRegistry、Tracer、HealthContributor 与日志配置不被覆盖；缺少可选类型时相应能力禁用而不是启动失败，不注册额外 HTTP 端点。
- trace 一致性：启用/未启用官方追踪两种模式下，HTTP 响应 X-Trace-Id、日志 MDC、Outbox 信封与下游可获得的 traceId 规则一致；不出现两套互不关联的 ID，不接受非法入站值直接落日志或响应，异步结束无上下文泄漏。
- 日志与脱敏：MDC 字段在正常、异常、超时与线程复用场景均能恢复并清理；敏感键与典型敏感模式被掩码或省略，日志辅助不打印完整载荷、凭据、SQL 参数与缓存值；不干扰未接入本模块的第三方库日志。
- 指标与健康：在 SimpleMeterRegistry 等可控测试注册表下验证命名、类型、计数与耗时，标签只来自有限枚举且无租户、用户、traceId、原始 URI；不重复注册官方已有指标；健康与 info 输出不含敏感配置值，Actuator 缺失时无副作用。
- 职责与交付：文档清晰列出与 Spring Boot/官方组件的责任边界、依赖开关、用法、禁用方式、脱敏范围及不提供导出/告警/审计；单元、条件装配与上下文测试通过，若依赖外部导出后端则另在真实环境按官方组件验收，不把本模块测试等同于完整可观测平台验收。

## 12 snail-platform-framework-excel 详细设计

### 12.1 模块定位与作用

framework-excel 是规划中的通用 Excel 导入导出基础设施模块，面向后台服务与业务模块，提供流式 xlsx 写出、流式 xlsx 读取、列映射、类型转换、逐行错误收集与资源安全限制。它只解决“表格文件如何可靠地读写”，不包含任何业务校验规则、数据落库、审批流程或导出数据权限。

首期交付范围仅限 Office Open XML 工作簿（.xlsx），不扩展 .xls、.xlsb、.xlsm、CSV、PDF 或图片渲染；若后续确有需求须独立评审范围与安全风险。模块以流式处理为硬约束，不把整表加载为 Java 对象集合、不把大文件全量缓存在堆内存中，导入导出结果不直接绑定 Servlet 响应或上传对象。

本模块优先复用成熟引擎的流式能力而非自研 OOXML 解析器。引擎仅作为内部实现依赖隔离，公共 API 不暴露其类型；在 12.6 的选型门禁完成前不锁定最终坐标与版本，也不宣称任何候选已满足全部容量与安全基线。

### 12.2 依赖与包结构

本模块当前未创建 Maven 子模块或源码，拟采用如下依赖与包结构；最终 Excel 引擎以 12.6 的验证结论为准。

| 项目 | 内容 |
| --- | --- |
| 依赖 | 编译期只硬依赖 framework-core；framework-i18n 为 optional，用于表头、枚举显示值及错误消息本地化；不依赖 framework-web、framework-data、framework-security 或 framework-bootstrap。底层流式 Excel 引擎为必需的内部实现依赖，由 BOM 统一锁定唯一通过门禁的版本，不向业务透传其 API。 |
| 包结构 | 基础包 com.snail.platform.framework.excel，拟分 export（导出契约与流式实现）、importing（导入契约与 SAX/流式读取器，避免关键字 import）、convert（类型与格式转换）、template（表头映射与模板校验）、limits（行列、大小、压缩比、错误数与安全防护）、i18n（可选本地化适配）；引擎实现类不出现在公共方法签名。 |
| 对外入口 | 拟提供 ExcelExporter 与 ExcelImporter 门面及少量类型：ExportOptions、ImportOptions、RowError、ImportResult、ExcelColumn、CellConverter、PagedDataSource 等；调用方提供 OutputStream/InputStream、数据提供者与行处理回调，框架不依赖具体 Web 或持久化实现，也不保存上传文件或生成业务下载链接。 |
| 制品形态 | 纯库与少量工具类，不提供 Starter，不注册自动装配，不新增 snail.excel.* 必须配置项，不注册模块元数据、不拥有 Schema 与迁移；只有正式业务案例出现且经评审时才考虑独立 Web 下载适配，不把 Servlet/MultipartFile 引入基础工具层。 |

### 12.3 导出设计

- 流式写出：ExcelExporter 通过开放 OutputStream 或调用方提供的输出目标工作，按行写入并受控 flush，不在内存聚合完整工作簿字节数组；统一支持单文件多 Sheet（如首期纳入），但同一时刻只处理当前 Sheet 与当前行，不预先加载全部数据。
- 列与顺序：ExcelColumn 按声明顺序定义列标识、表头消息 key 或字面值、宽度、类型转换器与可选示例；表头可本地化，实际列顺序只由导出定义决定，业务 DTO 字段顺序、Map 遍历顺序或注解扫描顺序不得隐式决定列顺序。
- 数据来源：小数据可传有界集合，大数据必须通过 PagedDataSource 按页（如固定页大小或游标）供应；ExcelExporter 每次只请求并消费当前页，不保留全部行。分页查询、快照一致性、排序稳定与数据权限由导出业务负责，框架不自动开启跨页长事务或持有游标阻塞数据库。
- 值转换：只通过受控 CellConverter/声明类型处理值，金额使用 BigDecimal 且不经过 double 丢精度；日期时间按明确的 UTC 瞬时或业务时区格式化，禁止依赖 JVM 默认时区与区域；枚举显示名通过显式映射或 i18n，未匹配、为空与转换失败分别处理，不伪造默认值。
- 公式与安全：导出单元格一律写为文本、数值或规范日期类型，不执行、计算或重算公式；以 =、+、-、@、制表符、回车等开头的不可信字符串不得成为可执行公式，应作文本安全转义并记录策略。换行、控制字符、非法 XML 字符与超长单元格按规则禁止或清洗，不使用 CSV 式拼字符串生成 xlsx。
- 生命周期与失败：写出前校验 options、列定义和必要转换器；IO 异常、数据库页读取失败、输出流中断或调用方取消时必须尽快终止、关闭受控资源并向调用方报告真实失败，不得返回看似完整但缺行的文件。HTTP 响应已提交后的失败不能改写业务结果，由上层记录指标与清理临时产物。

### 12.4 导入设计

- 流式读取：ExcelImporter 从 InputStream 或调用方管理的临时文件读取，使用只读、流式事件解析，不把整本工作簿载入 DOM/堆。InputStream/临时文件的所有权与关闭者必须写清，避免框架关闭调用方流或遗留临时文件；上传大小限制在进入解析器前可由 Web/网关先拒绝。
- 表头与模板：先定位指定 Sheet 与表头行，读取表头并校验必需列、列顺序、重名列与未知列；模板采用显式列契约（header key、别名、必填性、Excel 列索引）而非硬编码业务类字段。表头缺失、必需列缺失、重复列或文件结构损坏属于结构性错误，立即失败且不向业务提交任何行。
- 结构错误与数据错误分层：无法继续流式解析的文件损坏、非 xlsx、Zip 炸弹、超限或加密文件属于结构/安全错误，必须终止；可定位到行与列的空值、类型转换、长度、枚举或业务规则失败属于行级数据错误，默认收集并在上限内报告。任何错误都不得静默跳过或吞掉。
- 转换规则：字符串去除策略按列显式声明，默认不裁剪可能具有业务含义的空白；数值以 BigDecimal 解析并校验精度，不先转 double；日期时间区分 Excel 序列日期、LocalDate 与带时区时刻，处理 1900 闰年兼容差异，时区与精度未确认时拒绝猜测，禁止依赖 JVM 默认时区；布尔、空单元格、公式单元格与错误单元格须有明确策略。
- 不执行不可信公式：读取公式单元格默认只接受文档缓存结果或按配置拒绝公式并报错；框架绝不调用引擎计算引擎、外部链接、宏或任意表达式求值。清除/忽略公式时不得用缓存旧值冒充业务正确值，具体以列策略与安全要求为准。
- 行处理与事务边界：导入器按行流式回调业务处理器或收集转换后的行，不打开业务数据库事务、不自动保存到 framework-data。是否先全量校验再写入、分批事务、幂等键与重复导入策略由业务明确；业务在回调内写入就必须自行承担部分成功语义，框架不承诺整文件原子性。没有幂等与审计保证时不得提供“一键导入即落库”的默认行为。
- 错误报告：RowError 至少包含 Sheet、Excel 行号、列标识或索引、稳定错误码、消息 key 与安全参数；不直接拼接用户输入作为日志/消息模板，不回显包含敏感信息的整格原文到外部响应。错误报告本身用流式 xlsx 输出并复用资源上限，达到最大错误数时停止并设置“结果已截断”标记，不谎称为全部错误。

### 12.5 资源限制与安全基线

Excel 文件在本质上是压缩包，必须按不可信输入处理。ExcelOptions 及全局安全配置拟暴露有界可调的限制；默认值在正式实现前经基准测试与安全评估冻结，不允许通过 import 参数或业务绕开绝对上限。

- 压缩与解压：首期仅接受合法 .xlsx（拒绝 .xlsm/.xlsb 与含宏内容）；限制输入字节数、单条目与总解压字节数、压缩比、条目数量、嵌套路径与异常分片，防御 Zip 炸弹、路径穿越与 XML 实体扩展。解析器必须关闭外部实体解析，不读取外部 DTD/网络资源。
- 结构与容量：限制 Sheet 数、单表行列数、合并单元格/共享字符串/样式等结构规模、单个与累计文本长度、最大错误数、最大导入导出行或文件大小；超过限制以明确错误终止并清理资源，不继续耗尽内存或线程。框架仅引用实际需要的条目，不信任 zip 中央目录中的未验证长度。
- 耗时与并发：导入导出提供显式超时/取消检查点、有界的引擎缓冲与行批次；长时间任务应能响应中断并释放临时文件，禁止无界线程池或一请求一永久线程。大文件异步任务、队列、重试与存储配额由业务/平台作业体系负责，本模块不内置消息队列和调度器。
- 数据保护：错误报告、指标、日志与异常不包含完整敏感单元格、完整行数据或本机路径与堆栈内部；临时文件放在受控目录、权限最小化、首次失败即清理，最终由业务/存储生命周期确认删除。病毒扫描、DLP、水印与下载授权由平台相应安全能力负责，本模块不宣称提供这些能力。

### 12.6 上游引擎风险与选型门禁

仓库当前 BOM 曾选型统一使用 cn.idev.excel:fastexcel:1.3.0（本设计更新时的事实基线，不代表本模块已依赖）。该上游已变更组织与坐标，Apache Fesod 官方仓库以 org.apache.fesod 的 fesod-sheet 为坐标（本项目调研时官方 README/示例为 2.1.0-incubating）；旧坐标与新坐标、版本成熟度、迁移兼容与维护活跃度必须在真实依赖验证中确认，不能把调研 README 当作本项目已定版。

- 候选栈：优先验证 Apache Fesod 的流式 Sheet 读写能力，必要时评估 Apache POI 的 SXSSF/事件模型作为备选；不为使用新库而盲目升级全仓库 Apache POI 与 Jackson/XML 组件。EasyExcel/FastExcel 旧制品是否继续、是否存在二进制兼容与安全迁移风险，以官方发布与实测为准，不在本设计中直接拍板。
- 门禁内容：正式编码前编写独立最小验证工程，确认 Java 21、Spring Boot 4.1.3 与 Maven 构建兼容；验证流式导出/读取内存上界、多 Sheet、日期数值枚举、逐行读取公式/错误单元格、错误定位、关闭行为、许可证（Apache 2.0）、传递依赖冲突与已知 CVE；记录命令、版本和可复现结果。
- 定版规则：只选一个引擎作为默认实现，版本由 snail-platform-bom 统一管理并在 README 记录选型依据；业务模块不得直接依赖该引擎绕过框架抽象，不在首期并行维护两套实现。若门禁不通过，应调整范围或延期，不把不可用候选写入构建。
- 防泄漏：公共 API 不出现 org.apache.poi、org.apache.fesod、FastExcel 的类、异常或枚举；底层引擎异常转换为框架可识别异常并保留可诊断原因，避免调用方锁定实现。未来更换引擎以通过框架契约测试为前提。

### 12.7 职责边界

- 不负责业务：不定义哪些列必填、业务编码是否存在、组织权限、审批状态、金额计算规则或落库映射；业务通过列转换器、校验回调和独立应用服务完成，错误消息 key 与描述由业务域提供。
- 不负责存储与流程：不做数据库 ID 生成、幂等、分布式锁、文件对象存储、下载链接、病毒扫描、内容审查、打印、PDF 转换、水印、签章、邮件发送、定时任务或导入审批流；这些由业务模块或平台服务按需建设。
- 不负责复杂报表：不提供 BI 报表设计器、透视表、图表、复杂公式计算、嵌套模板引擎、图表图片渲染或低代码导出平台；首期不做无界样式模板，仅保留受控的表头与单元格格式约定，避免样式/富文本进入业务数据通道。

### 12.8 当前实现状态与实施顺序

截至 V2.8 更新，framework-excel 仅为规划与详细设计：尚未创建 Maven 子模块，未写代码、未确定最终引擎坐标与版本、未修改 BOM、未加入父 POM、未提供自动装配或任何可运行导出导入能力；真实业务场景、容量目标与选型验证均尚未完成。

实施按以下门禁顺序推进，前一步未通过不得自称完成后续能力：

1. 场景与选型：收集真实导入导出场景、列规模、单文件行数与内存预算；执行 12.6 最小验证与许可证/安全审查，形成唯一选型结论并更新 BOM 计划。
2. 导出最小闭环：定义列契约、转换器、ExportOptions 与流式导出门面；接入选定引擎，实现表头本地化、受控类型/日期金额和公式注入防护，先以小型数据集验证正确性。
3. 流式导入与错误：实现只读 SAX/流式读取、表头模板校验、行级错误收集上限、截断标记及 RowError 报告；覆盖坏文件、公式/错误单元格、日期时区、混合类型与业务回调异常。
4. 资源安全：实现并测试压缩比、解压大小、行列/文本/单元格/错误数等可配置上限及超时取消、资源清理；以故意构造的 Zip 炸弹、超长 cell 和超大畸形文件验证拒绝路径，不将安全限制留作后续。
5. 观测与集成：提供不含敏感数据的耗时/行数/失败类别等低基数观测与结构化错误，接入可选 i18n；业务按需接入 framework-web 下载上传，不在基础库绑定 Servlet。
6. 压测与回写：在独立性能测试中验证约定行数下堆上界、GC、背压、流中断与取消清理，记录真实基准但不以单个基准替代业务容量评审；完成测试与使用说明后才更新实现状态、README、BOM 与模块文档。

### 12.9 验收标准

以下为规划模块正式落地后的验收基线，当前均未实现、未执行；上游验证、真实业务场景与大文件基准未完成前不得宣称框架已支持 Excel 导入导出。

- 选型与依赖：完成 Fesod-sheet 与必要的 POI 备选最小验证并记录 Java 21/Spring Boot 4.1.3 兼容、许可证、CVE、依赖冲突和流式内存结果；BOM 只锁定一个通过门禁的版本，业务模块不直接依赖底层引擎，公共签名无引擎类型。
- 导出正确性：列顺序由定义决定，表头/金额/日期/枚举/空值转换正确且不依赖默认时区；多 Sheet（如纳入首期）一致；不可信公式前缀写为安全文本；正常、业务转换失败、流中断与底层异常均关闭资源并报告真实结果，不产生伪成功。
- 导入正确性与边界：流式读取不聚合整本工作簿；表头缺失/重复/未知列与文件损坏立即失败；逐行错误包含稳定位置、错误码与消息 key，达到上限截断并标记；不执行公式、不自动开业务事务或落库，部分成功与幂等由业务明确接受。
- 资源与安全：在可控小阈值与真实恶意样例下验证压缩/解压/压缩比/行列/文本/错误数/超时限制生效，Zip 炸弹、实体扩展、宏/旧格式、路径穿越与超大 cell 被明确拒绝；不存在无界内存、线程、临时文件或资源泄漏。
- 性能与观测：用可复现基准验证约定规模流式导出导入的堆上界与背压行为，输出不含敏感值、完整行或本机路径的日志、错误和低基数指标；基准数据与机器条件公开，不以 H2/单测或小样本推断任意规模可用。
- 交付与回写：具有自动化单测（正常、边界、畸形、安全）、与真实业务导出导入场景的验收用例及使用说明，文档明确只读/流式/公式策略/错误上限/不落库与不提供能力；全部验证通过后才将模块从规划状态回写为已实现并更新模块划分、README 与 BOM。

## 13 snail-platform-framework-archunit 详细设计

### 13.1 模块定位与作用

framework-archunit 是 snail-platform-framework 的共享架构约束库，以 ArchUnit 规则把《项目结构与模块设计方案》中的模块边界、分层依赖和基础设施隔离约定固化为可复用的静态检查。它只提供规则定义、规则作用域与使用约定，不提供业务类、运行时注解处理器、Spring 自动装配、Maven 插件或代码生成能力；依赖它的服务在自身测试或独立架构测试模块中执行检查。

本模块服务于“逻辑边界固定、物理部署可变”的模块化单体：业务可以按部署档位装配到同一进程，但不能因此跨服务直接引用实现、绕过 API 契约或借同一个 JVM 访问其他模块的数据。规则在编译后字节码的类型依赖层面提前暴露违规，作为单元测试、集成测试和代码评审之外的快速门禁；不替代 framework-bootstrap 的模块元数据与装配校验，也不替代 framework-data 的数据源、Schema 与事务边界和真实环境测试。

本模块不包含业务领域模型、规则豁免审批系统、源码风格检查、测试覆盖率门槛或 CI 平台实现，也不修改生产代码。规则无法证明的部分（例如通过字符串 SQL 访问其他 Schema、通过反射或运行时 Bean 名称绕过边界、事务传播和提交结果）必须在设计中明确标为限制，并由数据层强制边界、运行时验证或评审补足。

### 13.2 依赖与包结构

| 项目 | 内容 |
| --- | --- |
| 依赖 | com.tngtech.archunit:archunit（版本由 snail-platform-bom 的 archunit.version 管理）；仅自身规则测试使用 JUnit Jupiter。规则库不依赖 Spring、Web、MyBatis-Plus 或 framework-data/security 等运行时模块，也不引入 Nacos、RabbitMQ、RocketMQ 客户端。 |
| 包结构 | 基础包 com.snail.platform.framework.archunit。SnailArchitectureRules 是规则统一入口；ArchitectureScope 描述一次检查覆盖的服务根包、多子域与允许使用可选基础设施客户端的适配命名空间；其余包内类型是实现细节，不作为业务模块公开 API。现有 SnailArchitectureRules 位于同一基础包，本次不新建 Maven 模块。 |
| 对外形态 | 规则为 ArchUnit ArchRule。不提供 starter，不注册 META-INF/spring/*.AutoConfiguration.imports，不增加任何 snail.* 配置属性，不启动 Spring 上下文，不读写数据库或网络。 |
| 引入方式 | 业务模块或独立架构测试模块以 test 作用域引入本模块，导入已编译的主代码类后执行规则；不得被生产代码引用，也不得被框架其他模块反向依赖。 |
| 现有入口 | 兼容入口：SnailArchitectureRules 保留两个 public static final ArchRule 常量 API_MUST_NOT_DEPEND_ON_IMPLEMENTATION、ERP_SERVICES_MUST_NOT_REFERENCE_OPTIONAL_INFRA_API；完整基线由 SnailArchitectureRules.baseline(ArchitectureScope)（等价入口 rulesFor）按作用域生成，常量继续作为旧调用方的兼容入口。 |

### 13.3 规则契约与作用域

规则库按“一条规则一个稳定标识、一个明确作用域、一种可解释违规”设计。调用规则不修改系统属性、Locale、时钟或全局配置，不启动容器，不写快照或基线文件；在相同库版本与相同导入类集合下，判断结果与违规输出必须可重复。

- 作用域声明：ArchitectureScope 至少声明业务服务根包（如 com.snail.erp.purchase、com.snail.platform.iam）、多子域服务的子域包名，以及允许直接使用可选基础设施客户端的适配命名空间。服务清单与子域划分只在架构测试的一处声明，规则库不扫描磁盘猜包名，也不在各规则中重复硬编码服务列表。
- 生成与执行：不依赖清单的通用规则以 SnailArchitectureRules 公开的 ArchRule 提供；需要服务清单、子域关系或适配白名单的规则由 SnailArchitectureRules 基于 ArchitectureScope 生成。统一基线入口返回该作用域下应执行的全部规则，调用方以同一份 JavaClasses 逐一 check；不得只挑选部分规则却宣称通过框架基线。
- 目标代码范围：规则检查编译后的主代码，不分析测试代码、样式资源或业务 SQL/XML；规则的 that(...) 只选中生产包。测试夹具只能位于测试源码并使用独立夹具包，不能被打入生产制品。
- 类集合完整性：全局规则（跨服务依赖、可选基础设施隔离、Locale 使用等）要求一次导入完整相关服务的主代码及其依赖。仅有单个服务自身 jar 的模块内测试只能执行该服务自洽规则；要声明跨服务基线通过，必须由独立架构测试模块同时导入覆盖范围内的 api/core 实现并执行。跨服务目标类不在测试类路径时规则无法发现该依赖，不得用模块内部分执行替代。
- 空集合失败关闭：基线规则不启用“没有可检查类就视为成功”的空匹配豁免。声明的作用域未导入任何目标生产类、服务根包拼写错误或规则应命中类为空时，测试必须失败并报告作用域与目标包；只有调用方显式传入的空作用域用于规则自测时才可使用空匹配例外，而不作为生产门禁默认。
- 违规输出：每条规则输出稳定规则编号与标识、被检查类、违规依赖目标和必要的依赖路径；不得只打印一个失败数量。违规信息不能包含运行环境凭据或从业务数据读取的值。
- 合规输入白名单：规则只对禁止项做精确排除：其他服务的 api 契约、共享框架的非可选基础能力、JDK 与获准通用库不被误伤。可选基础设施白名单仅允许 ArchitectureScope 中显式声明的适配命名空间，不按类名正则模糊放行。

### 13.4 规则目录与判定边界

目标基线在两条现有规则之上补齐服务依赖、api 轻依赖、Controller 分层、子域隔离、跨服务事务与数据访问、可选基础设施隔离和国际化约束。规则编号与规则标识是稳定的逻辑门禁标识，不等同于具体的 Java 常量名；实现可将既有常量作为兼容别名，但违规输出必须能定位到编号与标识。下表同时写明静态规则能发现的行为边界。

| 编号 | 规则标识 | 约束内容与判定边界 |
| --- | --- | --- |
| A-01 | API_LAYER_ISOLATION | api 契约类不得依赖 application、domain、infrastructure、config、starter 等实现层类型，也不得依赖其他服务未通过 api 暴露的内部类型。规则按类型依赖而非方法调用层级判定。现有  
API_MUST_NOT_DEPEND_ON_IMPLEMENTATION  
常量保留为兼容入口；目标基线按 ArchitectureScope 的 api 根包精确匹配，不把任意第三方包路径中的 api 当作本平台契约。 |
| A-02 | API_LIGHT_DEPENDENCY | api 不得依赖持久化、Web/Servlet 实现或数据库访问类型（MyBatis、MyBatis-Plus、Mapper、Repository、数据库实体、jakarta.servlet、Spring MVC 实现类型等）。禁止清单集中维护并经评审；通用契约注解如确需保留，应列入显式允许范围，不能通过整包排除放行。 |
| A-03 | SERVICE_DEPENDENCY_DIRECTION | 任一服务的 core 主代码不得依赖其他服务的 core、starter 或未公开内部包；可依赖自身全部实现层、自身与其他服务的 api 契约、共享框架的非可选基础模块。按 ArchitectureScope 中的业务服务根包判定，只分析本次导入的完整类集合；starter 负责装配，不适用本规则。 |
| A-04 | CONTROLLER_LAYERING | 以 @RestController 或 @Controller 标注的控制器不得依赖本服务的 domain、infrastructure、Mapper、Repository 类型，只能把用例编排委托给 application 层；控制器对 DTO、参数校验及 framework-web/core 契约的依赖允许。判定依据为字段、构造器、方法参数、返回类型和调用目标的类型依赖；通过动态代理、反射或运行时按 Bean 名获取实现不在静态规则能力内。 |
| A-05 | SUBDOMAIN_ISOLATION | 同一服务的不同子域（如 wms/tms、mes/qms/eam/aps）不得互相访问对方内部包，只允许依赖对方的 api 契约包或通过事件契约交互。子域清单由 ArchitectureScope 显式声明；服务级共享包与单子域服务的 application/domain/infrastructure 不当作子域，避免误报。 |
| A-06 | NO_CROSS_SERVICE_DATA_OR_TX | 服务代码不得直接引用另一服务的 ModuleDataAccess、模块 DataSource、JdbcTemplate、事务管理器、Flyway 入口或其他服务的 Mapper，也不得用 @Transactional 显式绑定另一服务的 transactionManager。规则只是类型与注解层面的防误用哨兵，不能识别 SQL 字符串内的跨 Schema 写法、XML Mapper 资源、运行时代理或事务传播；这些边界必须由 framework-data 的模块隔离、测试与评审保证，不能仅因本规则通过就宣称事务或 Schema 已安全。 |
| A-07 | OPTIONAL_INFRA_ISOLATION | 业务服务的 api、core 主代码不得直接依赖 Nacos、APISIX、RocketMQ、RabbitMQ 等可选基础设施的专属客户端及其 Spring 集成包；仅在 ArchitectureScope 显式声明的适配器命名空间内允许。禁止包清单集中维护并随技术选型核对；框架公共基础模块也不得把上述客户端变为必选依赖。现有  
ERP_SERVICES_MUST_NOT_  
REFERENCE_OPTIONAL_INFRA_API  
常量保留为兼容入口，其原先只覆盖 com.snail.erp.. 下 Nacos/RocketMQ 的范围不足，完整基线以作用域化规则为准。 |
| A-08 | NO_LOCALE_SET_DEFAULT | 生产代码不得调用 Locale.setDefault(Locale) 或 Locale.setDefault(Locale.Category, Locale)，避免修改 JVM 级全局默认语言并污染其他线程或请求；Locale 必须通过 framework-i18n 的上下文读写。规则检查直接的静态方法调用，不覆盖反射、第三方库内部调用或 JVM 启动参数；目标为 com.snail.. 下全部生产类（含框架模块）。 |
| A-09 | BUSINESS_I18N_CONTRACT | 业务服务主代码不得直接依赖 java.util.ResourceBundle、Spring MessageSource/MessageSourceAccessor 等自行解析消息，应通过 framework-i18n 的 I18nMessageResolver 契约获取本地化消息；framework-i18n 自身实现包和显式声明的国际化适配命名空间除外。规则只验证使用入口，不验证消息 key 存在、中英文资源是否完整或文案正确性；资源完整性由 framework-i18n 自带测试与各模块消息资源测试保证。 |

上表 A-01 与 A-07 对应现有两条规则的能力来源，其余为扩展基线。规则标识高于现有常量名：实现可以调整内部条件类，但须保持编号、标识、判定范围和违规可读性稳定。规则因架构方案变更而废除时，应有替代规则并经明确评审，不能静默删除约束。

### 13.5 使用方式、例外治理与演进

规则应在不启动 Spring 上下文、不连接数据库或中间件的纯 JUnit 测试中执行：以 ClassFileImporter 导入已编译主代码，使用同一 ArchitectureScope 获取 SnailArchitectureRules 的基线规则集合并逐一执行 check(JavaClasses)。模块内测试与独立架构测试模块的分工遵循 13.3 节，不得用 Mock 类、空类集合或测试夹具代替真实生产类来宣称基线通过。

- 门禁接入：每个引入规则的模块至少提供一条纳入默认构建的架构测试，规则库只提供规则，不取代具体构建插件；CI 失败时保留 ArchUnit 违规明细。跨服务声明由独立架构测试模块统一执行，不能由单个服务的局部测试代替。
- 例外治理：不做全仓库快照、自动接受新违规、基线抑制文件或“违规数不增加即通过”，规则库不读取外部 ignore 文件。唯一受支持的差异化范围是 ArchitectureScope 中显式声明的可选基础设施适配命名空间；确需其他局部例外时，由消费方在自身架构测试中对具体类做窄范围排除，注明原因、责任人、移除条件并经评审，不得把整包或整服务排除伪装为例外。
- 规则维护：规则标识、作用域语义、禁止包清单与正反夹具必须在同一变更中维护；新增服务、子域、分层包或中间件客户端时同步更新 ArchitectureScope、规则目录、禁用包和验收用例。约束收紧不得用扩大全局豁免抵消，既有常量名、规则标识和违规含义不得无说明地破坏式修改。
- 与运行时约束互补：规则只提供编译期与测试期快速反馈，不替代 framework-bootstrap 的模块元数据与启动装配校验，不替代 framework-data 的模块数据源、Schema 归属、Flyway 与事务隔离，也不替代 framework-i18n 的资源完整性测试。误报应按架构约定修正规则并补正反夹具，不能直接删除约束。

### 13.6 当前实现状态与实施顺序

截至本设计更新时，framework-archunit 已实现 ArchitectureScope、SnailArchitectureRules 的规则集合与 A-01 至 A-09 规则，保留 API_MUST_NOT_DEPEND_ON_IMPLEMENTATION 与 ERP_SERVICES_MUST_NOT_REFERENCE_OPTIONAL_INFRA_API 兼容常量，并配有正反夹具和 JUnit 5 自测；适配器白名单按显式声明的命名空间生效。当前规则库自测已通过，但尚未接入各业务服务构建门禁；业务代码落地后仍须由独立架构测试模块导入完整相关类集合执行，规则库自测夹具不代表全部业务服务已接入或已通过全量基线。

已按以下顺序实施，先冻结规则语义与作用域，再实现规则，最后接入规则库自测与使用说明：

1. 冻结约定与作用域：已以 ArchitectureScope 显式声明服务根包、多子域清单、api 契约包命名以及可选基础设施的禁止包与适配命名空间白名单；跨模块业务服务接入时仍须保持《项目结构与模块设计方案》与模块元数据中的服务、子域名称一致，避免规则与目录漂移。
2. 规则实现：已保留两条既有常量名，并以 A-01 至 A-09 的 ArchRule 或自定义 ArchCondition 实现及按作用域生成规则的统一基线入口补齐完整规则集；禁止包名集中维护，违规消息包含稳定规则编号、标识、被检查类与依赖目标。现有规则集仍受 13.3 节的静态判定边界约束。
3. 自验证夹具：已在测试源码为每条规则准备正反例，覆盖允许的契约依赖与受限框架、合法跨服务 api 调用与违规 core 引用、控制器合法调用 application 与违规访问 Mapper、同子域调用与其他子域内部访问、允许适配器与业务直接引用客户端、Locale 正常上下文操作与 setDefault 调用等场景。使用纯 ArchUnit 导入夹具类并断言违规命中或不命中，不启动 Spring。
4. 规则库自测与说明：已提供 test 作用域引入方式、作用域声明、标准测试写法、空匹配与类路径覆盖约束；规则库自身测试已纳入默认构建，独立架构测试模块与业务模块的门禁接入待业务代码落地后执行，不得将规则库自测宣称成全部业务服务已接入或已通过全量基线。

### 13.7 验收标准

以下为 framework-archunit 本次补充设计落地后的整体验收基线。当前规则库、作用域、兼容入口与夹具自测已落地；各业务服务的构建门禁接入以及覆盖完整业务代码的独立架构测试仍需在业务模块具备实现后执行。不得以规则库自测夹具冒充全部业务服务已经接入。

- 规则库与依赖：仅依赖 BOM 管理的 ArchUnit；无 Spring 自动装配、starter、业务模块或可选基础设施客户端依赖；引入不改变应用启动、Locale、系统属性或生产包内容。
- 作用域与接口：ArchitectureScope 可显式声明服务根包、多子域和适配命名空间；统一基线入口对同一作用域返回确定、不可变且无全局状态的规则集合；既有两条常量名仍可编译使用，完整基线来自作用域化规则集合。
- API 与依赖方向：每条规则有独立违规消息；A-01、A-02 能命中 api 对实现层、Mapper/Repository、Web 实现的违规依赖且不误伤合法契约；A-03 能命中 core 引用另一服务 core、内部包或错误引用 starter，允许自身实现与其他服务的 api；A-07 对业务代码直引可选基础设施报错，只对显式适配命名空间放行。
- 分层与子域：以 @RestController、@Controller 识别的控制器直接依赖 domain、infrastructure、Mapper、Repository 必失败，经 application 层与契约访问的通过；已声明的不同子域互相访问内部包必失败，经子域 api、事件契约或同子域内部调用通过；未声明子域的服务不误报。
- 数据与国际化边界：A-06 能检出其他服务数据访问入口或事务管理器类型及限定名违规并报告限制；A-08 命中两种 Locale.setDefault 调用；A-09 命中业务代码直接使用 ResourceBundle 或 MessageSource。文档和测试须明确上述规则不能代替 SQL、Schema、事务的运行时验收与资源完整性测试。
- 空匹配、类路径与例外：作用域拼错、无目标类、只导入不完整类集合不会静默成功；跨服务声明需要独立架构测试导入完整主代码类；快照或全局豁免不存在，适配白名单仅来自显式作用域，未授权的整包排除或按类模糊豁免不可生效。
- 测试与交付：每条规则均有 JUnit 5 自测的正例（不报）与至少一个违规反例（必报且含规则编号或标识、被检查类与目标）；framework-archunit 的 mvn -B test 通过，新增违规夹具可使构建失败；使用说明覆盖 test 作用域、作用域配置、执行方式、限制与新增规则流程。全量服务接入验证以业务代码落地后独立架构测试模块的运行结果为准。

## 14 snail-platform-framework-test 详细设计

### 14.1 模块定位与作用

framework-test 是平台共享的测试基础模块，统一测试 Profile 读取约定、Spring 集成测试入口、应用上下文测试辅助、framework-bootstrap 元数据与装配报告构造器以及 Testcontainers 真实依赖生命周期封装，减少各模块重复样板并使测试口径一致。它只存在于测试类路径，不提供生产运行能力。

本模块只提供“怎么启动、怎么构造测试前置、怎么释放资源”，不提供业务断言、领域数据工厂、业务端口 Mock、场景脚本或业务数据清理。服务与框架模块自行声明测试目的、输入和断言，并决定 Mock、H2 或真实中间件的适用范围；本模块不把容器测试作为全部测试的前提，也不允许用 H2 或内存队列冒称真实 MySQL、RabbitMQ 验收。

framework-test 不执行架构规则（由 framework-archunit 提供），不重复 framework-data 的 Schema 与 Flyway 逻辑，也不替代 CI 编排。Testcontainers 只是为显式集成测试提供真实依赖容器，组件中的业务验证责任始终属于使用方。

### 14.2 依赖与包结构

| 项目 | 内容 |
| --- | --- |
| 依赖 | spring-boot-starter-test（版本由 BOM 管理，提供 JUnit Jupiter、AssertJ、Mockito 与 Spring Test/Spring Boot Test）；framework-bootstrap 与 Spring Boot Web 为 optional，分别供测试构造器与可选 Web 上下文辅助使用；Testcontainers 2.x `testcontainers-junit-jupiter` 与 `testcontainers-mysql` 为 optional，仅在使用真实容器时由消费方以 test 作用域显式引入；MySQL Connector/J 仅用于自身容器测试。RabbitMQ 容器支持还要求 BOM 增加 org.testcontainers:testcontainers-rabbitmq 并沿用 testcontainers.version，当前 BOM 未管理该模块，不硬编码版本。 |
| 包结构 | com.snail.platform.framework.test：SnailTestSupport、SnailIntegrationTest、SnailContextTestSupport、ModuleMetadataTestBuilder、DeploymentReportTestBuilder、TestcontainersSupport。均不放入 starter，不放自动装配注册文件，不新增 Maven 子模块。 |
| 现有代码 | 已实现 SnailTestSupport、SnailIntegrationTest、SnailContextTestSupport、ModuleMetadataTestBuilder、DeploymentReportTestBuilder 与 TestcontainersSupport；activeProfile() 缺省返回 test 并规范化多值。日常自动化测试通过；真实 MySQL 8.4 容器用例以独立 docker 标签保留，本环境无 Docker 未执行，RabbitMQ 容器工厂未提供。 |
| 制品与作用域 | 业务与框架模块在 pom 中以 test 作用域引入本模块，生产代码不得以 compile 或 runtime 依赖本模块；framework-bootstrap、framework-web 与 Testcontainers 设为 optional，避免只使用 Profile、上下文辅助或测试构造器的模块被迫加载额外自动装配或 Docker 依赖。 |
| 配置属性 | 无 snail.test.* 配置属性，不读取应用密钥、生产连接串或本机配置文件；测试参数由 JUnit、Spring Test 注解、系统属性或消费方显式设置。 |

| 组件 | 形态 | 职责与边界 |
| --- | --- | --- |
| SnailTestSupport | final 工具类 | 测试 Profile 规范读取；不激活 Spring Profile，不修改系统属性或任何线程上下文。 |
| @SnailIntegrationTest | 组合注解 | 标识并启动完整 Spring 应用上下文集成测试：@SpringBootTest、test Profile 与 integration 标签；不启动容器、不导入业务配置。 |
| SnailContextTestSupport | final 工具类 | 显式自动装配列表的 ApplicationContextRunner/WebApplicationContextRunner 创建与统一约定；不加载完整应用，不做业务断言。 |
| ModuleMetadataTestBuilder | 测试构造器 | 流式构造真实 ModuleMetadata，用于元数据加载、依赖校验等正反例；不校验或补全模块语义。 |
| DeploymentReportTestBuilder | 测试构造器 | 流式构造真实 DeploymentReport，用于装配报告、能力降级与校验失败样例；不调用 DeploymentAssembler。 |
| TestcontainersSupport | final 工厂/生命周期适配 | 返回配置好的 MySQL 8.4 或后续 RabbitMQ 容器句柄，依托 Testcontainers JUnit 生命周期启停；不迁移、不建表、不预声明队列、不注入 Spring 属性。 |

### 14.3 使用边界与执行约定

公共测试基座不得暗中改变被测上下文或扩大测试依赖范围，因此各类测试按以下约定选用能力：

- 单元、切片、契约测试默认不启动真实外部依赖。需要 Spring 上下文时使用 SnailContextTestSupport 的显式自动装配入口；@WebMvcTest 等 Spring Boot 测试切片由消费方自行选择，本模块不强制统一注解，也不替代 Spring Boot Test 本身。
- 需要完整 Spring Boot 应用上下文的集成测试使用 @SnailIntegrationTest。真实 MySQL、RabbitMQ 测试另外显式声明并启动所需容器，二者不互相绑定：全上下文测试不一定使用容器，容器连通性测试也不一定需要 Spring。
- 框架模块可沿用各模块既有测试风格，不因提供 framework-test 而批量迁移；只有公共 Profile 约定、上下文辅助、测试构造器或容器工厂能减少重复时才使用，既有业务断言不迁移到本模块。
- 测试自行清理其创建的业务数据、线程与上下文；容器停止由统一生命周期钩子兜底。禁止把生产凭据带入测试，不依赖开发人员本机已安装的数据库或消息中间件，也不在基座中根据测试类名推断所需中间件。

### 14.4 测试 Profile 约定

自动化测试的约定 Profile 为 test，本地开发或联动场景可显式使用 dev，两者口径与既有设计一致。SnailTestSupport.activeProfile() 是测试基座对 spring.profiles.active 的规范化读取入口，不负责真正激活 Spring Profile。

- 读取规则：只读 JVM 系统属性 spring.profiles.active。按逗号拆分、去掉各项首尾空白并忽略空项，返回首个非空 Profile；属性缺失、空白或仅含分隔符时返回 test。不回退 dev，不读取其他自定义开关。
- 无副作用：activeProfile() 不设置、清除或重写系统属性或环境变量，不修改 LocaleContext、MDC、安全上下文，不启动 Spring 上下文；多次调用在环境不变时结果一致。
- 实际激活：真正激活由测试的 @ActiveProfiles("test")、@SnailIntegrationTest 或 Maven Surefire 的 spring.profiles.active 系统属性完成；@SnailIntegrationTest 固定激活 test。其他测试自行指定 Profile 时以该测试注解或配置为准，但不得把 dev、prod 作为自动化测试的隐式默认。
- 当前实现：SnailTestSupport.activeProfile() 已按本节规则实现，属性缺失、空白或仅含分隔符时返回 test，多值按逗号拆分、去空白后取首个非空值，且不修改系统属性或线程上下文；对应规范化单测已纳入默认构建。

### 14.5 集成测试标记与应用上下文测试辅助

@SnailIntegrationTest 用于需要完整 Spring Boot 应用上下文的集成测试，是对外稳定的组合元注解而非测试执行器：对测试类生效并支持继承，元注解包括 @SpringBootTest、@ActiveProfiles("test") 与 JUnit 5 @Tag("integration")，默认 webEnvironment 为 MOCK。

- 属性透传：通过 @AliasFor 支持测试类指定 @SpringBootTest 的 classes、webEnvironment 与 properties；未显式指定时沿用 Spring Boot 的配置发现规则。注解不隐式扫描额外配置类，不改变 test Profile，不设置 spring.main.* 或业务配置。
- 只提供测试入口：注解只打标签并启动上下文，不启动容器、不设置数据源、不导入业务模块。是否启用安全、事件、数据等自动装配完全由测试类路径、测试属性与被测应用配置决定；上下文测试失败按 Spring Boot 原有行为报告。
- 测试分类：CI 可按 JUnit 标签 integration 选择集成测试，普通单元测试不携带该标记。纯 ArchUnit、普通 JUnit 或只验证 Testcontainers 连通性的测试不应使用 @SnailIntegrationTest，可按构建约定直接使用 @Tag("integration")；使用标签不等于自动获得容器或 Spring 上下文。

SnailContextTestSupport 面向框架模块与条件自动装配测试，封装 Spring Boot ApplicationContextRunner/WebApplicationContextRunner 的创建与统一约定，不加载完整 @SpringBootApplication。

- 入口：提供 contextRunner(Class<?>... autoConfigurations) 与 webContextRunner(Class<?>... autoConfigurations)。调用方必须显式列出被测自动装配类，返回的 runner 可继续用 withPropertyValues、withBean、withUserConfiguration 等方式设置输入并 run 断言。
- 上下文类型：普通入口创建非 Web 上下文，Web 入口创建 Servlet Web 上下文并默认使用 Mock Servlet 环境，不启动真实嵌入式端口。项目不提供 WebFlux 或响应式上下文入口；测试需要的 Bean、属性与配置类均由调用方显式提供。
- 不隐式加载：不自动扫描 classpath 上的配置类或组件，不默认导入整个框架的自动装配列表，不提供生产配置默认值、不读取开发者本机 spring.config.* 文件，也不缓存跨测试的 Spring 上下文。验证自动装配顺序或条件时，由测试显式列出相关配置并设置属性。
- 生命周期与失败：每次 run 创建独立上下文并在正常或断言失败结束后关闭，关闭失败必须报告；自动装配强校验抛出的异常、缺失 Bean 与配置属性路径原样可见，helper 不吞异常、不自动补救、不把失败变成跳过。Spring Boot 按类路径和条件注解决定是否加载配置，helper 不代替条件判定。

### 14.6 模块元数据与装配报告测试构造器

测试构造器把 framework-bootstrap 的真实 ModuleMetadata、DeploymentReport 变成可读的测试数据，避免各模块重复手写长构造参数、空列表与 Map。它们构造真实 record 值而不是 Mock，不调用 DeploymentAssembler，也不执行类路径扫描或真实模块装配。

- ModuleMetadataTestBuilder：通过静态 module(String id) 取得构造器，提供 name、provides、requires、optionalRequires、schemas、migrations 的流式覆盖方法，build() 返回 com.snail.platform.framework.bootstrap.module.ModuleMetadata。默认采用最小空集合，id 取入参，所有字段可显式覆写；构造器不校验、不补全依赖闭包，允许构造空 id、重复依赖等元数据校验负例。
- DeploymentReportTestBuilder：提供 report() 最小默认构造，deploymentName、eventMode、gatewayProvider、enabledModuleIds、modules、missingStrongDependencies、missingOptionalDependencies、dependencyCycles、schemas、moduleSchemas、unconfiguredModuleIds、capabilities、degradedCapabilities 全部字段可覆盖，build() 返回 com.snail.platform.framework.bootstrap.deployment.DeploymentReport。默认缺失强依赖与循环依赖为空、valid() 为 true；显式设置任一缺失强依赖或循环依赖后 valid() 为 false，requireValid() 抛出 IllegalStateException。
- 不复制校验逻辑：构造器只构造记录原样接受的值，不重新实现元数据编码、Schema 归属、依赖闭包或循环算法，不自动填充缺失依赖、能力或降级集合。要得到缺失依赖、能力降级、Schema 冲突等正反例，测试显式组合模块与报告字段，不用启动真实部署或伪造类路径。
- 契约同步：构造器直接依赖真实 record 的规范构造器签名（按组件位置传参），不复制字段定义。组件增删、类型变化或同位置类型不兼容必须同步更新并触发编译失败；同类型组件的仅改名或顺序调整可能仍编译通过，由构造器访问器逐字段接线及自测兜底，不得以反射扫描组件或 Map 绕过契约。构造结果不共享可变状态，每次 build 返回独立值对象，record 自身完成不可变集合复制。
- valid 的含义：DeploymentReportTestBuilder 的默认有效只表示 DeploymentReport.valid() 的记录判定通过（缺失强依赖与循环依赖为空），不代表该报告能由真实部署配置装配。真实装配、模块元数据加载与报告生成仍由 framework-bootstrap 的测试和实际启动验证。

### 14.7 Testcontainers 生命周期支持

TestcontainersSupport 为需要真实中间件的集成测试提供统一的容器创建与生命周期配置，不是容器编排器，也不为每个测试自动启动容器。MySQL 8.4 是当前数据层验收的基础依赖，优先实现；RabbitMQ 为可选后续，仅在 BOM 纳入对应 Testcontainers 模块后交付。

- 启用与依赖：调用方以 test 作用域显式引入 Testcontainers 2.x 的 `org.testcontainers:testcontainers-junit-jupiter` 以及所需模块（`org.testcontainers:testcontainers-mysql`，RabbitMQ 规划使用 `testcontainers-rabbitmq`），通过 Testcontainers 的 JUnit 5 支持显式声明容器生命周期。未使用容器能力的测试不得触发 Docker 检查；框架不在静态初始化块中启动容器，不自动改写系统属性或连接串。
- MySQL 工厂：TestcontainersSupport.mysql() 返回配置好的 `org.testcontainers.mysql.MySQLContainer`（2.x 起不再带泛型）。默认镜像使用项目基线 mysql:8.4，随机映射端口，使用仅限容器内的非敏感测试凭据，不读取生产或个人凭据；允许调用方显式传入带 MySQL 8 主版本标签的兼容镜像以适配内部镜像仓库。工厂校验镜像名可解析、版本标签属于 8 主版本线并声明与 mysql 兼容，不限定镜像仓库或镜像内容，不隐式切换数据库主版本，不启用容器 reuse。
- 生命周期：按 Testcontainers JUnit 5 扩展约定在测试类开始前启动容器、本测试类全部相关用例结束后停止（静态 @Container 每测试类启动一次）；不在不同测试类之间共享已启动实例，不依赖测试执行顺序。消费方可在自己的测试内用事务回滚或数据清理保持隔离；helper 不提供业务数据清理。
- 连接坐标：helper 只返回容器句柄及其 JDBC URL、用户名等测试坐标。测试通过 @DynamicPropertySource 或显式构造被测 DataSource、ModuleDataAccess 注入这些坐标；不得假设存在 spring.datasource 自动配置。framework-data 的多模块数据源、Schema 与 Flyway 测试仍需自行创建模块级配置与迁移，helper 不写 application.yml 或环境变量。
- 失败与清理：Docker 不可用、镜像拉取失败、容器启动或等待就绪失败必须使该测试类失败并保留清晰的异常原因；不捕获后以 assumeTrue 跳过，不自动降级 H2 或外部数据库。测试失败或中断时由 JUnit 与 Testcontainers 生命周期尽力停止容器，Java 进程异常退出依靠 Testcontainers Ryuk 等资源清理机制，不使用固定端口规避冲突。
- 职责边界：不执行建表、Flyway 迁移、SQL 脚本、RabbitMQ 交换机或队列声明，也不包含业务断言或部署装配测试。容器只提供真实 MySQL、RabbitMQ 运行环境；迁移、并发迁移锁、执行计划与数据权限隔离等验收仍由 framework-data 等对应模块的测试拥有。
- RabbitMQ 可选计划：BOM 引入 Testcontainers 2.x 的 `org.testcontainers:testcontainers-rabbitmq` 并锁定到同一 testcontainers.version 后，TestcontainersSupport.rabbitMq() 返回同样约定的 RabbitMQContainer 工厂值，使用与项目兼容的固定主版本镜像、随机端口与测试专用凭据，仍不预声明交换机或队列。当前 BOM 未管理该依赖，不提供伪实现或硬编码版本，不把本机已有 RabbitMQ 当作容器验收；其验证要求见 14.9 节。

### 14.8 当前实现状态与实施顺序

截至本设计更新时，framework-test 已实现 SnailTestSupport（缺省 test 的规范化读取）、@SnailIntegrationTest、SnailContextTestSupport、ModuleMetadataTestBuilder、DeploymentReportTestBuilder 与 TestcontainersSupport 的 MySQL 容器工厂，并配有自动化测试和使用说明。spring-boot-starter-test 为编译依赖，framework-bootstrap、framework-web 与 Testcontainers 2.x `testcontainers-junit-jupiter`/`testcontainers-mysql` 为 optional，MySQL Connector/J 仅用于自身容器测试；当前不提供 RabbitMQ 容器工厂。无 Docker 的自动化测试已通过；使用独立 docker 标签的真实 MySQL 8.4 容器用例已编写但本环境无 Docker 未执行，需在具备 Docker 的 CI 中补齐真实验收证据。

实现按以下顺序推进，已落地范围与尚未满足的容器验收条件按实际状态分别记录：

1. 冻结约定与依赖边界：已将 Profile 读取规则、@SnailIntegrationTest 语义、无自动装配与无生产作用域约定写入使用说明；已将 framework-bootstrap、framework-web 与 Testcontainers 2.x `testcontainers-junit-jupiter`/`testcontainers-mysql` 声明为 optional，并补充 Spring Boot 管理的 MySQL Connector/J 仅用于自身容器测试；RabbitMQ 仍需先纳入 BOM 管理的依赖后才可交付。
2. Profile 与集成注解：已实现 SnailTestSupport 的规范化读取行为（test 缺省、规范化、不修改环境）及 @SnailIntegrationTest 组合注解；以不启动 Spring 的单测验证缺省、空白、多值与无副作用，并以最小 Spring Boot 测试验证 Profile、标签、属性透传及上下文关闭。
3. 上下文辅助：已实现 SnailContextTestSupport 的非 Web 与 Web 显式自动装配入口；以最小示例验证条件加载、属性与 Bean 覆盖、切片隔离、正常及失败上下文的关闭和异常原样报告，不依赖真实数据库或容器。
4. 测试构造器：已以 optional framework-bootstrap 实现 ModuleMetadataTestBuilder、DeploymentReportTestBuilder；测试覆盖每个字段、合法默认值、缺失强依赖与循环依赖等无效报告以及 requireValid() 异常，以真实 record 规范构造签名编译约束字段同步、访问器逐字段接线自测兜底，不复制 bootstrap 校验。
5. 容器支持：已实现 MySQL 8.4 容器工厂与需 Docker 的集成自测；真实连接、每类启停、失败关闭与资源释放仍需在具备 Docker 的环境验收。RabbitMQ 在 BOM 引入并锁定依赖后按同一契约补齐和验收，不以本机安装、H2 或其它中间件替代。
6. 接入与说明：已编写模块使用说明，覆盖 test 作用域、Profile、集成注解、上下文辅助、测试构造器、容器、JUnit 标签及 CI 选择；既有 framework-data、security、event 已保持各自 H2 自动化回归，按需将重复的公共样板接入或补齐真实环境验收，不修改业务断言。无 Docker 的 mvn test 已通过；带 Docker 的 MySQL 8.4 容器真实验证尚未取得，待具备 Docker 的 CI 环境补齐后回写实现状态。

### 14.9 验收标准

以下为 framework-test 本次补充设计落地后的整体验收基线。当前测试基座类型、文档与无 Docker 自动化测试已落地；真实 Docker/MySQL 8.4 容器用例尚未执行，RabbitMQ 工厂未提供，仍需在具备 Docker 的环境中补齐验收证据。纯单元测试不能替代需要 Docker 的真实 MySQL 验收。

- 作用域与装配边界：本模块仅作为测试作用域依赖，不进入任何生产包或启动流程；无 Spring 自动装配注册文件、无 starter、无 snail.test.* 配置；未使用 bootstrap 或 Testcontainers 能力的模块不因 optional 声明被加载其类；引入本模块不自动启动 Spring 上下文或容器，不修改全局属性。
- Profile：属性缺失、空白或仅分隔符时 activeProfile() 返回 test，多值去空白后取首个非空值，普通值去除首尾空白；不设置或清除系统属性，不修改 Spring Environment、LocaleContext、MDC 或安全上下文；实际激活由 @ActiveProfiles 或 Maven 配置完成；@SnailIntegrationTest 激活 test 并带 integration 标签，自动化测试不依赖 dev 缺省。
- 集成注解与上下文：@SnailIntegrationTest 支持类继承并可透传 classes、webEnvironment、properties，默认 MOCK，不自动引入业务配置或容器；SnailContextTestSupport 仅加载显式传入的自动装配列表，非 Web 与 Servlet Web 入口隔离，支持显式属性与 Bean 覆盖，正常及断言失败均关闭上下文，缺失依赖或强校验失败由 Spring Boot 条件判定且异常原样可见，不启动真实端口或连接池。
- 测试构造器：ModuleMetadataTestBuilder 可通过流式覆盖设置 record 全部字段，默认取最小空集合，不校验、不补全依赖闭包，可构造元数据负例；DeploymentReportTestBuilder 可覆盖 report 全部字段，默认 valid() 为 true，设置缺失强依赖或循环依赖后 valid() 为 false 且 requireValid() 抛出 IllegalStateException，全部集合与能力、降级状态按设置保留并不可变；不调用 DeploymentAssembler、不宣称默认报告等同真实可部署。
- Testcontainers MySQL：在 Docker 可用环境按约定启动真实 MySQL 8.4，镜像主版本固定、端口随机、凭据仅测试用且不敏感、默认不 reuse；测试类结束或失败后容器停止，连接坐标可用且不被 helper 自动注入任何 Spring 属性；容器不执行迁移、建表、种子或业务断言；Docker 不可用、拉取或启动失败必须明确失败，绝不静默跳过或回退 H2 或外部数据库。
- RabbitMQ（后续项）：仅在 BOM 引入并锁定 Testcontainers 2.x 的 `org.testcontainers:testcontainers-rabbitmq` 后交付；须验证真实 broker 可启动、可连接、测试结束后停止，失败关闭和资源释放与 MySQL 一致，不预声明交换机或队列、不硬编码版本。未交付前 API、README 与设计不得宣称已支持。
- 自测与交付：framework-test 具备 Profile 规范化单测、注解与上下文辅助验证、两类构造器字段及成功失败路径测试，以及需 Docker 的 MySQL 真实验证；容器用例以独立 JUnit 标签在具备 Docker 的 CI 显式运行并保留证据，日常无 Docker 测试不误触发 Docker；使用说明覆盖依赖作用域、各类用法、限制与其他模块接入方式；既有框架模块测试不因本模块引入而回归，H2 测试与真实 MySQL、RabbitMQ 的验收结论分别记录。

## 15 跨模块装配顺序与配置汇总

### 15.1 自动装配顺序

1. DeploymentAutoConfiguration（framework-bootstrap）：无前置自动装配，扫描模块元数据、校验依赖闭包、生成并校验 DeploymentReport。
2. I18nAutoConfiguration（framework-i18n）排在 Spring Boot MessageSourceAutoConfiguration 之前，创建 MessageSource、I18nMessageResolver、SupportedLocaleMatcher 并贡献 LocaleContextSnapshotProvider，用户自定义 MessageSource 时保留用户 Bean；WebAutoConfiguration（framework-web）排在 I18nAutoConfiguration 之后、Spring MVC 的 WebMvcAutoConfiguration 之前，在 Servlet Web 应用中注册 LocaleFilter 与异常处理等 Web 适配。
3. ContextPropagationAutoConfiguration（framework-bootstrap）排在 DeploymentAutoConfiguration 之后，收集容器内全部 ContextSnapshotProvider，创建唯一全局 ContextPropagator，不依赖具体 provider 实现模块。
4. framework-data 的三个自动装配：DataAutoConfiguration 排在 DeploymentAutoConfiguration 之后；SnailMybatisAutoConfiguration 在 DataAutoConfiguration 之后，仅当 MyBatis-Plus 拦截器类存在时生效；SnailDataObservabilityAutoConfiguration 也在 DataAutoConfiguration 之后，仅当健康与指标类型存在且已装配模块数据源注册表时生效。
5. framework-security 的两个自动装配：SecurityAutoConfiguration 排在 Spring Boot ServletWebSecurityAutoConfiguration 之前，并声明排在 framework-data 的 DataAutoConfiguration、SnailMybatisAutoConfiguration 之前，按安全开关与类路径条件启用资源服务器；SnailSecurityDisabledWarningAutoConfiguration 排在 SecurityAutoConfiguration 之后，在安全能力显式关闭时输出告警。
6. framework-event 的两个自动装配：SnailEventAutoConfiguration 按名称排在 framework-data 的 DataAutoConfiguration、framework-security 的 SecurityAutoConfiguration 与 framework-i18n 的 I18nAutoConfiguration 之后；SnailEventObservabilityAutoConfiguration 排在 SnailEventAutoConfiguration 之后，仅在观测类型与事件资源提供者可用时生效。
7. 上述约束是局部偏序而不是完整总序；未声明相对顺序的自动装配不得假定先后。任何强校验失败均应在上下文刷新阶段抛出异常终止启动，不允许继续创建后续业务 Bean。

V2.8 新增模块的拟采用装配约束（均为规划，仅在对应模块通过评审并正式落地后生效，不改变以上现有模块已生效的顺序）：framework-cache 的自动装配仅依赖 framework-core 与 Spring Boot 自动装配基础设施，在配置属性绑定校验完成后按 enabled 与 provider 条件启用；provider=redis 时缺少 Redisson 类或客户端 Bean 必须启动失败，不回退本地缓存，不声明早于或晚于现有模块的强制顺序。

framework-observability 的自动装配仅在启用且对应官方类型可用时条件生效，不覆盖用户已有 Bean；不成为任何旧模块的前置依赖，缺失 Actuator、Micrometer 或 OpenTelemetry 时保持无操作或仅保留已有日志能力。framework-excel 为纯库，不注册自动装配、不提供 Starter；其底层引擎在实现内部实例化，不进入应用启动装配链。

上述三个规划模块未经实现和验收前，不加入 framework 父 POM、snail-platform-bom 依赖管理或任何既有模块的依赖闭包，也不得在 README 或装配报告中被宣称为可用能力。

### 15.2 配置示例

```yaml
server:
  port: 8083
spring:
  application:
    name: snail-trade-app
  flyway:
    enabled: false          # 由 framework-data 按模块注册迁移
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
  event:
    mode: outbox-local
  gateway:
    provider: nginx
  i18n:
    default-locale: zh-CN
    supported-locales:
      - zh-CN
      - en-US
    fallback-locale: zh-CN
    message-basename: classpath:i18n/messages
```

V2.8 说明：上述示例仅展示现有模块的可启动配置。新增的 framework-cache、framework-observability、framework-excel 为规划模块，尚未进入构建，不在此示例中声明其配置；正式落地后分别按第10.3节与11.3节的约定启用并更新示例。framework-excel 通过 API options 控制行为，不新增 snail.excel.* 全局配置。

### 15.3 框架整体验收基线

- 全量框架模块可通过 mvn -B -DskipTests compile 编译，无循环依赖与非法框架反向依赖。
- 启动装配报告正确输出部署名称、模式、启用模块、Schema 与依赖校验结果；强依赖缺失失败，弱依赖缺失告警。
- framework-data 按第7章统一建设范围与验收基线推进：已实现按启用模块创建 Schema 与独立 Flyway 历史表、模块数据源与本地事务、每模块 MyBatis-Plus 持久化上下文、分页与安全排序、多租户行级隔离、审计填充、逻辑删除、类型处理及运行观测，并通过 H2 自动化验证。真实 MySQL 8.4 Testcontainers 下的建库迁移、并发锁、执行计划与数据库权限隔离等验收仍待执行，不能用 H2 结果替代。
- HTTP 请求按 Accept-Language 与 q 权重协商，缺失或空白使用 default-locale、显式不支持使用 fallback-locale，返回本地化错误消息与 canonical Content-Language，线程上下文无泄漏。
- framework-i18n 配置非法启动失败，CommonErrorCode 全部 key 在中英文资源可解析；用户自定义 MessageSource 不被覆盖；异步任务快照恢复和清理无串语言、无残留。
- 框架模块对 Nacos、RabbitMQ、RocketMQ 等基础设施均不得形成必选依赖；未由应用引入对应官方客户端时不参与装配。
- V2.8 新增的 framework-cache、framework-observability、framework-excel 当前均为规划，未创建 Maven 子模块、未实现、未验收；不改变现有 9 个模块的构建、测试与验收结论，也不将设计目标视为实现证据。
- 三个规划模块正式落地前须各自通过评审并补齐实现、自动化测试、真实基础设施验收（适用时）、使用说明与模块元数据；实现完成后回写第1.4节状态、相应章节、模块 README 及模块划分文档，未落地不得纳入发布或装配基线。

V2.1 同步 framework-data 落地实现状态：统一建设范围内代码与 H2 自动化验证已完成，真实 MySQL 8.4 Testcontainers 验收仍待执行；V2.0 统一了 framework-data 建设范围并加入五列公共字段与审计填充设计；V1.9 补齐分页、排序与多租户数据隔离设计；V1.8 统一第6章 framework-web 的格式；V1.7 同步 framework-data 初步设计。后续各子框架实现完成后，应继续补充真实环境测试与验收记录，并同步更新本详细设计及模块 README；若实现价值高于设计，应反向更新文档，否则修正实现。 V2.2 补齐 framework-remote 与 remote-nacos 的建设设计、开源选型结论和验收基线，未改变当前代码实现状态。 V2.3 按实际实现重写第 10 章：以 Spring Cloud OpenFeign 为内部同步 HTTP 客户端，同步 Facade 登记与代理、LOCAL/DIRECT/NACOS 路由、JSON 编解码、远程错误映射与出站上下文传播；删除未落地的 framework-remote-nacos 设计，NACOS 复用官方 Nacos Discovery 与 Spring Cloud LoadBalancer，并明确服务端协议、真实 Nacos 验收、治理与可观测性尚未闭环。 V2.4 移除仅保留 Maven 与 README 的 framework-config-nacos、framework-event-rabbitmq、framework-event-rocketmq 三个空壳模块及其独立设计章节，框架子模块由 13 个收敛为 10 个；Nacos、RabbitMQ、RocketMQ 客户端由业务应用按需引入，不再预设独立框架适配模块。 V2.5 移除 framework-remote 模块及 snail.transport.* 配置、校验、测试与设计章节，框架子模块由 10 个收敛为 9 个；当前不再提供服务间同步调用 SDK，后续仅按实际场景独立评审官方客户端方案，不保留无使用需求的框架模块。 V2.6 补齐 framework-archunit 与 framework-test 的详细设计：明确规则作用域、规则目录、判定边界、使用治理与验收基线，以及测试 Profile、上下文测试辅助、元数据与装配报告测试构造器、Testcontainers 生命周期约定；未改变当前代码实现状态。 V2.7 同步 framework-security、framework-event、framework-archunit 与 framework-test 的实现状态与依赖关系，修正当前状态、测试 Profile、构造器契约同步和容器镜像校验口径，补充 12 项自动装配的偏序约束；明确真实 MySQL、Keycloak/JWKS 与 Docker 验收仍待执行。 V2.8 新增 framework-cache、framework-observability、framework-excel 三个模块的规划详细设计，并同步更新模块划分、配置前缀与模块清单；三个新模块尚未创建 Maven 子模块或形成实现，不改变现有模块已落地状态与验收结论，其中 observability 是否独立建模块须先通过薄层必要性评估，excel 底层引擎以选型门禁结论为准。
