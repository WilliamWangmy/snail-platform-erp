package com.snail.erp.common.core.application;

import com.snail.erp.common.api.facade.NumberingFacade;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 单据编号应用服务——{@link NumberingFacade} 契约的进程内实现。
 *
 * <p>编号序号持久化在 number_sequence 表中，按业务键独立递增；
 * 写入采用"更新失败则插入"的方式初始化新业务键的序列。</p>
 */
public class CommonNumberingFacade implements NumberingFacade {

    /** 当日日期部分的格式：yyyyMMdd。 */
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    /** 序号部分的宽度：不足左补 0。 */
    private static final int SEQ_WIDTH = 6;

    /** JDBC 模板，操作 number_sequence 表。 */
    private final JdbcTemplate jdbcTemplate;

    /** 本模块归属 Schema；为空时使用连接默认 Schema（由装配方按部署档位决定）。 */
    private final String schema;

    /**
     * 构造编号服务。
     *
     * @param jdbcTemplate JDBC 模板（由装配方提供，绑定当前数据源）
     * @param schema       本模块归属 Schema，空串表示连接默认 Schema
     */
    public CommonNumberingFacade(JdbcTemplate jdbcTemplate, String schema) {
        this.jdbcTemplate = jdbcTemplate;
        this.schema = schema == null ? "" : schema;
    }

    /**
     * 返回带 Schema 限定的表名；Schema 为空时退化为裸表名。
     *
     * <p>编号序列表固定落在本模块（common）Schema 内，
     * 各业务模块通过 Facade 调用取号，而非直连本表。</p>
     *
     * @return 限定后的表名
     */
    private String table() {
        return schema.isBlank() ? "number_sequence" : schema + ".number_sequence";
    }

    /**
     * 生成指定业务键的下一个编号。
     *
     * <p>方法标记事务：序列更新与读取在同一事务内完成，保证一致性。</p>
     *
     * @param bizKey 业务键，不得为空白
     * @return 形如 {@code 业务键-yyyyMMdd-000001} 的编号
     */
    @Override
    @Transactional
    public String nextNumber(String bizKey) {
        // 业务键是编号的一部分，空白值直接拒绝
        if (bizKey == null || bizKey.isBlank()) {
            throw new IllegalArgumentException("bizKey must not be blank");
        }
        // 先尝试将序列前移一格；业务键不存在时更新语句影响行数为 0
        int updated = jdbcTemplate.update(
                "UPDATE " + table() + " SET current_value = current_value + 1 WHERE biz_key = ?",
                bizKey);
        if (updated == 0) {
            // 首次使用该业务键：插入序列并从 1 开始
            jdbcTemplate.update(
                    "INSERT INTO " + table() + " (biz_key, current_value) VALUES (?, 1)",
                    bizKey);
            return format(bizKey, 1);
        }
        // 序列已存在：读取前移后的当前值作为本次序号
        Long current;
        try {
            current = jdbcTemplate.queryForObject(
                    "SELECT current_value FROM " + table() + " WHERE biz_key = ?",
                    Long.class, bizKey);
        } catch (EmptyResultDataAccessException ex) {
            // 并发删除序列属于数据异常，转换为明确的运行时错误
            throw new IllegalStateException("number sequence missing after update: " + bizKey, ex);
        }
        // 查询不应返回 null（列非空），防御性判空
        if (current == null) {
            throw new IllegalStateException("number sequence value is null: " + bizKey);
        }
        return format(bizKey, current);
    }

    /**
     * 拼接编号：业务键 + 当日日期 + 左补零序号。
     *
     * @param bizKey 业务键
     * @param seq    序号
     * @return 完整编号
     */
    private String format(String bizKey, long seq) {
        // 编号格式：业务键-yyyyMMdd-6位序号
        return bizKey + "-" + LocalDate.now().format(DATE_FORMAT)
                + "-" + String.format("%0" + SEQ_WIDTH + "d", seq);
    }
}
