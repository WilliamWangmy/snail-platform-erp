package com.snail.platform.hrm.infrastructure.persistence.po.employee;

import com.snail.platform.hrm.infrastructure.persistence.po.common.AuditablePo;

import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDate;

/**
 * 员工敏感资料持久化对象，对应 hrm_employee_profile；证件号只存密文信封与独立 HMAC 摘要。
 */
@TableName("hrm_employee_profile")
public class EmployeeProfilePo extends AuditablePo {

    /** 员工 ID，一对一关联。 */
    private Long employeeId;

    /** 性别稳定编码。 */
    private String genderCode;

    /** 出生日期。 */
    private LocalDate birthDate;

    /** 手机号。 */
    private String mobile;

    /** 电子邮箱。 */
    private String email;

    /** 证件类型稳定编码。 */
    private String idType;

    /** 证件号 AES-GCM 密文信封（含格式版本、密钥版本、随机 nonce 与认证标签）。 */
    private byte[] idNoCipher;

    /** 证件号独立 HMAC-SHA256 十六进制摘要，仅用于等值检索。 */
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
