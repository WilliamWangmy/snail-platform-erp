# snail-platform-framework-security

本模块是 Snail Platform 的安全基础设施自动装配，提供多发行方 JWT 解码与校验、不可变平台主体、功能权限与资源实例权限的判定入口、租户/审计窄接口适配，以及显式身份作用域。以下内容均从本模块源码与测试提取。

## 定位与不做什么

- **做**：把已验签的 Bearer 令牌转换为不可变的 `PlatformPrincipal`，提供默认只读安全上下文、默认安全过滤链、`@RequiresPermission` 声明式权限拦截、数据权限/资源实例权限的默认拒绝组合器、`IdentityScope` 显式线程级身份作用域，以及 framework-data 所需的 `TenantProvider`、`TenantAccessAuthorizer`、`AuditActorProvider` 适配实现。
- **不做**：不签发令牌、不管理 IAM 用户/角色/权限数据、不实现登录页或会话；不提供真实的角色-权限映射（只看令牌 `permissions` 精确匹配）；不执行跨租户数据库切换或审计落库（分别由 framework-data 的受控入口与审计出口完成）；不在本模块内定义 `DataPermissionProvider`、`ResourceInstancePermissionChecker` 的业务实现；不负责 Keycloak 侧 realm/client/协议映射器配置。
- 令牌只接受 `principal_type=user|client`；`system` 仅由本地配置的系统主体管理器构造，来自任何令牌的 `system` 均被拒绝。

## 自动装配条件与顺序

注册入口：`src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`，包含 `SecurityAutoConfiguration` 与 `SnailSecurityDisabledWarningAutoConfiguration`。

`SecurityAutoConfiguration`：

- 条件：类路径存在 `org.springframework.security.oauth2.jwt.JwtDecoder`；`snail.security.enabled=true`（`matchIfMissing=true`，默认开启）。
- 顺序：`@AutoConfiguration(before = ServletWebSecurityAutoConfiguration.class)`，并通过 `@AutoConfigureBefore` 排在 `com.snail.platform.framework.data.DataAutoConfiguration`、`com.snail.platform.framework.data.SnailMybatisAutoConfiguration` 之前（后两者按全限定名引用）。
- 配置属性：`@EnableConfigurationProperties(SnailSecurityProperties.class)`，属性类实现 `InitializingBean`，启动时执行 `validate()`；配置非法抛 `IllegalArgumentException` 阻止启动，消息带属性路径与发行方逻辑名，不打印令牌/密钥内容。
- 核心 Bean（`SecurityContextFacade`、`PermissionChecker`、`ResourceInstancePermissionService`、`PlatformPrincipalConverter`、`TrustedIssuerRegistry`、`SystemIdentityManager`、`DataPermissionService`）均为 `@ConditionalOnMissingBean`，应用可显式覆盖。`MultiIssuerJwtDecoder` 为 `@ConditionalOnMissingBean(JwtDecoder.class)`，应用自备 `JwtDecoder` 时不注册。
- **默认安全链**（仅 Servlet Web 且存在 `SecurityFilterChain`，且存在 `SnailErrorWriter` 时）：CSRF 关闭、表单登录关闭、HTTP Basic 关闭、`SessionCreationPolicy.STATELESS`；`permit-paths` 中的精确路径 `permitAll()`，其余 `anyRequest().authenticated()`；`oauth2ResourceServer` 的 JWT 解码器使用容器内 `JwtDecoder`、认证转换器使用 `PlatformPrincipalConverter`，401 走 `SnailAuthenticationEntryPoint`、403 走 `SnailAccessDeniedHandler`，错误体由 `SnailErrorWriter` 输出。
- **缺少错误出口的 Web 应用不静默放行**：启用安全的 Servlet 应用classpath 上缺少 `SnailErrorWriter` 时，`MissingWebIntegrationGuardConfiguration` 注册一个创建即抛 `IllegalStateException` 的 Bean，应用启动失败。
- **数据集成**：`DataIntegrationConfiguration` 以类路径存在 `AuditActorProvider` 为条件，按 `@ConditionalOnMissingBean` 注册 `AuditActorProvider`、`TenantProvider`、`TenantAccessAuthorizer` 三个适配器；应用提供同类型 Bean 时让位。
- **显式关闭**：`snail.security.enabled=false` 时上述安全装配不生效，`SnailSecurityDisabledWarningAutoConfiguration` 在 `SecurityAutoConfiguration` 之后注册初始化 Bean，启动期记录风险告警（不注册 Snail 安全链；若类路径仍有 Boot 默认安全装配则由应用自行确认）。
- 权限拦截器 `SnailPermissionInterceptor` 与挂载它的 `WebMvcConfigurer` 仅在 Web 错误出口集成配置内装配；显式身份绑定兜底清理过滤器 `SnailSecurityContextCleanupFilter` 以 `WebFilterOrder.SECURITY_CONTEXT_CLEANUP` 顺序注册，请求退出 `finally` 时清理 `SnailIdentityHolder`。

