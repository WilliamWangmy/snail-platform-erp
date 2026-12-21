package com.snail.platform.hrm.core.domain;

/**
 * 部门领域模型：组织人事域的核心实体。
 *
 * <p>以编码为业务标识、以主键为存储标识；仅承载组织结构事实，
 * 不包含持久化与传输细节（分别由仓储与 DTO 承担）。</p>
 *
 * @param id 数据库主键；未持久化时为 null
 * @param code 部门编码，全局唯一
 * @param name 部门名称
 * @param parentCode 上级部门编码；顶级部门为 null
 */
public record Department(Long id, String code, String name, String parentCode) {
}
