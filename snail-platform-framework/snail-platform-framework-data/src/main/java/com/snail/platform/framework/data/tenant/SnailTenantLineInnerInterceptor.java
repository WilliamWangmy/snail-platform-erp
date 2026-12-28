package com.snail.platform.framework.data.tenant;

import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.ExpressionVisitorAdapter;
import net.sf.jsqlparser.expression.JdbcParameter;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.Values;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.statement.update.UpdateSet;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.ParameterMapping;

/**
 * 在 MyBatis-Plus 租户拦截器基础上封堵 INSERT/UPDATE 显式携带 tenant_id 的跨租户写入。
 */
public final class SnailTenantLineInnerInterceptor extends TenantLineInnerInterceptor {

    /** 结合解析后的表引用判断白名单，避免限定名被截成最后一段后误放行。 */
    private final SnailTenantLineHandler tenantHandler;

    /**
     * 当前线程本次 SQL 处理中因移除不可信 tenant_id 而需同步删除的 JDBC 参数序号；
     * 在 beforePrepare 对齐 ParameterMapping 后于 finally 清理，避免线程复用造成串扰。
     */
    private final ThreadLocal<Set<Integer>> removedParameterIndexes = ThreadLocal.withInitial(TreeSet::new);

    /**
     * 创建租户拦截器。
     *
     * @param handler 提供可信租户值与平台表白名单的租户处理器
     */
    public SnailTenantLineInnerInterceptor(SnailTenantLineHandler handler) {
        super(handler);
        this.tenantHandler = handler;
    }

    /**
     * SQL 准备前先由父类改写租户条件，再同步删除被移除租户参数对应的 ParameterMapping，
     * 保证 SQL 占位符与参数列表仍然对齐。
     *
     * @param sh 语句处理器，用于读取改写后的参数映射
     * @param connection 当前数据库连接
     * @param transactionTimeout 事务超时时间，透传给父类
     */
    @Override
    public void beforePrepare(StatementHandler sh, Connection connection, Integer transactionTimeout) {
        Set<Integer> removed = removedParameterIndexes.get();
        try {
            // 父类改写 SQL 时会经 processInsert/processUpdate 记录被移除的参数序号。
            super.beforePrepare(sh, connection, transactionTimeout);
            if (removed.isEmpty()) {
                return;
            }
            PluginUtils.MPBoundSql boundSql = PluginUtils.mpStatementHandler(sh).mPBoundSql();
            List<ParameterMapping> mappings = new ArrayList<>(boundSql.parameterMappings());
            // 按序号从大到小删除，避免先删前面的元素导致后续下标偏移。
            for (Integer index : new TreeSet<>(removed).descendingSet()) {
                // 序号越界说明改写与参数映射不一致，拒绝执行（fail closed）。
                if (index == null || index < 1 || index > mappings.size()) {
                    throw new IllegalArgumentException("Cannot safely align removed tenant parameters");
                }
                mappings.remove(index - 1);
            }
            boundSql.parameterMappings(mappings);
        } finally {
            // 无论成功失败都清理本次线程记录，防止影响后续 SQL。
            removedParameterIndexes.remove();
        }
    }

