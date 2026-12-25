# Snail Platform 框架可观测性薄适配

本模块提供可观测性公共约定与可选适配：稳定 MDC 字段、显式日志脱敏入口、`traceId` 统一读取与回退、core 上下文快照提供者、低基数 Micrometer 指标辅助，以及条件化健康项。它只做薄层适配，不引入日志/指标/追踪后端，也不自动埋点。

## 定位与边界

- **做**：定义与 core 一致的 MDC 字段名；提供幂等的 MDC 作用域；对敏感键和典型卡号/证件号模式提供可复用的脱敏入口；在官方 Span 存在时读取其 `traceId`/`spanId`，否则回退 core `TraceContext`；按 `snail.<domain>.<metric>` 与白名单标签计数、计时；报告本模块薄层启用状态。
- **不做**：不提供 exporter、collector、appender 或 Java Agent，不创建 Span、不采样、不导出；不替换用户的 `MeterRegistry`、`Tracer`、其他 `HealthIndicator`，也不创建 `MeterRegistry` 或 `Tracer`；不自动脱敏任意日志，不自动为全部指标埋点。
- **不自动接线 Web**：现有 `framework-web` 的 `TraceFilter` 不会自动接入官方 Span，本模块也不修改它。需要统一 `traceId` 的调用方须显式使用 `SnailTraceBridge`，详见下文。
- 只操作既有 SLF4J MDC 与 core `TraceContext`，不新建 `ThreadLocal`。

## 依赖与自动装配

