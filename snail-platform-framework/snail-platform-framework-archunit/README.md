# snail-platform-framework-archunit

Snail Platform ERP 的共享架构约束规则库，将模块边界、分层依赖与基础设施隔离约定固化为可复用的 ArchUnit 静态规则。

- 所属工程：`snail-platform-erp`
- Maven 坐标：`com.snail:snail-platform-framework-archunit:${revision}`
- 基础包名：`com.snail.platform.framework.archunit`
- 运行环境：Java 21，纯 JUnit/ArchUnit，不启动 Spring、不连接数据库或网络

## 模块定位

本模块只做**编译后类型依赖的静态检查**，不是业务模块、不是运行时校验器，也不包含自动装配。业务模块或独立架构测试模块在 `test` 作用域引入本模块，用 ArchUnit 导入已编译生产类并执行规则；生产代码不应依赖本模块。

模块服务于“逻辑边界固定、物理部署可变”的模块化单体：业务服务可以按部署档位装配到同一进程，但不能因此通过直接引用实现类绕过 API 契约、访问其他服务数据库或共享事务。

## 规则目录

`SnailArchitectureRules.baseline(ArchitectureScope)` 按以下顺序返回规则；未声明子域时不返回 A-05，因此规则数为 8 或 9。

| 编号 | 规则标识 | 约束与判定边界 |
| --- | --- | --- |
| A-01 | `API_LAYER_ISOLATION` | 声明的 `api` 契约类不得依赖任何已声明服务的 `application`、`domain`、`infrastructure`、`config`、`starter` 等实现层类型，也不得依赖其他服务未公开的内部类型。按类型依赖判定，`api` 根包按作用域精确匹配。 |
| A-02 | `API_LIGHT_DEPENDENCY` | `api` 类不得依赖持久化、Web/Servlet 实现或数据访问类型（MyBatis、MyBatis-Plus、JDBC、Spring MVC 实现、Mapper、Repository、数据库实体等）。 |
| A-03 | `SERVICE_DEPENDENCY_DIRECTION` | 服务 `core` 主代码不得依赖其他已声明服务的 `core`、`starter` 或未公开内部包；可依赖自身实现、其他服务公开的 `api` 及共享框架非可选基础能力。`api` 与 `starter` 不作为本条来源。 |
| A-04 | `CONTROLLER_LAYERING` | 被 `@RestController`、`@Controller` 或其组合注解标注的控制器不得依赖本服务的 `domain`、`infrastructure`、Mapper、Repository；对 `application`、DTO 与 `framework-web/core` 契约的依赖允许。控制器识别会沿父类与接口层级查找 Spring 语义下可获得的注解（含 `abstract` 基类、组合注解），再检查字段、构造器、方法参数、返回类型和调用目标产生的类型依赖。 |
| A-05 | `SUBDOMAIN_ISOLATION` | 同一服务内显式声明的不同子域不得依赖兄弟子域的 `application/domain/infrastructure` 等内部包，只允许依赖对方的 `api` 契约或经事件契约交互。未声明为子域的共享包不参与本条。 |
| A-06 | `NO_CROSS_SERVICE_DATA_OR_TX` | 服务代码不得直接依赖其他已声明服务的 `ModuleDataAccess`/`DataAccess`、模块 DataSource、JdbcTemplate、事务管理器、Flyway 入口或 Mapper；`@Transactional` 的 `transactionManager`/`value`（含 `@Transactional("...")` 写法）也不得显式绑定可识别为其他服务的 Bean 名称。检查范围包含服务类自身、可获得的父类/接口继承方法及类级注解，以及作用域外声明但可读取的组合注解；声明在外部的注解/基类本身不会被当作违规来源。 |
| A-07 | `OPTIONAL_INFRA_ISOLATION` | 业务服务的 `api`/`core`（以及子域代码）不得直接依赖 Nacos、APISIX、RocketMQ、RabbitMQ 专属客户端及 Spring 集成包，只有作用域显式声明的适配器命名空间可放行；`starter` 与适配器自身不作为来源。 |
| A-08 | `NO_LOCALE_SET_DEFAULT` | `com.snail` 下全部生产类（含框架）不得直接调用或通过方法引用引用 `Locale.setDefault(Locale)` / `Locale.setDefault(Locale.Category, Locale)`（包含 lambda 内的直接调用与 `Locale::setDefault`）；Locale 应经 `framework-i18n` 上下文读写。 |
| A-09 | `BUSINESS_I18N_CONTRACT` | 业务服务类不得直接依赖 `java.util.ResourceBundle`、Spring `MessageSource` 等消息解析入口，应使用 `framework-i18n` 的 `I18nMessageResolver`；作用域显式声明的国际化适配器命名空间除外。 |

