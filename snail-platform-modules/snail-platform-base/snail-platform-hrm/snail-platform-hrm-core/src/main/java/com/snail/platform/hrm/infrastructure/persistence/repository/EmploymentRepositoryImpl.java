package com.snail.platform.hrm.infrastructure.persistence.repository;

import com.snail.platform.hrm.application.domain.EmploymentData;
import com.snail.platform.hrm.application.repository.EmploymentRepository;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistence;
import com.snail.platform.hrm.infrastructure.persistence.mapper.employee.EmploymentMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.EmploymentPo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 雇佣关系仓库实现。
 */
@Component
public class EmploymentRepositoryImpl implements EmploymentRepository {

    /** HRM 持久化入口。 */
    private final HrmPersistence persistence;

    /** 创建雇佣仓库实现。 */
    public EmploymentRepositoryImpl(HrmPersistence persistence) {
        this.persistence = persistence;
    }

    /** 获取雇佣 Mapper。 */
    private EmploymentMapper mapper() {
        return persistence.mapper(EmploymentMapper.class);
    }

    @Override
    public EmploymentData findById(long tenantId, long id) {
        return HrmRepositoryConverter.toData(mapper().selectCurrentById(tenantId, id));
    }

    @Override
    public List<EmploymentData> findByEmployeeId(long tenantId, long employeeId) {
        return mapper().selectByEmployeeId(tenantId, employeeId).stream()
                .map(HrmRepositoryConverter::toData).toList();
    }

    @Override
    public List<EmploymentData> lockByEmployeeId(long tenantId, long employeeId) {
        return mapper().selectByEmployeeIdForUpdate(tenantId, employeeId).stream()
                .map(HrmRepositoryConverter::toData).toList();
    }

    @Override
    public int countPriorEmployments(long tenantId, long employeeId, long toEmploymentId) {
        return mapper().countPriorEmployments(tenantId, employeeId, toEmploymentId);
    }

    @Override
    public EmploymentData insert(EmploymentData employment) {
        EmploymentPo po = HrmRepositoryConverter.toPo(employment);
        mapper().insert(po);
        return HrmRepositoryConverter.toData(po);
    }

    @Override
    public int updateStatusAndEndDate(long tenantId, long id, int version, String status, LocalDate endDate,
                                      long updaterId, Instant updateTime) {
        return mapper().updateStatusAndEndDate(tenantId, id, version, status, endDate, updaterId, updateTime, null);
    }
}
