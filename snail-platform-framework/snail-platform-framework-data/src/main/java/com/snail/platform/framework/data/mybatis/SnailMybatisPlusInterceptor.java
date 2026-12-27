package com.snail.platform.framework.data.mybatis;

import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.parser.JsqlParserSupport;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.snail.platform.framework.data.audit.AuditFields;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.ExpressionVisitorAdapter;
import net.sf.jsqlparser.expression.JdbcParameter;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.statement.update.UpdateSet;
import org.apache.ibatis.cache.CacheKey;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.reflection.SystemMetaObject;
import java.sql.Connection;

/**
 * 在 MyBatis-Plus 内层插件执行前守住审计公共字段：创建人、创建人姓名与创建时间不进入任何 UPDATE 赋值。
 */
@Intercepts({
    @Signature(type = StatementHandler.class, method = "prepare", args = {Connection.class, Integer.class}),
    @Signature(type = StatementHandler.class, method = "getBoundSql", args = {}),
    @Signature(type = Executor.class, method = "update", args = {MappedStatement.class, Object.class}),
    @Signature(
            type = Executor.class,
            method = "query",
            args = {MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class}),
    @Signature(
            type = Executor.class,
            method = "query",
            args = {
                MappedStatement.class,
                Object.class,
                RowBounds.class,
                ResultHandler.class,
                CacheKey.class,
                BoundSql.class
            })
})
public final class SnailMybatisPlusInterceptor extends MybatisPlusInterceptor {