    /**
     * 处理 INSERT：平台表白名单表交给父类原有逻辑；受保护表要求显式列清单与 VALUES 行，
     * 移除所有显式 tenant_id 列及对应值后，再由父类统一注入可信租户值。
     *
     * @param insert 解析得到的 INSERT 语句
     * @param index 语句序号
     * @param sql 原始 SQL
     * @param obj 参数或实体对象
     * @throws IllegalArgumentException INSERT 形态不受支持、列值数量不匹配或移除 tenant_id 后无业务列时抛出
     */
    @Override
    protected void processInsert(Insert insert, int index, String sql, Object obj) {
        if (tenantHandler.isPlatformTable(insert.getTable())) {
            // 仅精确命中平台表白名单的表委托父类处理，不注入租户列。
            super.processInsert(insert, index, sql, obj);
            return;
        }
        if (insert.getValues() == null || insert.getColumns() == null || insert.getColumns().isEmpty()) {
            // 缺少显式列清单或 VALUES 时无法安全定位 tenant_id，直接拒绝（fail closed）。
            throw new IllegalArgumentException(
                    "Tenant-scoped INSERT requires an explicit column list and VALUES");
        }
        String tenantColumn = getTenantLineHandler().getTenantIdColumn();
        ExpressionList<Column> columns = insert.getColumns();
        Values values = insert.getValues();
        ExpressionList<Expression> rows = values.getExpressions();
        if (rows == null || rows.isEmpty()) {
            throw new IllegalArgumentException("Tenant-scoped INSERT VALUES must not be empty");
        }
        int originalColumnCount = columns.size();
        List<ParenthesedExpressionList<?>> tuples = new ArrayList<>();
        if (rows instanceof ParenthesedExpressionList<?> singleRow) {
            tuples.add(singleRow);
        } else {
            for (Expression row : rows) {
                if (row instanceof ParenthesedExpressionList<?> tuple) {
                    tuples.add(tuple);
                } else {
                    // INSERT ... SELECT / SET 等非显式 VALUES 行无法逐列改写，拒绝执行。
                    throw new IllegalArgumentException(
                            "Tenant-scoped INSERT requires explicit VALUES rows; INSERT ... SELECT or SET is not supported");
                }
            }
        }
        // 每行值数量必须与列数量一致，否则无法建立列与值的对应关系。
        for (ParenthesedExpressionList<?> tuple : tuples) {
            if (tuple.size() != originalColumnCount) {
                throw new IllegalArgumentException("INSERT column count does not match VALUES count");
            }
        }
        // 从后往前遍历，删除列与每行同位置值不会影响尚未处理的列下标。
        for (int i = columns.size() - 1; i >= 0; i--) {
            if (tenantColumn.equalsIgnoreCase(columns.get(i).getColumnName())) {
                // 显式 tenant_id 一律视为不可信输入：移除其列和每行同位置值，由拦截器统一注入可信值。
                for (ParenthesedExpressionList<?> tuple : tuples) {
                    recordRemovedParameter(tuple.get(i));
                }
                columns.remove(i);
                for (ParenthesedExpressionList<?> tuple : tuples) {
                    tuple.remove(i);
                }
            }
        }
        if (insert.getColumns().isEmpty()) {
            // 不允许把整个 INSERT 改写成只剩租户列的注入语句。
            throw new IllegalArgumentException("Tenant-scoped INSERT must write at least one business column");
        }
        // ON DUPLICATE KEY UPDATE 中的 tenant_id 赋值同样移除，防止借冲突分支改租户。
        removeDuplicateTenantAssignments(insert.getDuplicateUpdateSets(), tenantColumn);
        // 已按完整表引用判定为受保护表，禁用父类按末段表名忽略的判断，确保补齐可信租户列与参数。
        tenantHandler.runForProtectedTable(() -> {
            super.processInsert(insert, index, sql, obj);
            return null;
        });
    }

    /**
     * 处理 UPDATE：平台表委托父类；受保护表移除 SET 中的 tenant_id 赋值，
     * 禁止通过更新修改租户归属，再由父类追加租户过滤条件。
     *
     * @param update 解析得到的 UPDATE 语句
     * @param index 语句序号
     * @param sql 原始 SQL
     * @param obj 参数或实体对象
     * @throws IllegalArgumentException SET 中 tenant_id 是唯一赋值或列值无法对应时抛出
     */
    @Override
    protected void processUpdate(Update update, int index, String sql, Object obj) {
        if (tenantHandler.isPlatformTable(update.getTable())) {
            // 平台表白名单表不追加租户条件。
            super.processUpdate(update, index, sql, obj);
            return;
        }
        String tenantColumn = getTenantLineHandler().getTenantIdColumn();
        List<UpdateSet> sets = update.getUpdateSets();
        if (sets != null) {
            for (UpdateSet set : sets) {
                removeTenantAssignments(set, tenantColumn);
            }
            // 移除 tenant_id 后清理空 SET 分组。
            sets.removeIf(set -> set.getColumns() == null || set.getColumns().isEmpty());
            if (sets.isEmpty()) {
                // 不允许只修改 tenant_id 的 UPDATE，避免产生无业务含义的跨租户写入。
                throw new IllegalArgumentException("tenant_id must not be modified by an UPDATE");
            }
        }
        // 已按完整表引用判定为受保护表，禁用父类按末段表名忽略的判断，统一追加可信租户过滤条件。
        tenantHandler.runForProtectedTable(() -> {
            super.processUpdate(update, index, sql, obj);
            return null;
        });
    }

