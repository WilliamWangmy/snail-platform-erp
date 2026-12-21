package com.snail.platform.hrm.core.infrastructure;

import com.snail.platform.hrm.core.domain.Department;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

/**
 * 部门仓储：基于 JdbcTemplate 的 snail_platform_hrm.department 表访问实现。
 *
 * <p>当前为 M0 阶段的轻量实现，仅依赖 spring-jdbc；后续框架 data 模块落地后
 * 可平滑切换到 MyBatis-Plus，本类作为唯一持久化出入口封装 SQL 细节。</p>
 */
public class DepartmentRepository {

    /** 部门表名；与 Flyway 迁移脚本中的建表语句保持一致。 */
    private static final String TABLE = "department";

    /** 结果集到领域模型的映射器；列名与建表语句一一对应。 */
    private static final RowMapper<Department> ROW_MAPPER = (rs, rowNum) -> new Department(
            // id 列允许为 null，映射为可空的 Long
            rs.getObject("id", Long.class),
            // 编码列必填
            rs.getString("code"),
            // 名称列必填
            rs.getString("name"),
            // 上级编码列可空，顶级部门为 null
            rs.getString("parent_code"));

    /** Spring JDBC 模板，由 Starter 装配注入。 */
    private final JdbcTemplate jdbcTemplate;

    /** 本模块归属 Schema；为空时使用连接默认 Schema（由装配方按部署档位决定）。 */
    private final String schema;

    /**
     * 构建仓储实例。
     *
     * @param jdbcTemplate JDBC 模板
     * @param schema       本模块归属 Schema，空串表示连接默认 Schema
     */
    public DepartmentRepository(JdbcTemplate jdbcTemplate, String schema) {
        this.jdbcTemplate = jdbcTemplate;
        this.schema = schema == null ? "" : schema;
    }

    /**
     * 返回带 Schema 限定的表名；Schema 为空时退化为裸表名。
     *
     * <p>一服务一 Schema：模块的表固定落在本模块 Schema 内，
     * 跨 Schema 访问由调用方显式限定，仓储内部禁止联表。</p>
     *
     * @return 限定后的表名
     */
    private String table() {
        return schema.isBlank() ? TABLE : schema + "." + TABLE;
    }

    /**
     * 插入部门并返回数据库生成的主键。
     *
     * @param department 待插入的部门（id 忽略，由数据库自增生成）
     * @return 数据库生成的主键
     */
    public long insert(Department department) {
        // 使用 KeyHolder 捕获自增主键
        KeyHolder keyHolder = new GeneratedKeyHolder();
        // 插入语句：id 由数据库生成，其余列取自领域模型
        jdbcTemplate.update(connection -> {
            // 预编译语句并声明需要返回生成主键
            var ps = connection.prepareStatement(
                    "INSERT INTO " + table() + " (code, name, parent_code) VALUES (?, ?, ?)",
                    new String[]{"id"});
            // 绑定编码参数
            ps.setString(1, department.code());
            // 绑定名称参数
            ps.setString(2, department.name());
            // 绑定上级编码参数；顶级部门为 null
            ps.setString(3, department.parentCode());
            return ps;
        }, keyHolder);
        // 提取生成的主键；插入成功时必然存在
        Number key = keyHolder.getKey();
        if (key == null) {
            // 驱动未返回主键属于环境缺陷，直接失败避免脏数据
            throw new IllegalStateException("Insert department did not return generated id");
        }
        return key.longValue();
    }

    /**
     * 按编码查询部门。
     *
     * @param code 部门编码
     * @return 命中的部门；不存在时返回空 Optional
     */
    public Optional<Department> findByCode(String code) {
        // 查询结果列表按编码唯一约束至多一条
        List<Department> result = jdbcTemplate.query(
                "SELECT id, code, name, parent_code FROM " + table() + " WHERE code = ?",
                ROW_MAPPER, code);
        // 空结果转为空 Optional；结果多于一条说明唯一约束被破坏
        if (result.isEmpty()) {
            return Optional.empty();
        }
        if (result.size() > 1) {
            throw new IllegalStateException("Duplicate department rows for code: " + code);
        }
        return Optional.of(result.get(0));
    }

    /**
     * 查询全部部门。
     *
     * @return 部门列表；无数据时返回空列表
     */
    public List<Department> findAll() {
        // 全表查询，按主键排序保证输出稳定
        return jdbcTemplate.query(
                "SELECT id, code, name, parent_code FROM " + table() + " ORDER BY id",
                ROW_MAPPER);
    }

    /**
     * 统计部门总数。
     *
     * @return 表内记录数
     */
    public long count() {
        // 聚合查询直接返回计数值
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table(), Long.class);
        // COUNT(*) 不会返回 null，防御性判空
        return count == null ? 0L : count;
    }
}
