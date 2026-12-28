# snail-platform-framework-test

Snail Platform ERP 的共享测试基础模块，统一测试 Profile 读取、Spring 集成测试入口、显式自动装配的上下文测试辅助、元数据/装配报告测试构造器及 Testcontainers 生命周期适配。

- 所属工程：`snail-platform-erp`
- Maven 坐标：`com.snail:snail-platform-framework-test:${revision}`
- 基础包名：`com.snail.platform.framework.test`
- 运行环境：Java 21、JUnit Jupiter、AssertJ、Spring Test / Spring Boot Test

## 模块定位

本模块只解决“测试怎么启动、怎么构造前置数据、怎么释放资源”，不提供业务断言、领域数据工厂、业务端口 Mock 或场景脚本。它只存在于测试类路径，不提供生产运行能力，也没有 starter、自动装配注册文件或 `snail.test.*` 配置属性。

它服务于各框架模块和业务模块的测试收敛：统一 `spring.profiles.active` 规范化读取为 `test` 缺省约定，提供完整的 Spring Boot 上下文集成测试组合注解、无隐式扫描的上下文运行器、两个真实 `record` 构造器和 MySQL 容器工厂；不替代 Spring Boot Test、JUnit 5 或 framework-data 的迁移/数据源逻辑，也不强制所有测试都启动 Spring 或 Docker。

## 依赖与引入

模块自身依赖：

- `org.springframework.boot:spring-boot-starter-test`：提供 JUnit Jupiter、AssertJ、Mockito、Spring Test 与 Spring Boot Test。
- `com.snail:snail-platform-framework-bootstrap`（`optional`）：仅供两个测试构造器使用，用于直接编译并创建真实的 `ModuleMetadata`、`DeploymentReport`。
- `org.springframework.boot:spring-boot-starter-web`（`optional`）：支持 Servlet Web 上下文运行器与 Mock Servlet 环境。
- `org.testcontainers:testcontainers-junit-jupiter`、`org.testcontainers:testcontainers-mysql`（`optional`，Testcontainers 2.x 坐标）：仅显式使用真实 MySQL 容器时需要。
- `com.mysql:mysql-connector-j`（仅自身测试）：用于容器验收测试，不会被消费方传递。

`framework-bootstrap` 与 Testcontainers 均为可选依赖，只使用 Profile/上下文辅助的消费方无需引入额外自动装配或 Docker。消费方按需在自己的 `test` 作用域声明；不得在生产代码中以 `compile` 或 `runtime` 作用域依赖本模块。

```xml
<dependency>
    <groupId>com.snail</groupId>
    <artifactId>snail-platform-framework-test</artifactId>
    <version>${revision}</version>
    <scope>test</scope>
</dependency>

<!-- 不编写 fake 模块数据时按需引入，仅测试作用域使用 -->
<dependency>
    <groupId>com.snail</groupId>
    <artifactId>snail-platform-framework-bootstrap</artifactId>
    <version>${revision}</version>
    <scope>test</scope>
</dependency>

<!-- 仅显式使用真实 MySQL 容器时由消费方引入 -->
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>junit-jupiter</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>mysql</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>com.mysql</groupId>
    <artifactId>mysql-connector-j</artifactId>
    <scope>test</scope>
</dependency>
```

## 组件与职责

| 组件 | 形态 | 职责与边界 |
| --- | --- | --- |
| `SnailTestSupport` | `final` 工具类 | `activeProfile()` 规范化读取 `spring.profiles.active`；不激活 Spring Profile，不修改系统属性或线程上下文。 |
| `@SnailIntegrationTest` | 组合注解 | 标识并启动完整 Spring Boot 应用上下文集成测试：`@SpringBootTest`、`@ActiveProfiles("test")`、JUnit `@Tag("integration")`；不启动容器、不导入业务配置。 |
| `SnailContextTestSupport` | `final` 工具类 | 以显式自动装配类列表创建 `ApplicationContextRunner`（非 Web）或 `WebApplicationContextRunner`（Servlet Web）；不加载完整应用，不做业务断言。 |
| `ModuleMetadataTestBuilder` | 测试构造器 | 以流式 API 构造真实 `ModuleMetadata`，仅记录字段值，不校验或补全模块语义。 |
| `DeploymentReportTestBuilder` | 测试构造器 | 以流式 API 构造真实 `DeploymentReport`；不调用 `DeploymentAssembler`，不重新计算依赖、Schema 归属或能力降级。 |
| `TestcontainersSupport` | `final` 工厂 | 返回配置好的 MySQL 8.4（或显式同主版本）容器句柄；生命周期由 Testcontainers JUnit 扩展负责，本模块不启动容器、不迁移、不建表、不注入 Spring 属性。RabbitMQ 容器支持尚未提供。 |

