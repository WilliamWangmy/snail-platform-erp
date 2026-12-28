package com.snail.platform.framework.data.datasource;

import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 模块连接上的 SQL 守卫：拒绝通过 USE、SET SCHEMA/CATALOG/SEARCH_PATH 切换当前 Schema，
 * 防止原生 SQL 绕过 {@link SchemaBindingDataSource} 的模块绑定。
 */
final class SchemaBoundSqlGuard {

    /** 顶层切换 Schema 的语句前缀，忽略大小写；已去掉注释并压缩空白。 */
    private static final Pattern SCHEMA_SWITCH = Pattern.compile(
            "^(?:USE\\b|SET\\s+(?:(?:SESSION|LOCAL)\\s+)?(?:SCHEMA|CATALOG|SEARCH_PATH|CURRENT_SCHEMA)\\b)");

    /** 工具类不实例化。 */
    private SchemaBoundSqlGuard() {}

    /**
     * 校验 SQL 文本，任一顶层语句切换 Schema 时抛出 {@link SQLFeatureNotSupportedException}。
     *
     * @param sql 待执行 SQL，可为 {@code null} 或空白
     * @throws SQLException 发现切库语句时抛出
     */
    static void check(String sql) throws SQLException {
        if (sql == null || sql.isBlank()) {
            return;
        }
        StringBuilder statement = new StringBuilder();
        int length = sql.length();
        char quote = 0;
        for (int i = 0; i < length; i++) {
            char current = sql.charAt(i);
            if (quote != 0) {
                // 引号内内容原样保留，连续两个引号视为转义，不提前结束字符串。
                statement.append(current);
                if (current == quote) {
                    if (i + 1 < length && sql.charAt(i + 1) == quote) {
                        statement.append(sql.charAt(++i));
                    } else {
                        quote = 0;
                    }
                }
                continue;
            }
            if (current == '\'' || current == '"' || current == '`') {
                quote = current;
                statement.append(current);
                continue;
            }
            if (current == '-' && i + 1 < length && sql.charAt(i + 1) == '-') {
                // 单行注释替换为空白，避免与前后 Token 粘连。
                i = skipLineComment(sql, i + 2);
                statement.append(' ');
                continue;
            }
            if (current == '#') {
                i = skipLineComment(sql, i + 1);
                statement.append(' ');
                continue;
            }
            if (current == '/' && i + 1 < length && sql.charAt(i + 1) == '*') {
                // 块注释同样替换为空白；未闭合注释吞掉剩余内容。
                int end = sql.indexOf("*/", i + 2);
                i = end < 0 ? length - 1 : end + 1;
                statement.append(' ');
                continue;
            }
            if (current == ';') {
                // 逐条检查分号分隔的语句，防止前置无害语句夹带 USE 等切库语句。
                verify(statement);
                statement.setLength(0);
                continue;
            }
            if (Character.isWhitespace(current)) {
                if (statement.length() > 0 && statement.charAt(statement.length() - 1) != ' ') {
                    statement.append(' ');
                }
                continue;
            }
            statement.append(current);
        }
        verify(statement);
    }

    /**
     * 检查单条已去除注释的语句是否为切库语句。
     *
     * @param statement 单条语句文本
     * @throws SQLException 语句切换 Schema 时抛出
     */
    private static void verify(CharSequence statement) throws SQLException {
        String normalized = statement.toString().trim().toUpperCase(Locale.ROOT);
        if (!normalized.isEmpty() && SCHEMA_SWITCH.matcher(normalized).lookingAt()) {
            throw new SQLFeatureNotSupportedException(
                    "Schema-switching SQL is not allowed on a schema-bound connection");
        }
    }

    /**
     * 跳过单行注释，返回注释结束位置（换行符或文本末尾）。
     *
     * @param sql 完整 SQL
     * @param from 注释内容起始下标
     * @return 换行符下标；无换行时返回文本末尾下标
     */
    private static int skipLineComment(String sql, int from) {
        int newline = sql.indexOf('\n', from);
        return newline < 0 ? sql.length() - 1 : newline;
    }
}