- 编译与运行基线：Java 21、Spring Boot 4.1.3（由工程 BOM/父工程管理）。
- 必需依赖：`framework-core`、`spring-boot-autoconfigure`、`slf4j-api`。MDC 的具体实现由应用日志绑定提供（测试仅用 `logback-classic`）。
- 可选依赖（均为 `optional=true`）：`micrometer-core`、`spring-boot-actuator`、`spring-boot-health`（Spring Boot 4 的健康契约在独立制品中）。未引入 Micrometer Tracing 或 OpenTelemetry 依赖；官方 Tracer/Span 只通过反射按需探测。
- 应用以坐标 `com.snail:snail-platform-framework-observability` 引入模块依赖（版本随工程 BOM/父工程管理）。自动装配入口为 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`，包含三个配置类；引入依赖即可生效，无需 `@EnableXxx` 或额外 starter。

| 自动装配 | 生效条件 | 默认注册的 Bean |
| --- | --- | --- |
| `SnailObservabilityAutoConfiguration` | `snail.observability.enabled=true`（默认）；绑定 `SnailObservabilityProperties` | `SensitiveDataMasker`、`SnailTraceBridge`、`TraceContextSnapshotProvider` |
| `SnailObservabilityMetricsAutoConfiguration` | 类路径存在 `MeterRegistry`；总开关及 `metrics.enabled` 为 `true`；容器存在唯一或 primary 的 `MeterRegistry` 候选 | `SnailMetrics`（使用该注册表，并附加已解析服务名的常量 `service` 标签） |
| `SnailObservabilityHealthAutoConfiguration` | 类路径存在 `HealthIndicator`；总开关及 `health.enabled` 为 `true` | `SnailObservabilityHealthIndicator` |

- 总开关 `enabled=false` 时上述装配全部退出，本模块不注册任何 Bean（包括属性对象），不产生副作用。单独关闭某个子开关只停用对应能力。
- 每个 `@Bean` 都有 `@ConditionalOnMissingBean`：应用声明同类型 Bean 时默认实现退让。`SensitiveKeyProvider` Bean 会被聚合用于扩展脱敏键，其他 `HealthIndicator` 与本模块健康项共存。
- 指标与健康自动装配另排在核心装配之后；指标装配还排在 Boot 的 `MetricsAutoConfiguration`、`CompositeMeterRegistryAutoConfiguration` 之后。缺少 Micrometer 或健康契约时只跳过对应能力，不影响其余能力启动。
- 应用自行提供 `MeterRegistry` 或官方 `Tracer` 时，本模块只读取使用，不创建、不替换。存在多个非 primary 的 `MeterRegistry` 时，本模块不注册默认 `SnailMetrics`。

## 配置

前缀为 `snail.observability`。所有布尔开关默认开启。

| 配置键 | 默认值 | 说明 |
| --- | --- | --- |
| `enabled` | `true` | 总开关；`false` 时本模块不注册任何 Bean |
| `service-name` | 未配置（`null`） | 显式逻辑服务名；`null`/空白视为未配置；非空值去首尾空白后校验 |
| `logging.mask-enabled` | `true` | 默认脱敏入口是否执行脱敏；`false` 时入口仍可用但原样返回 |
| `metrics.enabled` | `true` | 是否注册默认 `SnailMetrics`（仍需类路径与唯一注册表条件） |
| `health.enabled` | `true` | 是否注册默认健康项（仍需健康契约类存在） |

- 逻辑服务名解析顺序：显式 `service-name` → `spring.application.name`（去首尾空白，非空白才采用）→ 字面量 `application`。最终值必须匹配 `[A-Za-z0-9][A-Za-z0-9._-]{0,63}`，否则抛出 `IllegalArgumentException`；属性绑定阶段校验显式值，`spring.application.name` 在创建指标/健康项时按同规则校验。非法值会阻止相应装配启动，而不是写入指标标签或健康详情。
- 服务名用于 `SnailMetrics` 的常量 `service` 标签和健康详情 `service`；合法值不代表指标后端可用。

## 使用方式

### MDC 字段与作用域

`SnailMdcFields` 复用 core 常量并补充稳定字段名：`traceId`、`spanId`、`module`、`tenantId`、`logicalService`、`stage`。其中 `spanId`、`stage` 为本模块新增约定，其余与 core `SnailMdcKeys` 相同；常量只约定名称，不自动写入值。

```java
try (SnailMdcContext.Scope ignored = SnailMdcContext.open(Map.of(
        SnailMdcFields.MODULE, "order",
        SnailMdcFields.STAGE, "dispatch"))) {
    // 当前线程在作用域内可读取这些 MDC 字段。
}
// 退出后按进入前的值恢复；原来不存在的键被移除。
```

- `SnailMdcContext.open(Map<String, String>)` 只操作既有 SLF4J MDC；`Scope.close()` 幂等，支持嵌套。
- 空白值或 `null` 值在作用域内移除对应键；空白键名被忽略；`null`/空 Map 为无副作用空作用域。
- 不生成 `traceId`，不自动从桥接或官方追踪复制字段，需要调用方传值。

### traceId 读取、回退与单向同步

```java
// 默认装配提供 SnailTraceBridge Bean；非 Bean 场景可直接 new SnailTraceBridge()。
String traceId = bridge.syncToCore();       // 官方 Span 优先；没有官方值时保留 core 现值；都无则清理并返回 null
String spanId = bridge.currentSpanId();     // 仅官方 Span 的 spanId，没有时为 null
boolean official = bridge.hasOfficialSpan(); // 是否存在带有效 traceId 的官方 Span
```

- `SnailTraceBridge.currentTraceId()`：读取官方 Span 的非空白 `traceId`；没有时回退 core `TraceContext.get()`（非空白才返回），两者都没有返回 `null`。
- `syncToCore()`：把上述结果单向写入 core `TraceContext`（同时写入 MDC `traceId`）。没有官方 `traceId` 时不会覆盖已有 core 值，不会生成新 ID。之后依赖 core `TraceContext` 的日志与框架传播可沿用该 `traceId`。
- `currentSpanId()` 只返回官方 Span 的 `spanId`，不用 core 值填充；`spanId` 不会由读取或同步自动写入 MDC。需要日志携带时，调用方可把 `currentSpanId()` 放入 `SnailMdcContext.open(...)`；无值时该键被省略。
- `clear()` 只清理 core `TraceContext` 及其 MDC `traceId`，不结束官方 Span、不修改官方 `spanId`；官方值仍可再次读取或同步。调用退出时仍应自行清理 core 上下文，避免线程复用残留。
- 默认构造和自动装配 Bean 都通过反射探测官方上下文：优先读取可选 `io.micrometer.tracing.Tracer` Bean 的 `currentSpan()`，否则尝试 OpenTelemetry 静态当前 Span；类缺失、无候选 Bean、多个候选、实现不兼容、读取异常或结果为空时视为没有官方上下文。`forTracer(Object)` 可显式传入官方 Tracer 对象（如测试替身或非自动探测场景），公共签名不暴露第三方 Tracer/Span 类型。
- 桥接只读取与单向同步，不创建或结束 Span，不进行 HTTP 提取/注入，不导出、不采样。

### 异步上下文快照

`TraceContextSnapshotProvider` 实现 core 的 `ContextSnapshotProvider`，稳定名称为 `traceContext`：`capture()` 捕获 core `traceId`，`restore(Object)` 仅恢复字符串快照（其他类型按空上下文清理），`clear()` 清理 core `traceId` 与 MDC `traceId`。默认装配会注册该 Bean；接入 core 上下文传播（例如显式注册到 `ContextPropagator`）后可跨线程恢复/清理：

```java
ContextPropagator propagator = new ContextPropagator();
propagator.register(new TraceContextSnapshotProvider());
ContextPropagator.Snapshot snapshot = propagator.capture(); // 捕获当前 core traceId
// 工作线程：propagator.restore(snapshot) 恢复；propagator.restore(null) 清理。
```

- 只覆盖 core `traceId` 快照，不新建 `ThreadLocal`。官方 Span 的跨线程传播由官方追踪组件负责；启用官方追踪时应先 `syncToCore()`，再使用框架的上下文传播。
- 本模块只注册提供者 Bean，不修改 core 的 `ContextPropagator`，也不自动包裹线程池或任务提交。

### 日志脱敏

```java
String masked = masker.mask("password", rawValue);      // 默认 MASK 模式返回固定 "***"
String detail = masker.mask("remark", rawValue);        // 普通键值仅替换命中的卡号/证件号片段
String omitted = masker.mask("pin", rawValue);          // 省略模式命中时返回 null
```

- 默认装配的 `SensitiveDataMasker` 使用 `logging.mask-enabled` 作为启用状态，默认模式为 `MASK`；切换为 `OMIT` 可通过 `withMode(SensitiveDataMasker.Mode.OMIT)` 或自行声明同类型 Bean。`withMode(...)`、`withExtraSensitiveKeys(...)` 返回新实例，不修改原实例。
- 内置敏感键在忽略大小写及 `-`、`_`、`.`、空白后匹配：`password`、`passwd`、`secret`、`token`、`access_token`、`refresh_token`、`authorization`、`cookie`、`set-cookie`。字段名完整等于敏感键或以敏感键结尾（如 `X-Auth-Token`）即按敏感键处理。
- 敏感键在 `MASK` 模式下整体替换为 `"***"`（不保留原值长度），在 `OMIT` 模式下返回 `null`。普通键值仅替换命中的 18 位/15 位居民身份证和 16–19 位银行卡片段，保留末尾 4 位字母数字、其余字母数字替换为 `*`、分隔符原样保留；`OMIT` 模式下命中片段则整值返回 `null`。
- `null` 或空串原样返回；空键名只做值模式识别；`enabled=false` 时入口原样返回。脱敏不修改入参、不打印日志或原值，由日志/审计/异常组装方显式调用，不拦截第三方日志输出。
- 业务可声明 `SensitiveKeyProvider` Bean（返回额外键名集合），核心装配会聚合所有提供者并采用同一归一化与匹配规则；也可用 `new SensitiveDataMasker(enabled, extraKeys, mode)` 直接构造。

### 低基数指标

```java
enum OrderOperation { CREATE, CANCEL }

