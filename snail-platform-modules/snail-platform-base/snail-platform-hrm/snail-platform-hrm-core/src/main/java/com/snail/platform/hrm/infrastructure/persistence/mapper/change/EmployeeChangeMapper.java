package com.snail.platform.hrm.infrastructure.persistence.mapper.change;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.snail.platform.hrm.infrastructure.persistence.po.change.EmployeeChangePo;
import java.time.LocalDate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 只追加异动流水数据访问：仅提供新增（BaseMapper.insert）与查询，不提供更新删除 SQL。
 */
@Mapper
public interface EmployeeChangeMapper extends BaseMapper<EmployeeChangePo> {

    /** 按租户内幂等键查询已成功流水。 */
    EmployeeChangePo selectByRequestId(@Param("tenantId") long tenantId, @Param("requestId") String requestId);

    /** 统计员工指定生效日已有成功流水数量，用于同日多次异动拦截。 */
    int countByEmployeeAndEffectiveDate(@Param("tenantId") long tenantId,
                                        @Param("employeeId") long employeeId,
                                        @Param("effectiveDate") LocalDate effectiveDate);

    /** 分页查询员工异动时间线，固定按生效日与 ID 升序。 */
    IPage<EmployeeChangePo> selectChangePage(IPage<EmployeeChangePo> page,
                                             @Param("tenantId") long tenantId,
                                             @Param("employeeId") long employeeId,
                                             @Param("changeType") String changeType,
                                             @Param("fromDate") LocalDate fromDate,
                                             @Param("toDate") LocalDate toDate);
}
