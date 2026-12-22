# snail-platform-framework-i18n

![Java](https://img.shields.io/badge/Java-21-blue)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.3-6DB33F)
![License](https://img.shields.io/badge/License-MIT-green)

Snail Platform ERP 的业务无关国际化基础设施模块。

`framework-i18n` 统一管理语言配置、消息资源、语言标签规范化与候选 Locale 匹配、消息解析、Locale 上下文读写及异步上下文快照。它基于 Spring `MessageSource` 与 `LocaleContextHolder` 工作，不依赖 Web，也不解析 HTTP 请求头。

- 所属工程：`snail-platform-erp`
- Maven 坐标：`com.snail:snail-platform-framework-i18n:1.0.0-SNAPSHOT`
- 基础包名：`com.snail.platform.framework.i18n`
- 版本策略：继承 BOM 中的 `revision`
- License：[MIT](../../LICENSE)

## 目录

- [模块定位与作用](#模块定位与作用)
- [功能一览](#功能一览)
- [模块依赖关系](#模块依赖关系)
- [快速开始](#快速开始)
- [包结构](#包结构)
- [配置属性](#配置属性)
- [功能说明](#功能说明)
  - [配置校验与消息源](#配置校验与消息源)
  - [语言标签规范化与 Locale 匹配](#语言标签规范化与-locale-匹配)
  - [消息解析](#消息解析)
  - [Locale 上下文与异步传播](#locale-上下文与异步传播)
  - [消息资源规范](#消息资源规范)
- [依赖说明](#依赖说明)
- [职责边界](#职责边界)
- [设计约定](#设计约定)
- [构建与验证](#构建与验证)
- [License](#license)

## 模块定位与作用

`framework-i18n` 为框架模块和业务模块提供统一的国际化基础能力：

- 校验 `snail.i18n.*` 配置，应用启动阶段拒绝非法语言与资源路径；
- 创建或复用 `MessageSource`，统一管理公共消息与业务模块消息资源；
- 对语言标签进行严格的 BCP 47 规范化，按受支持语言列表匹配候选 Locale；
- 通过 `I18nMessageResolver` 统一解析消息，缺失时使用默认消息或 messageKey 兜底；
- 通过 `SnailLocaleContext` 统一读写 Spring `LocaleContextHolder`，不维护第二套 ThreadLocal；
- 提供 `LocaleContextSnapshotProvider`，将 Locale 接入 `framework-core` 的通用上下文传播 SPI。

本模块不解析 `Accept-Language`，不写 HTTP `Content-Language` 响应头，也不实现用户语言偏好持久化或租户/法人默认语言；这些职责由 Web、业务或后续能力模块承担。

## 功能一览

| 能力 | 说明 |
| --- | --- |
| 配置绑定 | `snail.i18n.default-locale`、`supported-locales`、`fallback-locale`、`message-basename` |
| 启动校验 | 校验语言标签、规范化后重复项、默认/回退语言归属及消息路径格式 |
| 消息源装配 | 创建 UTF-8、禁用系统语言回退的 `ResourceBundleMessageSource`，支持多资源 basename |
| 自定义消息源兼容 | 容器已有 `MessageSource` 时保留用户 Bean，不覆盖 |
| 自动装配顺序 | 排在 Spring Boot `MessageSourceAutoConfiguration` 之前，优先使用 `snail.i18n.*` |
| 语言标签规范化 | 严格校验 BCP 47 标签并统一输出 canonical 形式 |
| Locale 匹配 | 精确匹配 → 同语言同脚本 → 同语言，均按配置顺序，最终回退 |
| 统一消息解析 | `I18nMessageResolver` 支持当前 Locale、显式 Locale、位置参数与默认消息 |
| 缺失消息兜底 | 有默认消息时返回默认消息；无默认消息时记录 WARN 并返回 messageKey |
| Locale 上下文 | `SnailLocaleContext` 委托 Spring `LocaleContextHolder`，与 Spring MVC/Validation 同源 |
| 异步上下文传播 | 提供名为 `locale` 的 `ContextSnapshotProvider`，接入 bootstrap 的全局传播器 |
| 公共消息资源 | `messages.properties`、`messages_zh_CN.properties`、`messages_en_US.properties` 均覆盖 `CommonErrorCode` |

## 模块依赖关系

```text
snail-platform-framework-i18n
        ├── framework-core（ContextSnapshotProvider SPI）
        ├── Spring Context（MessageSource / LocaleContextHolder）
        └── Spring Boot Autoconfigure
```

- `framework-i18n` 依赖 `framework-core`，实现其通用 `ContextSnapshotProvider` 接口；
- `framework-i18n` 不依赖 `framework-bootstrap` 或 `framework-web`；`framework-bootstrap` 也不依赖 `framework-i18n`；
- 应用同时引入 `framework-bootstrap` 与 `framework-i18n` 时，bootstrap 的 `ContextPropagationAutoConfiguration` 会自动收集 `LocaleContextSnapshotProvider` Bean 并注册到全局 `ContextPropagator`；
- `pom.xml` 中声明的 `framework-bootstrap` 依赖仅为 `test` 范围，用于跨模块集成测试，不进入生产依赖闭包。

## 快速开始

### Maven 依赖

```xml
<dependency>
    <groupId>com.snail</groupId>
    <artifactId>snail-platform-framework-i18n</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

在 Monorepo 内部模块中无需声明版本号，由 `snail-platform-bom` 统一管理。

### 配置示例

```yaml
snail:
  i18n:
    default-locale: zh-CN
    supported-locales:
      - zh-CN
      - en-US
    fallback-locale: zh-CN
    message-basename: classpath:i18n/messages
```

引入依赖后 `I18nAutoConfiguration` 自动生效；不配置时使用上表默认值即可。

### 使用消息解析器

```java
String zh = resolver.resolve("snail.common.error.not-found",
        Locale.forLanguageTag("zh-CN"));
String en = resolver.resolve("snail.common.error.not-found",
        Locale.forLanguageTag("en-US"));
String missing = resolver.resolve("snail.example.not-exist");
```

业务代码、异常处理器与校验错误统一经 `I18nMessageResolver` 取文案，不直接拼接或返回原始异常消息。

## 包结构

```text
com.snail.platform.framework.i18n
├── I18nProperties                    国际化配置绑定与启动校验
├── I18nAutoConfiguration             Spring Boot 自动装配入口
├── SupportedLocaleMatcher            语言标签规范化与 Locale 候选匹配
├── I18nMessageResolver               统一消息解析入口
├── SnailLocaleContext                Spring Locale 上下文统一门面
└── LocaleContextSnapshotProvider     异步任务 Locale 上下文快照提供者
```

主要资源文件：

```text
src/main/resources/
├── i18n/
│   ├── messages.properties           基础资源（按默认语言 zh-CN 维护）
│   ├── messages_zh_CN.properties     简体中文资源
│   └── messages_en_US.properties     美式英文资源（UTF-8）
└── META-INF/spring/
    └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

## 配置属性

配置前缀：`snail.i18n`。

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `snail.i18n.default-locale` | Locale | `zh-CN` | 没有任何显式语言输入且上下文无 Locale 时使用的语言；必须是受支持 Locale |
| `snail.i18n.supported-locales` | List\<String> | `zh-CN,en-US` | 受支持语言列表；非空、严格 BCP 47、规范化后无重复，配置顺序用于同语言匹配 |
| `snail.i18n.fallback-locale` | Locale | `zh-CN` | 候选语言均不受支持时的回退语言，也是消息源默认 Locale；必须包含在 `supported-locales` 中 |
| `snail.i18n.message-basename` | String | `classpath:i18n/messages` | 消息资源 basename；多个以逗号分隔，每项必须带 `classpath:` 前缀且 basename 非空、不重复 |

### 配置校验规则

配置在启动阶段完成校验，非法配置抛出 `IllegalArgumentException`，错误信息包含配置项名称与非法值：

- `supported-locales` 不能为 null 或空列表；每项去除首尾空白后严格规范化，拒绝空值、`und`、`root`、无法规范化回读或非 canonical 的写法；
- `supported-locales` 规范化后不允许重复（例如大小写不同的同一标签），保留配置顺序；
- `default-locale`、`fallback-locale` 必须格式合法并包含在 `supported-locales` 中；
- 默认与回退 Locale 的原始配置文本会单独校验，避免 Spring 宽松转换掩盖 `en_US`、`not a tag` 等非法标签；
- `message-basename` 按逗号拆分并逐项去除首尾空白，拒绝空项、缺少 `classpath:` 前缀、空前缀后的 basename 及重复项。

### 配置示例：追加业务模块消息

```yaml
snail:
  i18n:
    message-basename: classpath:i18n/messages,classpath:i18n/finance/messages
```

业务模块使用独立路径，例如 `classpath:i18n/finance/messages`，并在应用配置中追加自己的 basename；不要复用其他模块的 `i18n/messages` 路径，避免多个模块声明同一资源路径产生冲突。

## 功能说明

### 配置校验与消息源

- `I18nProperties` 绑定 `@ConfigurationProperties(prefix = "snail.i18n")`，在初始化及创建国际化 Bean 前执行校验；
- `I18nAutoConfiguration` 通过 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 自动装配；
- 自动配置显式声明在 Spring Boot `MessageSourceAutoConfiguration` 之前；
- 容器没有自定义 `MessageSource` 时，创建 `ResourceBundleMessageSource`：使用规范化后的 basename、编码 UTF-8、`fallbackToSystemLocale=false`、`defaultLocale` 取 `fallback-locale`；
- 即使配置了 `spring.messages.basename` 或存在根级 `messages.properties`，项目仍按 `snail.i18n.*` 创建消息源；
- 容器已有用户自定义 `MessageSource` Bean 时保留用户 Bean，`I18nMessageResolver` 使用该自定义消息源解析；
- `SupportedLocaleMatcher`、`I18nMessageResolver`、`LocaleContextSnapshotProvider` 同样使用 `@ConditionalOnMissingBean`，允许应用声明同类型 Bean 替换默认实现。

### 语言标签规范化与 Locale 匹配

`SupportedLocaleMatcher` 负责语言标签规范化与候选匹配，不解析 HTTP 头。

`normalizeTag(String)` 与 `normalize(String)` 的行为：

- 拒绝 null、空白标签；
- 使用 `Locale.forLanguageTag` 解析后，拒绝空语言、`und`、`root`；
- 要求 `Locale.toLanguageTag()` 的结果与输入仅大小写不敏感地一致，并验证回读一致；
- 统一返回 canonical BCP 47 标签对应的 `Locale`，例如 `zh-CN`、`en-US`。

`match(List<Locale>)` 的行为：

- 按候选列表顺序依次尝试，每个候选内部按 `supported-locales` 配置顺序匹配；
- 匹配优先级：精确匹配 → 同语言同脚本 → 同语言；
- 第一个命中的受支持 Locale 即返回，返回值始终来自 `supported-locales`；
- 候选列表为 null、为空或全部不匹配时返回 `fallback-locale`；
- 候选 Locale 必须为合法、可规范化的 Locale，非法候选抛出 `IllegalArgumentException`，不会静默接受。

`framework-i18n` 只负责规范化与匹配；Web 层负责解析 `Accept-Language` 的 q 权重并生成候选列表，事件与远程调用跨进程边界使用 canonical BCP 47 字符串传递 Locale，接收端再复用本模块校验与匹配规则。

### 消息解析

`I18nMessageResolver` 封装 `MessageSource` 与 `I18nProperties`，提供以下重载：

| 方法 | 说明 |
| --- | --- |
| `resolve(String messageKey)` | 使用当前 Locale；上下文无 Locale 时使用 `default-locale` |
| `resolve(String messageKey, Locale locale)` | 使用指定 Locale，为 null 时按当前上下文/默认 Locale 解析 |
| `resolve(String messageKey, Locale locale, Object[] arguments)` | 支持 `MessageFormat` 位置参数 |
| `resolve(String messageKey, Locale locale, Object[] arguments, String defaultMessage)` | 缺少消息时使用默认消息 |

解析规则：

- 显式传入的非 null Locale 优先；否则读取 `SnailLocaleContext`，上下文无值时使用 `snail.i18n.default-locale`；
- 传入非 null `defaultMessage` 时，缺失消息返回默认消息；
- 未传默认消息时，内部调用 `MessageSource.getMessage` 抛出的 `NoSuchMessageException` 会被捕获，记录 WARN 日志并返回 `messageKey` 本身，不让缺失文案被升级为 500；
- 位置参数使用 Spring `MessageFormat` 约定（`{0}`、`{1}` 等），参数数组直接传递，不把已拼接结果再次交给 `MessageFormat`；
- 当前只使用 Spring 内置消息格式化能力，不引入 ICU4J；业务 messageKey 契约保持不变。

缺失消息只影响返回的 `message` 文本，不改变错误码、响应结构或 HTTP 状态；调用方也不应通过修改语言来改变这些结构。

### Locale 上下文与异步传播

`SnailLocaleContext` 是 Locale 上下文的统一门面，读写全部委托 Spring `LocaleContextHolder`，不维护独立的 `ThreadLocal`：

| 方法 | 说明 |
| --- | --- |
| `get()` | 从 `LocaleContextHolder.getLocaleContext()` 读取当前 Locale，未设置时返回 `null` |
| `getOrDefault(Locale defaultLocale)` | 当前 Context 无 Locale 时返回传入默认值 |
| `set(Locale locale)` | 写入 Spring Locale 上下文；传入 null 时清理上下文 |
| `clear()` | 调用 `LocaleContextHolder.resetLocaleContext()` 清理当前线程上下文 |

`MessageSource`、参数校验、Spring MVC 与业务读取共享同一份 Spring 上下文；不得调用 `Locale.setDefault` 修改 JVM 默认 Locale，也不得将 JVM 默认 Locale 作为请求回退来源。

`LocaleContextSnapshotProvider` 实现 `framework-core` 的 `ContextSnapshotProvider`：

- `name()` 固定返回 `"locale"`；
- `capture()` 返回当前 Locale，无上下文时为 `null`；
- `restore(Object snapshot)` 接受 Locale 或 `null`：Locale 写入当前线程上下文，`null` 清理目标线程原有 Locale；其他类型抛出 `IllegalArgumentException`；
- `clear()` 调用 `SnailLocaleContext.clear()`。

异步任务传播示例（`propagator` 由 `framework-bootstrap` 自动装配的全局 `ContextPropagator`）：

```java
var snapshot = propagator.capture(); // 在提交任务线程捕获
executor.submit(() -> {
    propagator.restore(snapshot);     // 执行线程恢复
    try {
        // 业务逻辑读取 SnailLocaleContext
    } finally {
        propagator.clear();           // finally 清理，避免线程池复用污染
    }
});
```

约定：快照在提交任务线程 `capture()`，执行线程在任务开始时 `restore()`，在 `finally` 中 `clear()`；任务执行线程不得再次 `capture()`；禁止使用 `InheritableThreadLocal` 作为线程池传播机制。恢复 `null` 快照会清理执行线程上可能残留的旧 Locale。

### 消息资源规范

消息 key 统一使用 `snail.<domain>.<scene>` 命名空间，并与 `ErrorCode.messageKey()` 保持一致。

默认资源配置：

| 文件 | 语言 | 说明 |
| --- | --- | --- |
| `i18n/messages.properties` | 默认语言基线（当前为 zh-CN） | 无区域后缀的基础资源 |
| `i18n/messages_zh_CN.properties` | 简体中文 `zh-CN` | 中文文案 |
| `i18n/messages_en_US.properties` | 美式英文 `en-US` | 英文文案 |

三个文件均为 UTF-8，key 集合保持一致且值非空。当前已补齐 `CommonErrorCode` 全部错误码的中英文文案：

| 错误码 | messageKey |
| --- | --- |
| `BAD_REQUEST` | `snail.common.error.bad-request` |
| `VALIDATION_ERROR` | `snail.common.error.validation` |
| `UNAUTHORIZED` | `snail.common.error.unauthorized` |
| `FORBIDDEN` | `snail.common.error.forbidden` |
| `NOT_FOUND` | `snail.common.error.not-found` |
| `CONFLICT` | `snail.common.error.conflict` |
| `TOO_MANY_REQUESTS` | `snail.common.error.too-many-requests` |
| `INTERNAL_ERROR` | `snail.common.error.internal` |
| `SERVICE_UNAVAILABLE` | `snail.common.error.service-unavailable` |

新增或修改错误码时，须同步更新 base、`zh_CN`、`en_US` 三份资源并保持 key 集合一致；某语言缺少 key 时 ResourceBundle 会静默回退到基础资源，不能以回退行为掩盖资源漏配。

### 归属规则：只承载公共国际化内容

本模块资源包只承载**框架公共契约**的文案（framework-core 的 `CommonErrorCode` 错误码与 `@EnumValue` 等校验注解消息），不承载任何其他模块的国际化内容：

- 其他框架模块（如 framework-web）与业务模块的文案**随各自模块自带**资源包（如 framework-web 的 `classpath:i18n/web/messages`），并通过 `snail.i18n.message-basename` 并入项目 MessageSource，不得写入本模块资源包；
- 本模块以命名空间守卫测试强制该规则：资源包中出现 `snail.common.error.*`、`snail.validation.*` 之外的 key 时测试失败。

## 依赖说明

| 依赖 | 作用域 | 用途 |
| --- | --- | --- |
| `com.snail:snail-platform-framework-core` | compile | 通用上下文快照 SPI（`ContextSnapshotProvider`） |
| `org.springframework.boot:spring-boot-autoconfigure` | compile | Spring Boot 自动装配与配置属性绑定 |
| `org.springframework:spring-context` | compile | `MessageSource`、`ResourceBundleMessageSource`、`LocaleContextHolder` |
| `org.junit.jupiter:junit-jupiter` | test | 单元测试与自动装配测试 |
| `org.assertj:assertj-core` | test | 断言 |
| `org.springframework.boot:spring-boot-test` | test | `ApplicationContextRunner` 自动装配测试 |
| `com.snail:snail-platform-framework-bootstrap` | test | 跨模块验证 Locale 快照接入全局 `ContextPropagator` |

生产代码通过 SLF4J 日志门面记录缺失消息 WARN 日志。所有第三方版本由 `snail-platform-bom` 统一管理，本模块不重复声明版本号。

## 职责边界

| 能力 | 归属模块 |
| --- | --- |
| Locale 配置、语言标签规范化、受支持 Locale 匹配 | `framework-i18n` |
| `MessageSource` 默认装配、消息解析、缺失兜底、Locale 上下文门面 | `framework-i18n` |
| Locale 上下文快照提供者（`locale` provider） | `framework-i18n` |
| 通用上下文快照 SPI、可传播快照容器 | `framework-core` |
| 应用唯一 `ContextPropagator` 装配、收集全部快照提供者 | `framework-bootstrap` |
| HTTP `Accept-Language` q 权重解析、`Content-Language` 响应头、统一异常响应 | `framework-web` |
| 用户语言偏好、租户/法人默认语言 | 后续业务/安全模块，本期未实现 |

本模块不依赖 Servlet/Web、Security、JDBC、MyBatis/Flyway、Nacos/MQ 等基础设施模块，也不包含业务 Controller 或业务消息文案。

## 设计约定

- Locale 上下文以 Spring `LocaleContextHolder` 为唯一事实源，不另建第二套 Locale 状态；
- 进程内统一使用 `Locale` 传递，跨进程边界使用 canonical BCP 47 字符串；
- 接收外部语言标签时先规范化并匹配 `supported-locales`，不直接透传请求标签作为当前 Locale；
- 异步传播以快照 + `restore`/`clear` 明确管理生命周期，不依赖线程继承；
- 公共与业务消息都经 `I18nMessageResolver` 解析，缺失文案降级为默认消息或 messageKey；
- 本模块只承载框架公共契约文案（framework-core），其他模块国际化内容随模块自带并经 basename 机制并入，不得写入本模块资源包；
- 不修改 JVM 默认 Locale，也不把 JVM 默认 Locale 当作请求回退来源。

## 构建与验证

在仓库根目录执行：

```bash
# 编译 i18n 及其依赖
mvn -B -DskipTests -pl snail-platform-framework/snail-platform-framework-i18n -am compile

# 执行 i18n 测试（含与 bootstrap 的 Locale 传播集成测试）
mvn -B -pl snail-platform-framework/snail-platform-framework-i18n -am test

# 执行全量编译
mvn -B -DskipTests compile
```

## License

本项目采用 [MIT License](../../LICENSE)。