## Profile 约定：`SnailTestSupport.activeProfile()`

自动化测试的约定 Profile 为 `test`，本地开发或联动场景可显式使用 `dev`；两者口径与既有设计一致。`activeProfile()` 是测试基座对 `spring.profiles.active` 的**规范化读取入口**，不负责真正激活 Profile。

- 只读取 JVM 系统属性 `spring.profiles.active`，不读取其他自定义开关或 Spring Environment。
- 按逗号拆分，忽略空项并去掉首项非空 Profile 的首尾空白；缺失、空白或仅含分隔符时返回 `test`。
- 不回退到 `dev`，不修改系统属性、环境变量、`LocaleContext`、MDC 或安全上下文，也不启动 Spring 上下文；多次调用在环境不变时结果一致。
- 真正激活 Profile 由测试的 `@ActiveProfiles("test")`、`@SnailIntegrationTest` 或 Maven Surefire 的系统属性完成；其它测试自行指定 Profile 时以实际测试注解/配置为准，不应把 `dev` 当作自动化测试的隐式默认。

| `spring.profiles.active` 系统属性 | `activeProfile()` |
| --- | --- |
| 未设置 | `test` |
| `""` / `"   "` / `", ,"` | `test` |
| `"test"` | `test` |
| `" , dev , test "` | `dev` |
| `"prod"` | `prod`（不阻止调用方误配；门禁应自行拒绝 prod） |

## 集成测试：`@SnailIntegrationTest`

`@SnailIntegrationTest` 是需要完整 Spring Boot 应用上下文的集成测试的统一入口，本身不是测试执行器。它对测试类生效并支持继承，元注解包括 `@SpringBootTest`、`@ActiveProfiles("test")` 与 JUnit 5 `@Tag("integration")`，默认 `webEnvironment` 为 `MOCK`。

```java
@SnailIntegrationTest
class PurchaseApplicationIntegrationTest {

    @Autowired
    ApplicationContext context;

    @Test
    void contextStartsWithTestProfile() {
        assertThat(context.getEnvironment().getActiveProfiles()).contains("test");
    }
}
```

- 支持覆盖 `classes`、`webEnvironment`、`properties`，它们通过 `@AliasFor` 透传给 `@SpringBootTest`；未显式指定的项沿用 Spring Boot 配置发现规则。注解本身不扫描额外配置类、不设置 `spring.main.*`。
- 只标记测试并启动上下文，不启动容器、不设置数据源、不导入业务模块。是否启用安全、事件、数据等自动装配完全由测试类路径、测试属性和被测应用配置决定；上下文启动失败按 Spring Boot 原有报告行为暴露。
- CI 可按 JUnit 标签 `integration` 选择集成测试。纯 ArchUnit、普通 JUnit 或只验证容器连通性的测试不应加此注解，可直接使用 `@Tag("integration")`；标签不等于自动获得容器或 Spring 上下文。

## 显式上下文测试：`SnailContextTestSupport`

`SnailContextTestSupport` 面向框架模块和条件自动装配测试，只加载**显式传入**的自动装配类，封装 Spring Boot `ApplicationContextRunner`/`WebApplicationContextRunner` 的创建与统一约定，不加载完整 `@SpringBootApplication`。

- `contextRunner(Class<?>... autoConfigurations)`：返回普通非 Web `ApplicationContextRunner`。
- `webContextRunner(Class<?>... autoConfigurations)`：返回 Servlet Web `WebApplicationContextRunner`，使用 Mock Servlet 环境，不启动真实嵌入式端口；不提供 WebFlux/响应式上下文入口。
- 至少传入一个自动装配类，数组不能为 `null`、空或包含 `null`，否则立即抛出 `IllegalArgumentException`；调用方传入列表会被复制，后续外部修改不影响运行器。
- 返回的 runner 可继续链式调用 `withPropertyValues`、`withBean`、`withUserConfiguration` 等方法设置测试输入并 `run` 断言。测试需要的 Bean、属性与配置类均由调用方显式提供。

```java
@Test
void autoConfigurationAppliesOnlyWithExplicitInput() {
    SnailContextTestSupport.contextRunner(SampleAutoConfiguration.class)
            .withPropertyValues("snail.sample.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(SampleService.class);
            });
}
```

