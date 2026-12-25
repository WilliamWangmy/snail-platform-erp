package com.snail.platform.hrm.api.dto.report;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

/**
 * 组织在职人数聚合项。
 *
 * @param orgId 任职组织 ID
 * @param headcount 该组织有效主任职员工人数
 */
public record OrgHeadcount(@JsonSerialize(using = ToStringSerializer.class) Long orgId, long headcount) {
}
