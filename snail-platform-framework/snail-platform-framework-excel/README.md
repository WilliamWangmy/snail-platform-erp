# snail-platform-framework-excel

![Java](https://img.shields.io/badge/Java-21-blue)
![License](https://img.shields.io/badge/License-MIT-green)

Snail Platform ERP 的框架级流式 xlsx 导入导出模块。

`framework-excel` 以显式列契约驱动 xlsx 的导出、导入与导入错误报告导出：不绑定 Servlet、数据库或具体业务 DTO，公共 API 不暴露底层引擎类型，不执行公式。首期只支持 xlsx，采用“临时文件落地 + 流式解析/写出 + 调用方流最终拷贝”的方式，避免在堆内聚合完整工作簿。

- 所属工程：`snail-platform-erp`
- Maven 坐标：`com.snail:snail-platform-framework-excel:1.0.0-SNAPSHOT`
- 基础包名：`com.snail.platform.framework.excel`
- 版本策略：继承 BOM 中的 `revision`
- License：[MIT](../../LICENSE)
- 首期规模：主代码 37 个 Java 文件、5 个测试源文件（30 个自动化用例）

## 目录

- [模块定位与作用](#模块定位与作用)
- [功能一览](#功能一览)
- [模块依赖关系与引擎选型](#模块依赖关系与引擎选型)
- [快速开始](#快速开始)
- [包结构与公开 API](#包结构与公开-api)
- [导出行为说明](#导出行为说明)
- [导入行为说明](#导入行为说明)
- [错误报告导出](#错误报告导出)
- [类型转换与日期时间](#类型转换与日期时间)
- [资源限制与安全防护](#资源限制与安全防护)
- [错误码约定](#错误码约定)
- [构建与验证](#构建与验证)
- [职责边界与已知未完成项](#职责边界与已知未完成项)

## 模块定位与作用

- 提供 `ExcelExporter`：按声明顺序把多 Sheet、分页数据源写为 xlsx，字符串公式注入防护、金额精度保护、显式时区、枚举显式映射、列宽与自定义转换器均在此生效。
- 提供 `ExcelImporter`：从调用方 `InputStream`（有界复制到框架临时文件，框架不关闭调用方流）或调用方自行管理的 `Path`（只读，不删除、不改写）流式读取指定 Sheet，逐行回调成功记录；数据错误以有限 `RowError` 列表返回。
- 提供 `ExcelErrorReportExporter`：把 `ImportResult` / `RowError` 写成两 Sheet 的 xlsx 报告，复用 `ExcelExporter` 的注入防护、资源限制、超时取消与临时文件清理。
- 提供列契约、转换器 SPI、可选 i18n 表头/枚举标签解析、资源上限与稳定错误码；不依赖 Spring Web、Servlet、数据库、事务或 MyBatis。

本模块**不负责**：上传/下载 HTTP 接口、文件落库或业务唯一性校验、导入事务提交策略、模板文件生成、`.xls/.xlsb/.xlsm/CSV/PDF` 读写、公式计算、权限控制、业务指标与日志接入。

## 功能一览

| 能力 | 说明 |
| --- | --- |
| 流式导出 | 多 Sheet、分页数据源、按声明顺序写列、每页写出后不保留全量行 |
| 流式导入 | 事件监听逐行处理，不缓存全量数据行；只保留最多 `maxErrors` 条行错误 |
| 列契约 | `ExcelColumn` 声明 id、表头字面量/消息 key、别名、必填、默认不 trim、列宽、列级文本上限、目标类型、自定义转换器、枚举映射、0 开始显式 Excel 列索引（仅导入） |
| 表头校验 | 指定 Sheet 名称或 0 开始索引、指定表头行；显式列索引优先绑定（非空表头仍须属于该列标签），未声明索引按表头文本/key/别名匹配；可要求声明顺序；可拒绝或忽略未知列 |
| 类型转换 | 默认支持文本、整数、BigDecimal/BigInteger、浮点、Boolean、日期时间、带偏移瞬时类型；枚举必须显式映射；自定义 `CellConverter` 双向转换 |
| 精度保护 | BigDecimal 及超出 double 精确表示的整数导出为精确文本；导入数值单元格优先使用原始十进制值，文本金额按 `BigDecimal` 精确解析 |
| 日期时间 | 导出 ISO 文本；`Instant/OffsetDateTime/ZonedDateTime` 按显式 `ZoneId`（默认 UTC）输出偏移；导入支持明确偏移文本、本地 ISO 文本及 Excel 序列日期（1900/1904，拒绝虚构的 1900-02-29 序列 60），不依赖 JVM 默认时区 |
| 公式注入防护 | 字符串始终写成文本单元格；默认对 `= + - @ Tab CR LF` 开头的不可信字符串加单引号，或配置 `REJECT` 直接失败；普通负数金额/数字不受影响 |
| 公式与错误单元格 | 导入从不计算公式：`CACHED_VALUE`（默认）只读缓存结果，缓存缺失报行错误；`REJECT` 拒绝任何公式。错误单元格默认 `REJECT`，可配置 `AS_BLANK` |
| 行错误 | `RowError` 携带 Sheet 名称/索引、Excel 行号、列 id/索引、稳定错误码、消息 key、安全参数；达到 `maxErrors` 后截断并设置 `truncated`，不谎称全部错误 |
| 错误报告 | `ExcelErrorReportExporter` 输出“导入汇总”“错误明细”两个 Sheet，保留安全参数、错误码、定位与截断标记 |
| 安全预检 | ZIP 根/条目白名单、路径穿越、宏/VBA、嵌入对象/外链/ActiveX 拒绝；实际解压总量、单条目解压量、压缩比、条目数、XML `DOCTYPE/ENTITY` 声明检查；结构计数扫描 |
| 可选 i18n | 直接使用 `ExcelTextResolver` 函数式接口，或引入 `framework-i18n` 后使用 `I18nExcelTextResolver` |
| 可复用错误模型 | `ExcelException`/`ExcelImportException`/`ExcelExportException` 使用框架 `ErrorCode` 与安全参数，消息不拼入底层异常文本、整格原文或本机路径 |

## 模块依赖关系与引擎选型

```text
snail-platform-framework-excel
        ├── framework-core（ErrorCode / SnailException，编译依赖）
        ├── framework-i18n（optional，仅 I18nExcelTextResolver 适配）
        └── cn.idev.excel:fastexcel:1.3.0（BOM 管理，模块 pom 直接依赖）
```

- **唯一引擎**：按用户确认的选型结论使用现有 FastExcel `cn.idev.excel:fastexcel` **1.3.0**，版本由 BOM 管理并由本模块 `pom.xml` 直接依赖；不引入 Apache POI、Fesod 或其它 Excel 引擎，未修改父 POM/BOM，未新增外部依赖。
- `framework-i18n` 为 `<optional>true</optional>`；不引入时仍可使用字面量表头、字面量枚举标签或自定义 `ExcelTextResolver`。
- 测试仅使用 `pom.xml` 已有的 JUnit 5 与 AssertJ（test scope），不需要应用上下文、数据库或 Servlet 容器。
- 公开 API 不出现 `cn.idev.excel.*` 类型；引擎相关代码收口于 `ExcelExporter`、`ExcelImporter`、包内 `ImportRowListener`、`CellCodec`、`ColumnWidthHandler`、`ZipPreflight` 等实现类。

## 快速开始

### Maven 依赖

```xml
<dependency>
    <groupId>com.snail</groupId>
    <artifactId>snail-platform-framework-excel</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

Monorepo 内部模块无需声明版本，由 BOM 统一管理。

### 导出示例

```java
record OrderRow(String orderNo, BigDecimal amount) { }

List<ExcelColumn<?>> columns = List.of(
        ExcelColumn.<OrderRow>builder("orderNo").headerKey("excel.order.no").required()
                .valueType(String.class).valueExtractor(OrderRow::orderNo).width(20).build(),
        ExcelColumn.<OrderRow>builder("amount").header("金额")
                .valueType(BigDecimal.class).valueExtractor(OrderRow::amount).build());

// 第二、三参为分页数据源：pageIndex 从 0 开始，返回空 List 结束；pageSize 由 ExportSheet.pageSize 传入，页大小即消费者取数提示
ExportSheet<OrderRow> sheet = ExportSheet.<OrderRow>builder("订单", columns,
        (pageIndex, pageSize) -> fetchOrderPage(pageIndex, pageSize)).pageSize(500).build();

// target 由调用方拥有并负责关闭；导出失败时不会向 target 写入半成品
ExportResult result = new ExcelExporter().export(target, ExportOptions.builder(sheet)
        .zoneId(ZoneId.of("Asia/Shanghai"))
        .formulaInjectionPolicy(FormulaInjectionPolicy.ESCAPE)
        .limits(ExcelLimits.defaults())
        .tempDirectory(tempDir)          // 可选；null 使用引擎默认临时目录
        .cancellationToken(() -> cancelledFlag.get())
        .build());
// result.sheetNames()、result.totalRows()
```

### 导入示例

```java
List<ExcelColumn<?>> columns = List.of(
        ExcelColumn.<Object>builder("orderNo").header("订单号").aliases("订单编号")
                .columnIndex(0).required().valueType(String.class).build(),
        ExcelColumn.<Object>builder("amount").header("金额")
                .valueType(BigDecimal.class).build(),
        ExcelColumn.<Object>builder("status").header("状态")
                .enumMapping(EnumMapping.<OrderStatus>builder(OrderStatus.class)
                        .option(OrderStatus.PAID, "已支付").build()).build());

ImportOptions options = ImportOptions.builder(columns)
        .sheetName("订单")             // 与 sheetIndex 互斥；都未设置时读取第 0 个 Sheet
        .headerRowNumber(1)            // Excel 1 开始的行号
        .maxErrors(100)                // 0..10000
        .formulaCellPolicy(FormulaCellPolicy.CACHED_VALUE)
        .errorCellPolicy(ErrorCellPolicy.REJECT)
        .zoneId(ZoneId.of("Asia/Shanghai"))
        .build();

List<ImportedRow> accepted = new ArrayList<>();
ImportResult result = new ExcelImporter().importExcel(inputStream, options, row -> {
    // 只有整行没有数据错误的成功行才会回调；回调内按业务决定暂存/处理
    String orderNo = row.get("orderNo", String.class);
    BigDecimal amount = row.get("amount", BigDecimal.class);
    accepted.add(row);
});
// 导入结束后按 result 决定事务提交/回滚；结构/安全/资源错误会直接抛 ExcelImportException，不会返回部分结果
// result.totalRows() / successRows() / failedRows() / errorCount() / truncated() / errors()
```

```java
// 调用方自行管理的临时文件：只读该文件，导入后不删除、不改写内容与时间戳
ImportResult fromFile = new ExcelImporter().importExcel(callerManagedPath, options, row -> { });
```

### 错误报告导出

```java
new ExcelErrorReportExporter().exportErrors(result, reportOutputStream,
        ErrorReportOptions.builder().tempDirectory(tempDir).build());
// 或使用默认选项：exportErrors(result, reportOutputStream)
```

## 包结构与公开 API

```text
com.snail.platform.framework.excel
├── ExcelExporter / ExcelImporter / ExcelErrorReportExporter     对外入口
├── ExportOptions / ExportSheet / PagedDataSource / ExportResult 导出模型
├── ErrorReportOptions                                            错误报告导出选项
├── ImportOptions / ImportResult / ImportedRow / RowError         导入模型
├── ExcelColumn / EnumMapping                                    显式列契约与枚举映射
├── ExcelLimits                                                  资源限制
├── ExcelErrorCode / ExcelRowErrorCode                           错误码
├── ExcelException / ExcelImportException / ExcelExportException 异常
├── FormulaInjectionPolicy / FormulaCellPolicy / ErrorCellPolicy / UnknownColumnPolicy
├── ExcelCellKind / ExcelTextResolver / CancellationToken
├── convert.CellConverter / ReadCellContext / WriteCellContext / CellConversionException
├── i18n.I18nExcelTextResolver
└── 包内实现：CellCodec / ColumnWidthHandler / ImportRowListener / TaskGuard / ZipPreflight
```

| 公开类型 | 关键 API |
| --- | --- |
| `ExcelExporter` | 无参构造；`ExportResult export(OutputStream target, ExportOptions options)` |
| `ExcelImporter` | 无参构造；`ImportResult importExcel(InputStream, ImportOptions, Consumer<ImportedRow>)`；`ImportResult importExcel(Path, ImportOptions, Consumer<ImportedRow>)` |
| `ExcelErrorReportExporter` | 无参构造；`exportErrors(ImportResult, OutputStream)`、`exportErrors(ImportResult, OutputStream, ErrorReportOptions)`，返回 `ExportResult` |
| `ExportOptions.Builder` | `formulaInjectionPolicy`、`zoneId`、`cancellationToken`、`limits`、`tempDirectory`、`textResolver`；`builder(ExportSheet<?>...)` / `builder(List<ExportSheet<?>>)` |
| `ExportSheet.Builder<T>` | `builder(sheetName, List<ExcelColumn<?>> columns, PagedDataSource<T> source, Function<? super T, Object[]> valuesMapper)`、`pageSize(int)` |
| `PagedDataSource<T>` | `List<T> nextPage(int pageIndex, int pageSize)`；页索引 0 开始，返回空集合表示结束 |
| `ImportOptions.Builder` | `sheetName`/`sheetIndex`、`headerRowNumber`、`ignoreEmptyRows`、`unknownColumnPolicy`、`requireDeclarationOrder`、`maxErrors`、`formulaCellPolicy`、`errorCellPolicy`、`zoneId`、`textResolver`、`limits`、`cancellationToken`、`tempDirectory` |
| `ExcelColumn.Builder<T>` | `header`、`headerKey`、`aliases`、`width`、`required`、`trim`、`maxTextLength`、`valueType`、`converter`、`enumMapping`、`valueExtractor`、`example`、`columnIndex` |
| `EnumMapping.Builder<E>` | `option(E, literal)`、`optionKey(E, messageKey)`；`isMapped`、`labelOf(E, resolver)`、`lookup(resolver)` |
| `ImportedRow` | `sheetName()`、`sheetIndex()`（0 开始）、`rowNumber()`（1 开始）、`columnCount()`、`columnIds()`、`get(String columnId)`、`get(String, Class<T>)`、`get(int declaredIndex)`、`values()` |
| `ImportResult` | `sheetName`、`sheetIndex`、`totalRows`、`successRows`、`failedRows`、`errorCount`、`truncated`、`errors`；`errors` 不可变且不超过 `maxErrors` |
| `RowError` | `sheetName`、`sheetIndex`、`rowNumber`（1 开始）、`columnId`（行级错误可为 null）、`columnIndex`（0 开始，可为 null）、`errorCode`、`messageKey`、`args`（不可变安全参数） |
| `ExportResult` | `sheetNames`、`totalRows`（成功写出的数据行数，不含表头） |
| `CellConverter<T>` | `T convert(ReadCellContext)` 必需；`default Object format(Object value, WriteCellContext)` 默认原样返回 |
| `ReadCellContext` | `column()`、`rowNumber()`、`columnIndex()`、`cellKind()`、`textValue()`、`numberValue()`、`booleanValue()`、`zoneId()`、`date1904()`、`formula()`、`textResolver()` |
| `WriteCellContext` | `column()`、`rowNumber()`、`columnIndex()`、`zoneId()`、`textResolver()` |
| `ExcelTextResolver` | `@FunctionalInterface String resolve(String key)`；`I18nExcelTextResolver(I18nMessageResolver)` 为可选 i18n 实现 |
| `CancellationToken` | `@FunctionalInterface boolean isCancelled()`；`static CancellationToken never()` |

- `ExcelColumn.columnIndex(int)`：0 开始的 Excel 物理列索引（A 列为 0），仅导入使用、导出忽略。显式索引列先占用该物理列位置，优先于表头文本匹配；该位置表头允许为空，若非空则必须等于本列解析后的表头/别名之一，否则抛出 `COLUMN_HEADER_MISMATCH`。未设置索引的列仍在剩余表头单元格中按文本/key/别名匹配。
- `ImportOptions` 在构建时校验：显式列索引不重复且小于 `limits.maxColumns`、列 id 不重复；`sheetIndex` 与 `sheetName` 互斥，`headerRowNumber` 在 1..1048576，`maxErrors` 在 0..10000；无 `converter` 且无 `enumMapping` 时 `valueType` 必须在默认支持类型内。
- `source` 的 `dataSource` 或取值函数抛异常时，导出以稳定 `ExcelExportException` 终止；`PagedDataSource` 返回 `null` 等非法行为不在约定内，业务实现应返回列表。

## 导出行为说明

- **列顺序**：只由 `ExportSheet.columns` 的声明顺序和 `valuesMapper` 返回值逐列对应决定；不读取 DTO 字段顺序、Map 顺序或注解。`valuesMapper` 返回的数组必须与列数对齐，否则属于调用方使用错误。
- **多 Sheet 与分页**：`ExportOptions.sheets` 顺序即工作簿 Sheet 顺序；Sheet 名必须非空且互不重复。`PagedDataSource.nextPage(pageIndex, pageSize)` 按页拉取，直到返回空 List；页大小由 `ExportSheet.pageSize` 决定。每页只作为当前页集合存在，框架不保留全量行。
- **写出路径**：先写入受控临时文件，成功后再有界复制到调用方 `OutputStream`；发生数据源、转换、限制、注入拒绝、超时或取消错误时不会向目标流输出半成品，临时文件在 `finally` 清理。导出过程不关闭调用方输出流（成功或失败均不关闭）。
- **空值与文本**：null 列值写为空白单元格；字符串默认不裁剪（导出保留原值，注入转义除外）。可选 `width(int)` 设置列宽（1..255）。
- **示例元数据**：`ExcelColumn.example` 仅保存契约元数据，首期不写入模板。
- **BigDecimal/整数精度**：BigDecimal 无法被 double 精确表示时导出为精确十进制文本；整数超出 double 精确整数范围时同样写文本。可安全表示的值写为数值单元格，避免静默丢精度。
- **公式注入**：所有字符串写成 OOXML 文本单元格，永不写为公式。`ESCAPE`（默认）对以 `=`、`+`、`-`、`@`、制表符、回车或换行开头的不可信字符串前缀单引号 `'`；`REJECT` 直接抛出 `FORMULA_INJECTION_REJECTED` 且不写出半成品。数值类型（包括负数金额）不套用该前缀。
- **非法字符**：字符串包含 XML 1.0 非法控制字符或未配对代理项时抛 `ILLEGAL_CHARACTER`；字符串长度超过列级/全局上限抛 `TEXT_TOO_LONG`。
- **导出限制**：超过 `limits.maxSheets`、列数、行数（单 Sheet 数据行）、`maxTextLength`、`maxOutputBytes` 以稳定错误码失败。

## 导入行为说明

- **流所有权**：`InputStream` 入口由框架以 8 KiB 缓冲有界复制到框架临时文件后预检/读取，读完不关闭调用方输入流；框架临时文件无论成功失败均删除。`Path` 入口只读打开调用方管理的文件，不删除、不改写文件内容与时间戳；仍执行相同输入大小、ZIP 预检与结构上限。当前不提供“由调用方提供输出流或已打开引擎对象”的低层入口。
- **Sheet 与表头**：优先 `sheetName`，其次 `sheetIndex`；都未设置读取第 0 个 Sheet；不存在或越界抛 `SHEET_NOT_FOUND`。表头行号 `headerRowNumber` 为 Excel 1 开始行号；表头行之前的内容被忽略；表头行缺失/全空抛 `HEADER_ROW_MISSING`。
- **表头结构**：未知表头由 `unknownColumnPolicy` 控制（默认 `FAIL`，`IGNORE` 忽略未声明列）；缺少任一已声明列抛 `COLUMN_MISSING`；同一文件表头重复命中同一声明列、或同一显式索引位置冲突（配置期）按 `DUPLICATE_COLUMN`/`IllegalArgumentException` 处理；一个表头文本同时匹配多个未绑定声明列抛 `DUPLICATE_COLUMN`；`requireDeclarationOrder(true)` 时声明列必须在文件中按声明顺序出现，否则 `COLUMN_ORDER_MISMATCH`。表头结构错误立即终止，不提交任何数据行。
- **显式列索引**：见公开 API 说明；显式索引位置的非空表头不匹配该列标签时抛 `COLUMN_HEADER_MISMATCH`。
- **逐行处理**：表头之后的数据行逐行处理；`ignoreEmptyRows(true)`（默认）跳过空白行（空白指没有任何非空单元格）；`false` 时空白行也按普通行做必填校验。默认不裁剪文本，只有列声明 `trim()`/`trim(true)` 的字符串列才裁剪首尾空白；空值判定使用裁剪后的文本。
- **必需列**：`required()` 的列在空白或空文本时记 `REQUIRED_VALUE_MISSING`；自定义转换器返回 null 也按空值处理。
- **文本长度**：列级 `maxTextLength` 与全局 `limits.maxTextLength` 取较小者。
- **错误收集**：数据错误不立即抛异常而是记入 `RowError` 并继续后续行；存在数据错误的行不回调消费者、计入 `failedRows`；成功行回调消费者。`maxErrors` 限制已收集错误条数，达到上限后新错误被丢弃并置 `truncated=true`；`failedRows` 仍统计所有失败行，`errorCount` 为实际收集条数。调用方必须用 `truncated` 判断错误列表是否完整。
- **回调与事务**：消费者在流式读取过程中逐行被调用；消费者抛出异常将终止导入并包装为 `ExcelImportException`（`ENGINE_ERROR` 或保留 `ExcelException` 错误码）。框架不自动开启/提交数据库事务，是否提交由调用方根据 `ImportResult` 统计与业务策略决定。
- **不执行公式**：`formulaCellPolicy=CACHED_VALUE`（默认）只读取文档缓存结果，缓存可能已过期，调用方应按业务可信度自行确认；没有可用缓存时报 `FORMULA_CACHE_MISSING`。`REJECT` 对任何带公式单元格报 `FORMULA_CELL_REJECTED`。框架从不计算公式或执行表达式。
- **错误单元格**：`errorCellPolicy=REJECT`（默认）对 Excel 错误单元格报 `ERROR_CELL_VALUE`；`AS_BLANK` 视为空值，仍受必填校验约束。注意 FastExcel 读取普通文本时，恰好等于 Excel 错误字面量（如 `#REF!`）的字符串文本也可能被识别为错误单元格，这是引擎返回类型的限制。

## 错误报告导出

`ExcelErrorReportExporter.exportErrors(...)` 复用 `ExcelExporter` 写出两个 Sheet（名称固定）：

| Sheet | 列（按顺序） | 说明 |
| --- | --- | --- |
| `导入汇总` | `Sheet名称`、`Sheet索引`、`总行数`、`成功行数`、`失败行数`、`已收集错误数`、`错误是否截断` | 恒为 1 条数据行，对应 `ImportResult` 统计与 `truncated` |
| `错误明细` | `Sheet名称`、`Sheet索引`、`Excel行号`、`列标识`、`列索引`、`错误码`、`消息Key`、`安全参数个数`、`安全参数`、`结果已截断` | 每个已收集 `RowError` 一行；`安全参数` 按原顺序以 `" | "` 拼接；每行重复截断标记 |

- 无行错误时明细 Sheet 只有表头，回读为 0 条数据行。`errors` 被截断时，汇总行 `错误是否截断=true`，明细每行 `结果已截断=true`，不会把截断列表误标为完整。
- 明细按 256 行分页映射为导出器行，仅复制当前页并逐页写出，不把明细工作簿聚合在堆内。
- `ErrorReportOptions` 默认 `FormulaInjectionPolicy.ESCAPE`、UTC、`CancellationToken.never()`、`ExcelLimits.defaults()`、无指定临时目录；可配置 `limits`、`formulaInjectionPolicy`、`zoneId`、`cancellationToken`、`tempDirectory`。报告中的文本（包括来自文件元数据的 Sheet 名称）同样经过注入防护：`REJECT` 下危险文本会令报告导出以 `FORMULA_INJECTION_REJECTED` 失败且不写目标流。
- 报告导出同样受 `maxOutputBytes`、`maxRows`、`maxSheets` 等上限约束，临时文件清理与不关闭调用方流语义同 `ExcelExporter`。若使用 `ExcelLimits` 将 `maxRows` 设得很小，错误明细行数可能先触及上限而整体导出失败，这是实际的 `ROW_LIMIT_EXCEEDED` 行为。
- 空参数错误在明细中写出空文本单元格，按框架“空文本视为空值”的导入语义回读为 null；`安全参数个数` 列提供准确计数以区分。

## 类型转换与日期时间

- **默认支持的 `valueType`**（未设置 `converter`/`enumMapping` 时）：`String`、`Object`、`BigDecimal`、`BigInteger`、`Byte`、`Short`、`Integer`、`Long`、`Float`、`Double`、`Boolean`、`LocalDate`、`LocalDateTime`、`LocalTime`、`Instant`、`OffsetDateTime`、`ZonedDateTime`。其它类型必须提供 `CellConverter`（或枚举 `enumMapping`）。
- **枚举**：必须用 `EnumMapping` 显式建立枚举值与字面量/消息 key 的映射；未映射的导入文本报 `ENUM_NOT_MAPPED`。`enumMapping` 会同步 `valueType` 为枚举类型，构建时校验一致。
- **自定义转换器**：导入通过 `convert(ReadCellContext)` 解码，导出通过 `format(Object, WriteCellContext)` 编码（默认原样返回，可只实现解码）。失败应抛 `CellConversionException`（框架转为行级错误，导出则包装为导出异常）；参数必须是安全参数，不含整格原文。
- **日期时间**：`ExportOptions.zoneId` 与 `ImportOptions.zoneId` 默认 UTC，必须显式设置所需业务时区，不读取 JVM 默认时区。导出 `LocalDate/LocalDateTime/LocalTime` 为 ISO 文本，瞬时类型按显式时区输出带偏移文本。导入时数值日期序列（Excel 1900/1904 日期系统）换算本地日期时间，1900 系统拒绝虚构闰日序列 60；`Instant/OffsetDateTime/ZonedDateTime` 仅接受带偏移/时区的文本，不把无偏移或纯数值序列猜测为某个时区。无缓存值的公式与错误单元格按前述策略处理。
- **空白与格式**：导入不会把数值/布尔强制当文本解析；数值单元格按原始十进制值解析，避免 double 精度丢失；浮点非有限值导出会被拒绝。

## 资源限制与安全防护

`ExcelLimits` 为不可变值对象，默认 `ExcelLimits.defaults()`；所有字段经 builder 或公共构造器设置并在构造时校验范围 `(0, ABSOLUTE]`（压缩比与超时单独校验），超过绝对上限即抛 `IllegalArgumentException`。限制由调用方显式传入，框架不提供进程级全局配置覆盖。

| 限制字段 | 默认值 | 绝对上限 | 作用域 |
| --- | --- | --- | --- |
| `maxInputBytes` | 64 MiB | 1 GiB | 导入输入字节上限（InputStream 复制计数；Path 长度检查） |
| `maxOutputBytes` | 256 MiB | 2 GiB | 导出文件字节上限 |
| `maxZipEntries` | 512 | 10 000 | ZIP 条目数（含目录条目） |
| `maxUncompressedBytes` | 256 MiB | 4 GiB | 实际累计解压字节 |
| `maxCompressionRatio` | 200.0 | 10 000.0 | 实际累计解压字节 / 输入字节 |
| `maxSheets` | 32 | 1024 | 工作簿 Sheet 数（导入预检/读取；导出选项） |
| `maxRows` | 100 000 | 1 048 576 | 单 Sheet 数据行数（导入/导出/报告） |
| `maxColumns` | 256 | 16 384 | 列数（导入表头/数据、导出列、显式列索引） |
| `maxTextLength` | 32 767 | 32 767 | 单个字符串单元格字符数上限（与列级上限取小） |
| `maxSingleEntryUncompressedBytes` | 128 MiB | 2 GiB | 实际单个 ZIP 条目解压字节数 |
| `maxSharedStrings` | 1 000 000 | 5 000 000 | `xl/sharedStrings.xml` 中 `si` 条目数 |
| `maxStyles` | 4 096 | 65 536 | `xl/styles.xml` 中 `cellXfs` 内 `xf` 数量 |
| `maxMergedCells` | 100 000 | 1 000 000 | 每个工作表 `mergeCell` 数量（逐表重新计数） |
| `maxCumulativeTextLength` | 16 000 000 | 64 000 000 | 共享字符串与工作表中 `<t>` 文本累计字符数 |
| `timeout` | 60 s | 24 h | 任务超时（在检查点轮询，超限抛 `TIMEOUT` 并终止任务） |

行错误收集上限由 `ImportOptions.maxErrors` 控制（0..10000，默认 100），不是 `ExcelLimits` 字段。取消通过 `CancellationToken.isCancelled()` 在流复制、预检、逐行/逐页写出检查点协作式轮询，触发时抛 `CANCELLED` 并清理资源。

**ZIP/XML 预检（在引擎解析之前，实际读取计数，不信任中央目录声明大小）**：

- 仅允许 OOXML 必要根：`[Content_Types].xml`、`_rels/`、`xl/`、`docProps/`；拒绝绝对路径、盘符、`..`、大小写重名、NUL 名称；拒绝 `vbaproject.bin`/`xl/macrosheets/`/`xl/macro*`（`MACRO_NOT_ALLOWED`）以及 `xl/embeddings/`、`xl/externallinks/`、`xl/activex/`、`xl/ctrlprops/`（`ZIP_UNSAFE_ENTRY`）；要求存在 `[Content_Types].xml` 与 `xl/workbook.xml`。
- `.xml/.rels` 实际读取时跨块大小写不敏感扫描 `<!DOCTYPE`/`<!ENTITY`，命中抛 `UNSAFE_XML`；结构扫描器使用 StAX 并显式设置 `SUPPORT_DTD=false`、`IS_SUPPORTING_EXTERNAL_ENTITIES=false`。
- 逐块实际计数每个条目解压量与全 ZIP 总解压量，分别检查单条目与总量/压缩比上限；超限立即失败且不回调任何数据行。
- 结构扫描只对 `xl/sharedStrings.xml`、`xl/styles.xml`、`xl/worksheets/*.xml` 做流式计数（不建 DOM/不保留文本），分别检查共享字符串数、`cellXfs` 样式数、每表合并单元格数与累计 `<t>` 文本字符数。
- 文件头必须是 ZIP `PK`（空 ZIP 头亦识别）；OLE2 复合文档返回 `UNSUPPORTED_FORMAT`，非 ZIP/损坏文件返回 `INVALID_FILE`；不支持旧版 `.xls`、加密容器、`.xlsm` 宏工作簿。

**明确未覆盖的安全/结构项**：完整 OWASP/OOXML 结构配额矩阵未实现——未限制每表单元格总数/节点总数、超链接/批注/数据验证/条件格式/绘图/定义名称数量、字体/填充/边框总数、跨表公式或文本之外的元素数；累计文本只统计共享字符串与工作表 `<t>`（不统计批注、页眉页脚、绘图文本等）；除所列白名单外其它 `xl/` 下普通条目未按内容分类限额；未做 ZIP 异常分片/重叠条目的完整取证级校验（依赖 JDK `ZipFile` 解析与逐条实际读取计数）；未独立审计或改写第三方 FastExcel 内部 SAX 解析器配置，传入引擎的文件仅依赖上述字节级声明预检和默认解析器行为作为防护。框架预检不替代网关/上传层的文件大小、鉴权与限流。

## 错误码约定

所有错误码实现 `com.snail.platform.framework.core.error.ErrorCode`；`code()` 稳定可低基数统计，`messageKey()` 为消息资源 key，`defaultHttpStatus()` 供上层 Web 适配参考。`ExcelErrorCode` 用于立即终止任务的结构/安全/资源/框架错误；`ExcelRowErrorCode` 用于可定位的行级数据错误（`RowError.errorCode()` 为稳定文本、`messageKey()` 为资源 key、`args` 仅安全参数）。

### 结构、安全与框架错误 `ExcelErrorCode`（`EXCEL_` + 枚举名）

| 枚举 | 典型触发 | messageKey |
| --- | --- | --- |
| `INVALID_ARGUMENT` | 调用参数/列定义不合法 | `excel.error.invalid_argument` |
| `INVALID_FILE` | 损坏/非 ZIP/非 xlsx 结构（含结构扫描 XML 损坏） | `excel.error.invalid_file` |
| `UNSUPPORTED_FORMAT` | OLE2、旧版 xls、缺失必要 OOXML 条目 | `excel.error.unsupported_format` |
| `ENCRYPTED_FILE` | 预留的错误码定义（首期不解析加密工作簿） | `excel.error.encrypted_file` |
| `MACRO_NOT_ALLOWED` | 含宏/VBA 内容 | `excel.error.macro_not_allowed` |
| `UNSAFE_XML` | XML 出现 `DOCTYPE`/`ENTITY` 声明 | `excel.error.unsafe_xml` |
| `ZIP_UNSAFE_ENTRY` | 路径穿越/非法路径/重名/嵌入对象/外链/ActiveX 等 | `excel.error.zip_unsafe_entry` |
| `INPUT_TOO_LARGE` | 输入字节超限（`args` 含上限） | `excel.error.input_too_large` |
| `OUTPUT_TOO_LARGE` | 导出字节超限 | `excel.error.output_too_large` |
| `ZIP_ENTRY_COUNT_EXCEEDED` | ZIP 条目数超限 | `excel.error.zip_entry_count_exceeded` |
| `ZIP_UNCOMPRESSED_SIZE_EXCEEDED` | 累计实际解压字节超限 | `excel.error.zip_uncompressed_size_exceeded` |
| `ZIP_ENTRY_UNCOMPRESSED_SIZE_EXCEEDED` | 单个条目实际解压字节超限 | `excel.error.zip_entry_uncompressed_size_exceeded` |
| `ZIP_COMPRESSION_RATIO_EXCEEDED` | 实际累计压缩比超限 | `excel.error.zip_compression_ratio_exceeded` |
| `SHEET_LIMIT_EXCEEDED` | Sheet 数超限 | `excel.error.sheet_limit_exceeded` |
| `ROW_LIMIT_EXCEEDED` | 数据行数超限 | `excel.error.row_limit_exceeded` |
| `COLUMN_LIMIT_EXCEEDED` | 列数超限 | `excel.error.column_limit_exceeded` |
| `TEXT_TOO_LONG` | 导出文本超过全局/列级上限 | `excel.error.text_too_long` |
| `SHARED_STRINGS_LIMIT_EXCEEDED` | 共享字符串条目数超限 | `excel.error.shared_strings_limit_exceeded` |
| `STYLES_LIMIT_EXCEEDED` | `cellXfs` 样式数量超限 | `excel.error.styles_limit_exceeded` |
| `MERGED_CELLS_LIMIT_EXCEEDED` | 单表合并单元格数量超限 | `excel.error.merged_cells_limit_exceeded` |
| `CUMULATIVE_TEXT_LENGTH_EXCEEDED` | 共享/内联文本累计字符数超限 | `excel.error.cumulative_text_length_exceeded` |
| `SHEET_NOT_FOUND` | 指定 Sheet 不存在/索引越界 | `excel.error.sheet_not_found` |
| `HEADER_ROW_MISSING` | 表头行缺失、全空或全空文本 | `excel.error.header_row_missing` |
| `COLUMN_MISSING` | 已声明列在表头找不到 | `excel.error.column_missing` |
| `DUPLICATE_COLUMN` | 表头重复/多列歧义/同一列被多次命中 | `excel.error.duplicate_column` |
| `UNKNOWN_COLUMN` | `FAIL` 策略下遇到未声明表头/表头外数据列 | `excel.error.unknown_column` |
| `COLUMN_ORDER_MISMATCH` | 要求声明顺序但实际列顺序不一致 | `excel.error.column_order_mismatch` |
| `COLUMN_HEADER_MISMATCH` | 显式列索引位置的非空表头不属于该列声明 | `excel.error.column_header_mismatch` |
| `TIMEOUT` | 任务超过 `limits.timeout` | `excel.error.timeout` |
| `CANCELLED` | `CancellationToken` 触发取消 | `excel.error.cancelled` |
| `IO_ERROR` | 输入输出读写失败 | `excel.error.io_error` |
| `DATA_SOURCE_ERROR` | 导出数据源读取失败（底层异常仅作 cause，不拼消息） | `excel.error.data_source_error` |
| `CONVERSION_FAILED` | 导出值无法编码为受支持单元格值 | `excel.error.conversion_failed` |
| `FORMULA_INJECTION_REJECTED` | `REJECT` 策略下危险前缀字符串 | `excel.error.formula_injection_rejected` |
| `ILLEGAL_CHARACTER` | XML 1.0 非法字符或未配对代理项 | `excel.error.illegal_character` |
| `ENGINE_ERROR` | 底层引擎抛出未归类异常 | `excel.error.engine_error` |

- `ExcelException` 是框架导出/导入异常基类（继承核心 `SnailException`）；`ExcelImportException`、`ExcelExportException` 分别用于导入/导出失败。异常消息只使用错误码等安全文本，不把底层异常消息、整格原文或本机路径拼入对外消息；底层异常可经 `getCause()` 诊断。
- 参数约定：超限类错误 `getArgs()` 含上限值；`UNKNOWN_COLUMN` 含表头文本，`COLUMN_MISSING`/`COLUMN_HEADER_MISMATCH` 等含列 id；其它安全参数为类型简单名、单元格种类、长度等。

### 行级数据错误 `ExcelRowErrorCode`（`EXCEL_ROW_` + 枚举名）

| 枚举 | 典型触发 | messageKey |
| --- | --- | --- |
| `REQUIRED_VALUE_MISSING` | 必填列值为空（含转换器返回 null） | `excel.row.required_value_missing` |
| `TEXT_TOO_LONG` | 单元格文本超长，参数为上限、实际长度 | `excel.row.text_too_long` |
| `CONVERSION_FAILED` | 自定义转换器抛出 `CellConversionException` 的通用兜底；参数为类型简单名 | `excel.row.conversion_failed` |
| `INVALID_NUMBER` | 数值文本/数值单元格无法按目标数值类型精确解析 | `excel.row.invalid_number` |
| `INVALID_INTEGER` | 整数值溢出或含小数 | `excel.row.invalid_integer` |
| `INVALID_BOOLEAN` | 布尔文本/单元格值无法解析 | `excel.row.invalid_boolean` |
| `INVALID_DATE` | 日期文本或 Excel 日期序列非法/无法按时区规则解析 | `excel.row.invalid_date` |
| `ENUM_NOT_MAPPED` | 枚举文本未命中显式映射 | `excel.row.enum_not_mapped` |
| `ENUM_MAPPING_MISSING` | 枚举类型缺少显式映射 | `excel.row.enum_mapping_missing` |
| `UNSUPPORTED_TYPE` | 声明类型不受默认转换器支持且无自定义转换器 | `excel.row.unsupported_type` |
| `FORMULA_CELL_REJECTED` | `FormulaCellPolicy.REJECT` 遇到公式单元格 | `excel.row.formula_cell_rejected` |
| `FORMULA_CACHE_MISSING` | `CACHED_VALUE` 下公式没有可用缓存值 | `excel.row.formula_cache_missing` |
| `ERROR_CELL_VALUE` | 错误单元格按 `ErrorCellPolicy.REJECT` 处理，参数为固定错误字面量 | `excel.row.error_cell_value` |

## 构建与验证

执行需求指定命令（在仓库根目录）：

```bash
mvn -B -pl snail-platform-framework/snail-platform-framework-excel -am test
```

本轮最终实测结果：**BUILD SUCCESS**。

- `snail-platform-framework-excel`：**30 tests，0 failures，0 errors，0 skipped**
  - `ExcelRoundTripTest` 5：真实导出→回读多 Sheet、BigDecimal 精度、日期时区、枚举/i18n、分页与空数据源、自定义转换器、数据源失败错误码。
  - `ExcelImportTest` 7：表头结构错误零回调/别名/忽略策略、行错误收集与截断、默认不 trim 与忽略空行、公式缓存值/拒绝策略、1900/1904 日期序列与时区无关性、带/不带 BOM 的合法 UTF-8/UTF-16 工作簿导入、超大指数整数错误不分配巨量整数。
  - `ExcelSafetyTest` 10：公式注入转义/拒绝、非法 XML 字符与超长文本、流不关闭与临时文件清理、异常消息不泄露与失败清理、输入/行/Sheet/列/文本限制、坏文件/OLE2/非 ZIP、ZIP 不安全结构与压缩炸弹、Unicode 编码 XML DTD 拒绝与 UTF-16 压缩炸弹按实际字节计量、取消、超时。
  - `ExcelFollowUpTest` 8：调用方 Path 文件不改不删（含坏文件与输入超限）、显式列索引优先/空表头/文本回退及不匹配与非法配置、错误报告 xlsx 导出回读（汇总/明细/安全参数/截断/共享注入防护/行上限）、空错误报告、单条目与累计文本超限、共享字符串/样式/合并单元格超限、新限制默认值与绝对上限。
- 同命令 reactor 上游：core 9 tests、bootstrap 9 tests、i18n 80 tests 全部通过。
- 测试为 JUnit 5 + AssertJ 的本地自动化测试，覆盖真实 xlsx 导出回读与手写最小 OOXML 工作簿（含 OOXML 结构负向样例）；最终日志位于模块 `target/test-followup-final.log`，surefire 报告位于 `target/surefire-reports/`。未执行基准、真实业务验收或生产环境测试。

## 职责边界与已知未完成项

**已实现并验证的边界**

- 首期仅 xlsx；列契约、多 Sheet、分页、类型转换、金额精度、显式时区、枚举映射、默认不 trim、公式注入防护、错误单元格/公式策略、结构错误提前失败、行错误上限与截断、输入/输出所有权、调用方 Path 只读入口、错误报告 xlsx 导出、15 项可配置资源/结构限制及绝对上限、取消/超时。
- 导出/导入均不在堆内聚合完整工作簿；临时文件在任务结束后清理（成功与失败均已测）。

**已知未完成/未验证项（请勿据此宣称已满足）**

1. **真实大文件基准未做**：未测量大工作簿的吞吐、峰值内存、GC、临时磁盘峰值、背压或端到端性能，也未做真实业务场景/数据库集成验收、Docker/压测。当前只是本地内存级功能与安全自动化验证。
2. **不完全的 OWASP/OOXML 结构上限**：仅实现上表所列限制；未限制单元格总数/XML 节点数、批注/超链接/数据验证/条件格式/绘图/字体/填充/边框等元素数量，累计文本只覆盖共享字符串与工作表 `<t>`。不存在“所有 OOXML 结构皆有界”的保证。
3. **引擎内部解析器未独立审计**：预检对全部 `.xml/.rels` 做字节级 DTD/ENTITY 拒绝，结构扫描器显式关闭 DTD/外部实体；FastExcel 自身 SAX 解析器的外部实体/实体扩展配置未独立审计或改写，其安全性依赖预检拒收与引擎默认行为。
4. **流式落点**：导入先把 `InputStream` 落到临时文件；导出先完整写临时文件再拷贝到调用方 `OutputStream`（失败时不写半成品），目标流在导出完成前收不到字节。不提供直接管道式增量写出或调用方临时文件导出入口，也暂不提供 `Path` 之外的模板/回调等扩展入口。
5. **无模板与 Web/观测集成**：无独立 `template` 包、不生成导入模板文件（`ExcelColumn.example` 仅契约元数据）；无 Spring/Servlet 自动配置、控制器或数据库读取器；无 metrics/日志/低基数观测接入。
6. **库 API 限制**：FastExcel 默认 `readDefaultReturn=STRING` 会丢失类型/公式/错误信息，本模块已显式使用 `READ_CELL_DATA`；普通文本恰好等于 Excel 错误字面量（如 `#REF!`）可能被引擎转为错误单元格类型并按错误策略处理；`CACHED_VALUE` 策略忠实返回缓存值而不检查新鲜度（缓存可能过期），框架不计算公式。
7. **错误报告固定结构**：Sheet 名称与列布局固定；空安全参数在报告中写成空文本，回读时为 null，需结合 `安全参数个数` 列判断；行错误列表依 `ImportResult` 截断，不额外重新扫描工作簿。
8. **未做对比选型验证**：按用户决定直接采用现有 FastExcel 1.3.0，未做与 Fesod/Apache POI 的性能或许可证/CVE 对比，未执行依赖漏洞扫描；未启动真实 Web 应用做端到端回归。
9. **其它格式不支持**：`.xls`、`.xlsb`、`.xlsm`、CSV、PDF、加密工作簿不支持；不校验上传文件名后缀，只按文件内容预检。

## License

[MIT](../../LICENSE)