## 关键配置键与默认值

前缀均为 `snail.security`。配置校验在启动时执行。

| 配置键 | 默认值 / 校验 |
|---|---|
| `enabled` | 默认 `true`；仅显式 `false` 关闭 |
| `permit-paths` | 默认空列表；每个必须 `/` 开头、非空白、不重复；禁止 `* ? { } [ ] ^ $ | + ( ) \` 等通配符/正则元字符；无隐式业务白名单 |
| `issuers.<name>.issuer-uri` | 必填绝对 URI；与令牌 `iss` 精确匹配；同一 `issuer-uri` 只能使用一次；必须 HTTPS |
| `issuers.<name>.jwk-set-uri` | 必填绝对 URI；必须 HTTPS；只从该配置地址取公钥，不由令牌内容拼接 |
| `issuers.<name>.audiences` | 必填非空、无空白元素、不重复；令牌 `aud` 至少命中其中一个精确值 |
| `issuers.<name>.algorithms` | 必填非空、不重复；仅允许 `RS256/RS384/RS512/PS256/PS384/PS512/ES256/ES384/ES512` |
| `issuers.<name>.clock-skew` | 默认 30 秒；`[0, 5 分钟]` |
| `jwk.connect-timeout` | 默认 2 秒；`> 0` 且 `<= 10 秒` |
| `jwk.read-timeout` | 默认 5 秒；`> 0` 且 `<= 30 秒` |
| `jwk.cache-ttl` | 默认 5 分钟；`> 0` 且 `<= 24 小时`，且必须严格大于 `min-refresh-interval` |
| `jwk.min-refresh-interval` | 默认 30 秒；`> 0` 且 `<= 10 分钟` |
| `allow-insecure-localhost` | 默认 `false`；仅当为 `true` 且主机为 `localhost` 或 `127.0.0.1` 时允许 `http` 的本地测试地址（用于 issuer-uri / jwk-set-uri） |
| `system-principal.operator-id` | 未配置系统主体时可不填；配置时必须为正整数 |
| `system-principal.display-name` | 配置系统主体时必填；去首尾空白后非空且不超过 64 字符 |
| `system-principal.all-tenants` | 默认 `false`；为 `true` 时全局范围，且不得同时指定 `tenant-ids` |
| `system-principal.tenant-ids` | 默认空列表；未开启全局范围时必填、每项为正整数且不重复 |

- `issuers` 启用安全时至少一项（`enabled=false` 时不校验 `issuers`，但 `permit-paths`/`jwk`/`system-principal` 配置仍按上述规则校验）。
- `system-principal` 允许缺省：启动不报错，运行期需要系统主体的任务调用 `IdentityScope`/`SystemIdentityManager` 时明确拒绝。

### JWK 生命周期（`TrustedIssuerRegistry` / `MultiIssuerJwtDecoder`）

- 每个发行方独立构建 `NimbusJwtDecoder`（`NimbusJwtDecoder.withJwkSource(...).jwsAlgorithms(白名单)`）。`JWKSourceBuilder` 使用 `cache(cacheTtl, refreshTimeout)`，关闭后台预刷新 `refreshAheadCache(false)`，并用 `rateLimited(minRefreshInterval)` 限频未知 `kid` 刷新；`refreshTimeout` 取连接超时+读取超时；`DefaultResourceRetriever` 使用配置的连接/读取超时。JWKS 拉取失败/解码失败即认证失败（fail-closed）。
- 解码器先对令牌做未验签结构解析，只取 `iss` 在本地注册表精确查找（`Map` 索引），查不到直接 `InvalidBearerTokenException("Token issuer is not a trusted issuer")`；`iss` 从不用于拼接 JWK 地址。解析阶段同时要求 `kid` 非空，缺失/空白拒绝。之后交给该发行方自己的解码器完成验签和全部校验。
- 每个发行方的校验链：`JwtTimestampValidator(clockSkew)`（`allowEmptyExpiryClaim=false` 且 `allowEmptyNotBeforeClaim=false`，exp/nbf 必填并做时钟偏差窗口）、`SnailIssuedAtValidator(clockSkew)`（iat 必填、非未来超偏差）、`JwtIssuerValidator(issuerUri)`（精确匹配）、`SnailJwtClaimContractValidator(audiences)`。
- 验签与声明契约通过后、构建认证主体前，依次调用容器中的 `TokenRevocationChecker`；判定为已吊销时拒绝认证，判定器抛运行时异常时按失败关闭处理。未注册判定器时不做吊销判定；IAM 的令牌吊销桥接与会话撤销状态见 IAM 模块文档。
- 日志只记录 JWT 错误类型、发行方逻辑名、traceId，不记录令牌或 `iss` 原文。

## 主体、令牌声明契约与权限

- `PlatformPrincipal` 是不可变 Java record；紧凑构造器校验并复制集合（`permissions`、`authorizedTenantIds` 缺省为空集，元素不得空白/非正数/重复）。`permissions` 仅按字符串精确匹配，空白权限码一律不持有。
- 令牌声明契约（`SnailJwtClaimContractValidator` 在验签后执行，`PlatformPrincipalConverter` 做同规则的最终防御性检查，不补默认值、失败转 `InvalidBearerTokenException`）：
  - `principal_type` 必填且仅 `user`/`client`；`iss`、`sub`、`client_id` 必填非空字符串；
  - `tenant_id`、`legal_entity_id` 必填且为正整数；整数声明统一经 `SnailIntegralNumbers.toLong(Number)` 严格判定（仅接受整型数值类型，浮点需为有限值且恰为 long 范围内的整数，拒绝 NaN/Infinity、小数、负数、零、超 long 范围）；
  - `aud` 必填非空数组且至少命中当前发行方 `audiences` 之一；
  - `exp`、`nbf` 由时间校验器强制必填并在 clock-skew 内；`iat` 必填且不得晚于 exp、不得超前于当前时间+clock-skew；
  - `user`：`uid` 必填正整数、`display_name` 必填且去空白后 1–64 字符；`uid` 存在时 `PlatformPrincipal` 仍要求正整数；
  - `client`：不得携带 `uid`（防冒充用户）；其它可选声明按契约校验；`client` 无 `display_name` 也可认证；
  - `permissions` 可缺省；出现时必须为字符串数组、元素非空白；`authorized_tenant_ids` 可缺省；出现时必须为数组、每项经严格正整数校验；去重检查在转换器集合构建时执行。
- `PlatformAuthentication` 持有 `PlatformPrincipal`；`DefaultSecurityContextFacade` 的解析顺序为：显式身份作用域绑定（`SnailIdentityHolder` 线程绑定）→ 请求线程内已认证的 `PlatformAuthentication`。`hasPermission` 空白码返回 false；`hasAllPermissions(null/空)` 返回 false，否则要求全部权限码精确命中。
- 功能权限：`PrincipalPermissionChecker` 委托 `SecurityContextFacade`；`@RequiresPermission` 的 `value()` 为空时视为无权限（403）。`SnailPermissionInterceptor` 对 `HandlerMethod` 按「方法级声明优先于类级声明」解析：先按方法层级（当前类→父类→接口）查找同签名方法上的直接/元注解，找不到再按类型层级查找类/父类/接口上的 `@RequiresPermission`（含组合元注解）；组合注解经 `AnnotatedElementUtils.getMergedAnnotation` 解析；不匹配用户或未持有全部权限返回 403（`CommonErrorCode.FORBIDDEN`），无权限码也 403。未声明 `@RequiresPermission` 的 `HandlerMethod` **默认拒绝**（403，失败关闭）；公开接口、登录/回调等自助接口必须显式标注 `@NoPermissionRequired`（类级或方法级，方法级优先）；仅非 `HandlerMethod` 处理器不经过该权限检查，仍受安全链认证约束。
- 资源实例权限与数据权限：`ResourceInstancePermissionService.check` 和 `DataPermissionService.evaluate` 都是默认拒绝组合器——请求为空、无匹配提供者/检查器、多个同时受理（视为规则冲突）、返回 null/拒绝、`supports` 或判定抛 `RuntimeException`，一律返回 deny。默认注册时没有提供者/检查器，因此全部拒绝。

## 显式身份作用域与租户约束

- `IdentityScope.open(PlatformPrincipal, Long tenantId)`：`principal` 不可空；`tenantId` 可为空（使用主体自身 tenant）。
  - `USER`：只允许 `tenantId == principal.tenantId()` 或 `principal.authorizedTenantIds().contains(tenantId)`；否则抛 `IllegalArgumentException`。
  - `CLIENT`：只允许自身 `tenantId` 或空；跨租户一律拒绝。
  - `SYSTEM`：不得通过公共 `open` 打开，必须走 `SystemIdentityManager`（包内 `openSystem` 校验主体类型、目标租户属于配置允许集合或全局范围）。
- `SnailIdentityHolder.bind(...)`/`unbind()` 为包内可见（仅 `IdentityScope` 同包使用）；`clear()` 公开供兜底清理。绑定入口校验主体非空、tenant 为正数；持有器为不可继承的 `ThreadLocal`，不自动跨线程传播。
- `IdentityScope` 实现 `AutoCloseable`：打开时先保存进入前绑定，再绑定新身份；`close()` 幂等、必须由打开线程调用（否则 `IllegalStateException` 且不破坏原状态），先解绑再恢复进入前的完整绑定（此前无绑定则保持清空），支持嵌套与异常退出后的恢复。
- `SystemIdentityManager`：`systemPrincipal()` 快照由配置构造（`userId=operatorId`、`subject=system-principal`、`issuer=local`、`clientId=system`、`displayName` 去空白、`tenantId/legalEntityId=null`、`permissions=空集`、`authorizedTenantIds=all-tenants ? 空集 : tenantIds`）；`openForTenant(long)` 要求正整数且在允许范围；`openGlobal()` 仅 `all-tenants=true` 可用；`canOperateTenant(principal, tenantId)` 要求 `principal` 是与当前配置 `operatorId` 一致的 `SYSTEM` 且目标租户在允许范围；未配置时相关调用抛 `IllegalStateException`/`IllegalArgumentException`。
- `SecurityTenantProvider`：优先返回数据层受控跨租户执行入口显式绑定的当前租户（`SnailTenantLineHandler.currentScopedTenantId()`，仅正值）；否则返回 `SecurityContextFacade.currentTenantId()`（显式绑定租户 → 当前主体 tenant）；缺失返回 null（由数据层拒绝访问），不读请求头/参数/MDC。
- `SecurityTenantAccessAuthorizer.canAccess(AuditActor, long tenantId)`：`actor` 空或 `tenantId<=0` 拒绝；必须有可信当前主体。`USER`：操作者 `actor.id() == principal.userId()` 且（目标租户等于主体当前租户或包含于 `authorized_tenant_ids`）；`SYSTEM`：操作者一致且 `systemIdentityManager.canOperateTenant(principal, tenantId)` 通过；`CLIENT`：一律拒绝。角色名、请求头、参数、超级管理员标识不参与判断。
- `SecurityAuditActorProvider.currentActor()`：`CLIENT` 或无可信主体返回 null；`USER`/`SYSTEM` 必须满足 `AuditActor` 的正整数 ID 与显示名约束，不合规/异常返回 null（使需要审计的写入失败），不伪造操作者。

## 测试资产与已知验收限制

- 模块测试覆盖：多发行方 JWT 解码选择/未知发行方/`kid` 缺失或未知刷新限频/算法与 `aud` 隔离/`exp`/`nbf`/`iat` 时钟偏差/声明契约整数严格化与类型边界、令牌吊销判定与判定器异常失败关闭、主体不可变与权限精确匹配、`IdentityScope` 与 `SystemIdentityManager` 越权/恢复、安全链 401/403 与错误出口、数据权限与资源实例默认拒绝、配置校验（含 JWK 上下界、系统主体、URI/HTTPS 本地例外）、审计/租户适配、`SnailPermissionInterceptor` 的接口/父类/组合元注解、方法级优先语义与未声明接口默认拒绝、`@NoPermissionRequired` 显式放行。
- **已知验收限制**：
  - 真实 Keycloak / IdP 签发的令牌、真实 JWKS 端点与密钥轮换未做端到端联调；现有测试使用本地生成的签名密钥与测试用 JWKS/JWT 夹具验证解码、校验与刷新生命周期，不能代表生产 IdP 配置已验收。
  - 受控跨租户的执行入口与审计出口的实际数据库/审计落库联调未完成：本模块只验证窄接口适配（`TenantProvider`、`TenantAccessAuthorizer`、`AuditActorProvider`）的契约行为及与数据层受控绑定的配合，未验证端到端业务写入、跨租户审计记录完整性与失败补偿。
  - 未在真实生产网络环境验证 JWKS 超时/重试、TLS 信任链、代理与高并发刷新；这些依赖 Nimbus/Spring 配置与部署环境。
  - `permit-paths` 仅校验配置形态，业务白名单路径是否最小化取决于各应用配置；本模块不提供默认业务放行路径。
