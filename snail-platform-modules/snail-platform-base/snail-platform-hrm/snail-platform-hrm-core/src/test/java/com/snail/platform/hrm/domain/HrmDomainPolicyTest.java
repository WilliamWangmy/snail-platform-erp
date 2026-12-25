package com.snail.platform.hrm.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import com.snail.platform.hrm.domain.common.HrmInputPolicy;
import com.snail.platform.hrm.domain.employee.AssignmentPolicy;
import com.snail.platform.hrm.domain.employee.EmploymentPolicy;
import com.snail.platform.hrm.domain.employee.ProfileInputPolicy;
import com.snail.platform.hrm.domain.organization.OrganizationTreePolicy;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 输入、组织树与雇佣日期领域规则单测。
 */
class HrmDomainPolicyTest {

    /** 验证编码、工号、姓名、备注与幂等键的规范化及格式长度限制。 */
    @Test
    void inputNormalizationEnforcesFormatsAndLimits() {
        assertThat(HrmInputPolicy.normalizeCode(" org-01 ")).isEqualTo("ORG-01");
        assertThatThrownBy(() -> HrmInputPolicy.normalizeCode("1abc"))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.REQUEST_INVALID);
        assertThat(HrmInputPolicy.normalizeEmployeeNo(" e001 ")).isEqualTo("e001");
        assertThat(HrmInputPolicy.normalizeEmployeeName(" 张三 ")).isEqualTo("张三");
        assertThat(HrmInputPolicy.normalizeRemark("  保留原文 ")).isEqualTo("  保留原文 ");
        assertThat(HrmInputPolicy.normalizeOptionalText("  ", 10)).isNull();
        assertThat(HrmInputPolicy.requireIdempotencyKey("abc-123_XYZ")).isEqualTo("abc-123_XYZ");
        assertThatThrownBy(() -> HrmInputPolicy.requireIdempotencyKey("bad key"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> HrmInputPolicy.requireIdempotencyKey(null))
                .isInstanceOf(BizException.class);
    }

