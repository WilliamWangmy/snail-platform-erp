package com.snail.platform.framework.data.datasource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Statement;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 模块逻辑数据源防护测试：验证 SQL 切换 Schema、连接/语句/结果集解包均无法绕过模块 Schema 绑定。
 */
class SchemaBindingDataSourceGuardTest {

    /** 目标模块 Schema。 */
    private static final String SCHEMA = "snail_demo";
    /** 用于验证越权切换的另一个 Schema。 */
    private static final String OTHER_SCHEMA = "other_schema";
    /** 底层 H2 数据源。 */
    private JdbcDataSource primary;

    /**
     * 创建独立内存库，在两个 Schema 中建立同名表并写入可区分的数据行。
     *
     * @throws Exception 初始化数据库失败时抛出
     */
    @BeforeEach
    void setUp() throws Exception {
        primary = new JdbcDataSource();
        primary.setURL("jdbc:h2:mem:guard_" + System.nanoTime()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        primary.setUser("sa");
        try (Connection raw = primary.getConnection(); Statement statement = raw.createStatement()) {
            statement.execute("CREATE SCHEMA " + SCHEMA);
            statement.execute("CREATE SCHEMA " + OTHER_SCHEMA);
            // 两个 Schema 各建一张同名表，用不同的行数证明连接始终停留在模块 Schema。
            statement.execute("CREATE TABLE " + SCHEMA + ".t (id INT)");
            statement.execute("CREATE TABLE " + OTHER_SCHEMA + ".t (id INT)");
            statement.execute("INSERT INTO " + SCHEMA + ".t VALUES (1)");
            statement.execute("INSERT INTO " + OTHER_SCHEMA + ".t VALUES (2)");
        }
    }

    /**
     * 验证连接与语句入口的 SET SCHEMA、USE、多语句夹带均被拒绝，且合法查询仍读取模块 Schema 的数据。
     *
     * @throws Exception 执行测试 SQL 失败时抛出
     */
    @Test
    void blocksSchemaSwitchingBetweenSchemas() throws Exception {
        SchemaBindingDataSource dataSource = new SchemaBindingDataSource(primary, SCHEMA);
        try (Connection connection = dataSource.getConnection()) {
            assertThat(connection.getSchema()).isEqualToIgnoringCase(SCHEMA);
            try (Statement statement = connection.createStatement()) {
                // 连接 API 与字符串 SQL 入口都必须拒绝切换 Schema。
                assertThatThrownBy(() -> connection.setSchema(OTHER_SCHEMA))
                        .isInstanceOf(SQLFeatureNotSupportedException.class);
                assertThatThrownBy(() -> connection.setCatalog(OTHER_SCHEMA))
                        .isInstanceOf(SQLFeatureNotSupportedException.class);
                assertThatThrownBy(() -> statement.execute("SET SCHEMA " + OTHER_SCHEMA))
                        .isInstanceOf(SQLFeatureNotSupportedException.class);
                assertThatThrownBy(() -> statement.executeUpdate("/* comment */ SET\nSCHEMA " + OTHER_SCHEMA))
                        .isInstanceOf(SQLFeatureNotSupportedException.class);
                assertThatThrownBy(() -> statement.execute("SELECT 1; USE " + OTHER_SCHEMA))
                        .isInstanceOf(SQLFeatureNotSupportedException.class);
                assertThatThrownBy(() -> statement.executeLargeUpdate("SET SESSION SCHEMA " + OTHER_SCHEMA))
                        .isInstanceOf(SQLFeatureNotSupportedException.class);
                assertThatThrownBy(() -> statement.addBatch("USE " + OTHER_SCHEMA))
                        .isInstanceOf(SQLFeatureNotSupportedException.class);
                assertThatThrownBy(() -> connection.prepareStatement("SET SCHEMA " + OTHER_SCHEMA))
                        .isInstanceOf(SQLFeatureNotSupportedException.class);
                assertThatThrownBy(() -> connection.prepareCall("SET SCHEMA " + OTHER_SCHEMA))
                        .isInstanceOf(SQLFeatureNotSupportedException.class);

                // 合法查询仍停留在模块 Schema：t 表只有 snail_demo 的一行。
                try (ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM t")) {
                    assertThat(resultSet.next()).isTrue();
                    assertThat(resultSet.getInt(1)).isEqualTo(1);
                }
                // 字符串常量与注释中的关键字不应被误判为切库语句。
                try (ResultSet resultSet =
                        statement.executeQuery("SELECT 'SET SCHEMA other_schema' /* USE other */")) {
                    assertThat(resultSet.next()).isTrue();
                    assertThat(resultSet.getString(1)).isEqualTo("SET SCHEMA other_schema");
                }
            }
            // 重复设置已绑定的目标 Schema 仍允许，兼容框架校准当前 Schema。
            connection.setSchema(SCHEMA);
        }
    }

    /**
     * 验证连接、语句与结果集的 unwrap 均无法取得底层 H2 对象，同时 getConnection/getStatement 返回受控代理。
     *
     * @throws Exception 执行测试 SQL 失败时抛出
     */
    @Test
    void blocksUnwrapAndReturnsControlledStatementAndConnectionProxies() throws Exception {
        SchemaBindingDataSource dataSource = new SchemaBindingDataSource(primary, SCHEMA);
        try (Connection connection = dataSource.getConnection()) {
            // 解包为目标接口自身应返回代理；解包为驱动实现类必须拒绝。
            assertThat(connection.unwrap(Connection.class)).isSameAs(connection);
            assertThat(connection.isWrapperFor(Connection.class)).isTrue();
            assertThatThrownBy(() -> connection.unwrap(org.h2.Driver.class))
                    .isInstanceOf(SQLFeatureNotSupportedException.class);
            assertThat(connection.isWrapperFor(org.h2.Driver.class)).isFalse();

            try (PreparedStatement prepared = connection.prepareStatement("SELECT ?")) {
                assertThat(prepared.getConnection()).isSameAs(connection);
                assertThat(prepared.unwrap(PreparedStatement.class)).isSameAs(prepared);
                assertThatThrownBy(() -> prepared.unwrap(org.h2.Driver.class))
                        .isInstanceOf(SQLFeatureNotSupportedException.class);
                assertThat(prepared.isWrapperFor(PreparedStatement.class)).isTrue();
                assertThat(prepared.isWrapperFor(org.h2.Driver.class)).isFalse();
                prepared.setInt(1, 7);
                try (ResultSet resultSet = prepared.executeQuery()) {
                    // 结果集回指的语句与连接都必须是受控代理，而不是底层对象。
                    assertThat(resultSet.getStatement()).isSameAs(prepared);
                    assertThat(resultSet.getStatement().getConnection()).isSameAs(connection);
                    assertThat(resultSet.unwrap(ResultSet.class)).isSameAs(resultSet);
                    assertThatThrownBy(() -> resultSet.unwrap(org.h2.Driver.class))
                            .isInstanceOf(SQLFeatureNotSupportedException.class);
                    assertThat(resultSet.isWrapperFor(org.h2.Driver.class)).isFalse();
                    assertThat(resultSet.next()).isTrue();
                    assertThat(resultSet.getInt(1)).isEqualTo(7);
                }
            }

            try (Statement statement = connection.createStatement()) {
                assertThat(statement.getConnection()).isSameAs(connection);
                assertThat(statement.unwrap(Statement.class)).isSameAs(statement);
                assertThatThrownBy(() -> statement.unwrap(org.h2.Driver.class))
                        .isInstanceOf(SQLFeatureNotSupportedException.class);
                assertThat(statement.isWrapperFor(org.h2.Driver.class)).isFalse();
            }
        }
    }
}
