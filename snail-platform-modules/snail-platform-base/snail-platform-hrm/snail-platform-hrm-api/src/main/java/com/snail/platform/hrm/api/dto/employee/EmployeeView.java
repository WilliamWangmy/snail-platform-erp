package com.snail.platform.hrm.api.dto.employee;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.Instant;

/**
 * 员工基本档案详情，不含证件与联系方式。
 *
 * @param id 员工 ID
 * @param employeeNo 工号
 * @param name 规范姓名
 * @param version 行版本
 * @param creatorId 创建人 ID
 * @param creatorName 创建人姓名快照
 * @param createTime 创建时间
 * @param updaterId 更新人 ID
 * @param updateTime 更新时间
 */
public record EmployeeView(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String employeeNo,
        String name,
        int version,
        @JsonSerialize(using = ToStringSerializer.class) Long creatorId,
        String creatorName,
        Instant createTime,
        @JsonSerialize(using = ToStringSerializer.class) Long updaterId,
        Instant updateTime) {
}
