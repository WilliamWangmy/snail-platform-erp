package com.snail.platform.hrm.application.domain;

/**
 * 组织在职人数聚合查询数据。
 *
 * @param orgId 组织 ID
 * @param headcount 有效主任职员工数
 */
public record OrgHeadcountResult(Long orgId, Long headcount) {
}
