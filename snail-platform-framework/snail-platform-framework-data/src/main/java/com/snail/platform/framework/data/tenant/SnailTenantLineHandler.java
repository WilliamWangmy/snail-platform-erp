package com.snail.platform.framework.data.tenant;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;

/**
 * 受保护表的租户条件处理器；租户身份只来自可信 {@link TenantProvider}，缺失或非法时拒绝 SQL。
 */
public final class SnailTenantLineHandler implements TenantLineHandler {

    /** 固定租户列名。 */
    public static final String TENANT_COLUMN = "tenant_id";

    /** 可信租户上下文来源，仅在无受控作用域绑定时读取。 */
    private final TenantProvider tenantProvider;
    /** 平台表精确白名单策略，决定哪些表绕过租户条件。 */
    private final TenantTablePolicy tablePolicy;
    /** 当前线程受控跨租户作用域绑定的目标租户 ID；仅在 runWithTenant 内生效。 */
    private final ThreadLocal<Long> scopedTenantId = new ThreadLocal<>();
    /** 当前线程是否正在处理已判定为受保护表的写入，避免限定表名末段命中白名单时被父类跳过。 */
    private final ThreadLocal<Boolean> forceProtectedTable = new ThreadLocal<>();

    /**
     * 创建处理器。
     *
     * @param tenantProvider 可信租户上下文
     * @param tablePolicy 平台表精确白名单策略
     */
    public SnailTenantLineHandler(TenantProvider tenantProvider, TenantTablePolicy tablePolicy) {
        this.tenantProvider = Objects.requireNonNull(tenantProvider, "tenantProvider");
        this.tablePolicy = Objects.requireNonNull(tablePolicy, "tablePolicy");
    }

    /**
     * 获取参数化租户 ID 表达式。
     *
     * @return LongValue；上下文缺失或非正整数时抛出异常拒绝执行
     * @throws IllegalStateException 可信租户 ID 缺失或非正整数时抛出
     */
    @Override
    public Expression getTenantId() {
        // 优先取受控作用域的绑定，避免显式跨租户执行被外层上下文覆盖。
        Long tenantId = scopedTenantId.get();
        if (tenantId == null) {
            // 无作用域绑定时只信任 TenantProvider 提供的已认证租户。
            tenantId = tenantProvider.currentTenantId();
        }
        // 缺失或非法租户 ID 直接抛错（fail closed），不生成无条件或可绕过的 SQL。
        if (tenantId == null || tenantId <= 0) {
            throw new IllegalStateException("Trusted tenant context is missing or invalid");
        }
        return new LongValue(tenantId);
    }

    /**
     * 返回当前线程由受控跨租户执行入口绑定的目标租户 ID。
     *
     * <p>仅用于框架安全适配层读取受控执行的当前租户；普通业务代码不得依赖该值绕过
     * TenantProvider，未处于受控绑定作用域时返回 null。</p>
     *
     * @return 受控绑定的目标租户 ID，未绑定时为 null
     */
    public Long currentScopedTenantId() {
        return scopedTenantId.get();
    }

    /**
     * 在受控作用域内临时绑定目标租户；仅由同包受控执行入口调用，不开放给普通业务自行切换租户。
     *
     * @param tenantId 已授权的目标租户
     * @param action 在该租户上下文中执行的普通 Mapper 调用
     * @param <T> 返回类型
     * @return 动作返回值
     * @throws RuntimeException 动作抛出的运行时异常原样传播，且绑定仍会恢复
     */
    <T> T runWithTenant(long tenantId, Supplier<T> action) {
        // 保存当前线程的原绑定，供 finally 精确恢复（可能为 null 或外层租户）。
        Long previous = scopedTenantId.get();
        scopedTenantId.set(tenantId);
        try {
            return action.get();
        } finally {
            // 原来无绑定则 remove，避免线程池复用残留；原有绑定则恢复为外层值。
            if (previous == null) {
                scopedTenantId.remove();
            } else {
                scopedTenantId.set(previous);
            }
        }
    }

    /**
     * 返回所有受保护表统一的租户列名。
     *
     * @return 固定列名 {@value #TENANT_COLUMN}
     */
    @Override
    public String getTenantIdColumn() {
        return TENANT_COLUMN;
    }

    /**
     * 判断表是否绕过租户条件；仅精确命中平台表白名单时忽略。
     *
     * @param tableName SQL 中的单个未限定表名，可带成对引用符
     * @return 白名单平台表返回 true，其余受保护表返回 false
     */
    @Override
    public boolean ignoreTable(String tableName) {
        // 写入入口已按完整表引用（含 Schema 限定）判定为受保护表时，父类不能再按末段表名跳过注入。
        if (Boolean.TRUE.equals(forceProtectedTable.get())) {
            return false;
        }
        return tablePolicy.isPlatformTable(tableName);
    }

    /**
     * 在已确认受保护表的写入路径上暂时关闭按表名忽略的判断，执行结束或异常后恢复原状态。
     *
     * @param action 依赖父类租户改写逻辑执行的动作
     * @param <T> 返回值类型
     * @return 动作返回值
     */
    <T> T runForProtectedTable(Supplier<T> action) {
        // 保存外层状态，支持嵌套调用后精确恢复，避免线程池复用残留。
        Boolean previous = forceProtectedTable.get();
        forceProtectedTable.set(Boolean.TRUE);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                forceProtectedTable.remove();
            } else {
                forceProtectedTable.set(previous);
            }
        }
    }

    /**
     * 仅当前数据源下未限定的精确平台表可绕过过滤；显式指定其他 Schema 的表一律按受保护表处理。
     *
     * @param table 解析后的表引用
     * @return 无 Schema 限定且精确命中白名单时为 true
     */
    public boolean isPlatformTable(Table table) {
        return table != null && table.getCatalogName() == null && table.getDatabaseName() == null
                && table.getSchemaName() == null && tablePolicy.isPlatformTable(table.getName());
    }

    /**
     * 不关闭 INSERT 的租户列注入；显式携带的 tenant_id 由子类清理后再统一注入可信值。
     *
     * @param columns 待插入列
     * @param tenantIdColumn 租户列名
     * @return 恒为 false，始终由拦截器注入租户列
     */
    @Override
    public boolean ignoreInsert(List<Column> columns, String tenantIdColumn) {
        // 插入列与值由 SnailTenantLineInnerInterceptor 清理后统一注入，不能关闭注入。
        return false;
    }
}
