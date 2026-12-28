package com.snail.platform.framework.data.datasource;

import java.io.PrintWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Statement;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.logging.Logger;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.AbstractDataSource;

/**
 * 池上的模块级逻辑数据源：每次借出绑定模块 Schema，归还前恢复并销毁不健康连接。
 */
final class SchemaBindingDataSource extends AbstractDataSource {

    /** 实际提供物理连接的底层连接池或主数据源。 */
    private final DataSource delegate;
    /** 本逻辑数据源要绑定并校验的目标模块 Schema。 */
    private final String schema;
    /** 当前模块的借出计数指标，与注册表观测的是同一实例。 */
    private final ConnectionBorrowMetrics borrowMetrics;

    /**
     * 创建使用独立借出计数器的模块逻辑数据源。
     *
     * @param delegate 提供物理连接的底层数据源，非空
     * @param schema 要绑定的模块 Schema，非空
     * @throws NullPointerException 任一参数为 {@code null} 时
     */
    SchemaBindingDataSource(DataSource delegate, String schema) {
        this(delegate, schema, new ConnectionBorrowMetrics());
    }

    /**
     * 创建共享调用方借出计数器的模块逻辑数据源。
     *
     * @param delegate 提供物理连接的底层数据源，非空
     * @param schema 要绑定的模块 Schema，非空
     * @param borrowMetrics 调用方提供的借出计数指标，非空
     * @throws NullPointerException 任一参数为 {@code null} 时
     */
    SchemaBindingDataSource(DataSource delegate, String schema, ConnectionBorrowMetrics borrowMetrics) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.schema = Objects.requireNonNull(schema, "schema");
        this.borrowMetrics = Objects.requireNonNull(borrowMetrics, "borrowMetrics");
    }

    /**
     * 从底层数据源借出连接并绑定模块 Schema，返回代理连接。
     * 借出失败会记录指标分类；绑定或代理创建失败时会销毁刚借出的连接。
     *
     * @return 绑定目标 Schema 的 JDBC 连接代理
     * @throws SQLException 底层借出或 Schema 绑定失败，或代理创建失败时
     */
    @Override
    public Connection getConnection() throws SQLException {
        long started = System.nanoTime();
        Connection connection;
        try {
            connection = delegate.getConnection();
        } catch (SQLException failure) {
            borrowMetrics.recordFailure(failure);
            throw failure;
        }
        borrowMetrics.recordAcquired(System.nanoTime() - started);
        try {
            // 绑定或代理创建失败时必须销毁物理连接，不能把未绑定或状态不明的连接还给池。
            SchemaBoundConnection handler = new SchemaBoundConnection(connection, schema);
            return (Connection) Proxy.newProxyInstance(
                    Connection.class.getClassLoader(), new Class<?>[] {Connection.class}, handler);
        } catch (Throwable failure) {
            // 先静默清理刚借出的连接，再保留 SQLException 或包装其他失败。
            destroyQuietly(connection);
            if (failure instanceof SQLException sql) {
                throw sql;
            }
            throw new SQLException("Could not bind connection to schema " + schema, failure);
        }
    }

    /**
     * 拒绝按调用方凭据借出连接；账号和密码只能配置在底层数据源。
     *
     * @param username 未使用的用户名
     * @param password 未使用的密码
     * @return 不返回
     * @throws SQLFeatureNotSupportedException 始终抛出
     */
    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        throw new SQLFeatureNotSupportedException("schema-bound module DataSource cannot override credentials");
    }

    /**
     * 读取底层数据源的日志 Writer。
     *
     * @return 底层数据源的日志 Writer
     * @throws IllegalStateException 底层读取抛出 SQLException 时，原异常作为 cause
     */
    @Override
    public PrintWriter getLogWriter() {
        try {
            return delegate.getLogWriter();
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read DataSource log writer", e);
        }
    }

    /**
     * 将日志 Writer 设置委托给底层数据源。
     *
     * @param out 要设置的日志 Writer
     * @throws SQLException 底层设置失败时
     */
    @Override
    public void setLogWriter(PrintWriter out) throws SQLException {
        delegate.setLogWriter(out);
    }

    /**
     * 将登录超时设置委托给底层数据源。
     *
     * @param seconds 登录超时，单位秒
     * @throws SQLException 底层设置失败时
     */
    @Override
    public void setLoginTimeout(int seconds) throws SQLException {
        delegate.setLoginTimeout(seconds);
    }

    /**
     * 读取底层数据源的登录超时。
     *
     * @return 登录超时，单位秒
     * @throws SQLException 底层读取失败时
     */
    @Override
    public int getLoginTimeout() throws SQLException {
        return delegate.getLoginTimeout();
    }

    /**
     * 读取底层数据源的父 Logger。
     *
     * @return 底层数据源的父 Logger
     * @throws UnsupportedOperationException 底层不支持 parent logger 时，原异常作为 cause
     */
    @Override
    public Logger getParentLogger() {
        try {
            return delegate.getParentLogger();
        } catch (SQLFeatureNotSupportedException e) {
            throw new UnsupportedOperationException(e);
        }
    }

    /**
     * 仅在当前逻辑数据源是 {@code iface} 实例时返回自身，不向底层对象解包。
     *
     * @param <T> 目标类型
     * @param iface 目标类型，非 {@code null}
     * @return 当前对象转换为 {@code iface} 后的引用
     * @throws NullPointerException {@code iface} 为 {@code null} 时
     * @throws SQLException 当前对象不是 {@code iface} 的实例时
     */
    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
        if (iface.isInstance(this)) {
            return iface.cast(this);
        }
        throw new SQLException("not a wrapper for " + iface);
    }

    /**
     * 仅判断当前逻辑数据源是否为 {@code iface} 的实例，不检查底层对象。
     *
     * @param iface 目标类型，非 {@code null}
     * @return 当前对象是 {@code iface} 的实例时为 true，否则为 false
     * @throws NullPointerException {@code iface} 为 {@code null} 时
     */
    @Override
    public boolean isWrapperFor(Class<?> iface) {
        return iface.isInstance(this);
    }

    /**
     * 静默销毁连接：优先 abort，失败时退回 close，销毁异常均忽略。
     *
     * @param connection 需要立即销毁的连接
     */
    private static void destroyQuietly(Connection connection) {
        try {
            // 优先 abort；失败时再尝试 close，销毁异常不能覆盖原始错误。
            connection.abort(Runnable::run);
        } catch (Throwable ignored) {
            try {
                connection.close();
            } catch (Throwable ignoredAgain) {
                // 已经没有可安全归还的连接
            }
        }
    }

    /**
     * 动态连接代理，只负责 Schema 生命周期与关闭状态，其余 JDBC 调用原样转发。
     */
    private static final class SchemaBoundConnection implements InvocationHandler {

        /** 被代理的底层池连接。 */
        private final Connection delegate;
        /** 必须保持绑定的目标模块 Schema。 */
        private final String targetSchema;
        /** 借出时的原始 catalog；读取失败或驱动返回 {@code null} 时为 {@code null}。 */
        private final String originalCatalog;
        /** 借出时的原始 schema；读取失败或驱动返回 {@code null} 时为 {@code null}。 */
        private final String originalSchema;
        /** 代理是否已关闭，用于幂等 close 及关闭后拦截普通调用。 */
        private boolean closed;
        /** 本次是否成功执行过 catalog 切换，决定关闭时是否恢复原 catalog。 */
        private boolean catalogBound;
        /** 本次是否成功执行过 schema 切换，决定关闭时是否恢复原 schema。 */
        private boolean schemaBound;

        /**
         * 保存原始 catalog/schema，并将连接绑定到目标 Schema。
         * 绑定失败时尝试恢复已改动的状态；恢复异常作为 suppressed 附在原异常上后继续抛出原异常。
         *
         * @param connection 刚从底层池借出的连接
         * @param targetSchema 要绑定的模块 Schema
         * @throws SQLException 绑定失败时；回滚失败会通过 suppressed 异常保留
         */
        SchemaBoundConnection(Connection connection, String targetSchema) throws SQLException {
            this.delegate = connection;
            this.targetSchema = targetSchema;
            String catalog = null;
            String schema = null;
            try {
                catalog = connection.getCatalog();
                schema = connection.getSchema();
            } catch (SQLException ignored) {
                // 个别驱动不支持 catalog/schema 读取；保留 null，由后续绑定和校验处理。
            }
            this.originalCatalog = catalog;
            this.originalSchema = schema;
            try {
                // 尝试绑定目标 Schema；若抛出 SQLException，由 catch 恢复已改动的状态。
                bind(connection);
            } catch (SQLException failure) {
                try {
                    restore(connection);
                } catch (SQLException restoreFailure) {
                    // 保留原始绑定异常，把恢复失败作为 suppressed 附加。
                    failure.addSuppressed(restoreFailure);
                }
                throw failure;
            }
        }

        /**
         * 先尝试 catalog、再尝试 schema 绑定，并用实际读回值校验绑定结果。
         * 只有成功执行的切换才标记为待恢复。
         *
         * @param connection 尚可直接操作的底层连接
         * @throws SQLException 切换或最终校验失败时；由调用方负责回滚已完成的切换
         */
        private void bind(Connection connection) throws SQLException {
            boolean targetInCatalog = false;
            try {
                targetInCatalog = targetSchema.equals(connection.getCatalog());
            } catch (SQLException ignored) {
                // 后续仍可尝试 schema
            }
            if (!targetInCatalog) {
                // 先尝试把目标 Schema 设为 catalog（MySQL 等以此表示 Schema）；成功后标记待恢复。
                try {
                    connection.setCatalog(targetSchema);
                    catalogBound = true;
                } catch (SQLFeatureNotSupportedException ignored) {
                    // 驱动只支持 schema 时由下面的 setSchema 处理
                }
            }
            try {
                // 再按忽略大小写比较并切换 schema；不支持该 API 时由 catalog 结果兜底。
                String current = connection.getSchema();
                if (!targetSchema.equalsIgnoreCase(current)) {
                    connection.setSchema(targetSchema);
                    schemaBound = true;
                }
            } catch (SQLFeatureNotSupportedException ignored) {
                // MySQL Connector/J 以 catalog 表示 schema
            } catch (AbstractMethodError ignored) {
                // JDBC 4.0 之前的代理驱动
            }
            String actualCatalog = safeCatalog(connection);
            String actualSchema = safeSchema(connection);
            // 实际 catalog 精确匹配，或实际 schema 忽略大小写匹配，任一项成立才算绑定成功。
            if (!targetSchema.equals(actualCatalog)
                    && (actualSchema == null || !targetSchema.equalsIgnoreCase(actualSchema))) {
                throw new SQLException("Could not bind connection to schema " + targetSchema);
            }
        }

        /**
         * 按与绑定相反的顺序恢复本次成功修改过的 schema、catalog，未修改的维度不动。
         * 多个恢复失败会合并保留：首个失败作为主异常，后续失败作为 suppressed 附加。
         *
         * @param connection 尚可直接操作的底层连接
         * @throws SQLException 任一已改动维度恢复失败时
         */
        private void restore(Connection connection) throws SQLException {
            SQLException failure = null;
            // 与绑定顺序相反：先恢复 schema，再恢复 catalog；首个失败记录下来后继续尝试另一维度。
            if (schemaBound) {
                try {
                    connection.setSchema(originalSchema);
                } catch (SQLException | AbstractMethodError e) {
                    failure = asSql(e);
                }
            }
            if (catalogBound) {
                try {
                    connection.setCatalog(originalCatalog);
                } catch (SQLException e) {
                    if (failure == null) {
                        failure = e;
                    } else {
                        failure.addSuppressed(e);
                    }
                }
            }
            if (failure != null) {
                throw failure;
            }
        }

        /**
         * 安全读取当前 catalog，读取失败或驱动不支持时返回 {@code null}。
         *
         * @param connection 底层连接
         * @return 当前 catalog，不可读时为 {@code null}
         */
        private String safeCatalog(Connection connection) {
            try {
                return connection.getCatalog();
            } catch (SQLException | AbstractMethodError e) {
                return null;
            }
        }

        /**
         * 安全读取当前 schema，读取失败或驱动不支持时返回 {@code null}。
         *
         * @param connection 底层连接
         * @return 当前 schema，不可读时为 {@code null}
         */
        private String safeSchema(Connection connection) {
            try {
                return connection.getSchema();
            } catch (SQLException | AbstractMethodError e) {
                return null;
            }
        }

        /**
         * 将恢复阶段的非 SQL 异常转换为 SQLException，原 SQLException 保持实例不变。
         *
         * @param failure 恢复阶段的异常，非空
         * @return 可直接抛出的 SQLException
         */
        private SQLException asSql(Throwable failure) {
            if (failure instanceof SQLException sql) {
                return sql;
            }
            return new SQLException("Could not restore connection schema", failure);
        }

        /**
         * 统一处理 close/abort、关闭状态、连接身份语义和 Schema 切换限制，其余 JDBC 方法反射转发。
         *
         * @param proxy 代理连接自身，用于按对象身份实现 equals/hashCode
         * @param method 被调用的 JDBC 方法
         * @param args 方法参数，可为 {@code null}
         * @return 转发调用的返回值；close、abort 返回 {@code null}
         * @throws Throwable 底层方法抛出的原始异常，或关闭、禁止切换 Schema 时的 SQLException
         */
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            // 先处理代理自身的生命周期与身份语义，其余调用再检查状态后转发。
            String name = method.getName();
            switch (name) {
                case "close":
                    close();
                    return null;
                case "isClosed":
                    // 本地关闭标志优先，关闭后不再询问可能已归还池的底层连接。
                    return closed || delegate.isClosed();
                case "abort":
                    // abort 直接销毁底层连接而非归还，不恢复 Schema；先标记关闭以拒绝后续普通调用。
                    closed = true;
                    delegate.abort((Executor) args[0]);
                    return null;
                case "equals":
                    // 代理按对象身份实现 equals/hashCode，toString 只暴露目标 Schema 名。
                    return proxy == args[0];
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "toString":
                    return "SchemaBoundConnection[" + targetSchema + "]";
                default:
                    break;
            }
            // 关闭后拒绝其他普通调用，防止继续使用已标记结束的代理连接。
            if (closed) {
                throw new SQLException("Connection is closed");
            }
            // 绑定期间禁止切换到其他 catalog/schema，保证模块 SQL 不脱离目标 Schema；
            // 允许重复设置当前已绑定的目标 Schema（Flyway 等框架会校准当前 Schema）。
            if ("setCatalog".equals(name) || "setSchema".equals(name)) {
                if (args != null && args.length == 1 && targetSchema.equals(args[0])) {
                    return null;
                }
                throw new SQLFeatureNotSupportedException("schema-bound connection cannot change schema");
            }
            // 禁止通过 unwrap 取得底层连接旁路模块数据源与 Schema 绑定。
            if ("unwrap".equals(name)) {
                Class<?> iface = args != null && args.length == 1 ? (Class<?>) args[0] : null;
                if (iface != null && iface.isInstance(proxy)) {
                    return iface.cast(proxy);
                }
                throw new SQLFeatureNotSupportedException("schema-bound connection cannot be unwrapped to "
                        + (iface == null ? "null" : iface.getName()));
            }
            if ("isWrapperFor".equals(name)) {
                Class<?> iface = args != null && args.length == 1 ? (Class<?>) args[0] : null;
                return iface != null && iface.isInstance(proxy);
            }
            if ("prepareStatement".equals(name) || "prepareCall".equals(name)) {
                // 预编译入口先校验 SQL，拒绝切库语句进入驱动。
                if (args != null && args.length > 0 && args[0] instanceof String sql) {
                    SchemaBoundSqlGuard.check(sql);
                }
            }
            Object result;
            try {
                // 还原反射包装，向调用方抛出底层方法的原始结果或异常。
                result = method.invoke(delegate, args);
            } catch (InvocationTargetException e) {
                throw e.getTargetException();
            }
            // 语句与结果集同样需要代理，防止通过 getConnection/unwrap 取回未受控对象。
            if (result instanceof Statement statement) {
                Class<?> statementType = statementType(name);
                if (statementType != null) {
                    return wrapStatement(statement, statementType, proxy);
                }
            }
            return result;
        }

        /**
         * 幂等关闭代理：先恢复此前改过的 catalog/schema，再归还底层连接。
         * 恢复失败时尝试用 abort 销毁连接并抛出 SQLException，避免状态不明的连接回池；
         * abort 自身失败会作为 suppressed 异常保留。
         *
         * @throws SQLException 恢复或底层归还失败时；恢复失败时原因为恢复异常
         */
        private void close() throws SQLException {
            if (closed) {
                return;
            }
            // 先置关闭标志，使重复 close 直接返回，恢复失败后代理也保持关闭。
            closed = true;
            SQLException restoreFailure = null;
            try {
                restore(delegate);
            } catch (SQLException e) {
                restoreFailure = e;
            }
            if (restoreFailure != null) {
                // 状态不明的连接不能回到池中；abort 直接终止底层连接，避免被再次借用。
                try {
                    delegate.abort(Runnable::run);
                } catch (Throwable abortFailure) {
                    restoreFailure.addSuppressed(abortFailure);
                }
                throw new SQLException(
                        "Failed to restore schema for module connection; underlying connection was destroyed",
                        restoreFailure);
            }
            // 只有恢复成功才走底层连接的正常归还路径。
            delegate.close();
        }
    }

    /**
     * 按创建语句的连接方法返回需要暴露的 JDBC 接口类型。
     *
     * @param methodName 连接方法名
     * @return 语句接口类型；非语句创建方法返回 {@code null}
     */
    private static Class<?> statementType(String methodName) {
        switch (methodName) {
            case "createStatement":
                return Statement.class;
            case "prepareStatement":
                return PreparedStatement.class;
            case "prepareCall":
                return CallableStatement.class;
            default:
                return null;
        }
    }

    /**
     * 包装物理语句，拦截字符串执行入口的切库 SQL 并遮蔽底层解包能力。
     *
     * @param delegate 底层语句
     * @param statementType 对外暴露的语句接口
     * @param connectionProxy 所属模块连接代理
     * @return 语句代理
     */
    private static Object wrapStatement(Statement delegate, Class<?> statementType, Object connectionProxy) {
        InvocationHandler handler = new SchemaBoundStatement(delegate, connectionProxy);
        return Proxy.newProxyInstance(
                SchemaBindingDataSource.class.getClassLoader(), new Class<?>[] {statementType}, handler);
    }

    /**
     * 包装物理结果集，使其 getStatement 返回受控语句代理且不能解包到底层对象。
     *
     * @param delegate 底层结果集
     * @param statementProxy 创建该结果集的语句代理
     * @return 结果集代理
     */
    private static Object wrapResultSet(ResultSet delegate, Object statementProxy) {
        InvocationHandler handler = new SchemaBoundResultSet(delegate, statementProxy);
        return Proxy.newProxyInstance(
                SchemaBindingDataSource.class.getClassLoader(), new Class<?>[] {ResultSet.class}, handler);
    }

    /**
     * 模块语句代理：执行字符串 SQL 前做切库校验，其余调用转发给底层语句。
     */
    private static final class SchemaBoundStatement implements InvocationHandler {

        /** 被代理的底层语句。 */
        private final Statement delegate;
        /** 创建该语句的模块连接代理。 */
        private final Object connectionProxy;

        /**
         * 创建语句代理处理器。
         *
         * @param delegate 底层语句
         * @param connectionProxy 模块连接代理
         */
        SchemaBoundStatement(Statement delegate, Object connectionProxy) {
            this.delegate = delegate;
            this.connectionProxy = connectionProxy;
        }

        /**
         * 拦截字符串执行、addBatch 与解包语义，其余方法转发给底层语句。
         *
         * @param proxy 语句代理自身
         * @param method 被调用的 JDBC 方法
         * @param args 方法参数，可为 {@code null}
         * @return 底层返回值；结果集会被包装为受控代理
         * @throws Throwable 底层异常或切库、禁止解包时的 SQLException
         */
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            switch (name) {
                case "getConnection":
                    return connectionProxy;
                case "unwrap": {
                    Class<?> iface = args != null && args.length == 1 ? (Class<?>) args[0] : null;
                    if (iface != null && iface.isInstance(proxy)) {
                        return iface.cast(proxy);
                    }
                    throw new SQLFeatureNotSupportedException("schema-bound statement cannot be unwrapped to "
                            + (iface == null ? "null" : iface.getName()));
                }
                case "isWrapperFor": {
                    Class<?> iface = args != null && args.length == 1 ? (Class<?>) args[0] : null;
                    return iface != null && iface.isInstance(proxy);
                }
                case "execute":
                case "executeUpdate":
                case "executeLargeUpdate":
                case "addBatch":
                    // 直接执行/批处理的 SQL 文本同样禁止切换 Schema。
                    if (args != null && args.length > 0 && args[0] instanceof String sql) {
                        SchemaBoundSqlGuard.check(sql);
                    }
                    break;
                default:
                    break;
            }
            Object result;
            try {
                result = method.invoke(delegate, args);
            } catch (InvocationTargetException e) {
                throw e.getTargetException();
            }
            if (result instanceof ResultSet resultSet) {
                return wrapResultSet(resultSet, proxy);
            }
            return result;
        }
    }

    /**
     * 模块结果集代理：遮蔽底层语句与解包能力，其余调用转发给底层结果集。
     */
    private static final class SchemaBoundResultSet implements InvocationHandler {

        /** 被代理的底层结果集。 */
        private final ResultSet delegate;
        /** 产生该结果集的模块语句代理。 */
        private final Object statementProxy;

        /**
         * 创建结果集代理处理器。
         *
         * @param delegate 底层结果集
         * @param statementProxy 模块语句代理
         */
        SchemaBoundResultSet(ResultSet delegate, Object statementProxy) {
            this.delegate = delegate;
            this.statementProxy = statementProxy;
        }

        /**
         * 返回受控语句代理，拒绝解包到底层结果集，其余方法转发。
         *
         * @param proxy 结果集代理自身
         * @param method 被调用的 JDBC 方法
         * @param args 方法参数，可为 {@code null}
         * @return 底层结果集返回值或受控语句代理
         * @throws Throwable 底层异常或禁止解包时的 SQLException
         */
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            switch (name) {
                case "getStatement":
                    return statementProxy;
                case "unwrap": {
                    Class<?> iface = args != null && args.length == 1 ? (Class<?>) args[0] : null;
                    if (iface != null && iface.isInstance(proxy)) {
                        return iface.cast(proxy);
                    }
                    throw new SQLFeatureNotSupportedException("schema-bound result set cannot be unwrapped to "
                            + (iface == null ? "null" : iface.getName()));
                }
                case "isWrapperFor": {
                    Class<?> iface = args != null && args.length == 1 ? (Class<?>) args[0] : null;
                    return iface != null && iface.isInstance(proxy);
                }
                default:
                    break;
            }
            try {
                return method.invoke(delegate, args);
            } catch (InvocationTargetException e) {
                throw e.getTargetException();
            }
        }
    }
}