    /** 验证规范化后相同但名称不同的 locale 标签被拒绝。 */
    @Test
    void duplicateCanonicalLocaleTagsWithDifferentNamesRejected() {
        Map<String, String> names = new HashMap<>();
        names.put("zh-CN", "总部");
        names.put("zh-cn", "另一个名字");
        assertThatThrownBy(() -> HrmInputPolicy.normalizeNames(names,
                tag -> java.util.Locale.forLanguageTag(tag)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.REQUEST_INVALID);
    }

    /** 验证组织显示名按请求语言、默认语言、任意语言、编码依次回退。 */
    @Test
    void organizationDisplayNameFallsBackInOrder() {
        Map<String, String> names = Map.of("zh-CN", "总部", "en-US", "HQ");
        assertThat(OrganizationTreePolicy.resolveDisplayName(names, java.util.Locale.US,
                java.util.Locale.SIMPLIFIED_CHINESE, "ORG_ROOT")).isEqualTo("HQ");
        assertThat(OrganizationTreePolicy.resolveDisplayName(names, java.util.Locale.UK,
                java.util.Locale.SIMPLIFIED_CHINESE, "ORG_ROOT")).isEqualTo("总部");
        assertThat(OrganizationTreePolicy.resolveDisplayName(Map.of("en-GB", "HQ2"), java.util.Locale.US,
                java.util.Locale.SIMPLIFIED_CHINESE, "ORG_ROOT")).isEqualTo("HQ2");
        assertThat(OrganizationTreePolicy.resolveDisplayName(Map.of("en-US", "HQ"), java.util.Locale.FRANCE,
                java.util.Locale.SIMPLIFIED_CHINESE, "ORG_ROOT")).isEqualTo("ORG_ROOT");
        assertThat(OrganizationTreePolicy.resolveDisplayName(Map.of(), java.util.Locale.US,
                java.util.Locale.SIMPLIFIED_CHINESE, "ORG_ROOT")).isEqualTo("ORG_ROOT");
    }

    /** 验证组织移动拒绝自指、移入后代与已有环，并正确收集子树。 */
    @Test
    void organizationMoveDetectsSelfDescendantAndExistingCycle() {
        Map<Long, Long> parents = new HashMap<>();
        parents.put(1L, null);
        parents.put(2L, 1L);
        parents.put(3L, 2L);
        assertThatThrownBy(() -> OrganizationTreePolicy.ensureMoveAllowed(1L, 3L, parents))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.ORGANIZATION_CYCLE);
        assertThatThrownBy(() -> OrganizationTreePolicy.ensureMoveAllowed(2L, 2L, parents))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.ORGANIZATION_CYCLE);
        OrganizationTreePolicy.ensureMoveAllowed(3L, 1L, parents);
        assertThat(OrganizationTreePolicy.collectSubtree(2L, parents)).containsExactlyInAnyOrder(2L, 3L);
        assertThat(OrganizationTreePolicy.collectSubtree(99L, parents)).isEmpty();
    }

    /** 验证任职区间为半开区间，以及试用期与雇佣状态流转规则。 */
    @Test
    void assignmentIntervalIsHalfOpenAndEmploymentRulesAreStrict() {
        LocalDate from = LocalDate.of(2026, 1, 1);
        LocalDate to = LocalDate.of(2026, 2, 1);
        assertThat(AssignmentPolicy.isEffective(from, to, from)).isTrue();
        assertThat(AssignmentPolicy.isEffective(from, to, to.minusDays(1))).isTrue();
        assertThat(AssignmentPolicy.isEffective(from, to, to)).isFalse();
        assertThat(AssignmentPolicy.overlaps(from, to, to, null)).isFalse();
        assertThat(AssignmentPolicy.overlaps(from, to, to.minusDays(1), null)).isTrue();

        LocalDate today = LocalDate.of(2026, 1, 10);
        assertThat(EmploymentPolicy.initialStatus(null)).isEqualTo(com.snail.platform.hrm.api.enums.employee.EmploymentStatus.ACTIVE);
        assertThat(EmploymentPolicy.initialStatus(today.plusDays(1)))
                .isEqualTo(com.snail.platform.hrm.api.enums.employee.EmploymentStatus.PROBATION);
        assertThatThrownBy(() -> EmploymentPolicy.validateProbationEndDate(today, today))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.CHANGE_INVALID_DATE);
        EmploymentPolicy.validateProbationEndDate(today, today.plusDays(1));

        assertThat(EmploymentPolicy.canRegularize(com.snail.platform.hrm.api.enums.employee.EmploymentStatus.PROBATION)).isTrue();
        assertThat(EmploymentPolicy.canRegularize(com.snail.platform.hrm.api.enums.employee.EmploymentStatus.ACTIVE)).isFalse();
        assertThat(EmploymentPolicy.canTransfer(com.snail.platform.hrm.api.enums.employee.EmploymentStatus.ACTIVE)).isTrue();
        assertThat(EmploymentPolicy.canTransfer(com.snail.platform.hrm.api.enums.employee.EmploymentStatus.PROBATION)).isFalse();
        assertThat(EmploymentPolicy.canOffboard(com.snail.platform.hrm.api.enums.employee.EmploymentStatus.PROBATION)).isTrue();
        assertThat(EmploymentPolicy.canOffboard(com.snail.platform.hrm.api.enums.employee.EmploymentStatus.LEFT)).isFalse();
    }

    /** 验证资料字段规范化、证件类型与证件号成对约束及空输入处理。 */
    @Test
    void profileRequiresIdTypeAndIdNoAsPair() {
        assertThat(ProfileInputPolicy.normalize(new com.snail.platform.hrm.api.dto.employee.ProfileInput(
                " M ", null, " 13800000000 ", null, null, null)).mobile()).isEqualTo("13800000000");
        assertThatThrownBy(() -> ProfileInputPolicy.normalize(new com.snail.platform.hrm.api.dto.employee.ProfileInput(
                null, null, null, null, "ID_CARD", null)))
                .isInstanceOf(BizException.class)
                .matches(ex -> ((BizException) ex).getErrorCode() == HrmErrorCode.PROFILE_ID_TYPE_REQUIRED);
        assertThat(ProfileInputPolicy.normalize(null).hasAny()).isFalse();
    }
}