两个历史常量 `API_MUST_NOT_DEPEND_ON_IMPLEMENTATION`、`ERP_SERVICES_MUST_NOT_REFERENCE_OPTIONAL_INFRA_API` 保留为兼容入口，名称与原有判定语义不变，其违规消息不带 `[A-xx]` 前缀；它们不等同于完整的九条作用域基线，需要统一违规编号的新测试应使用 `baseline(scope)`。

## 依赖与包结构

本模块仅依赖 BOM 管理的 `com.tngtech.archunit:archunit`（版本属性 `archunit.version`）；`junit-jupiter` 仅为自身测试依赖。没有自动装配注册文件，也没有 `snail.*` 配置项。

```text
com.snail.platform.framework.archunit
├── ArchitectureScope              # 公开的不可变作用域声明与校验
├── SnailArchitectureRules         # 两条兼容常量 + baseline/rulesFor 统一入口
├── RuleScopes                     # 包内：作用域到 ArchUnit 来源选择
├── ForbiddenDependencies          # 包内：集中维护的禁用包清单与目标判定
├── RuleConditions                 # 包内：带稳定规则编号的 ArchCondition
└── PackageNames                   # 包内：按包段而非字符串前缀判断边界
```

对外稳定入口是 `ArchitectureScope` 与 `SnailArchitectureRules`；其余类为包内实现，不应被消费方引用。

## 快速开始

消费方（通常为独立架构测试模块）在 `test` 作用域引入：

```xml
<dependency>
    <groupId>com.snail</groupId>
    <artifactId>snail-platform-framework-archunit</artifactId>
    <version>${revision}</version>
    <scope>test</scope>
</dependency>
```

声明本次检查覆盖的全部相关服务、多子域与允许的适配命名空间：

```java
ArchitectureScope scope = ArchitectureScope.builder()
        .services(
                "com.snail.erp.purchase",
                "com.snail.erp.sales")
        .subdomains(
                "com.snail.erp.wms",
                "com.snail.erp.wms.wms",
                "com.snail.erp.wms.tms")
        .infrastructureAdapters(
                "com.snail.erp.purchase.infrastructure.adapter.nacos",
                "com.snail.erp.purchase.infrastructure.adapter.rabbitmq")
        .i18nAdapters(
                "com.snail.erp.purchase.infrastructure.adapter.i18n")
        .build();
```

导入**覆盖本作用域的完整生产类集合**后执行全部规则：

```java
JavaClasses classes = new ClassFileImporter()
        .importPackages("com.snail.erp.purchase", "com.snail.erp.sales", "com.snail.erp.wms");

List<ArchRule> rules = SnailArchitectureRules.baseline(scope);
for (ArchRule rule : rules) {
    rule.check(classes); // 失败时保留 ArchUnit 违规明细并使测试/构建失败
}
```

需要按规则标识单独断言或调试时，可按 `rule.getDescription()` 前缀 `A-01 API_LAYER_ISOLATION` 过滤；正常门禁应执行返回的全部规则，不应只挑选部分规则后宣称通过基线。

## 作用域声明约定

- **服务根包**：至少声明一个，例如 `com.snail.erp.purchase`。根包不能以 `.api` 或 `.starter` 结尾，服务之间不得相同或相互嵌套，适配器命名空间不得等于或覆盖服务根包。
- **子域根包**：`subdomains(serviceRoot, subdomainRoot...)` 的子域必须是所属服务的严格子包（例如 `com.snail.erp.wms.wms`），不能位于 `api` 或 `starter` 下，不同子域之间不得重叠。调用时会同时登记所属服务根包。
- **基础设施适配器**：`infrastructureAdapters(...)` 只放行显式列出的适配器包及子包；适配器必须是某个已声明服务或子域的 `<root>.infrastructure.<具体适配器命名空间>`（严格位于该服务的 `infrastructure` 基础层之下），不能是整个 `.infrastructure` 或更高层包，也不能落在 `application`、`domain`、`api`、`config` 等其他位置。每个适配器命名空间只能归属于一个服务或子域，不得跨域重叠或覆盖；不同服务的适配器、基础设施适配器与国际化适配器之间不得重叠。A-07 中的“业务代码”因此仅排除 `starter` 和这些显式适配器，未落入适配器包的隐藏实现同样会被检查。
- **国际化适配器**：`i18nAdapters(...)` 的校验与基础设施适配器相同（同样必须位于已声明服务/子域的 `infrastructure` 下且不得与基础设施适配器或其他适配器命名空间重叠），只影响 A-09，不放宽 A-02 等其他规则。
- 所有列表保持声明顺序并去重，`ArchitectureScope` 构建后不可变，可跨规则和测试复用；`scope.describe()` 会写入规则描述，便于定位失败时使用的配置。