- 不隐式扫描类路径配置类或组件，不默认导入整个框架的自动装配列表，不提供生产配置默认值，不读取本机 `spring.config.*` 文件，不缓存跨测试上下文。
- 每次 `run` 创建独立上下文，正常或断言失败结束后都会关闭；失败时异常、缺失 Bean 与配置属性路径按 Spring Boot 原样报告，helper 不吞异常、不自动补救、不把失败变成跳过。是否加载自动装配由 Spring Boot 按类路径和条件注解决定，helper 不代替条件判定。

## 测试构造器

### `ModuleMetadataTestBuilder`

```java
ModuleMetadata metadata = ModuleMetadataTestBuilder.module("erp.purchase")
        .name("采购")
        .provides("purchase.order")
        .requires("platform.iam")
        .optionalRequires("platform.event")
        .schemas("erp_purchase")
        .migrations("classpath:db/migration/purchase")
        .build();
```

- 入口 `module(String id)` 接收模块标识（允许空字符串，便于构造非法元数据样例）；`name`、`provides`、`requires`、`optionalRequires`、`schemas`、`migrations` 均可流式覆盖。
- 默认值：`name=""`、`provides/requires/optionalRequires/schemas=[]`、`migrations=""`；默认列表均为不可变最小空集合。
- 集合字段同时提供可变参数重载和 `Collection` 重载；传 `null` 集合或 `null` 字符串由真实 `ModuleMetadata` compact constructor 按原语义规范化。
- 构造器不校验、不补全依赖闭包，允许空 id/重复依赖等非法样例；`build()` 每次基于当前字段值创建真实的 `com.snail.platform.framework.bootstrap.module.ModuleMetadata`，结果不可变。

### `DeploymentReportTestBuilder`

```java
DeploymentReport report = DeploymentReportTestBuilder.report()
        .deploymentName("erp-purchase-local")
        .eventMode("outbox-local")
        .gatewayProvider("none")
        .enabledModuleIds("erp.purchase", "platform.iam")
        .modules(metadata)
        .missingStrongDependencies("platform.mdm")
        .build();

assertFalse(report.valid());
```

- 入口 `report()` 构造最小可通过默认报告：`deploymentName="test-deployment"`、`eventMode="outbox-local"`、`gatewayProvider="none"`，其余集合/映射为空；`build()` 返回真实 `com.snail.platform.framework.bootstrap.deployment.DeploymentReport`。
- 可覆盖全部字段：`deploymentName`、`eventMode`、`gatewayProvider`、`enabledModuleIds`、`modules`、`missingStrongDependencies`、`missingOptionalDependencies`、`dependencyCycles`、`schemas`、`moduleSchemas`、`unconfiguredModuleIds`、`capabilities`、`degradedCapabilities`。`moduleSchemas` 保留传入映射顺序并复制每项 Schema 列表；能力集合按传入顺序去重。
- 传 `null` 集合/映射时保留给真实 record 的规范化语义；不允许元素为 `null` 的列表会被 `List.copyOf` 提前拒绝。构造器不调用 `DeploymentAssembler`、不重新实现依赖闭包或能力降级算法；`valid()`/`requireValid()` 的结果完全由真实 `DeploymentReport` 的字段计算。
- 默认报告仅表示 `DeploymentReport.valid()` 对空缺失依赖/循环的判定为 `true`，**不代表报告能被真实部署配置装配**。需要失败样例时显式设置 `missingStrongDependencies` 或 `dependencyCycles`；`requireValid()` 对无效报告抛出 `IllegalStateException`。
- `record` 由构造器按规范构造器位置参数创建：只有签名变化与实参不兼容（例如增删字段导致参数个数变化、类型不再兼容）才会触发编译失败；字段改名或同类型字段顺序调整不会改变构造器调用能否编译，不能依赖编译器发现。本模块自测通过访问器逐字段断言，字段改名或换序会使自测编译失败或断言失败并要求同步核对；不允许反射或通用 `Map` 绕过契约，每次 `build()` 独立，不共享可变集合状态。

## Testcontainers 生命周期支持

`TestcontainersSupport` 是需要真实中间件时的显式工厂，不是容器编排器：本模块不自动为测试启动容器或改写数据源。MySQL 8.4 是当前数据层验收的基础依赖；RabbitMQ 为可选的后续能力。

### MySQL

```java
@Tag("docker")
@Testcontainers
class OrderRepositoryDockerTest {

    @Container
    static final MySQLContainer MYSQL = TestcontainersSupport.mysql();

    @DynamicPropertySource
    static void dataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }
}
```

