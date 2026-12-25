# Snail Platform 缓存

本模块提供与提供者无关的应用级缓存抽象，默认使用 Caffeine 本地缓存，可在显式配置后接入 Redisson。它负责租户与版本隔离、受控值编码、进程内回源合并、故障降级及事务提交后按 key 失效，并提供可选的 Micrometer 指标与 Actuator 健康项。

## 定位与不做什么

- **做**：以 `SnailCacheManager` / `SnailCache` 访问单个逻辑缓存；用 `CacheSpec` 声明 TTL、容量、空值、抖动、故障策略、回源等待上限及可选自定义 codec；用 `CacheScope` 与 `CacheKey` 隔离模块、命名空间、租户、版本和业务 key。
- **不做**：不提供 Hibernate、JPA、MyBatis 等 ORM 的二级缓存；不实现 Spring Cache 的 `CacheManager` 或 `@Cacheable`、`@CacheEvict`、`@CachePut` 等注解；不提供全库扫描、按模式删除或跨租户批量清理；不提供跨 JVM 的分布式锁或回源合并；不自动创建、配置或关闭 `RedissonClient`。
- **边界**：缓存只保存值，不承担权限校验。`CacheScope` 防止缓存数据串租户，但不能替代业务鉴权；`shared` 范围只能用于确认不含租户私有数据的内容。

## 依赖与自动装配

- 模块依赖 `framework-core`、`spring-boot-autoconfigure`、`spring-tx`、SLF4J 与 Caffeine；`redisson`、`spring-boot-actuator`、`spring-boot-health`、`micrometer-core` 为 optional 依赖，版本由仓库 BOM 管理。
- 自动装配入口为 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`：`SnailCacheAutoConfiguration` 负责管理器，`SnailCacheMetricsAutoConfiguration` 与 `SnailCacheHealthAutoConfiguration` 负责可选观测。
- 默认 `snail.cache.enabled=true`、`provider=local`，不要求外部连接，无需声明其他 Bean。应用自行声明 `SnailCacheManager` Bean 时，默认管理器退让。
- `provider=redis` 时必须同时满足：类路径存在 Redisson、容器中**恰好一个** `RedissonClient` Bean、配置值合法。缺少 Redisson、没有客户端、存在多个客户端或提供者未知都会在启动期以 `CacheConfigurationException` 失败，不会静默改用本地实现。装配过程不主动连接 Redis。
- `snail.cache.enabled=false` 时不注册缓存管理器、指标适配器或健康项。应用提供 `SnailClock` 时本地 TTL 使用该时钟，否则使用框架系统时钟。

## 快速开始

依赖由 BOM 管理，只需声明模块坐标：

```xml
<dependency>
    <groupId>com.snail</groupId>
    <artifactId>snail-platform-framework-cache</artifactId>
</dependency>
```

默认本地模式无需任何配置。下面示例使用固定租户与内置白名单支持的值类型；业务仓储类仅作示意：

```java
// Web 动态租户可使用 CacheScope.tenant("goods", "detail", () -> currentTenantId())；
// 动态范围请复用同一 CacheScope 实例。
CacheScope scope = CacheScope.tenant("goods", "detail", "t-1001");
CacheSpec spec = CacheSpec.builder("goods-detail")
        .version("1")
        .ttl(Duration.ofMinutes(5))
        .maximumSize(2_000)
        .build();
SnailCache cache = cacheManager.getCache(scope, spec);

CacheKey key = CacheKey.of("sku", "SKU-001");
CacheLookup<String> lookup = cache.get(key, String.class);
if (lookup.isMiss()) {
    // 普通读取需要自行回源；需要合并并发回源时使用 getOrLoad。
    cache.put(key, loadNameFromRepository());
}

// 回源、写回与等待者共享同一结果；返回主回源结果，可能为 null。
String name = cache.getOrLoad(key, String.class, () -> loadNameFromRepository());

