package com.snail.platform.hrm.api.dto.employee;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * 敏感资料 upsert 请求；首次创建可不带 version，已存在档案时必须携带当前版本。
 *
 * @param genderCode 性别稳定编码
 * @param birthDate 出生日期
 * @param mobile 手机号
 * @param email 电子邮箱
 * @param idType 证件类型编码
 * @param idNo 证件号明文，落库前加密并生成 HMAC 摘要
 * @param version 当前档案版本；首次创建可为空
 */
public record ProfileUpsertRequest(
        @Size(max = 16, message = "{hrm.request.invalid}") String genderCode,
        LocalDate birthDate,
        @Size(max = 32, message = "{hrm.request.invalid}") String mobile,
        @Size(max = 254, message = "{hrm.request.invalid}") String email,
        @Size(max = 32, message = "{hrm.request.invalid}") String idType,
        @Size(max = 128, message = "{hrm.request.invalid}") String idNo,
        @Min(value = 0, message = "{hrm.request.invalid}") Integer version) {

    /**
     * 生成脱敏字符串，避免日志回显证件号。
     *
     * @return 脱敏后的字段摘要
     */
    @Override
    public String toString() {
        return "ProfileUpsertRequest[genderCode=" + genderCode + ", birthDate=" + birthDate + ", mobile=" + mobile
                + ", email=" + email + ", idType=" + idType + ", idNo=***, version=" + version + "]";
    }
}
