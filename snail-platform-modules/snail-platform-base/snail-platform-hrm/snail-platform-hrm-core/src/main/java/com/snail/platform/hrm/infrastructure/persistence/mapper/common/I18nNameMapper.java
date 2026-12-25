package com.snail.platform.hrm.infrastructure.persistence.mapper.common;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.common.I18nNamePo;
import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 组织/岗位多语言名称数据访问；名称只增量更新或新增，不物理删除。
 */
@Mapper
public interface I18nNameMapper extends BaseMapper<I18nNamePo> {

    /** 查询单个资源的全部名称行。 */
    List<I18nNamePo> selectByResource(@Param("tenantId") long tenantId,
                                      @Param("resourceType") String resourceType,
                                      @Param("resourceId") long resourceId);

    /** 按资源集合批量查询名称行，避免列表 N+1 回表。 */
    List<I18nNamePo> selectByResources(@Param("tenantId") long tenantId,
                                       @Param("resourceType") String resourceType,
                                       @Param("resourceIds") List<Long> resourceIds);

    /** 更新名称文本、版本与更新审计。 */
    int updateName(@Param("tenantId") long tenantId, @Param("id") long id, @Param("name") String name,
                   @Param("updaterId") long updaterId, @Param("updateTime") Instant updateTime, @Param("et") Object et);
}
