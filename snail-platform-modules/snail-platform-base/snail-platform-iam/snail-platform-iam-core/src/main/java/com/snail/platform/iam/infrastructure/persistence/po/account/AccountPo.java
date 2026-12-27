package com.snail.platform.iam.infrastructure.persistence.po.account;

import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.iam.infrastructure.persistence.po.common.AuditablePo;

/**
 * 账号主档持久化对象，对应 iam_account；同一租户内 username/keycloak_sub/employee_id 唯一。
 */
@TableName("iam_account")
public class AccountPo extends AuditablePo {

    /** 登录名，租户内唯一且创建后不可变。 */
    private String username;

    /** 显示名，1-64 字符，与 §8.4 display_name 声明同源。 */
    private String displayName;

    /** 账号类型编码（INTERNAL/EXTERNAL/SERVICE）。 */
    private String accountType;

    /** 账号状态编码（PENDING_ACTIVATION/ACTIVE/DISABLED/LOCKED）。 */
    private String status;

    /** Keycloak 主体标识，租户内唯一，可空（待激活账号可能尚未登录）。 */
    private String keycloakSub;

    /** HRM 员工逻辑引用，跨 Schema 不建外键。 */
    private Long employeeId;

    /** HRM 工号快照。 */
    private String employeeNo;

    /** 邮箱，可空。 */
    private String email;

    /** 展示语言偏好（BCP 47），不参与授权判定。 */
    private String locale;

    /** 展示时区偏好，不参与授权判定。 */
    private String timeZone;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getAccountType() {
        return accountType;
    }

    public void setAccountType(String accountType) {
        this.accountType = accountType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getKeycloakSub() {
        return keycloakSub;
    }

    public void setKeycloakSub(String keycloakSub) {
        this.keycloakSub = keycloakSub;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Long employeeId) {
        this.employeeId = employeeId;
    }

    public String getEmployeeNo() {
        return employeeNo;
    }

    public void setEmployeeNo(String employeeNo) {
        this.employeeNo = employeeNo;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getLocale() {
        return locale;
    }

    public void setLocale(String locale) {
        this.locale = locale;
    }

    public String getTimeZone() {
        return timeZone;
    }

    public void setTimeZone(String timeZone) {
        this.timeZone = timeZone;
    }
}