    /**
     * 先裁剪 UPDATE 与 INSERT ... ON DUPLICATE KEY UPDATE 对不可变审计列的赋值并同步参数映射，再交由 MyBatis-Plus 内层插件链处理。
     */
    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        if (invocation.getTarget() instanceof StatementHandler statementHandler) {
            // 仅 StatementHandler 拦截点持有可变的 BoundSql；Executor 拦截点直接透传
            PluginUtils.MPBoundSql boundSql = PluginUtils.mpStatementHandler(statementHandler).mPBoundSql();
            String original = boundSql.sql();
            ProtectedSql protectedSql = new AuditUpdateGuard().protect(original);
            if (!original.equals(protectedSql.sql())) {
                // SQL 被裁剪后必须同步删除被删表达式占用的参数映射，否则剩余占位符会错位
                List<ParameterMapping> mappings = new ArrayList<>(boundSql.parameterMappings());
                List<Integer> removedIndexes = protectedSql.removedParameterIndexes();
                for (int i = removedIndexes.size() - 1; i >= 0; i--) {
                    Integer index = removedIndexes.get(i);
                    if (index == null || index < 1 || index > mappings.size()) {
                        throw new IllegalArgumentException("Cannot safely align removed UPDATE audit parameters");
                    }
                    // JDBC 参数下标从 1 开始，映射列表下标从 0 开始
                    mappings.remove(index - 1);
                }
                boundSql.parameterMappings(mappings);
                boundSql.sql(protectedSql.sql());
            }
        }
        // 裁剪完成后交由父类按已注册的内层插件链继续处理
        return super.intercept(invocation);
    }

    /**
     * 在 MyBatis-Plus 生成审计 SQL 前校验标准 Mapper 的实体参数。
     * MyBatis-Plus 仅在实体声明了对应填充注解字段时才调用 MetaObjectHandler；
     * 因此完全没有声明审计属性的实体也必须在这里拒绝，不能落入数据库默认值。
     */
    static final class AuditableEntityGuard implements InnerInterceptor {

        /**
         * 在 INSERT/UPDATE 进入 SQL 生成前校验实体审计属性的可读写性。
         *
         * @param executor 当前执行器
         * @param statement 映射语句
         * @param parameter 原始参数，标准实体写入为实体本身或含 et 的参数表
         * @throws IllegalStateException 实体缺少本次写入必需的审计属性
         */
        @Override
        public void beforeUpdate(Executor executor, MappedStatement statement, Object parameter) {
            SqlCommandType command = statement.getSqlCommandType();
            if (command != SqlCommandType.INSERT && command != SqlCommandType.UPDATE) {
                return;
            }
            Object entity = findEntity(parameter);
            if (entity == null) {
                return;
            }
            // 日志型表（如 iam_audit_log）用 @NoAuditColumns 显式声明豁免
            if (entity.getClass().isAnnotationPresent(
                    com.snail.platform.framework.data.audit.NoAuditColumns.class)) {
                return;
            }
            org.apache.ibatis.reflection.MetaObject metaObject = SystemMetaObject.forObject(entity);
            // 完全未声明审计属性的实体必须拒绝：防止静默落入数据库默认值冒充可信审计；
            // 声明了的任一审计属性都必须具备可读写访问器，否则在 SQL 执行前失败
            boolean declaresAny = false;
            for (String field : AuditFields.DECLARABLE_AUDIT_FIELDS) {
                if (metaObject.hasGetter(field) || metaObject.hasSetter(field)) {
                    declaresAny = true;
                    AuditFields.requireAuditableProperties(metaObject, field);
                }
            }
            if (!declaresAny) {
                throw new IllegalStateException("Entity '" + entity.getClass().getName()
                        + "' declares no audit properties such as '" + AuditFields.CREATOR_ID
                        + "'; refusing to rely on database defaults. "
                        + "Append-only tables without audit columns must be annotated with @NoAuditColumns");
            }
        }

        /**
         * 从标准 Mapper 参数中取出 MyBatis-Plus 实体，跳过 Wrapper 与普通标量参数。
         *
         * @param parameter 原始调用参数
         * @return 受审计校验的实体；非实体或仅 Wrapper 更新时返回 null
         */
        private Object findEntity(Object parameter) {
            if (parameter instanceof Map<?, ?> values) {
                // MyBatis ParamMap 对缺失键的 get 会抛 BindingException，
                // 必须先 containsKey：无实体参数的自定义 XML 更新（散装 @Param）是合法场景
                if (!values.containsKey(Constants.ENTITY)) {
                    return null;
                }
                Object entity = values.get(Constants.ENTITY);
                return isEntity(entity) ? entity : null;
            }
            if (parameter instanceof Collection<?> values) {
                for (Object value : values) {
                    if (isEntity(value)) {
                        return value;
                    }
                }
                return null;
            }
            return isEntity(parameter) ? parameter : null;
        }

        /**
         * 判断参数是否为已注册的 MyBatis-Plus 实体。
         *
         * @param candidate 待判断参数
         * @return 是已注册实体时返回 true
         */
        private boolean isEntity(Object candidate) {
            return candidate != null && TableInfoHelper.getTableInfo(candidate.getClass()) != null;
        }
    }

    /**
     * 审计裁剪结果。
     *
     * @param sql 裁剪后的 SQL
     * @param removedParameterIndexes 被删除值表达式引用的 JDBC 参数索引（1 起始，升序）
     */
    private record ProtectedSql(String sql, List<Integer> removedParameterIndexes) {}

    /** JSqlParser 语句访问器：从 UPDATE 与 INSERT ... ON DUPLICATE KEY UPDATE 中剔除对不可变审计列的赋值。 */
    private static final class AuditUpdateGuard extends JsqlParserSupport {

        /** 不可在更新中改写的审计列：创建人 id、创建人姓名、创建时间。 */
        private static final Set<String> IMMUTABLE_COLUMNS =
                Set.of(AuditFields.CREATOR_ID_COLUMN, AuditFields.CREATOR_NAME_COLUMN, AuditFields.CREATE_TIME_COLUMN);

        /** 本次解析中被删除值表达式引用的参数索引，TreeSet 保证升序去重。 */
        private final Set<Integer> removedParameterIndexes = new TreeSet<>();

        /**
         * 解析并保护 SQL。
         *
         * @param sql 原始 SQL
         * @return 裁剪后的 SQL 及被移除的参数索引
         */
        private ProtectedSql protect(String sql) {
            // parserMulti 会依次回调对应的 processXxx 完成改写
            String guarded = parserMulti(sql, null);
            return new ProtectedSql(guarded, List.copyOf(removedParameterIndexes));
        }

        /** 处理 UPDATE：移除 SET 中对不可变审计列的赋值。 */
        @Override
        protected void processUpdate(Update update, int index, String sql, Object obj) {
            removeImmutableAssignments(update.getUpdateSets());
        }

        /** 处理 INSERT：仅裁剪 ON DUPLICATE KEY UPDATE 部分对不可变审计列的赋值。 */
        @Override
        protected void processInsert(Insert insert, int index, String sql, Object obj) {
            // 普通 INSERT 不改写；只处理冲突更新部分的 SET 列表
            if (insert.getDuplicateUpdateSets() != null && !insert.getDuplicateUpdateSets().isEmpty()) {
                removeImmutableAssignments(insert.getDuplicateUpdateSets());
            }
        }

        /** SELECT 不修改列值，无需处理。 */
        @Override
        protected void processSelect(Select select, int index, String sql, Object obj) {
            // SELECT 不涉及审计列赋值，无需处理。
        }

        /** DELETE 不涉及 SET 赋值，无需处理。 */
        @Override
        protected void processDelete(Delete delete, int index, String sql, Object obj) {
            // DELETE 不修改列值，不属于本守卫范围。
        }

        /**
         * 删除 SET 列表中不可变审计列的赋值并登记其参数索引。
         *
         * @param sets SET 赋值列表
         * @throws IllegalArgumentException 列与值数量不一致，或所有 SET 均被删空
         */
        private void removeImmutableAssignments(List<UpdateSet> sets) {
            if (sets == null || sets.isEmpty()) {
                return;
            }
            for (UpdateSet set : sets) {
                ExpressionList<Column> columns = set.getColumns();
                ExpressionList<?> values = set.getValues();
                if (columns == null || columns.isEmpty()) {
                    continue;
                }
                if (values == null || values.size() != columns.size()) {
                    // 列与值数量不一致时无法安全定位要删除的表达式
                    throw new IllegalArgumentException("Cannot safely validate UPDATE audit columns");
                }
                // 逆序删除，避免删除后未处理元素的下标前移
                for (int i = columns.size() - 1; i >= 0; i--) {
                    if (IMMUTABLE_COLUMNS.contains(columns.get(i).getColumnName().toLowerCase())) {
                        // 先登记值表达式引用的参数索引，稍后同步裁剪 parameterMappings
                        collectParameterIndexes(values.get(i));
                        columns.remove(i);
                        values.remove(i);
                    }
                }
            }
            // 列已全部删空的 SET 子项失去意义，一并移除
            sets.removeIf(set -> set.getColumns() == null || set.getColumns().isEmpty());
            if (sets.isEmpty()) {
                // 所有赋值都是不可变审计列时直接拒绝，不生成缺少 SET 的 UPDATE
                throw new IllegalArgumentException(
                        "creator_id, creator_name and create_time must not be modified by an UPDATE");
            }
        }

        /**
         * 收集被删值表达式中所有 JDBC 参数占位符的 1 起始索引。
         *
         * @param value 被删除的值表达式
         * @throws IllegalArgumentException 占位符没有可用索引
         */
        private void collectParameterIndexes(Object value) {
            if (!(value instanceof Expression expression)) {
                return;
            }
            ExpressionVisitorAdapter<Void> visitor = new ExpressionVisitorAdapter<>() {
                /**
                 * 收集被删审计字段值表达式中的 JDBC 参数索引。
                 *
                 * @param parameter JDBC 参数占位符
                 * @param context 表达式访问上下文
                 * @return 始终返回 null 以继续遍历
                 */
                @Override
                public <S> Void visit(JdbcParameter parameter, S context) {
                    Integer index = parameter.getIndex();
                    if (index == null) {
                        // 无法确定参数位置时安全失败，避免留下错位的参数映射
                        throw new IllegalArgumentException("Cannot safely identify removed UPDATE audit parameter");
                    }
                    removedParameterIndexes.add(index);
                    return null;
                }
            };
            // 递归访问表达式树，找出其中所有 JdbcParameter
            expression.accept(visitor, null);
        }
    }
}