SnailMetricTag operation = SnailMetricTag.of(SnailMetricTagKey.OPERATION, OrderOperation.CREATE);
SnailMetricTag result = SnailMetricTag.of(SnailMetricTagKey.RESULT, "SUCCESS", Set.of("SUCCESS", "FAILED"));
metrics.increment("order", "create.attempt", operation, result);             // snail.order.create.attempt
metrics.record("order", "create.duration", Duration.ofMillis(25), operation, result);
```

- `SnailMetrics` 使用应用提供的 `MeterRegistry`，默认装配的实例自动附加 `service=<解析后的服务名>` 标签；`new SnailMetrics(registry)` 不附加，`new SnailMetrics(registry, serviceName)` 在服务名非空白时附加。未注册默认 `SnailMetrics`（例如无注册表或开关关闭）时不能从容器注入它，可直接构造使用。
- 指标名必须是 `snail.<domain>.<metric>`：`domain` 为小写字母开头的小写字母数字；`metric` 为点分小写段。提供 `increment(domain, metric, tags...)`、`increment(domain, metric, amount, tags...)` 与 `record(domain, metric, duration, tags...)`；非法名称、非有限或负增量、负时长、空耗时、空标签元素、重复标签键（含与自动 `service` 冲突）都会在写入注册表前被拒绝。
- 标签键只能是 `SnailMetricTagKey` 的 `MODULE`、`OPERATION`、`RESULT`、`PROVIDER`（写入名分别为 `module`、`operation`、`result`、`provider`），不存在 `traceId`、`tenant`、`user` 等键。标签值只能由枚举常量（`SnailMetricTag.of(key, enumValue)`）或业务显式声明的有限白名单（`SnailMetricTag.of(key, value, allowedValues)`）生成，并需符合 `[A-Za-z0-9][A-Za-z0-9._-]{0,63}`；不在白名单内的动态值直接拒绝。
- 助手不自动注册或预热任何指标，只在实际调用时向传入注册表创建 Counter/Timer；不复制、不重复注册 data/event 模块已注册的 `snail.data.*`、`snail.event.*` 指标。

### 健康项

`SnailObservabilityHealthIndicator` 只报告本模块薄层状态：`health()` 始终为 `UP`，详情固定为 `service`、`loggingMaskEnabled`、`metricsEnabled` 三项。`metricsEnabled` 只表示 `metrics.enabled` 配置意图，不表示注册表或指标后端可用；健康项不探测日志、追踪、指标后端，不读取环境变量或凭据。默认装配注册该 `HealthIndicator`，但不创建或暴露 Actuator HTTP 端点；应用需自行引入 Actuator 并配置端点暴露方式。

## 自动化验证与已知限制

在仓库根目录运行本模块及其依赖的测试：

```powershell
mvn -B -pl snail-platform-framework/snail-platform-framework-observability -am test
```

结果为 `BUILD SUCCESS`：本模块 74 例全部通过（0 失败、0 错误、0 跳过）——自动装配 12 例、属性绑定 3 例、脱敏 35 例、MDC 6 例、指标 9 例、trace 桥接 7 例、上下文快照提供者 2 例；同 reactor 的 core 9 例也通过。测试使用 JUnit 5、AssertJ、`ApplicationContextRunner`、`SimpleMeterRegistry`、`FilteredClassLoader`（验证缺少 Micrometer/健康契约时的装配）以及测试用 Logback MDC 绑定，并包含反射调用假 Tracer 的桥接测试。

**尚未完成或不得据此宣称已验收的事项：**

- 未提供 exporter、collector、appender 或 Agent，未接入真实指标/日志/追踪后端；未验证真实 OpenTelemetry SDK/Agent 或 Micrometer Tracing 提供者的端到端行为、采样、导出与上下文传播，官方 Tracer 探测仅有反射假对象单测。
- 现有 `framework-web` 的 `TraceFilter` 未改、不会自动读取官方 Span；本模块不完成 HTTP filter、请求/响应头或采样接线，需调用方显式使用 `SnailTraceBridge` 并清理 core 上下文。
- 未验证 Spring Observation 自动观测、真实 Actuator HTTP 端点、告警阈值或任何监控后端暴露；健康项始终 `UP` 只代表薄层自身，不证明后端可用。
- `SnailMetrics` 与 `SensitiveDataMasker` 都必须由业务显式调用；未做自动埋点、自动日志拦截或对整个应用输出的脱敏验收。
