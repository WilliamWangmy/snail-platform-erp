package com.snail.platform.framework.data.mybatis;

import java.lang.reflect.Method;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

/**
 * 将枚举的业务编码写入数据库并从编码恢复枚举，避免依赖 ordinal。
 *
 * @param <E> 枚举类型
 */
public class EnumValueTypeHandler<E extends Enum<E>> extends BaseTypeHandler<E> {

    /** 目标枚举类型。 */
    private final Class<E> type;
    /** 枚举公开的无参 code() 方法，构造时解析一次并在读写时复用。 */
    private final Method codeMethod;

    /**
     * 创建枚举处理器，默认使用无参 {@code code()} 方法。
     *
     * @param type 枚举类型
     * @throws IllegalArgumentException type 为空或不含 public 无参 code() 方法
     */
    public EnumValueTypeHandler(Class<E> type) {
        if (type == null) {
            throw new IllegalArgumentException("type must not be null");
        }
        this.type = type;
        try {
            // 仅接受 public 无参 code()；缺失时构造即失败，避免到读写时才暴露问题
            this.codeMethod = type.getMethod("code");
        } catch (NoSuchMethodException e) {
            throw new IllegalArgumentException("enum must expose public code(): " + type.getName(), e);
        }
    }

    /** 将非空枚举按 code() 结果转为字符串写入预编译参数。 */
    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, E parameter, JdbcType jdbcType) throws SQLException {
        ps.setString(i, String.valueOf(code(parameter)));
    }

    /** 按列名读取字符串编码并还原枚举；数据库 NULL 返回 null。 */
    @Override
    public E getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return decode(rs.getString(columnName));
    }

    /** 按列下标读取字符串编码并还原枚举；数据库 NULL 返回 null。 */
    @Override
    public E getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return decode(rs.getString(columnIndex));
    }

    /** 从存储过程输出参数按列下标读取字符串编码并还原枚举；NULL 返回 null。 */
    @Override
    public E getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return decode(cs.getString(columnIndex));
    }

    /**
     * 反射调用枚举的 code() 并转为字符串。
     *
     * @param value 非空枚举值
     * @return 业务编码字符串
     * @throws IllegalArgumentException code() 返回 null
     * @throws IllegalStateException 反射调用失败
     */
    private String code(E value) {
        try {
            Object result = codeMethod.invoke(value);
            if (result == null) {
                // 拒绝空编码，避免 String.valueOf(null) 把无效值写成 "null"
                throw new IllegalArgumentException("enum code() returned null: " + value);
            }
            return String.valueOf(result);
        } catch (ReflectiveOperationException e) {
            // 反射异常统一包装为 IllegalStateException 并保留原因
            throw new IllegalStateException("Could not read enum code for " + type.getName(), e);
        }
    }

    /**
     * 将数据库编码还原为枚举：先精确匹配，再忽略大小写匹配 code() 文本。
     *
     * @param value 数据库读出的编码
     * @return 对应枚举；value 为 null 时返回 null
     * @throws IllegalArgumentException 编码未匹配任何枚举常量
     */
    private E decode(String value) {
        if (value == null) {
            return null;
        }
        for (E constant : type.getEnumConstants()) {
            if (String.valueOf(code(constant)).equals(value)
                    || String.valueOf(code(constant)).toUpperCase(Locale.ROOT).equals(value.toUpperCase(Locale.ROOT))) {
                return constant;
            }
        }
        // 未知编码快速失败，避免静默落到某个默认常量
        throw new IllegalArgumentException("Unknown " + type.getSimpleName() + " code: " + value);
    }
}
