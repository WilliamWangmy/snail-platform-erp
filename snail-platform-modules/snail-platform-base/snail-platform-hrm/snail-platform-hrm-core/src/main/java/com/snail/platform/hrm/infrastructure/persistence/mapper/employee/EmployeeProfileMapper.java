package com.snail.platform.hrm.infrastructure.persistence.mapper.employee;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.EmployeeProfilePo;
import java.time.Instant;
import java.time.LocalDate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 员工敏感资料数据访问；证件号密文与摘要成对写入。
 */
@Mapper
public interface EmployeeProfileMapper extends BaseMapper<EmployeeProfilePo> {

    /** 按员工查询未删除档案。 */
    EmployeeProfilePo selectByEmployeeId(@Param("tenantId") long tenantId, @Param("employeeId") long employeeId);

    /** 按员工锁定档案，避免并发 upsert 覆盖。 */
    EmployeeProfilePo selectByEmployeeIdForUpdate(@Param("tenantId") long tenantId,
                                                  @Param("employeeId") long employeeId);

    /** 乐观锁更新全部资料字段、密文/摘要与更新审计。 */
    int updateProfile(@Param("tenantId") long tenantId, @Param("id") long id, @Param("version") int version,
                      @Param("genderCode") String genderCode, @Param("birthDate") LocalDate birthDate,
                      @Param("mobile") String mobile, @Param("email") String email,
                      @Param("idType") String idType, @Param("idNoCipher") byte[] idNoCipher,
                      @Param("idNoHash") String idNoHash, @Param("updaterId") long updaterId,
                      @Param("updateTime") Instant updateTime, @Param("et") Object et);
}
