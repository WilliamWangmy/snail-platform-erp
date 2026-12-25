package com.snail.platform.hrm.starter;

import static org.assertj.core.api.Assertions.assertThat;

import com.snail.platform.hrm.api.enums.change.ChangeType;
import com.snail.platform.hrm.api.enums.employee.EmploymentStatus;
import com.snail.platform.hrm.api.enums.employee.EmploymentType;
import com.snail.platform.hrm.api.enums.common.EnableStatus;
import com.snail.platform.hrm.api.enums.organization.OrganizationType;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * HRM 国际化资源加载测试：验证所有错误码与枚举文案在 zh-CN/en-US 下可实际解析。
 */
class HrmMessageResourcesTest {

    /** 验证所有错误码和 5 个枚举的 zh/en 文案均有独立非空翻译。 */
    @Test
    void allErrorCodesAndEnumLabelsResolveInChineseAndEnglish() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("i18n/hrm/messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);

        for (HrmErrorCode code : HrmErrorCode.values()) {
            String zh = source.getMessage(code.code(), null, Locale.SIMPLIFIED_CHINESE);
            String en = source.getMessage(code.code(), null, Locale.US);
            assertThat(zh).as("zh message of %s", code.code())
                    .isNotBlank().isNotEqualTo(code.code());
            assertThat(en).as("en message of %s", code.code())
                    .isNotBlank().isNotEqualTo(code.code()).isNotEqualTo(zh);
        }
        assertThat(source.getMessage(HrmErrorCode.REQUEST_INVALID.code(), null, Locale.ROOT))
                .isEqualTo("请求参数不合法");

        List<EnumResource> enums = List.of(
                new EnumResource("organization-type", OrganizationType.values()),
                new EnumResource("enable-status", EnableStatus.values()),
                new EnumResource("employment-type", EmploymentType.values()),
                new EnumResource("employment-status", EmploymentStatus.values()),
                new EnumResource("change-type", ChangeType.values()));
        for (EnumResource resource : enums) {
            for (Enum<?> value : resource.values()) {
                String key = "hrm.enum." + resource.prefix() + "." + value.name();
                String zh = source.getMessage(key, null, Locale.SIMPLIFIED_CHINESE);
                String en = source.getMessage(key, null, Locale.US);
                assertThat(zh).as("zh message of %s", key).isNotBlank().isNotEqualTo(key);
                assertThat(en).as("en message of %s", key).isNotBlank().isNotEqualTo(key).isNotEqualTo(zh);
            }
        }
    }

    /** 枚举资源前缀及其取值集合。 */
    private record EnumResource(String prefix, Enum<?>[] values) {
    }
}
