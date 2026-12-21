package com.snail.erp.purchase.infrastructure;

import com.snail.erp.purchase.domain.PurchaseOrder;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

/**
 * 采购单仓储——基于 JdbcTemplate 的轻量持久化实现。
 *
 * <p>M0 阶段不引入 ORM；framework-data 落地后可替换为 MyBatis-Plus 实现，
 * 领域模型与应用服务不受影响。表结构见采购模块的 Flyway 迁移脚本。</p>
 */
public class PurchaseOrderRepository {

    /** 结果集到领域模型的映射：列名与迁移脚本中的列一一对应。 */
    private static final RowMapper<PurchaseOrder> ROW_MAPPER = (rs, rowNum) -> new PurchaseOrder(
            rs.getLong("id"),
            rs.getString("code"),
            rs.getString("supplier_name"),
            rs.getString("remark"),
            rs.getString("status"));

    /** JDBC 模板，操作采购模块 Schema 内的 purchase_order 表。 */
    private final JdbcTemplate jdbcTemplate;

    /** 本模块归属 Schema；为空时使用连接默认 Schema（由装配方按部署档位决定）。 */
    private final String schema;

    /**
     * 构造采购单仓储。
     *
     * @param jdbcTemplate JDBC 模板（由装配方提供，绑定当前数据源）
     * @param schema       本模块归属 Schema，空串表示连接默认 Schema
     */
    public PurchaseOrderRepository(JdbcTemplate jdbcTemplate, String schema) {
        this.jdbcTemplate = jdbcTemplate;
        this.schema = schema == null ? "" : schema;
    }

    /**
     * 返回带 Schema 限定的表名；Schema 为空时退化为裸表名。
     *
     * <p>一服务一 Schema：模块的表固定落在本模块 Schema 内，
     * 仓储内部只访问本模块的表，禁止跨 Schema 联表。</p>
     *
     * @return 限定后的表名
     */
    private String table() {
        return schema.isBlank() ? "purchase_order" : schema + ".purchase_order";
    }

    /**
     * 插入采购单，主键由数据库自增并回填。
     *
     * @param order 待插入的领域模型（id 忽略）
     * @return 回填主键后的领域模型
     */
    public PurchaseOrder insert(PurchaseOrder order) {
        // KeyHolder 用于接住数据库自增主键
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            // 使用 PreparedStatement 显式声明列，保证自增主键正确回填
            var ps = connection.prepareStatement(
                    "INSERT INTO " + table() + " (code, supplier_name, remark, status) VALUES (?, ?, ?, ?)",
                    new String[]{"id"});
            ps.setString(1, order.code());
            ps.setString(2, order.supplierName());
            ps.setString(3, order.remark());
            ps.setString(4, order.status());
            return ps;
        }, keyHolder);
        // 返回携带数据库主键的新领域模型
        return new PurchaseOrder(keyHolder.getKey().longValue(), order.code(),
                order.supplierName(), order.remark(), order.status());
    }

    /**
     * 按单据编号查询。
     *
     * @param code 单据编号
     * @return 命中时返回领域模型，否则返回空
     */
    public Optional<PurchaseOrder> findByCode(String code) {
        try {
            // 单条查询：编号唯一约束保证至多一行
            return Optional.ofNullable(jdbcTemplate.queryForObject(
                    "SELECT id, code, supplier_name, remark, status FROM " + table() + " WHERE code = ?",
                    ROW_MAPPER, code));
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            // 查无此单返回空，由上层决定如何处理
            return Optional.empty();
        }
    }

    /**
     * 查询全部采购单，按主键升序（即创建顺序）返回。
     *
     * @return 采购单列表，无数据时返回空列表
     */
    public List<PurchaseOrder> findAll() {
        return jdbcTemplate.query(
                "SELECT id, code, supplier_name, remark, status FROM " + table() + " ORDER BY id",
                ROW_MAPPER);
    }

    /**
     * 更新单据状态。
     *
     * @param code      单据编号
     * @param newStatus 目标状态
     * @return 影响行数：1 表示更新成功，0 表示单据不存在
     */
    public int updateStatus(String code, String newStatus) {
        return jdbcTemplate.update(
                "UPDATE " + table() + " SET status = ? WHERE code = ?",
                newStatus, code);
    }
}
