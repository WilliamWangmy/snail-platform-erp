package com.snail.platform.hrm.infrastructure.persistence.repository;

import com.snail.platform.hrm.application.domain.AssignmentData;
import com.snail.platform.hrm.application.domain.AuditableData;
import com.snail.platform.hrm.application.domain.EmployeeChangeData;
import com.snail.platform.hrm.application.domain.EmployeeData;
import com.snail.platform.hrm.application.domain.EmployeeProfileData;
import com.snail.platform.hrm.application.domain.EmploymentData;
import com.snail.platform.hrm.application.domain.I18nNameData;
import com.snail.platform.hrm.application.domain.OrganizationData;
import com.snail.platform.hrm.application.domain.PositionData;
import com.snail.platform.hrm.infrastructure.persistence.po.change.EmployeeChangePo;
import com.snail.platform.hrm.infrastructure.persistence.po.common.AuditablePo;
import com.snail.platform.hrm.infrastructure.persistence.po.common.I18nNamePo;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.AssignmentPo;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.EmployeePo;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.EmployeeProfilePo;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.EmploymentPo;
import com.snail.platform.hrm.infrastructure.persistence.po.organization.OrganizationPo;
import com.snail.platform.hrm.infrastructure.persistence.po.position.PositionPo;

/**
 * 持久化对象与应用层数据对象转换器：隔离 PO 结构，供各仓库复用。
 */
final class HrmRepositoryConverter {

    /** 工具类禁止实例化。 */
    private HrmRepositoryConverter() {
    }

    /** 复制公共审计字段到应用层数据。 */
    private static void copyAudit(AuditablePo po, AuditableData data) {
        data.setId(po.getId());
        data.setTenantId(po.getTenantId());
        data.setCreatorId(po.getCreatorId());
        data.setCreatorName(po.getCreatorName());
        data.setCreateTime(po.getCreateTime());
        data.setUpdaterId(po.getUpdaterId());
        data.setUpdateTime(po.getUpdateTime());
        data.setVersion(po.getVersion());
    }

    /** 复制公共审计字段到持久化对象。 */
    private static void copyAudit(AuditableData data, AuditablePo po) {
        po.setId(data.getId());
        po.setTenantId(data.getTenantId());
        po.setCreatorId(data.getCreatorId());
        po.setCreatorName(data.getCreatorName());
        po.setCreateTime(data.getCreateTime());
        po.setUpdaterId(data.getUpdaterId());
        po.setUpdateTime(data.getUpdateTime());
        po.setVersion(data.getVersion());
    }

    /** 组织 PO 转应用层数据。 */
    static OrganizationData toData(OrganizationPo po) {
        if (po == null) {
            return null;
        }
        OrganizationData data = new OrganizationData();
        copyAudit(po, data);
        data.setParentId(po.getParentId());
        data.setOrgType(po.getOrgType());
        data.setCode(po.getCode());
        data.setStatus(po.getStatus());
        data.setSortOrder(po.getSortOrder());
        return data;
    }

    /** 组织应用层数据转 PO。 */
    static OrganizationPo toPo(OrganizationData data) {
        OrganizationPo po = new OrganizationPo();
        copyAudit(data, po);
        po.setParentId(data.getParentId());
        po.setOrgType(data.getOrgType());
        po.setCode(data.getCode());
        po.setStatus(data.getStatus());
        po.setSortOrder(data.getSortOrder());
        return po;
    }

    /** 岗位 PO 转应用层数据。 */
    static PositionData toData(PositionPo po) {
        if (po == null) {
            return null;
        }
        PositionData data = new PositionData();
        copyAudit(po, data);
        data.setOrgId(po.getOrgId());
        data.setCode(po.getCode());
        data.setStatus(po.getStatus());
        data.setSortOrder(po.getSortOrder());
        return data;
    }

