package com.snail.erp.common.infrastructure.persistence.mapper.file;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.file.FileObjectPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 文件对象 Mapper；自定义查询显式带 tenant_id，防止跨租户访问。
 */
@Mapper
public interface FileObjectMapper extends BaseMapper<FileObjectPo> {

    /**
     * 按租户与主键查询文件元数据，跨租户不可见。
     *
     * @param tenantId 租户 ID
     * @param id 文件对象 ID
     * @return 文件对象或 null
     */
    @Select("SELECT * FROM common_file_object WHERE tenant_id = #{tenantId} AND id = #{id}")
    FileObjectPo selectByIdAndTenant(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 按租户与主键加行锁查询，串行化完成确认、绑定、删除与清理。
     *
     * @param tenantId 租户 ID
     * @param id 文件对象 ID
     * @return 加锁后的文件对象或 null
     */
    @Select("SELECT * FROM common_file_object WHERE tenant_id = #{tenantId} AND id = #{id} FOR UPDATE")
    FileObjectPo selectByIdAndTenantForUpdate(@Param("tenantId") long tenantId, @Param("id") long id);
}