    /**
     * 处理 DELETE：平台表委托父类；受保护表即使末段表名命中平台表白名单也要追加租户过滤条件，
     * 防止通过 Schema 限定的同名表跨租户删除。
     *
     * @param delete 解析得到的 DELETE 语句
     * @param index 语句序号
     * @param sql 原始 SQL
     * @param obj 参数或实体对象
     */
    @Override
    protected void processDelete(Delete delete, int index, String sql, Object obj) {
        if (tenantHandler.isPlatformTable(delete.getTable())) {
            // 仅当前 Schema 下精确命中的平台表不追加租户条件。
            super.processDelete(delete, index, sql, obj);
            return;
        }
        tenantHandler.runForProtectedTable(() -> {
            super.processDelete(delete, index, sql, obj);
            return null;
        });
    }

    /**
     * SELECT 的 JOIN、子查询与 FROM 表均经此入口添加租户条件；限定表不能因末段同名而绕过。
     *
     * @param table 解析后的表引用
     * @param where 未使用的原条件
     * @param whereSegment 未使用的条件片段
     * @return 平台表返回 null，其余表返回参数化租户条件
     */
    @Override
    public Expression buildTableExpression(Table table, Expression where, String whereSegment) {
        if (tenantHandler.isPlatformTable(table)) {
            return null;
        }
        return new EqualsTo(getAliasColumn(table), tenantHandler.getTenantId());
    }

    /**
     * 移除 INSERT ... ON DUPLICATE KEY UPDATE 中显式的 tenant_id 赋值，并清理空赋值组。
     *
     * @param sets 冲突更新赋值组，可为 null
     * @param tenantColumn 租户列名
     */
    private void removeDuplicateTenantAssignments(List<UpdateSet> sets, String tenantColumn) {
        if (sets == null) {
            return;
        }
        for (UpdateSet set : sets) {
            removeTenantAssignments(set, tenantColumn);
        }
        sets.removeIf(set -> set.getColumns() == null || set.getColumns().isEmpty());
    }

    /**
     * 从单个 UPDATE SET 分组中移除 tenant_id 赋值及其对应值；列与值数量不一致时拒绝改写。
     *
     * @param set 一个 SET 赋值组
     * @param tenantColumn 租户列名
     * @throws IllegalArgumentException 列值数量不一致，或移除的 tenant_id 值含无法定位的 JDBC 参数时抛出
     */
    private void removeTenantAssignments(UpdateSet set, String tenantColumn) {
        ExpressionList<Column> columns = set.getColumns();
        ExpressionList<?> values = set.getValues();
        if (columns == null || columns.isEmpty()) {
            return;
        }
        if (values == null || values.size() != columns.size()) {
            // 列与值不能一一对应时无法安全定位 tenant_id 对应值，拒绝执行（fail closed）。
            throw new IllegalArgumentException("Cannot safely validate UPDATE tenant_id assignments");
        }
        // 从后往前删除，避免下标前移影响剩余元素定位。
        for (int i = columns.size() - 1; i >= 0; i--) {
            if (tenantColumn.equalsIgnoreCase(columns.get(i).getColumnName())) {
                recordRemovedParameter(values.get(i));
                columns.remove(i);
                values.remove(i);
            }
        }
    }

    /**
     * 记录被移除 tenant_id 赋值中的 JDBC 参数序号，供 beforePrepare 同步删除对应 ParameterMapping。
     * 非表达式值或参数缺少序号时拒绝，避免参数错位。
     *
     * @param value 被移除赋值对应的值表达式
     * @throws IllegalArgumentException 值不是表达式，或其中 JDBC 参数缺少序号时抛出
     */
    private void recordRemovedParameter(Object value) {
        if (!(value instanceof Expression expression)) {
            throw new IllegalArgumentException("Cannot safely identify removed tenant parameter");
        }
        expression.accept(new ExpressionVisitorAdapter<Void>() {
            /**
             * 收集 JDBC 参数的序号；参数无序号时拒绝。
             */
            @Override
            public <S> Void visit(JdbcParameter parameter, S context) {
                Integer index = parameter.getIndex();
                if (index == null) {
                    // 无序号无法定位待删除的 ParameterMapping，拒绝执行（fail closed）。
                    throw new IllegalArgumentException("Cannot safely identify removed tenant parameter");
                }
                removedParameterIndexes.get().add(index);
                return null;
            }
        }, null);
    }
}
