package com.snail.platform.hrm.application.domain;

/**
 * 应用层员工主档。
 */
public class EmployeeData extends AuditableData {

    /** 工号。 */
    private String employeeNo;
    /** 规范姓名。 */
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
