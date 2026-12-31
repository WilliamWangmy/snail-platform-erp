package com.snail.platform.hrm.infrastructure.persistence.repository;

import com.snail.platform.hrm.application.domain.EmployeeProfileData;
import com.snail.platform.hrm.application.repository.EmployeeProfileRepository;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistence;
import com.snail.platform.hrm.infrastructure.persistence.mapper.employee.EmployeeProfileMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.EmployeeProfilePo;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/**
 * 员工敏感资料仓库实现。
 */
@Component
public class EmployeeProfileRepositoryImpl implements EmployeeProfileRepository {

    /** HRM 持久化入口。 */
    private final HrmPersistence persistence;

    /** 创建敏感资料仓库实现。 */
    public EmployeeProfileRepositoryImpl(HrmPersistence persistence) {
        this.persistence = persistence;
    }

    /** 获取敏感资料 Mapper。 */
    private EmployeeProfileMapper mapper() {
        return persistence.mapper(EmployeeProfileMapper.class);
    }

    @Override
    public EmployeeProfileData findByEmployeeId(long tenantId, long employeeId) {
        return HrmRepositoryConverter.toData(mapper().selectByEmployeeId(tenantId, employeeId));
    }

    @Override
    public EmployeeProfileData lockByEmployeeId(long tenantId, long employeeId) {
        return HrmRepositoryConverter.toData(mapper().selectByEmployeeIdForUpdate(tenantId, employeeId));
    }

    @Override
    public EmployeeProfileData insert(EmployeeProfileData profile) {
        EmployeeProfilePo po = HrmRepositoryConverter.toPo(profile);
        mapper().insert(po);
        return HrmRepositoryConverter.toData(po);
    }

    @Override
    public int updateProfile(long tenantId, long id, int version, String genderCode, LocalDate birthDate,
                             String mobile, String email, String idType, byte[] idNoCipher, String idNoHash,
                             long updaterId, Instant updateTime) {
        return mapper().updateProfile(tenantId, id, version, genderCode, birthDate, mobile, email,
                idType, idNoCipher, idNoHash, updaterId, updateTime, null);
    }
}
