package com.snail.platform.iam.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.dto.permission.PermissionRegisterRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 权限码格式策略与注册请求约束测试，覆盖带连字符的实际业务权限码。
 */
class PermissionCodePolicyTest {

    /** 被测权限码策略。 */
    private final PermissionCodePolicy policy = new PermissionCodePolicy();

    /**
     * 验证 IAM 数据规则与 HRM 设计中带段内连字符的权限码可注册，且注册请求校验一致通过。
     */
    @Test
    void acceptsHyphenatedBusinessPermissionCodes() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        for (String code : List.of(
                "iam:data-rule:view",
                "iam:data-rule:manage",
                "hrm:employee:update-basic",
                "hrm:employee-profile:view",
                "hrm:employee-profile:update",
                "hrm:org:change-status",
                "hrm:position:change-status",
                "hrm:org:view")) {
            assertThatCode(() -> policy.validate(code)).as(code).doesNotThrowAnyException();
            assertThat(validator.validate(new PermissionRegisterRequest(code, null))).as(code).isEmpty();
        }
    }

    /**
     * 验证段首尾连字符、空段、通配符、超长与非法大小写仍被拒绝。
     */
    @Test
    void rejectsInvalidPermissionCodes() {
        for (String code : List.of(
                "-hrm:org:view",
                "hrm:org-:view",
                "hrm:org--view:read",
                "hrm::view",
                "hrm:org:view:extra",
                "HRM:org:view",
                "hrm:org:*",
                "hrm:org:read?")) {
            assertThatThrownBy(() -> policy.validate(code))
                    .as(code)
                    .isInstanceOf(BizException.class);
        }
        assertThatThrownBy(() -> policy.validate("hrm:" + "a".repeat(125) + ":view"))
                .isInstanceOf(BizException.class);
    }
}
