package com.snail.platform.hrm.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.snail.platform.hrm.api.dto.change.EmployeeChangeResult;
import com.snail.platform.hrm.api.dto.change.OnboardRequest;
import com.snail.platform.hrm.api.dto.organization.OrganizationView;
import com.snail.platform.hrm.api.dto.change.TransferRequest;
import com.snail.platform.hrm.api.enums.change.ChangeType;
import com.snail.platform.hrm.api.enums.employee.EmploymentStatus;
import com.snail.platform.hrm.api.enums.common.EnableStatus;
import com.snail.platform.hrm.api.enums.organization.OrganizationType;
import com.snail.platform.hrm.api.event.employee.EmployeeMovementPayload;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * API JSON 契约单测：长整型 ID 输出为字符串，请求可将字符串 ID 绑定为 Long，并识别显式 null 的可空字段。
 */
class HrmJsonContractTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    /** 验证响应 DTO 与事件载荷中的长整型 ID 均序列化为 JSON 字符串。 */
    @Test
    void responseAndEventIdsSerializeAsStrings() {
        OrganizationView view = new OrganizationView(5L, "ORG", 1L, OrganizationType.GROUP, EnableStatus.ENABLED,
                0, 3, Map.of("zh-CN", "总部"), "总部", 9L, "管理员", Instant.EPOCH, 10L, Instant.EPOCH);
        String json = mapper.writeValueAsString(view);
        assertThat(json).contains("\"id\":\"5\"").contains("\"parentId\":\"1\"")
                .contains("\"creatorId\":\"9\"").contains("\"updaterId\":\"10\"")
                .contains("\"version\":3");

        EmployeeChangeResult result = new EmployeeChangeResult(8L, ChangeType.ONBOARD, false, 7L, "E001",
                LocalDate.of(2026, 12, 25), null, 6L, null, 12L, null, EmploymentStatus.PROBATION, false);
        String resultJson = mapper.writeValueAsString(result);
        assertThat(resultJson).contains("\"changeId\":\"8\"").contains("\"employeeId\":\"7\"")
                .contains("\"toEmploymentId\":\"6\"").contains("\"fromEmploymentId\":null");

        EmployeeMovementPayload payload = new EmployeeMovementPayload(8L, ChangeType.ONBOARD, false, 7L,
                "E001", "张三", LocalDate.of(2026, 12, 25), null, 3L, null, 6L, null, 12L, null,
                EmploymentStatus.PROBATION, 4L, 11L, null, Instant.EPOCH);
        String payloadJson = mapper.writeValueAsString(payload);
        assertThat(payloadJson).contains("\"changeId\":\"8\"").contains("\"legalEntityId\":\"3\"")
                .contains("\"orgId\":\"4\"").contains("\"positionId\":\"11\"");
    }

    /** 验证请求字符串 ID 可绑定为 Long，并区分显式 null 与缺失的汇报对象键。 */
    @Test
    void requestBindsStringIdsAndDetectsExplicitNullableManagerKey() {
        OnboardRequest onboard = mapper.readValue("""
                {"effectiveDate":"2026-12-25","employeeNo":"E001","name":"张三",
                 "legalEntityId":"3","orgId":"4","positionId":"5","employmentType":"FULL_TIME",
                 "reportToAssignmentId":"9"}
                """, OnboardRequest.class);
        assertThat(onboard.legalEntityId()).isEqualTo(3L);
        assertThat(onboard.orgId()).isEqualTo(4L);
        assertThat(onboard.positionId()).isEqualTo(5L);
        assertThat(onboard.reportToAssignmentId()).isEqualTo(9L);

        TransferRequest withNull = mapper.readValue("""
                {"employeeId":"7","effectiveDate":"2026-12-25","targetLegalEntityId":"3",
                 "targetOrgId":"4","targetPositionId":"5","reportToAssignmentId":null}
                """, TransferRequest.class);
        assertThat(withNull.isReportToAssignmentIdProvided()).isTrue();
        assertThat(withNull.getReportToAssignmentId()).isNull();

        TransferRequest missing = mapper.readValue("""
                {"employeeId":"7","effectiveDate":"2026-12-25","targetLegalEntityId":"3",
                 "targetOrgId":"4","targetPositionId":"5"}
                """, TransferRequest.class);
        assertThat(missing.isReportToAssignmentIdProvided())
                .as("serialized=" + mapper.writeValueAsString(missing) + " manager=" + missing.getReportToAssignmentId())
                .isFalse();
    }
}
