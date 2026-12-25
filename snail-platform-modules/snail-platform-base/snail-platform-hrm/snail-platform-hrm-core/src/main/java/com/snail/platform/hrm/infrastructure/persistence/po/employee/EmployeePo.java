package com.snail.platform.hrm.infrastructure.persistence.po.employee;

import com.snail.platform.hrm.infrastructure.persistence.po.common.AuditablePo;

import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 员工自然人主档持久化对象，对应 hrm_employee；再次入职复用同一行。
 */
@TableName("hrm_employee")
public class EmployeePo extends AuditablePo {

    /** 工号，租户内唯一且创建后不可变。 */
    private String employeeNo;

    /** 规范姓名，只存一份，不做多语言拆分。 */
    private String name;

    public String getEmployeeNo() {
        return employeeNo;
    }

    public void setEmployeeNo(String employeeNo) {
        this.employeeNo = employeeNo;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