## 空匹配、违规输出与限制

- **非空作用域不放宽空匹配**：统一入口生成的每条规则都调用 `allowEmptyShould(false)`。声明的类路径拼错、未导入对应编译产物或作用域无目标类时，规则会失败而不是静默通过；`baseline(scope)` 未声明子域时会省略 A-05，不视为漏检。
- **自测专用空匹配**：只有 `ArchitectureScope.emptyForRuleSelfTest()` 创建的空作用域允许 `should` 为空，仅供规则库自身验证。业务门禁不得使用该入口。
- **规则描述与违规消息**：规则以 `A-xx 规则标识 | scope: ...` 为描述，并附 `because` 说明；每条违规以 `[A-xx 规则标识]` 开头，包含被检查类、目标类型与依赖路径（ArchUnit 依赖描述）。同一规则集对相同类集合输出稳定、不依赖运行环境凭据。
- **只能检查本次导入的类型**：规则不扫描磁盘。跨服务规则需要一次导入双方完整 `api`/`core` 生产类；仅在单个服务 jar 内导入无法看到外部目标类时，不得用空匹配或局部类集合宣称通过，应由独立架构测试模块补充完整依赖后检查。控制器注解继承、父类/接口上的 `@Transactional` 和组合注解也只有在相应类/注解字节码可被 ArchUnit 读取时才能识别；不可见的运行时映射注解、接口默认实现细节和 `@AliasFor` 动态重写不保证覆盖。
- **静态规则的边界**：不能识别 SQL/XML 中的跨 Schema 访问、反射/动态代理/按 Bean 名称运行时取实现、事务传播或线程上下文传播；也不能验证消息 key/翻译完整性。A-04 只按类型层级上可读取的注解和包名判定，控制器/基类/组合注解本身落在 `domain`/`infrastructure` 包时，对这些类型的依赖仍会被视为对相应层的依赖，Web 控制器及其基类和注解应放在非 `domain`/`infrastructure` 的 Web 包；接口方法级 `@RequestMapping` 等映射注解不参与控制器识别。A-06 的继承/接口判定是静态近似：仅检查显式声明的 `transactionManager`/`value` 以及对可读取父类/接口方法的继承，组合注解的属性重写、运行时选定的代理/事务管理器 Bean、被重写父类方法的 Spring 运行时语义仍需集成测试或代码评审确认。A-08 只检查直接方法调用和方法引用，不覆盖反射、MethodHandle、JVM 参数、第三方字节码或通过其他 API 间接改写默认 Locale。这些边界由 `framework-data`、`framework-i18n` 的测试/运行时隔离和代码评审保证。
- **例外治理**：不要通过扩大全局前缀、整包排除或关闭空匹配来消除误报；优先把规则目标调整到明确的适配器命名空间。真正需要局部例外时由消费方在自己的架构测试中对具体类做窄范围排除并记录原因、责任人、移除条件与评审结论，不能修改本库来接受业务私有包。规则新增或收紧应与夹具、README 和门禁同变更。

## 实现边界与当前状态

公开实现已经包含显式作用域、统一基线入口、A-01 至 A-09 规则和自测夹具。当前仓库的业务服务目录仍没有实际业务代码落地，因此本库只通过包内夹具与自测验证规则命中/放行，**尚未批量接入业务服务构建门禁**；接入时各消费方仍需声明真实包名并按 10.3 节的类集合覆盖要求执行。规则能力不代表 SQL、Schema、事务或国际化资源已在运行环境验收。

## 构建与验证

在仓库根目录执行：

```bash
# 编译主代码（仅要求 JDK 21 / Maven）
mvn -B -pl snail-platform-framework/snail-platform-framework-archunit -am -DskipTests compile

# 执行本模块全部自测
mvn -B -pl snail-platform-framework/snail-platform-framework-archunit -am -Dtest='com.snail.platform.framework.archunit.*Test' -Dsurefire.failIfNoSpecifiedTests=false test
```

测试夹具位于 `src/test/java`：`com.snail.archfixture.clean` 覆盖合法契约/适配器/跨服务 API/子域 API 等正例，`com.snail.archfixture.bad.a01` 至 `a09` 覆盖每条规则的反例；`bad.a04inherit` 覆盖父类/接口/组合注解继承控制器，`bad.a06tx` 覆盖父类/接口继承与共享组合注解的 `@Transactional`，`bad.a08ref` 覆盖直接调用、lambda 内调用与方法引用；`com.snail.archfixture.clean.wms` 等另有子域与共享包边界。夹具与桩类只用于自测，不进入生产制品。
