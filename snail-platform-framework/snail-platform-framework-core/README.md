# snail-platform-framework-core

![Java](https://img.shields.io/badge/Java-21-blue)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.3-6DB33F)
![License](https://img.shields.io/badge/License-MIT-green)

Snail Platform ERP 的全模块共享公共基础内核。

`framework-core` 只提供与具体业务和基础设施协议无关的通用能力：统一响应、分页契约、统一异常与错误码、公共常量、traceId 上下文、通用工具、树结构、通用校验、时间抽象与加密工具。Web、安全、数据访问、事件、远程调用等能力分别由其他框架模块实现，业务模块依赖本模块即可获得统一的基础契约。

- 所属工程：`snail-platform-erp`
- Maven 坐标：`com.snail:snail-platform-framework-core:1.0.0-SNAPSHOT`
- 基础包名：`com.snail.platform.framework.core`
- 版本策略：继承 BOM 中的 `revision`
- License：[MIT](../../LICENSE)

## 目录

- [模块定位](#模块定位)
- [功能一览](#功能一览)
- [模块依赖关系](#模块依赖关系)
- [快速开始](#快速开始)
- [包结构](#包结构)
- [功能说明与示例](#功能说明与示例)
  - [统一响应与分页](#统一响应与分页)
  - [统一异常与错误码](#统一异常与错误码)
  - [公共常量与 traceId 上下文](#公共常量与-traceid-上下文)
  - [上下文传播 SPI](#上下文传播-spi)
  - [通用工具](#通用工具)
  - [树结构工具](#树结构工具)
  - [时间抽象](#时间抽象)
  - [通用校验](#通用校验)
  - [加密工具](#加密工具)
- [依赖说明](#依赖说明)
- [职责边界](#职责边界)
- [设计约定](#设计约定)
- [构建与验证](#构建与验证)
- [License](#license)

## 模块定位

`framework-core` 是所有框架模块与业务模块共享的公共基础内核，承担以下职责：

- 定义全模块统一的响应、分页、异常与错误码契约；
- 提供无业务语义的常量、上下文、工具、树、校验与时间抽象；
- 为异步线程、定时任务、事件消费、远程调用提供通用的上下文快照扩展 SPI。

`framework-core` 不承载业务领域模型，不依赖任何业务服务模块；登录人、租户/法人上下文、权限与数据权限由 `framework-security` 负责；Locale 与消息资源由 `framework-i18n` 负责；HTTP 异常处理与过滤器由 `framework-web` 负责。

## 功能一览

| 能力 | 说明 |
| --- | --- |
| 统一响应 | `ApiResponse<T>`：`code` 使用 String，成功码固定 `"0"` |
| 分页契约 | `PageResult<T>`（`items/total/page/size`）、`PageQuery`、`PageLimits` |
| 错误码与异常 | `ErrorCode`、`CommonErrorCode`、`SnailException`、`BizException`、`SystemException` |
| 公共常量 | 协议头、日志 MDC 键、日期格式、UTC/UTF-8 常量 |
| traceId 上下文 | 线程上下文与 MDC 同步、traceId 生成/校验、异步捕获恢复 |
| 上下文传播 SPI | `ContextSnapshotProvider`、`ContextPropagator`，不绑定登录/租户字段 |
| 通用工具 | JSON、日期、字符串、断言、文件、脱敏、HTTP、技术型 ID |
| 树结构 | `TreeNode<ID, T>`、`TreeUtils` 建树/环检测/扁平遍历 |
| 时间抽象 | `SnailClock`、`SystemSnailClock` |
| 通用校验 | `ValidationGroups`、`@EnumValue`、`EnumValueValidator` |
| 加密工具 | SM3、SM4、AES-GCM、SM2 签名验签（BouncyCastle） |

## 模块依赖关系

```text
snail-platform-framework-core
        ▲
        ├── framework-bootstrap
        ├── framework-i18n
        ├── framework-web
        ├── framework-data
        ├── framework-security
        └── framework-event
        ▲
        └── 业务服务模块（core / starter）
```

- 业务模块可直接依赖 `framework-core` 使用统一响应、错误码与通用工具；
- `framework-core` 不依赖任何其他框架子模块；
- API 模块保持轻依赖，可只依赖 `framework-core` 的纯契约/工具类。

## 快速开始

### Maven 依赖

```xml
<dependency>
    <groupId>com.snail</groupId>
    <artifactId>snail-platform-framework-core</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

在 Monorepo 内部模块中无需声明版本号，由 `snail-platform-bom` 统一管理。

### 最小示例

```java
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.response.PageResult;
import java.util.List;

public ApiResponse<PageResult<String>> list() {
    return ApiResponse.success(PageResult.of(List.of("A", "B"), 2L, 1, 20));
}
```

## 包结构

```text
com.snail.platform.framework.core
├── response      统一响应与分页结果
├── query         分页查询契约与分页边界
├── error         错误码与统一异常
├── constant      协议头、MDC 键、日期格式与技术常量
├── context       traceId 与通用上下文传播 SPI
├── clock         可测试时间抽象
├── util          JSON/日期/字符串/断言/文件/脱敏/HTTP/ID 工具
├── tree          通用树节点与树构建工具
├── validation    通用校验分组与枚举编码校验
└── crypto        国密与对称加密工具
```

## 功能说明与示例

### 统一响应与分页

#### `ApiResponse<T>`

统一 HTTP 响应信封，字段：`code`（String）、`message`、`data`、`traceId`、`timestamp`。

```java
// 成功（无数据）
ApiResponse<Void> ok = ApiResponse.success();

// 成功（带数据）
ApiResponse<String> data = ApiResponse.success("ok");

// 失败（错误码 + 可展示文案，文案由 Web 层本地化解析）
ApiResponse<Void> failed = ApiResponse.failure("snail.common.error.bad-request", "参数错误");
```

- 成功码固定为 `ApiResponse.SUCCESS_CODE = "0"`；
- 成功时 `message` 可为空，失败时 `data` 固定为空；
- `timestamp` 为 UTC `Instant`，`traceId` 自动从 `TraceContext` 获取。

#### `PageResult<T>`

```java
PageResult<String> page = PageResult.of(List.of("A", "B"), 100L, 1, 20);
// page.items() / page.total() / page.page() / page.size()

PageResult<String> empty = PageResult.empty(1, 20);
```

字段固定为 `items / total / page / size`，构造时 `items` 会归一化为不可变列表。

#### `PageQuery` 与 `PageLimits`

```java
public record OrderQuery(Integer pageNum, Integer pageSize) implements PageQuery {
    public OrderQuery {
        pageNum = pageNum == null ? PageLimits.DEFAULT_PAGE_NUM : pageNum;
        pageSize = pageSize == null ? PageLimits.DEFAULT_PAGE_SIZE : pageSize;
    }
}

PageLimits.Normalized p = PageLimits.normalize(new OrderQuery(null, null));
// p.pageNum() == 1, p.pageSize() == 20
```

`PageQuery` 用接口而非基类，避免占用业务 record 的单继承；分页对象装配由 `framework-data` 的 PageAssembler 统一完成。

### 统一异常与错误码

#### 内置错误码

`CommonErrorCode` 提供通用错误码：

| 枚举 | code / messageKey | 默认 HTTP 状态 |
| --- | --- | --- |
| `BAD_REQUEST` | `snail.common.error.bad-request` | 400 |
| `VALIDATION_ERROR` | `snail.common.error.validation` | 400 |
| `UNAUTHORIZED` | `snail.common.error.unauthorized` | 401 |
| `FORBIDDEN` | `snail.common.error.forbidden` | 403 |
| `NOT_FOUND` | `snail.common.error.not-found` | 404 |
| `CONFLICT` | `snail.common.error.conflict` | 409 |
| `TOO_MANY_REQUESTS` | `snail.common.error.too-many-requests` | 429 |
| `INTERNAL_ERROR` | `snail.common.error.internal` | 500 |
| `SERVICE_UNAVAILABLE` | `snail.common.error.service-unavailable` | 503 |

#### 自定义业务错误码

```java
public enum PurchaseErrorCode implements ErrorCode {
    ORDER_NOT_FOUND("snail.erp.purchase.order-not-found",
            "snail.erp.purchase.order-not-found", 404);

    private final String code;
    private final String messageKey;
    private final int defaultHttpStatus;

    PurchaseErrorCode(String code, String messageKey, int defaultHttpStatus) {
        this.code = code;
        this.messageKey = messageKey;
        this.defaultHttpStatus = defaultHttpStatus;
    }

    @Override public String code() { return code; }
    @Override public String messageKey() { return messageKey; }
    @Override public int defaultHttpStatus() { return defaultHttpStatus; }
}
```

#### 业务异常与系统异常

```java
// 快捷业务异常
throw BizException.badRequest();
throw BizException.notFound("order", code);
throw BizException.conflict();

// 自定义业务错误码
throw new BizException(PurchaseErrorCode.ORDER_NOT_FOUND, code);

// 系统级故障
throw new SystemException("database unavailable");
```

- `BizException`：业务预期内的拒绝；
- `SystemException`：系统级/基础设施故障；HTTP 状态取错误码默认值（无参构造器为 `INTERNAL_ERROR`/500），也可通过 `SnailException` 构造器显式覆盖；Web 层对状态码 ≥ 500 记录 ERROR，其余记录 WARN；
- 异常只携带错误码与参数，不拼接中文/英文文案，文案由 `framework-web` 解析 messageKey 后填充。

### 公共常量与 traceId 上下文

```java
import com.snail.platform.framework.core.constant.SnailHeaders;
import com.snail.platform.framework.core.constant.SnailMdcKeys;
import com.snail.platform.framework.core.context.TraceContext;

// 入口设置 traceId（通常由 framework-web 的 TraceFilter 调用）
TraceContext.set("8f3c2a1e-2b7d-4d9e-a1c5-1f2e3d4c5b6a");

String current = TraceContext.get();
String headerName = SnailHeaders.TRACE_ID;

// 异步任务传递
String snapshot = TraceContext.capture();
executor.submit(() -> {
    TraceContext.restore(snapshot);
    try {
        // 业务逻辑
    } finally {
        TraceContext.clear();
    }
});
```

常量类：

- `SnailHeaders`：`X-Trace-Id`、`Accept-Language`、`Content-Language`
- `SnailMdcKeys`：`traceId`、`logicalService`、`module`、`tenantId`、`legalEntityId`
- `SnailDateFormats`：`DAY`、`MONTH`、`DATETIME`、`FILE_STAMP`、`ISO_DATE`、`ISO_DATE_TIME`
- `SnailConstants`：`UTF_8`、`UTC`、`EMPTY`

### 上下文传播 SPI

`framework-core` 不关心登录人/租户/Locale 等具体字段，只提供通用快照扩展接口：

```java
public class LocaleContextProvider implements ContextSnapshotProvider {
    @Override public String name() { return "locale"; }
    @Override public Object capture() { return SnailLocaleContext.get(); }
    @Override public void restore(Object snapshot) { /* restore */ }
    @Override public void clear() { SnailLocaleContext.clear(); }
}

ContextPropagator propagator = new ContextPropagator();
propagator.register(new LocaleContextProvider());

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

登录人、租户、法人等上下文实现请放在 `framework-security`。

`restore(null)` 表示提交线程没有可传播的上下文，会清理当前线程上所有已注册提供者的旧状态，避免线程池复用导致上下文串用。恢复非空快照时会恢复快照中捕获的提供者状态，并清理当前已注册但未被该快照捕获的提供者旧状态。异步任务应在 `finally` 中调用 `clear()`。

### 通用工具

```java
// JSON
String json = JsonUtils.toJson(Map.of("k", "v"));
Map<?, ?> map = JsonUtils.fromJson(json, Map.class);
List<UserDto> list = JsonUtils.fromJsonList(jsonArray, UserDto.class);

// 日期（UTC 存储，显式传入展示时区）
Instant now = Instant.now();
String text = DateUtils.format(now, ZoneId.of("Asia/Shanghai"), SnailDateFormats.DATETIME);
Instant start = DateUtils.startOfDay(LocalDate.now(), ZoneOffset.UTC);
// 仅日期格式使用 parseDate 解析为 LocalDate，parse 仍用于日期时间
LocalDate day = DateUtils.parseDate("20261225", SnailDateFormats.DAY);

// 断言（失败抛出带错误码的 BizException）
Asserts.notNull(user, CommonErrorCode.BAD_REQUEST, "user");
Asserts.notBlank(code, CommonErrorCode.BAD_REQUEST, "code");

// 脱敏
String maskedPhone = MaskUtils.maskPhone("13812345678"); // 138****5678
String maskedEmail = MaskUtils.maskEmail("alice@example.com"); // a***@example.com

// 文件名
String safeName = FileUtils.sanitizeFileName("../../a/b?c.txt");
String ext = FileUtils.extensionOf("report.pdf"); // pdf
```

`HttpUtils.basicAuth` 要求用户名与口令均非空（`null` 抛 `NullPointerException`）；`HttpUtils.stripTrailingSlash` 去除全部尾斜杠并保留根路径 `/`，`joinPath` 可安全以 `/` 为基础路径拼接。

### 树结构工具

```java
public record DeptNode(String id, String parentId, List<DeptNode> children)
        implements TreeNode<String, DeptNode> {
    @Override public String id() { return id; }
    @Override public String parentId() { return parentId; }
    @Override public List<DeptNode> children() { return children; }
}

List<DeptNode> roots = TreeUtils.build(deptList);
List<DeptNode> flat = TreeUtils.flatten(roots, DeptNode::children);
```

支持组织树、部门树、菜单树、科目树、分类树等场景。`build` 保持输入顺序，重复 ID 抛出 `IllegalArgumentException`；`parentId` 为 `null`、父节点不存在或等于自身时按根节点处理，无法从根节点归集的循环/孤儿节点会抛出 `IllegalArgumentException`。当前只提供建树与前序展平，不提供树查找、排序、剪枝或路径 API。

### 时间抽象

```java
public class OrderService {
    private final SnailClock clock;

    public OrderService(SnailClock clock) {
        this.clock = clock;
    }

    public Instant createdAt() {
        return clock.now();
    }
}
```

默认实现为 `SystemSnailClock`（UTC），测试可替换为固定时钟实现。

### 通用校验

```java
public record OrderCreateRequest(
        @EnumValue(enumClass = OrderStatus.class, method = "code", groups = ValidationGroups.Create.class)
        String status) {
}

public enum OrderStatus {
    DRAFT("DRAFT"), SUBMITTED("SUBMITTED");

    private final String code;

    OrderStatus(String code) { this.code = code; }
    public String code() { return code; }
}
```

运行时校验实现由应用侧 Spring Boot Validation Starter 提供；校验失败由 `framework-web` 转为统一错误响应。

### 加密工具

```java
// SM3
String digest = CryptoUtils.sm3Hex("hello");

// SM4-CBC
byte[] key = ...; // 16 bytes
byte[] iv = ...;  // 16 bytes
byte[] cipher = CryptoUtils.sm4Encrypt(key, iv, plain);
byte[] plain = CryptoUtils.sm4Decrypt(key, iv, cipher);

// AES-GCM
byte[] aesKey = ...; // 16/24/32 bytes
byte[] aesIv = ...;  // 12 bytes
byte[] aesCipher = CryptoUtils.aesGcmEncrypt(aesKey, aesIv, plain);
byte[] aesPlain = CryptoUtils.aesGcmDecrypt(aesKey, aesIv, aesCipher);

// SM2
KeyPair kp = CryptoUtils.generateSm2KeyPair();
byte[] signature = CryptoUtils.sm2Sign(kp.getPrivate(), data);
boolean valid = CryptoUtils.sm2Verify(kp.getPublic(), data, signature);
```

`CryptoUtils` 只提供无业务语义的算法工具；密码哈希、JWT 与密钥管理由 `framework-security` 负责。

当前算法范围为 SM3 摘要（`sm3`/`sm3Hex`）、SM4-CBC、AES-GCM 与 SM2 密钥对生成、签名验签；不提供 SM2 公钥加解密，也不提供 AES-CBC/CTR 等其他对称加密模式。

## 依赖说明

| 依赖 | 用途 |
| --- | --- |
| `cn.hutool:hutool-all` | 统一通用工具底座（字符串、ID 等） |
| `tools.jackson.core:jackson-databind` | Jackson 3 JSON 序列化/反序列化 |
| `jakarta.validation:jakarta.validation-api` | 校验注解 API |
| `org.slf4j:slf4j-api` | 日志门面与 MDC |
| `org.bouncycastle:bcprov-jdk18on` | 国密 SM2/SM3/SM4 等算法 |

所有第三方版本由 `snail-platform-bom` 统一管理，本模块不重复声明版本号。

## 职责边界

| 能力 | 归属模块 |
| --- | --- |
| 统一响应/分页、异常与错误码、常量/上下文、通用工具/树/校验/时钟/加密 | `framework-core` |
| 登录人/租户/法人上下文、权限点、数据权限、JWT/认证 | `framework-security` |
| Locale 上下文、MessageSource、国际化资源 | `framework-i18n` |
| 统一异常处理、Locale/Trace 过滤器、Content-Language、客户端 IP 解析 | `framework-web` |
| 模块元数据、依赖闭包校验、部署报告 | `framework-bootstrap` |
| MyBatis-Plus、数据源、Flyway、分页装配 | `framework-data` |
| 事件信封、Outbox、MQ 适配 | `framework-event` 及适配器 |

`framework-core` 禁止依赖 Web/Servlet、Security、JDBC/MyBatis/Flyway、Nacos/MQ/Redis 等基础设施模块，也不包含业务枚举、业务状态与业务值对象。

## 设计约定

- `code` 使用 String，成功码统一为 `"0"`；
- 错误码与消息 key 使用 `snail.<domain>.<scene>` 命名空间，core 不写具体提示文案；
- 响应/异常/工具类优先不可变、线程安全与空值安全；
- 时间统一以 UTC 存储与传递，展示时由调用方显式传入时区；
- JSON 统一使用 Jackson 3，字符串统一使用 Hutool 封装出口；
- 新增公共类前先更新详细设计文档，不在 core 中堆放仅个别业务使用的工具。

## 构建与验证

在仓库根目录执行：

```bash
# 编译 core 及其依赖
mvn -B -DskipTests -pl snail-platform-framework/snail-platform-framework-core -am compile

# 执行 core 单元测试
mvn -B -pl snail-platform-framework/snail-platform-framework-core -am test
```

## License

本项目采用 [MIT License](../../LICENSE)。
