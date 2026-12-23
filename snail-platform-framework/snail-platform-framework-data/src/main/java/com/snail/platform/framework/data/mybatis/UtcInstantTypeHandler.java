package com.snail.platform.framework.data.mybatis;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

/**
 * Instant 与 MySQL DATETIME(3) 的 UTC 类型转换，不依赖 JVM 或数据库会话默认时区。
 */
public final class UtcInstantTypeHandler extends BaseTypeHandler<Instant> {

    /** 将非空 Instant 转为 UTC 的无时区 LocalDateTime 写入参数。 */
    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, Instant parameter, JdbcType jdbcType)
            throws SQLException {
        // 全程使用 UTC 偏移，避免受 JVM 默认时区影响
        ps.setObject(i, LocalDateTime.ofInstant(parameter, ZoneOffset.UTC));
    }

    /** 按列名读取 DATETIME 并按 UTC 还原为 Instant；数据库 NULL 返回 null。 */
    @Override
    public Instant getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return toInstant(rs.getObject(columnName, LocalDateTime.class));
    }

    /** 按列下标读取 DATETIME 并按 UTC 还原为 Instant；数据库 NULL 返回 null。 */
    @Override
    public Instant getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return toInstant(rs.getObject(columnIndex, LocalDateTime.class));
    }

    /** 从存储过程输出参数按列下标读取 DATETIME 并按 UTC 还原为 Instant；NULL 返回 null。 */
    @Override
    public Instant getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return toInstant(cs.getObject(columnIndex, LocalDateTime.class));
    }

    /**
     * 将数据库读出的无时区时间按 UTC 解释为 Instant。
     *
     * @param value 数据库读出的 LocalDateTime，可为空
     * @return UTC 时刻；value 为 null 时返回 null
     */
    private Instant toInstant(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
