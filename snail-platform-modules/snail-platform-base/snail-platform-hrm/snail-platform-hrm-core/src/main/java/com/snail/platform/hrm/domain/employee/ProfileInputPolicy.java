package com.snail.platform.hrm.domain.employee;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.hrm.api.dto.employee.ProfileInput;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import com.snail.platform.hrm.domain.common.HrmInputPolicy;
import java.time.LocalDate;

/**
 * 敏感资料输入规则：字段去空白/限长，并强制证件类型与证件号成对提供。
 */
public final class ProfileInputPolicy {

    /** 工具类禁止实例化。 */
    private ProfileInputPolicy() {
    }

    /**
     * 规范化资料字段；证件类型与证件号只允许同时为空或同时非空。
     *
     * @param input 原始资料输入
     * @return 规范化字段
     */
    public static NormalizedProfile normalize(ProfileInput input) {
        if (input == null) {
            return new NormalizedProfile(null, null, null, null, null, null);
        }
        String genderCode = HrmInputPolicy.normalizeOptionalText(input.genderCode(), 16);
        String mobile = HrmInputPolicy.normalizeOptionalText(input.mobile(), 32);
        String email = HrmInputPolicy.normalizeOptionalText(input.email(), 254);
        String idType = HrmInputPolicy.normalizeOptionalText(input.idType(), 32);
        String idNo = HrmInputPolicy.normalizeOptionalText(input.idNo(), 128);
        if ((idType == null) != (idNo == null)) {
            throw new BizException(HrmErrorCode.PROFILE_ID_TYPE_REQUIRED);
        }
        return new NormalizedProfile(genderCode, input.birthDate(), mobile, email, idType, idNo);
    }

    /**
     * 规范化后的资料字段。
     *
     * @param genderCode 性别编码
     * @param birthDate 出生日期
     * @param mobile 手机号
     * @param email 邮箱
     * @param idType 证件类型
     * @param idNo 规范化证件号明文
     */
    public record NormalizedProfile(String genderCode, LocalDate birthDate, String mobile, String email,
                                    String idType, String idNo) {

        /**
         * 判断是否存在任何需落库的资料字段。
         *
         * @return 任一字段非空返回 true
         */
        public boolean hasAny() {
            return genderCode != null || birthDate != null || mobile != null || email != null
                    || idType != null || idNo != null;
        }
    }
}