    /** 岗位应用层数据转 PO。 */
    static PositionPo toPo(PositionData data) {
        PositionPo po = new PositionPo();
        copyAudit(data, po);
        po.setOrgId(data.getOrgId());
        po.setCode(data.getCode());
        po.setStatus(data.getStatus());
        po.setSortOrder(data.getSortOrder());
        return po;
    }

    /** 员工 PO 转应用层数据。 */
    static EmployeeData toData(EmployeePo po) {
        if (po == null) {
            return null;
        }
        EmployeeData data = new EmployeeData();
        copyAudit(po, data);
        data.setEmployeeNo(po.getEmployeeNo());
        data.setName(po.getName());
        return data;
    }

    /** 员工应用层数据转 PO。 */
    static EmployeePo toPo(EmployeeData data) {
        EmployeePo po = new EmployeePo();
        copyAudit(data, po);
        po.setEmployeeNo(data.getEmployeeNo());
        po.setName(data.getName());
        return po;
    }

    /** 雇佣 PO 转应用层数据。 */
    static EmploymentData toData(EmploymentPo po) {
        if (po == null) {
            return null;
        }
        EmploymentData data = new EmploymentData();
        copyAudit(po, data);
        data.setEmployeeId(po.getEmployeeId());
        data.setLegalEntityId(po.getLegalEntityId());
        data.setEmploymentType(po.getEmploymentType());
        data.setEmploymentStatus(po.getEmploymentStatus());
        data.setProbationEndDate(po.getProbationEndDate());
        data.setStartDate(po.getStartDate());
        data.setEndDate(po.getEndDate());
        return data;
    }

    /** 雇佣应用层数据转 PO。 */
    static EmploymentPo toPo(EmploymentData data) {
        EmploymentPo po = new EmploymentPo();
        copyAudit(data, po);
        po.setEmployeeId(data.getEmployeeId());
        po.setLegalEntityId(data.getLegalEntityId());
        po.setEmploymentType(data.getEmploymentType());
        po.setEmploymentStatus(data.getEmploymentStatus());
        po.setProbationEndDate(data.getProbationEndDate());
        po.setStartDate(data.getStartDate());
        po.setEndDate(data.getEndDate());
        return po;
    }

    /** 任职 PO 转应用层数据。 */
    static AssignmentData toData(AssignmentPo po) {
        if (po == null) {
            return null;
        }
        AssignmentData data = new AssignmentData();
        copyAudit(po, data);
        data.setEmployeeId(po.getEmployeeId());
        data.setEmploymentId(po.getEmploymentId());
        data.setOrgId(po.getOrgId());
        data.setPositionId(po.getPositionId());
        data.setIsPrimary(po.getIsPrimary());
        data.setReportToAssignmentId(po.getReportToAssignmentId());
        data.setValidFrom(po.getValidFrom());
        data.setValidTo(po.getValidTo());
        return data;
    }

    /** 任职应用层数据转 PO。 */
    static AssignmentPo toPo(AssignmentData data) {
        AssignmentPo po = new AssignmentPo();
        copyAudit(data, po);
        po.setEmployeeId(data.getEmployeeId());
        po.setEmploymentId(data.getEmploymentId());
        po.setOrgId(data.getOrgId());
        po.setPositionId(data.getPositionId());
        po.setIsPrimary(data.getIsPrimary());
        po.setReportToAssignmentId(data.getReportToAssignmentId());
        po.setValidFrom(data.getValidFrom());
        po.setValidTo(data.getValidTo());
        return po;
    }

    /** 敏感资料 PO 转应用层数据。 */
    static EmployeeProfileData toData(EmployeeProfilePo po) {
        if (po == null) {
            return null;
        }
        EmployeeProfileData data = new EmployeeProfileData();
        copyAudit(po, data);
        data.setEmployeeId(po.getEmployeeId());
        data.setGenderCode(po.getGenderCode());
        data.setBirthDate(po.getBirthDate());
        data.setMobile(po.getMobile());
        data.setEmail(po.getEmail());
        data.setIdType(po.getIdType());
        data.setIdNoCipher(po.getIdNoCipher());
        data.setIdNoHash(po.getIdNoHash());
        return data;
    }

