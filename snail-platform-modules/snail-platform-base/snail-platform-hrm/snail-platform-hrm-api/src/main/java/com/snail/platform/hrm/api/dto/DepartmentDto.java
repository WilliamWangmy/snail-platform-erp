package com.snail.platform.hrm.api.dto;

/**
 * 部门数据传输对象，hrm 对外契约中的组织单元载体。
 *
 * <p>字段均为语言无关编码与数值口径，符合平台"语言无关数据"约定；
 * api 层仅依赖本 DTO，不得反向依赖 hrm 实现层。</p>
 *
 * @param id 数据库主键；新建请求时为 null，响应中由服务端回填
 * @param code 部门编码，全局唯一，业务标识
 * @param name 部门名称
 * @param parentCode 上级部门编码；顶级部门为 null
 */
public record DepartmentDto(Long id, String code, String name, String parentCode) {
}
