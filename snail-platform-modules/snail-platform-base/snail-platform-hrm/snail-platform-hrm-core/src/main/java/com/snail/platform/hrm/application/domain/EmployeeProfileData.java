package com.snail.platform.hrm.application.domain;

import java.time.LocalDate;

/**
 * 应用层员工敏感资料数据；证件号仅保留密文信封与摘要，不暴露明文。
 */
public class EmployeeProfileData extends AuditableData {

    /** 员工 ID。 */
    private Long employeeId;
    /** 性别编码。 */
    private String genderCode;
    /** 出生日期。 */
    private LocalDate birthDate;
    /** 手机号。 */
    private String mobile;
    /** 电子邮箱。 */
    private String email;
    /** 证件类型编码。 */
    private String idType;
    /** 证件号密文信封。 */
    private byte[] idNoCipher;
    /** 证件号 HMAC 摘要。 */
    private String idNoHash;

    public Long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Long employeeId) {
        this.employeeId = employeeId;
    }

    public String getGenderCode() {
        return genderCode;
    }

    public void setGenderCode(String genderCode) {
        this.genderCode = genderCode;
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }

    public void setBirthDate(LocalDate birthDate) {
        this.birthDate = birthDate;
    }

    public String getMobile() {
        return mobile;
    }

    public void setMobile(String mobile) {
        this.mobile = mobile;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getIdType() {
        return idType;
    }

    public void setIdType(String idType) {
        this.idType = idType;
    }

    public byte[] getIdNoCipher() {
        return idNoCipher;
    }

    public void setIdNoCipher(byte[] idNoCipher) {
        this.idNoCipher = idNoCipher;
    }

    public String getIdNoHash() {
        return idNoHash;
    }

    public void setIdNoHash(String idNoHash) {
        this.idNoHash = idNoHash;
    }
}
