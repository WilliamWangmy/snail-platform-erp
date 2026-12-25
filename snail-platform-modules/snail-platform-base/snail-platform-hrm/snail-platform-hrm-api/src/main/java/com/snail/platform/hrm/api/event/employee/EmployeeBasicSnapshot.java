package com.snail.platform.hrm.api.event.employee;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

/**
 * 员工基本身份快照；只包含最小展示字段，不含敏感资料。
 *
 * @param employeeId 员工主键
 * @param employeeNo 工号
 * @param name 规范姓名
 * @param version 员工行乐观锁版本
 */
public record EmployeeBasicSnapshot(@JsonSerialize(using = ToStringSerializer.class) Long employeeId, String employeeNo, String name, int version) {
}
