package com.snail.erp.common.infrastructure.persistence.mapper.notify;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyTemplateI18nPo;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 通知模板多语言内容 Mapper。
 */
@Mapper
public interface NotifyTemplateI18nMapper extends BaseMapper<NotifyTemplateI18nPo> {

    /**
     * 查询某版本全部语言内容。
     *
     * @param tenantId 租户 ID
     * @param versionId 版本 ID
     * @return 语言内容列表
     */
    @Select("SELECT * FROM common_notify_template_i18n WHERE tenant_id = #{tenantId} "
            + "AND version_id = #{versionId} ORDER BY locale ASC")
    List<NotifyTemplateI18nPo> selectByVersion(@Param("tenantId") long tenantId, @Param("versionId") long versionId);

    /**
     * 删除某版本全部语言内容（仅草稿版本整体替换时调用）。
     *
     * @param tenantId 租户 ID
     * @param versionId 版本 ID
     * @return 删除行数
     */
    @Delete("DELETE FROM common_notify_template_i18n WHERE tenant_id = #{tenantId} AND version_id = #{versionId}")
    int deleteByVersion(@Param("tenantId") long tenantId, @Param("versionId") long versionId);
}
