package com.snail.platform.hrm.api.dto.change;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import com.snail.platform.hrm.api.enums.change.ChangeType;
import com.snail.platform.hrm.api.enums.employee.EmploymentStatus;
import java.time.Instant;
import java.time.LocalDate;

/**
 * 已生效异动流水视图；只读，按生效日与 ID 顺序返回。
 *
 * @param changeId 流水 ID
 * @param changeType 异动类型
 * @param effectiveDate 生效日
 * @param reasonCode 原因编码
 * @param reasonText 原因本地化文案，缺翻译时回退原因编码
 * @param remark 原始备注
 * @param creatorId 操作人 ID
 * @param creatorName 操作人姓名快照
 * @param createTime 记录时间
 * @param fromEmploymentId 异动前雇佣 ID
 * @param toEmploymentId 异动后雇佣 ID
 * @param fromPrimaryAssignmentId 异动前主任职 ID
 * @param toPrimaryAssignmentId 异动后主任职 ID
 * @param fromStatus 异动前状态
 * @param toStatus 异动后状态
 */
public record ChangeView(
        @JsonSerialize(using = ToStringSerializer.class) Long changeId,
        ChangeType changeType,
        LocalDate effectiveDate,
        String reasonCode,
        String reasonText,
        String remark,
        @JsonSerialize(using = ToStringSerializer.class) Long creatorId,
        String creatorName,
        Instant createTime,
        @JsonSerialize(using = ToStringSerializer.class) Long fromEmploymentId,
        @JsonSerialize(using = ToStringSerializer.class) Long toEmploymentId,
        @JsonSerialize(using = ToStringSerializer.class) Long fromPrimaryAssignmentId,
        @JsonSerialize(using = ToStringSerializer.class) Long toPrimaryAssignmentId,
        EmploymentStatus fromStatus,
        EmploymentStatus toStatus) {
}
