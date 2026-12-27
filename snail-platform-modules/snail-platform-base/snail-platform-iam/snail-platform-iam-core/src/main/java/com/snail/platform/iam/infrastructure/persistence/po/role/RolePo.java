package com.snail.platform.iam.infrastructure.persistence.po.role;

import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.iam.infrastructure.persistence.po.common.AuditablePo;

/**
 * 角色主档持久化对象，对应 iam_role；角色名不是权限码，不产生隐式放行。
 */
@TableName("iam_role")
public class RolePo extends AuditablePo {

    /** 角色编码，租户内唯一且创建后不可变。 */
    private String code;

    /** 显示名。 */
    private String name;

    /** 默认数据范围类型（ALL/SELF/DEPARTMENT/DEPARTMENT_WITH_CHILDREN/ORGANIZATIONS/CUSTOMERS）。 */
    private String dataScopeDefault;

    /** 启停状态（ENABLED/DISABLED）。 */
    private String status;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDataScopeDefault() {
        return dataScopeDefault;
    }

    public void setDataScopeDefault(String dataScopeDefault) {
        this.dataScopeDefault = dataScopeDefault;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
