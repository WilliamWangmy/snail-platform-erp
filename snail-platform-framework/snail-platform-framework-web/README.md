# snail-platform-framework-web

![Java](https://img.shields.io/badge/Java-21-blue)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.3-6DB33F)
![License](https://img.shields.io/badge/License-MIT-green)

Snail Platform ERP 的 Servlet MVC 通用 HTTP 适配层模块。

`framework-web` 把 `framework-core` 与 `framework-i18n` 的通用契约映射为统一的 HTTP 行为：请求语言协商与 Locale 上下文绑定、MVC LocaleResolver 桥接、统一异常处理与错误响应、请求链路追踪入口适配及过滤器自动装配。它不是网关、鉴权中心或 BFF，不包含任何业务 Controller，也不负责认证、鉴权或权限判断。

- 所属工程：`snail-platform-erp`
- Maven 坐标：`com.snail:snail-platform-framework-web:1.0.0-SNAPSHOT`
- 基础包名：`com.snail.platform.framework.web`
- 版本策略：继承 BOM 中的 `revision`
- License：[MIT](../../LICENSE)

## 目录

- [模块定位与作用](#模块定位与作用)
- [功能一览](#功能一览)
- [模块依赖关系](#模块依赖关系)
- [快速开始](#快速开始)
- [包结构](#包结构)
- [功能说明](#功能说明)
  - [语言协商与 LocaleResolver 桥接](#语言协商与-localesolver-桥接)
  - [统一异常处理与错误响应](#统一异常处理与错误响应)
  - [错误写出器（供安全入口复用）](#错误写出器供安全入口复用)
  - [请求链路追踪](#请求链路追踪)
  - [过滤器顺序与派发类型](#过滤器顺序与派发类型)
  - [自定义与覆盖](#自定义与覆盖)
- [依赖说明](#依赖说明)
- [职责边界](#职责边界)
- [设计约定](#设计约定)
- [构建与验证](#构建与验证)
- [License](#license)

## 模块定位与作用

`framework-web` 是所有 Servlet MVC 应用、平台服务与 BFF 共用的 HTTP 适配层：

- 解析 `Accept-Language`（q 权重降序、稳定排序、q=0 剔除、通配符与非法项处理），经 `framework-i18n` 的 `SupportedLocaleMatcher` 匹配受支持语言，结果通过 `SnailLocaleContext` 单次写入；
- 在响应头写入 `Content-Language`（canonical BCP 47 标签），并注册 MVC `LocaleResolver` 桥接，使 DispatcherServlet 沿用过滤器解析结果，不重复解析请求头；
- 通过 `@RestControllerAdvice` 统一捕获业务异常、参数校验异常与框架级异常，映射稳定错误码与 HTTP 状态，本地化 message 后返回 `ApiResponse` 错误结构；
- 提供 `SnailErrorWriter` 错误写出器，供 `framework-security` 的 401/403 入口复用，保证与 MVC 异常响应结构一致；
- 提供 `TraceFilter`，校验并沿用上游 traceId、写入 MDC 与响应头，响应体 `ApiResponse.traceId` 同源。

本模块不混入 WebFlux、Gateway、RPC、消息队列、持久化或业务规则实现；统一成功响应包装、文件下载辅助、OpenAPI 文档与可观测接入属于后续增强（P1），首期不引入。

## 功能一览

| 能力 | 说明 |
| --- | --- |
| Accept-Language 解析 | q 权重解析、权重降序稳定排序、q=0 剔除、通配符接受默认语言、非法项忽略 |
| 语言协商过滤器 | 无显式候选→default-locale，显式候选均不支持→fallback-locale |
| Content-Language | 响应头写入最终 Locale 的 canonical BCP 47 标签（如 `zh-CN`） |
| MVC LocaleResolver 桥接 | 以 bean 名 `localeResolver` 注册，DispatcherServlet 沿用过滤器的解析结果 |
| 统一异常处理 | 业务异常、参数校验、框架级异常与未处理异常统一映射为 `ApiResponse` 错误响应 |
| 校验错误明细 | 字段级错误置于 `data.errors[]`（字段路径、稳定错误码、本地化消息） |
| 错误写出器 | 供安全入口 401/403 复用，与 MVC 异常响应结构一致 |
| 链路追踪 | 校验/沿用上游 traceId（多条同名请求头仅取首条）、写 MDC、响应头与响应体 traceId 同源，ERROR/ASYNC 派发复用同一标识 |
| 上下文清理 | 语言与 trace 上下文在正常、异常、错误派发与异步派发后均清理 |
| 自动装配 | Servlet Web 环境自动生效；默认 Bean 均可被应用自定义实现替换（LocaleResolver 遵循 Boot 的 `localeResolver` Bean 名约定） |
| 消息资源自带 | 错误文案随本模块携带，basename 经贡献器自动并入项目 MessageSource |

## 模块依赖关系

```text
snail-platform-framework-web
        ├── framework-core（ApiResponse、ErrorCode、SnailException、TraceContext、JsonUtils）
        ├── framework-i18n（I18nMessageResolver、SupportedLocaleMatcher、SnailLocaleContext）
        └── spring-boot-starter-web（Servlet MVC、过滤器、异常解析）
```

- `framework-web` 依赖 `framework-core` 与 `framework-i18n`，复用其响应契约、错误码、语言匹配与消息解析能力，不复制语言匹配规则、不维护第二套 Locale 状态；
- `framework-bootstrap` 不依赖 `framework-web`；应用同时引入时，bootstrap 先完成模块装配校验，web 装配随后注册过滤器与异常出口；
- `pom.xml` 中 `spring-boot-starter-test`、`spring-boot-webmvc-test`、`spring-boot-starter-validation` 仅为 `test` 范围，用于 MockMvc 集成测试，不进入生产依赖闭包。

## 快速开始

### Maven 依赖

```xml
<dependency>
    <groupId>com.snail</groupId>
    <artifactId>snail-platform-framework-web</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

在 Monorepo 内部模块中无需声明版本号，由 `snail-platform-bom` 统一管理。

### 生效条件

引入依赖并保证 Servlet Web 环境（`spring-boot-starter-web`）与 `framework-i18n` 存在时，`WebAutoConfiguration` 自动生效：

- 注册 `TraceFilter` 与 `LocaleFilter`（`FilterRegistrationBean`，覆盖 REQUEST/ERROR/ASYNC 派发，两个过滤器在这些派发中均执行 `doFilterInternal`）；
- 注册名为 `localeResolver` 的 `SnailLocaleContextResolver`；
- 注册 `SnailErrorWriter` 与 `GlobalWebExceptionHandler`。

语言协商行为受 `framework-i18n` 的 `snail.i18n.*` 配置控制，本模块自身无独立配置前缀。

### 业务代码接入

Controller 显式返回 `ApiResponse`，业务拒绝抛 `BizException`/`SnailException`（携带错误码与占位参数），不需要自行拼接错误响应：

```java
@GetMapping("/order/{id}")
public ApiResponse<OrderDto> getOrder(@PathVariable Long id) {
    OrderDto order = orderService.require(id); // 不存在时抛 BizException.notFound("order", id)
    return ApiResponse.success(order);
}
```

```java
throw new BizException(CustomErrorCode.ORDER_CONFLICT, orderNo); // 409 + 本地化消息 "订单 {0} 已存在"
```

## 包结构

```text
com.snail.platform.framework.web
├── WebFilterOrder                     过滤器顺序常量（Trace -300 / Locale -104）
├── i18n/                              语言协商
│   ├── AcceptLanguageParser           Accept-Language 解析（q 权重、通配符、非法项）
│   ├── LocaleFilter                   语言协商过滤器（默认/回退、Content-Language、清理）
│   ├── SnailLocaleContextResolver     MVC LocaleResolver 桥接（bean 名 localeResolver）
│   └── WebAutoConfiguration           Spring Boot 自动装配入口
├── error/                             统一错误出口
│   ├── WebErrorCode                   Web 框架级稳定错误码（400/405/406/413/415）
│   ├── FieldErrorItem                 字段级校验错误明细项
│   ├── ValidationErrorDetails         data.errors[] 校验明细结构
│   ├── GlobalWebExceptionHandler      @RestControllerAdvice 统一异常处理器
│   └── SnailErrorWriter               统一错误写出器（供安全入口复用）
└── trace/                             请求链路追踪
    └── TraceFilter                    traceId 校验/生成、MDC 绑定、响应头同步
```

自动装配入口：

```text
src/main/resources/META-INF/spring/
└── org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

消息资源（随本模块自带）：

```text
src/main/resources/i18n/web/
├── messages.properties               基础资源（按默认语言 zh-CN 维护）
├── messages_zh_CN.properties         简体中文资源
└── messages_en_US.properties         美式英文资源（UTF-8）
```

三个文件覆盖 `WebErrorCode` 全部错误码文案，key 集合保持一致且值非空；不把框架文案写入 `framework-i18n` 的公共资源包，也不占用业务模块的 `i18n/<module>/messages` 路径。

## 功能说明

### 语言协商与 LocaleResolver 桥接

`AcceptLanguageParser` 解析规则：

- 按逗号拆项，解析语言标签与 q 权重，缺省 q=1；q 值符合 RFC 9110 qvalue 语法（`0`、`0.xxx` 至多三位小数、`1`、`1.000`）；
- 按 q 从高到低稳定排序，同 q 保持原顺序；q=0 表示明确不接受，不作为候选；
- 通配符 `*` 表示接受默认语言，不产生候选；
- 畸形标签、非法或重复 q 值的整项忽略，不得把非法项当成显式不支持的语言；
- 候选标签统一规范化为 canonical BCP 47 Locale（如 `zh-cn` → `zh-CN`）；
- 多条 `Accept-Language` 请求头按 Servlet 语义等价于逗号连接后的单值参与解析。

`LocaleFilter` 处理流程：

1. OPTIONS 预检请求跳过语言解析，仍保证上下文清理；
2. 没有请求头、请求头空白或没有有效显式候选时使用 `snail.i18n.default-locale`；
3. 存在显式候选但均无法匹配 `supported-locales` 时，由 `SupportedLocaleMatcher` 回退 `fallback-locale`；
4. 解析结果通过 `SnailLocaleContext.set(locale)` 单次写入（与 Spring MVC/Validation 共用 `LocaleContextHolder`）；
5. 响应头 `Content-Language` 写入最终 Locale 的 canonical BCP 47 标签；
6. 正常或异常结束均在 finally 中清理 Locale 上下文；
7. `REQUEST`/`ERROR`/`ASYNC` 派发均执行上述协商与清理（`shouldNotFilterErrorDispatch()`/`shouldNotFilterAsyncDispatch()` 返回 `false`，与 `FilterRegistrationBean` 的派发类型注册一致）。

`SnailLocaleContextResolver` 实现框架的 `LocaleContextResolver` 并以 bean 名 `localeResolver` 注册（DispatcherServlet 仅按该名称查找解析器），使 DispatcherServlet 沿用 LocaleFilter 已选定的 Locale，避免默认解析器再次解析并覆盖上下文；过滤器未运行的场景（如静态资源）回退 default-locale。应用替换解析器须注册名为 `localeResolver` 的 Bean（与 Spring Boot MVC 自动配置的退让条件一致）：此时本框架桥接与 Boot 默认解析器同时让位；其他名称的同类型 Bean 不会被 DispatcherServlet 优先使用，桥接仍以 `localeResolver` 名称注册。

### 统一异常处理与错误响应

`GlobalWebExceptionHandler` 的异常映射：

| 异常场景 | HTTP 状态 | 错误码 |
| --- | --- | --- |
| 业务异常（`BizException`/`SnailException`） | 按异常定义 | 业务错误码与消息 key |
| 参数校验失败（`@Valid`/`@Validated`） | 400 | `snail.common.error.validation` |
| 参数缺失（查询参数、请求头、Cookie、矩阵变量）、类型不匹配、请求体无法解析 | 400 | `snail.web.error.malformed-request` |
| 资源不存在（静态资源/无处理器） | 404 | `snail.common.error.not-found` |
| 请求方法不支持 | 405 | `snail.web.error.method-not-allowed` |
| 无法产生可接受的响应 | 406 | `snail.web.error.not-acceptable` |
| 上传内容超过大小限制 | 413 | `snail.web.error.payload-too-large` |
| 媒体类型不支持 | 415 | `snail.web.error.unsupported-media-type` |
| 未处理异常 | 500 | `snail.common.error.internal` |

响应契约与约束：

- 响应体统一为 core 的 `ApiResponse`：`code` 为稳定错误码、`message` 经 `I18nMessageResolver` 按当前 Locale 解析、`traceId` 与响应头 `X-Trace-Id` 同源、`Content-Language` 与 LocaleFilter 解析结果一致；
- 字段级校验明细置于 `data.errors[]`（`ValidationErrorDetails`/`FieldErrorItem`），仅包含字段路径、稳定错误码与本地化消息，不回传敏感的被拒绝值；稳定错误码优先取注解消息 key（如 `snail.validation.enum-value`），否则取约束短名（如 `NotBlank`）；
- 消息按两层解析：优先使用项目 `MessageSource`；项目资源缺 key 时回退约束注解的本地化默认文案（如 Hibernate Validator 内置文案），仍未命中或模板无法解析时返回稳定错误码，不返回原始模板、堆栈或敏感值；
- 禁止返回异常原始 message、堆栈、SQL、类名或内部路径；4xx 记录 WARN，5xx 记录 ERROR（含 traceId 与堆栈）。
- 稳定错误码从约束的原始消息模板（`ConstraintViolation.getMessageTemplate()`）提取注解消息 key，因此 `@Valid` 绑定校验、`@Validated` AOP 方法校验与请求参数校验三条路径口径一致；缺失路径变量（`MissingPathVariableException`）属于服务端配置错误，不按 400 处理，走未处理异常 500 兜底。

### 错误写出器（供安全入口复用）

认证与授权失败发生在 Security 过滤链中，`@RestControllerAdvice` 无法捕获。`SnailErrorWriter` 提供与 MVC 异常一致的错误构造与写出能力（HTTP 状态、稳定错误码、本地化 message、traceId、Content-Language）：

```java
private final SnailErrorWriter errorWriter;

public void commence(HttpServletRequest request, HttpServletResponse response,
                     AuthenticationException ex) throws IOException {
    errorWriter.write(response, CommonErrorCode.UNAUTHORIZED);
}
```

本模块只提供错误输出能力，不负责认证、鉴权或权限判断。

### 请求链路追踪

`TraceFilter` 的行为：

- 从 `X-Trace-Id` 请求头接收 traceId，经 `TraceIdGenerator.resolveIncoming` 校验（8-64 位字母、数字与连字符）：合法沿用、缺失或非法生成新值，不无条件信任客户端输入；多条同名请求头仅取首条参与校验（`ServletRequest.getHeader` 语义），首条非法即生成新值，不回退读取后续值；
- 写入 `TraceContext` 与日志 MDC，并同步写入响应头 `X-Trace-Id`（先于过滤器链执行，成功、失败与异常响应均携带）；
- 响应体 `ApiResponse.traceId` 与响应头同源；
- finally 中清理 ThreadLocal 与 MDC，防止线程复用串号；
- 首次解析出的 traceId 保存在请求属性（`TraceFilter.TRACE_ID_ATTRIBUTE`）中；`REQUEST`/`ERROR`/`ASYNC` 派发复用同一标识，不重新生成、不覆盖响应头，响应体 `ApiResponse.traceId` 与响应头始终同源；`finally` 只清理线程上下文（`TraceContext`/MDC），不删除请求属性。

SSE、异步导出等跨线程场景须由使用方通过 `framework-bootstrap` 的全局 `ContextPropagator` 捕获、恢复并清理上下文，禁止依赖 `InheritableThreadLocal`。

### 过滤器顺序与派发类型

过滤器顺序固定为：

```text
TraceFilter(-300) → RequestContextFilter(-105, Boot 内置) → LocaleFilter(-104) → Security(-100) → MVC
```

- 顺序通过 `FilterRegistrationBean` 显式声明，不依赖 Bean 注册顺序；
- 两个过滤器均注册 REQUEST/ERROR/ASYNC 派发类型，并在这些派发中实际执行 `doFilterInternal`（覆盖 `shouldNotFilterErrorDispatch()`/`shouldNotFilterAsyncDispatch()` 返回 `false`）；所有退出路径保证上下文清理。LocaleFilter 在 ERROR/ASYNC 派发中按请求头重新协商 Locale 并写 `Content-Language`；TraceFilter 在 ERROR/ASYNC 派发中复用首次解析的 traceId；
- LocaleFilter 必须早于 Security 过滤链，保证 401/403 错误响应可按请求 Locale 本地化；
- LocaleFilter 必须晚于 Boot 的 RequestContextFilter：Framework 7 的 `RequestContextFilter` 在入口以 `request.getLocale()` 初始化 `LocaleContextHolder`，LocaleFilter 在其后运行并用协商结果覆盖，成为 Locale 的唯一事实源。

### 消息资源与 basename 自动并入

本模块错误文案由自带的 `classpath:i18n/web/messages` 资源包提供，并通过 `WebMessageBasenameContributor`（`BeanFactoryPostProcessor`）在 Bean 定义阶段把该 basename 追加到 `snail.i18n.message-basename`，借助 framework-i18n 的多 basename 机制并入项目唯一的 MessageSource：

- 应用已配置 basename 时在配置值之后追加（`ResourceBundleMessageSource` 按顺序解析，前面的 basename 优先，应用可在自己的资源包中覆盖框架文案）；
- 应用未配置时提供完整默认值 `classpath:i18n/messages,classpath:i18n/web/messages`，与 framework-i18n 默认保持一致；
- 已包含 web basename 时不重复追加，保证幂等；判断方式为按逗号拆分、逐项去除首尾空白后精确匹配（允许配置中带空格的写法），名称相近的其他 basename（如 `classpath:i18n/web/messages-v2`）不会被误判为已包含；
- 仅在 Servlet Web 应用生效，不影响非 Web 环境。

消息 key 统一使用 `snail.web.error.*` 命名空间；`snail.common.error.*` 与 `snail.validation.*` 等框架公共文案仍由 framework-i18n 公共资源包承载。

### 自定义与覆盖

自动装配的默认 Bean 均使用 `@ConditionalOnMissingBean`，应用可自定义同类型 Bean 替换，装配自动让位。LocaleResolver 是例外：遵循 Spring Boot 的按名约定，仅名为 `localeResolver` 的 Bean 参与退让（与 Boot 4 的 `WebMvcAutoConfiguration` 一致）：

| 自定义目标 | 方式 |
| --- | --- |
| MVC LocaleResolver | 声明名为 `localeResolver` 的自定义 `LocaleResolver`/`LocaleContextResolver` Bean，桥接与 Boot 默认解析器同时让位；其他名称的同类型 Bean 与 Boot 语义一致，不会被 DispatcherServlet 优先使用 |
| 校验/异常处理逻辑 | 声明自定义 `GlobalWebExceptionHandler` Bean |
| 错误写出器 | 声明自定义 `SnailErrorWriter` Bean |
| 过滤器实现 | 声明自定义 `TraceFilter`/`LocaleFilter` Bean，注册包装用户实现 |
| 过滤器注册 | 注册名为 `snailTraceFilterRegistration`/`snailLocaleFilterRegistration` 的 `FilterRegistrationBean`，完整接管顺序与派发类型 |

统一成功响应包装（`ResponseBodyAdvice`）、文件下载辅助、OpenAPI 与可观测属于后续增强（P1），首期不引入、不阻塞。

## 依赖说明

| 依赖 | 作用域 | 用途 |
| --- | --- | --- |
| `com.snail:snail-platform-framework-core` | compile | 响应契约、错误码、异常基类、traceId 工具、JSON 工具 |
| `com.snail:snail-platform-framework-i18n` | compile | 语言匹配、消息解析、Locale 上下文门面 |
| `org.springframework.boot:spring-boot-starter-web` | compile | Servlet MVC、过滤器、异常解析 |
| `org.springframework.boot:spring-boot-starter-test` | test | JUnit、AssertJ、MockMvc、Spring Test |
| `org.springframework.boot:spring-boot-webmvc-test` | test | `@AutoConfigureMockMvc` 测试自动装配 |
| `org.springframework.boot:spring-boot-starter-validation` | test | 运行时校验实现（校验链路测试） |

所有第三方版本由 `snail-platform-bom` 统一管理，本模块不重复声明版本号。

## 职责边界

| 能力 | 归属模块 |
| --- | --- |
| 语言标签规范化、受支持 Locale 匹配、消息解析 | `framework-i18n` |
| 统一响应模型 `ApiResponse`、`ErrorCode`/`SnailException` 契约 | `framework-core` |
| HTTP 语言协商、`Content-Language`、统一异常响应、trace 入口适配 | `framework-web` |
| 认证、JWT、权限点、租户/法人上下文 | `framework-security` 与 IAM（复用 `SnailErrorWriter` 输出错误） |
| 路由、限流熔断、灰度、WAF、跨域治理 | APISIX/Nginx/Sentinel 网关层 |
| 页面聚合、字段裁剪、导出打印 | BFF admin/mobile |
| 跨进程 Locale/traceId 传播载体 | `framework-event` |

本模块不包含业务 Controller、不解析业务规则，也不依赖持久化、消息队列或注册中心。

## 设计约定

- Locale 上下文以 Spring `LocaleContextHolder` 为唯一事实源，经 `SnailLocaleContext` 单次写入，不维护第二套 Locale 状态；
- 请求语言本期唯一来源为 `Accept-Language`，跨进程传播由 framework-event 按 canonical BCP 47 字符串处理；
- 异常只携带错误码与占位参数，文案由本模块按 Locale 解析填充，禁止拼接错误响应体；
- 模块错误文案随模块自带（`i18n/web/messages`），经 `snail.i18n.message-basename` 并入项目 MessageSource，不把框架文案写入 framework-i18n 公共资源包，也不占用业务模块资源路径；
- 响应不泄漏异常堆栈、SQL、类名、内部路径或被拒绝的敏感值；
- traceId 限制长度与字符集，不无条件信任客户端输入；
- 除 LocaleResolver 按 Spring Boot 约定以名为 `localeResolver` 的 Bean 为准外，默认 Bean 全部 `@ConditionalOnMissingBean`，不覆盖应用自定义的 MessageSource、Filter、ControllerAdvice 与错误写出器；
- 过滤器顺序通过 `FilterRegistrationBean` 显式固定，不依赖 Bean 注册顺序；
- 跨线程场景使用 `ContextPropagator` 快照传播，禁止 `InheritableThreadLocal`。

## 构建与验证

在仓库根目录执行：

```bash
# 编译 web 及其依赖
mvn -B -DskipTests -pl snail-platform-framework/snail-platform-framework-web -am compile

# 执行 web 测试（解析器/过滤器单测 + MockMvc 真实 MVC 链路集成测试）
mvn -B -pl snail-platform-framework/snail-platform-framework-web -am test

# 执行全量编译
mvn -B -DskipTests compile
```

测试覆盖：Accept-Language 解析器与 LocaleFilter/桥接/错误写出器单元测试、`TraceFilterTest`（ERROR/ASYNC 复用首次 traceId、多值请求头仅取首条、上下文清理）、`LocaleFilterTest`（ERROR/ASYNC 派发、多条 Accept-Language 请求头合并）、自动装配条件与 Bean 覆盖测试（`WebApplicationContextRunner`，含 `WebMvcAutoConfiguration` 共同装配时的 LocaleResolver 退让验证与 basename 精确匹配）、以及基于 `@SpringBootTest + MockMvc` 的真实 MVC 链路集成测试（语言协商、trace 同源、各异常场景含缺失请求头/Cookie、`@Valid` 与 `@Validated` 校验稳定错误码、zh/en 本地化与上下文清理）。

## License

本项目采用 [MIT License](../../LICENSE)。