- `TestcontainersSupport.mysql()` 返回未启动、使用 `mysql:8.4` 的 `org.testcontainers.mysql.MySQLContainer`（Testcontainers 2.x 起该类型不再带泛型）；显式 `mysql(String dockerImageName)` 可传同主版本镜像以适配内部仓库。镜像名解析集中在校验逻辑，只校验标签的 MySQL 主版本 8 前缀（标签为 `8`，或 `8` 后接 `.`、`_`、`+`、`-` 分隔符；例如 `mysql:8.4`、`mysql:8.4.6` 或显式同主版本的企业仓库镜像）；不校验镜像仓库来源、标签是否完整或镜像与当前 Testcontainers/Spring 的实际兼容性，调用方负责选择可拉取且兼容的镜像。标签缺失、非 8 主版本或空值立即抛出 `IllegalArgumentException`。
- 默认/显式工厂都固定随机映射端口、数据库 `snail_test`、用户名 `snail_test`、非敏感测试口令 `snail_test`，并禁用 reuse；不读取生产或个人凭据。
- 调用 `mysql()` 只配置句柄不启动容器；`@Container`/JUnit 5 Testcontainers 扩展在测试类用例开始前启动、本测试类结束后停止（静态容器每类启动一次）。不在不同测试类之间共享已启动实例，不依赖测试执行顺序。需要隔离事务或数据清理时由消费方在测试内完成，本模块不提供业务数据清理。
- helper 只返回容器句柄及其 JDBC URL、用户名、密码等坐标。通过 `@DynamicPropertySource` 显式注入或直接构造 `DataSource`/`ModuleDataAccess` 由消费方决定；不得假设存在 `spring.datasource` 自动配置。`framework-data` 的多模块数据源、Schema 与 Flyway 测试仍需自行创建模块级配置与迁移，helper 不写 `application.yml` 或环境变量。
- Docker 不可用、镜像拉取失败、容器启动失败或等待就绪超时会使测试失败并保留清晰原因；helper 不捕获后 `assumeTrue` 跳过，不自动降级 H2 或外部数据库。失败或中断时由 Testcontainers 生命周期钩子尽力停止/清理容器，不通过固定端口规避冲突。
- 容器只提供真实 MySQL 运行环境；不负责建表、Flyway 迁移、建库脚本、种子数据或业务断言，也不包含 RabbitMQ 交换机/队列声明。MySQL 容器可通过是数据层验收的必要环境，不等于 `framework-data` 的迁移/并发/多实例隔离用例已通过。

### RabbitMQ（后续项）

当前 BOM 未管理 Testcontainers 2.x 的 `org.testcontainers:testcontainers-rabbitmq`，因此本模块不提供 `rabbitMq()` 工厂、不硬编码其版本，也不把本机已有 RabbitMQ 当作容器验收。待 BOM 引入并锁定 `org.testcontainers:testcontainers-rabbitmq` 到 `testcontainers.version` 后，才按同一约定补齐 RabbitMQ 容器工厂、镜像版本、随机端口、测试凭据与生命周期验证。

## 日常测试与 Docker 分组

框架自身的 surefire 配置默认排除 `docker` 分组，因此日常 `mvn test` 不会触发 Docker 探测；只有显式标注 `@Tag("docker")` 且使用 Testcontainers 的用例才需要容器。模块提供 `docker-tests` Maven Profile 将排除值替换为不存在的标签，以显式执行该组：

```bash
# 日常测试：不要求 Docker
mvn -B -pl snail-platform-framework/snail-platform-framework-test -am -Dtest='com.snail.platform.framework.test.*Test' -Dsurefire.failIfNoSpecifiedTests=false test

# 仅显式启用需要 Docker 的验收用例（环境需可用 Docker；本模块当前仅有 MySQL 8.4 容器用例）
mvn -B -pl snail-platform-framework/snail-platform-framework-test -am -Pdocker-tests -Dtest=TestcontainersSupportDockerTest -Dsurefire.failIfNoSpecifiedTests=false test
```

常规单元测试覆盖 Profile 规范化、集成注解、上下文正常/失败关闭与属性 Bean 覆盖、两类构造器字段与 `valid()` 行为、容器工厂参数与合法/非法镜像校验。真实 MySQL 用例标记 `docker` 并保留在源码中；当前开发环境没有可用 Docker CLI，未执行该分组，也未以 H2/本机数据库替代。消费方 CI 只有在具 Docker 的环境执行并通过该分组后，才能把真实 MySQL 8.4 的容器连通性记为已验证；具体数据层业务断言仍由消费方测试负责。

## 职责边界

本模块不包含业务领域断言、环境/生产数据、迁移 SQL、扫描式上下文配置、生产自动装配、测试覆盖率门槛或 CI 流水线。`framework-archunit` 负责静态架构规则，`framework-data` 负责 Schema/数据源/Flyway 行为，业务模块测试负责自己的业务与隔离验证；三者不互相替代。
