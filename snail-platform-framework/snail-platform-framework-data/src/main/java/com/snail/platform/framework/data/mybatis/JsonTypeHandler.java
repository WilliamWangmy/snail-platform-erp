package com.snail.platform.framework.data.mybatis;

import com.snail.platform.framework.core.util.JsonUtils;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

/**
 * 基于 core 统一 Jackson 配置的 JSON 字段类型处理器。
 *
 * @param <T> JSON 对象类型
 */
public class JsonTypeHandler<T> extends BaseTypeHandler<T> {

    /** 反序列化的目标类型。 */
    private final Class<T> type;

    /**
     * 创建 JSON 类型处理器。
     *
     * @param type 反序列化目标类型，不能为空
     * @throws NullPointerException type 为空
     */
    public JsonTypeHandler(Class<T> type) {
        this.type = java.util.Objects.requireNonNull(type, "type");
    }

    /** 用 core 统一 Jackson 配置将非空对象序列化为 JSON 字符串写入参数。 */
    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, T parameter, JdbcType jdbcType) throws SQLException {
        ps.setString(i, JsonUtils.toJson(parameter));
    }

    /** 按列名读取 JSON 文本并反序列化；数据库 NULL 返回 null。 */
    @Override
    public T getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return decode(rs.getString(columnName));
    }

    /** 按列下标读取 JSON 文本并反序列化；数据库 NULL 返回 null。 */
    @Override
    public T getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return decode(rs.getString(columnIndex));
    }

    /** 从存储过程输出参数按列下标读取 JSON 文本并反序列化；NULL 返回 null。 */
    @Override
    public T getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return decode(cs.getString(columnIndex));
    }

    /**
     * 将 JSON 文本反序列化为目标类型。
     *
     * @param value JSON 文本，可为空
     * @return 目标对象；value 为 null 时返回 null
     */
    private T decode(String value) {
        return value == null ? null : JsonUtils.fromJson(value, type);
    }
}
