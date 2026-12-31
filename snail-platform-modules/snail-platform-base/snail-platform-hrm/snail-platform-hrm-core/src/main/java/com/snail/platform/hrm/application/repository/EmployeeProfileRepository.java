package com.snail.platform.hrm.application.repository;

import com.snail.platform.hrm.application.domain.EmployeeProfileData;
import java.time.Instant;
import java.time.LocalDate;

/**
 * 员工敏感资料仓库端口。
 */
public interface EmployeeProfileRepository {

    /** 按员工查询未删除档案。 */
    EmployeeProfileData findByEmployeeId(long tenantId, long employeeId);

    /** 按员工锁定档案。 */
    EmployeeProfileData lockByEmployeeId(long tenantId, long employeeId);

    /** 新增档案并返回含自增 ID 与审计字段的数据。 */
    EmployeeProfileData insert(EmployeeProfileData profile);

    /** 乐观锁更新全部资料字段、密文/摘要与更新审计。 */
    int updateProfile(long tenantId, long id, int version, String genderCode, LocalDate birthDate,
                      String mobile, String email, String idType, byte[] idNoCipher, String idNoHash,
                      long updaterId, Instant updateTime);
}