// 在业务事务中调用：提交成功后失效，回滚不失效；无事务时立即失效。
cache.evictAfterCommit(key);
```

接入 Redis 时，应用需自行引入 Redisson 并提供唯一的客户端 Bean，例如：

```java
@Bean(destroyMethod = "shutdown")
RedissonClient redissonClient() {
    Config config = new Config();
    config.useSingleServer().setAddress("redis://127.0.0.1:6379");
    return Redisson.create(config);
}
```

```yaml
snail:
  cache:
    provider: redis
    default-ttl: 30m
    operation-timeout: 1s
```

本模块不读取 Redis 地址、密码等连接配置，相关配置归应用的 Redisson 客户端所有。`provider=redis` 时不回退本地，`maximum-size` 与本地容量统计不参与远端存储；`operation-timeout` 约束每次远端读取、写入、删除和健康探测的等待。

## 配置

前缀为 `snail.cache`。配置在创建管理器时校验，非法值导致启动失败。

| 配置键 | 默认值 | 约束与说明 |
| --- | --- | --- |
| `enabled` | `true` | 是否注册缓存管理器及其默认观测组件 |
| `provider` | `local` | 仅支持 `local` 或 `redis`；其他值快速失败 |
| `key-prefix` | `snail:cache` | 全局物理 key 前缀，匹配 `[a-z0-9][a-z0-9:_-]{0,95}` |
| `default-ttl` | `30m` | 未显式指定 TTL 时使用；必须为正且不超过 365 天 |
| `maximum-size` | `10000` | 每个本地逻辑缓存的默认最大条目数，必须为正；Redis 不使用 |
| `statistics` | `false` | 是否开启 Caffeine 的命中、加载与淘汰统计采集；不控制 Micrometer 指标 |
| `operation-timeout` | `1s` | Redis 单次操作等待上限，必须为正；本地缓存不使用 |

### CacheSpec 字段

`CacheSpec.builder(name).build()` 冻结一份不可变规格。`name` 匹配 `[a-z][a-z0-9_-]{0,63}`；规格同时参与缓存身份比较，同身份换成不同规格会在 `getCache` 时抛出 `CacheConfigurationException`。

| Builder 方法 | 默认值 | 约束与说明 |
| --- | --- | --- |
| `version(String)` | `1` | 独立版本段，匹配 `[a-z0-9][a-z0-9._-]{0,31}` |
| `ttl(Duration)` | 继承 `default-ttl` | 必须为正；管理器解析默认值后还要求不超过 365 天 |
| `maximumSize(int)` | 继承 `maximum-size` | 必须为正；本地每个逻辑缓存独立计数，含空值哨兵 |
| `allowNullValues(boolean)` | `false` | 是否把空结果写成短 TTL 哨兵 |
| `ttlJitter(double)` | `0` | `[0, 0.1]`，仅对非空正常值生效的 TTL 最大随机提前比例 |
| `failurePolicy(CacheFailurePolicy)` | `BEST_EFFORT` | 缓存基础设施故障时的处理策略 |
| `loadTimeout(Duration)` | `10s` | 必须为正；`getOrLoad` 等待已有主回源的上限，不是主 loader 的执行超时 |
| `valueCodec(CacheValueCodec)` | 内置白名单 codec | 自定义受控编解码器；按实例身份参与规格比较 |

## 核心 API 与行为

### 隔离范围与 key

- `CacheScope.tenant(module, namespace, fixedTenant)` 固定租户；`CacheScope.tenant(module, namespace, Supplier<String>)` 每次访问解析动态租户；`CacheScope.shared(module, namespace)` 显式共享。`module`、`namespace` 在去空白并转小写后必须匹配 `[a-z][a-z0-9_-]{0,63}`。
- 固定或动态租户为空、非法或解析器抛异常时抛出 `CacheTenantRequiredException`，不会把缺失租户当成公共租户。动态解析器会在每次缓存操作时调用；`getOrLoad` 在读取、回源、写回期间固定首次解析的租户，`evictAfterCommit` 在注册回调时固定解析结果。动态解析器不参与值相等比较，因此应复用同一个 `CacheScope` 实例。
- `CacheKey.of(String...)` 接受 1 至 16 个非空逻辑段；单段去首尾空白后不超过 256 个字符且不得含 ISO 控制字符；编码后的逻辑段连同分隔符不超过 1024 字节，加入模块、缓存、版本和租户后的最终物理 key 也校验 1024 字节上限。入参数组和字符串不会被修改。
- 各段采用 UTF-8 百分号编码并按段隔离，包含 `:`、`%` 或 Unicode 字符的分段不会伪造其他租户、缓存或版本。业务段不应放入密钥、个人敏感数据等不可缓存的信息；`toString()` 只输出段数。
- `version` 是独立失效维度，切换版本可隔离新旧数据，但不扫描或主动删除旧版本条目，旧条目按其 TTL 过期。全模块、全租户或按模式失效均不提供。

### 读取、空值与类型

- `get(key, type)` 返回三态 `CacheLookup`：`HIT`（非空值）、`MISS`（未命中或按策略降级的读取失败）、`NULL`（有效的空值哨兵）。类型不匹配抛出 `CacheTypeMismatchException`，不会强制转换或当未命中忽略。
- `put(key, value)` 编码并覆盖值；`getOrLoad(key, type, loader)` 在未命中时调用 loader 并写回，命中或空值命中时不调用 loader。loader 抛出异常时异常传播给主调用者与同批等待者，不缓存异常；下一次调用会重新回源。
- `allowNullValues=false`（默认）时，`put(key, null)` 或 loader 返回 `null` 会精确移除该 key 的旧值，且不会写入空值。`allowNullValues=true` 时，空结果写为独立哨兵，`get` 返回 `NULL`，`getOrLoad` 直接返回 `null` 而不回源。
- 非空值 TTL 按写入时规格计算，读取不续期，更新会重设 TTL；Caffeine 本地过期依据统一 `SnailClock`，不启动后台过期线程。`ttlJitter>0` 时，每次写入随机提前最多 `ttl × ttlJitter`，不会延长 TTL。空值哨兵使用 `min(ttl/10, 30s)` 且不加抖动；极短 TTL 使其不足 1 纳秒时按 1 纳秒处理。
- 每个逻辑缓存拥有独立的本地后端和容量计数，容量淘汰单独统计，不与显式失效或过期混淆。`getCache` 以范围、名称和版本识别实例，同规格重复取得同一实例；关闭管理器会关闭框架拥有的本地缓存并使访问抛出 `CacheClosedException`，不会关闭外部注入的 Redis 客户端；`close()` 幂等。

### 进程内 single-flight

- `getOrLoad` 以完整物理 key 为粒度，在同一框架管理器、同一逻辑缓存实例、同一 JVM 内合并并发回源。主回源者执行 loader 并写回，其他等待者等待同一结果；租户不同则物理 key 不同，不共享结果。
- `loadTimeout` 只约束等待者等待已有主回源的时间；等待超时抛出 `CacheTimeoutException`，不取消主回源，不自行第二次启动 loader。主回源 loader 的失败会传播给同批等待者，但不缓存失败；空值是否写回取决于 `allowNullValues`。
- 回写失败仍受故障策略约束：`BEST_EFFORT` 放弃本次缓存写入并返回已取得的回源结果；`STRICT` 将回写异常作为本次回源失败传播。回源 loader 自身抛出的异常不受缓存故障策略吞掉。
- 该合并仅在进程内有效；多 JVM、多个管理器实例，或 Redis 多实例节点之间不提供分布式 single-flight。

### 故障策略与异常

| 策略 | 后端读取、写入、失效失败 | 编解码失败 |
| --- | --- | --- |
| `BEST_EFFORT` | 读取按未命中继续回源；写入与失效放弃本次操作但记录失败观测，返回结果按 API 语义处理 | 读取按未命中；写入放弃本次缓存写入 |
| `STRICT` | 抛出 `CacheUnavailableException`、`CacheTimeoutException` 等框架异常，不返回伪造的成功结果 | 读取或写入抛出 `CacheCodecException` |

- 两种策略都不吞业务 loader 的异常；`CacheTypeMismatchException`、缺失租户、无效 key、已关闭等调用契约错误始终直接抛出，不走降级。
- 异常均继承自 `CacheException`（再到平台异常基类），包括 `CacheUnavailableException`、`CacheTimeoutException`、`CacheCodecException`、`CacheConfigurationException`、`CacheTenantRequiredException`、`CacheTypeMismatchException`、`CacheClosedException`；公开 API 不暴露 Caffeine 或 Redisson 类型。

### 事务提交后失效

- `evictAfterCommit(key)` 在存在活动中的实际事务且事务同步启用时，只注册 `afterCommit` 回调；提交成功后才执行精确 key 删除，回滚不执行。没有活动事务时立即执行普通 `evict`，不会创建新事务。
- 注册回调时即固定物理 key（含已解析租户），提交后线程上下文变化不会失效错误租户。回调中的删除失败无论 `BEST_EFFORT` 还是 `STRICT` 都不抛回已提交业务，只记告警日志和失败指标；日志仅含模块、缓存名、提供者、固定操作名与异常类别，不含业务 key、租户或值。

### 受控编解码

- 写入和读取都经过 `CacheValueCodec`，本地与 Redis 使用相同规则。默认 `WhitelistValueCodec` 是版本化二进制白名单格式，不使用 Java 原生序列化、不根据载荷类名加载类。
- 内置白名单：`String`、`Integer`、`Long`、`Double`、`Float`、`Boolean`、`Byte`、`Short`、`Character`、`BigDecimal`、`BigInteger`、`UUID`、`Instant`、`LocalDate`、`LocalTime`、`LocalDateTime`、`OffsetDateTime`、`Duration`、`Period`、`List`、`Set`、`Map`；集合元素和 map 键值仍须属于白名单且不得为 `null`。编码载荷上限 1 MiB，最大嵌套深度 16，单值元素总数最多 10000。
- 解码拒绝未知标签/版本、非法 UTF-8、非规范布尔值、越界时间/数值、截断或尾随字节、重复集合元素或重复 map 键；每次解码返回独立的不可变集合副本，避免读写共享可变引用。不满足白名单的业务 DTO 默认不可缓存，需要提供显式自定义 codec；模块不提供通用 JSON/反射 POJO codec。
- 自定义 `CacheValueCodec` 必须是带版本、白名单可控的格式，禁止 JDK 原生反序列化和任意类加载；自行负责大小、深度和元素数边界、畸形输入处理与独立副本，并返回自有字节数组。Redis 信封还会限制自定义编码后的载荷不超过 1 MiB。解码失败应抛出 `CacheCodecException`。

### Redis 适配边界

- 仅在 `provider=redis` 且存在唯一 `RedissonClient` 时启用，通过二进制 `RBucket` 的精确 key 读取、带相对 TTL 写入、删除和有界 `EXISTS` 健康探测完成适配；不使用 `keys`、`scan`、`flush` 等全库操作。健康探测固定使用小 key `snail:cache:health:probe`，不写业务缓存。
- Redis 值采用版本化受控信封（魔数、类型标志、长度与载荷），只区分空值哨兵和非空字节载荷，载荷上限 1 MiB；拒绝错误魔数/版本、截断、越界长度、尾随字节与空载荷。读取后仍交给规格指定的受控 codec 解码，`RBucket` 使用二进制 codec，不依赖 Redisson 的 JDK 序列化默认值。
- 网关每次远端等待受 `operation-timeout` 限制，超时按框架超时异常处理并交给故障策略；适配器不取消底层远端 future，也不重试或回退本地。本模块不关闭注入的客户端，不实现缓存与数据库双写一致性。

## 观测与健康

- 指标仅在存在实际 `MeterRegistry` Bean、缓存启用且框架默认管理器存在时自动接入。指标通用标签为 `provider`、`module`、`cache`（逻辑缓存名）；结果/操作标签只使用实现内的固定桶，不含租户、物理 key、业务值或异常消息。
- 计数器：`snail.cache.hits`、`snail.cache.misses`、`snail.cache.loads`（`result=success|null|failure`）、`snail.cache.coalesced.waits`、`snail.cache.writes`（`result=success|failure`）、`snail.cache.evictions`（`result=success|miss|failure`）、`snail.cache.failures`（`operation` 为固定后端操作名）。本地模式另注册 `snail.cache.local.entries` 与 `snail.cache.local.size.evictions` gauge；Redis 不支持无扫描容量统计，不注册条目数 gauge。
- 健康项在类路径有 Actuator/Boot 健康接口、缓存启用且默认管理器存在时注册为 `SnailCacheHealthIndicator`，只报告状态与 `provider` 详情。本地缓存在管理器未关闭时为 UP、关闭后为 DOWN；Redis 使用受 `operation-timeout` 约束的 `EXISTS` 探测，失败或无结果时为 DOWN。直接构造健康项包装自定义非框架管理器时返回 UNKNOWN（`provider=custom`），健康检查异常时返回 DOWN（`provider=unknown`）。健康检查不输出连接串、密码、租户或业务 key，也不会因健康探测失败而回退本地。

## 自动化验证与尚未验证项

在仓库根目录运行模块及依赖测试：

```powershell
mvn -B -pl snail-platform-framework/snail-platform-framework-cache -am test
```

本次实现实际运行结果为：`framework-core` 9 项、`framework-cache` 56 项，失败 0、错误 0、跳过 0，`BUILD SUCCESS`。若本机默认 Maven 本地仓库只读，可在命令中追加 `-Dmaven.repo.local=<可写本地仓>`；这只影响依赖仓库位置，不改变测试内容。

覆盖范围包括：`CacheSpec`/`CacheKey` 校验、key 分段无歧义与编码字节上限、模块/命名空间/租户/版本隔离、缺失租户拒绝、TTL 与固定读不续期、容量隔离、空值哨兵、防御性复制、进程内 single-flight 的成功/失败/超时/动态租户固定、`BEST_EFFORT`/`STRICT` 与事务提交/回滚、本地与 Redis 条件自动装配、指标标签与健康状态、内置白名单编解码及畸形载荷、Redis 信封边界，以及使用真实 Redisson 3.45.0 API 动态代理的网关读取/写入/删除/超时/失败分类测试。

**已知限制与未验证事项：**

- 当前环境没有真实 Redis 服务。Redis 测试使用真实 Redisson 接口的动态代理 fake 验证网关与信封协议，未做真实 Redis 端到端验证；真实连通、服务端 TTL、网络超时、重连与多实例并发行为需在提供 Redis 后补测，不能据此宣称 Redis 生产验收通过。
- 不提供 ORM 二级缓存，不自动与数据库或其他进程同步失效；跨实例可见性依赖写入 TTL（可选抖动），`evictAfterCommit` 只删除当前配置指向的提供者的精确 key。
- 不提供 Spring Cache 注解或 Spring `CacheManager` 适配，业务必须显式使用 `SnailCacheManager`/`SnailCache`。
- 不提供扫描、全库清空、模式删除或按租户/版本批量失效；版本切换不会立即清理旧版本数据。single-flight 仅限进程内，Redis 模式也不提供跨 JVM 合并或分布式互斥。
- 不提供内置通用 POJO/JSON codec、分布式对象版本迁移或 Redis 容量 gauge；自定义值类型、自定义 codec 及真实 Redis 的运维与故障演练由应用接入方验收。