    /** 敏感资料应用层数据转 PO。 */
    static EmployeeProfilePo toPo(EmployeeProfileData data) {
        EmployeeProfilePo po = new EmployeeProfilePo();
        copyAudit(data, po);
        po.setEmployeeId(data.getEmployeeId());
        po.setGenderCode(data.getGenderCode());
        po.setBirthDate(data.getBirthDate());
        po.setMobile(data.getMobile());
        po.setEmail(data.getEmail());
        po.setIdType(data.getIdType());
        po.setIdNoCipher(data.getIdNoCipher());
        po.setIdNoHash(data.getIdNoHash());
        return po;
    }

    /** 多语言名称 PO 转应用层数据。 */
    static I18nNameData toData(I18nNamePo po) {
        if (po == null) {
            return null;
        }
        I18nNameData data = new I18nNameData();
        copyAudit(po, data);
        data.setResourceType(po.getResourceType());
        data.setResourceId(po.getResourceId());
        data.setLocale(po.getLocale());
        data.setName(po.getName());
        return data;
    }

    /** 多语言名称应用层数据转 PO。 */
    static I18nNamePo toPo(I18nNameData data) {
        I18nNamePo po = new I18nNamePo();
        copyAudit(data, po);
        po.setResourceType(data.getResourceType());
        po.setResourceId(data.getResourceId());
        po.setLocale(data.getLocale());
        po.setName(data.getName());
        return po;
    }

    /** 异动流水 PO 转应用层数据。 */
    static EmployeeChangeData toData(EmployeeChangePo po) {
        if (po == null) {
            return null;
        }
        EmployeeChangeData data = new EmployeeChangeData();
        data.setId(po.getId());
        data.setTenantId(po.getTenantId());
        data.setEmployeeId(po.getEmployeeId());
        data.setChangeType(po.getChangeType());
        data.setEffectiveDate(po.getEffectiveDate());
        data.setRequestId(po.getRequestId());
        data.setFromEmploymentId(po.getFromEmploymentId());
        data.setToEmploymentId(po.getToEmploymentId());
        data.setFromPrimaryAssignmentId(po.getFromPrimaryAssignmentId());
        data.setToPrimaryAssignmentId(po.getToPrimaryAssignmentId());
        data.setFromStatus(po.getFromStatus());
        data.setToStatus(po.getToStatus());
        data.setReasonCode(po.getReasonCode());
        data.setRemark(po.getRemark());
        data.setCreatorId(po.getCreatorId());
        data.setCreatorName(po.getCreatorName());
        data.setCreateTime(po.getCreateTime());
        return data;
    }

    /** 异动流水应用层数据转 PO。 */
    static EmployeeChangePo toPo(EmployeeChangeData data) {
        EmployeeChangePo po = new EmployeeChangePo();
        po.setId(data.getId());
        po.setTenantId(data.getTenantId());
        po.setEmployeeId(data.getEmployeeId());
        po.setChangeType(data.getChangeType());
        po.setEffectiveDate(data.getEffectiveDate());
        po.setRequestId(data.getRequestId());
        po.setFromEmploymentId(data.getFromEmploymentId());
        po.setToEmploymentId(data.getToEmploymentId());
        po.setFromPrimaryAssignmentId(data.getFromPrimaryAssignmentId());
        po.setToPrimaryAssignmentId(data.getToPrimaryAssignmentId());
        po.setFromStatus(data.getFromStatus());
        po.setToStatus(data.getToStatus());
        po.setReasonCode(data.getReasonCode());
        po.setRemark(data.getRemark());
        po.setCreatorId(data.getCreatorId());
        po.setCreatorName(data.getCreatorName());
        po.setCreateTime(data.getCreateTime());
        return po;
    }
}
