package com.snail.erp.approval.application;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.Map;

/** JDBC 行到驼峰 Map 的转换工具，所有查询列必须使用驼峰别名。 */
final class ApprovalRows {

    private ApprovalRows() {
    }

    /** 读取一行。 */
    static Map<String, Object> map(ResultSet rs, int rowNum) throws SQLException {
        ResultSetMetaData meta = rs.getMetaData();
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            Object value = rs.getObject(i);
            if (value instanceof Timestamp timestamp) {
                value = timestamp.toLocalDateTime();
            } else if (value instanceof java.sql.Date date) {
                value = date.toLocalDate();
            }
            row.put(meta.getColumnLabel(i), value);
        }
        return row;
    }
}
