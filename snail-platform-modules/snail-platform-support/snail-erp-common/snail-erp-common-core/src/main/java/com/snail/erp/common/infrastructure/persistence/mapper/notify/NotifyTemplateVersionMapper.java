package com.snail.erp.common.infrastructure.persistence.mapper.notify;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyTemplateVersionPo;
import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 通知模板版本 Mapper；状态迁移使用带版本号/原状态的条件更新。
 */
@Mapper
public interface NotifyTemplateVersionMapper extends BaseMapper<NotifyTemplateVersionPo> {

    /**
     * 按租户与主键查询版本。
     *
     * @param tenantId 租户 ID
     * @param id 版本主键
     * @return 版本或 null
     */
    @Select("SELECT * FROM common_notify_template_version WHERE tenant_id = #{tenantId} AND id = #{id}")
    NotifyTemplateVersionPo selectByIdAndTenant(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 按模板与版本号查询版本。
     *
     * @param tenantId 租户 ID
     * @param templateId 模板头 ID
     * @param versionNo 版本号
     * @return 版本或 null
     */
    @Select("SELECT * FROM common_notify_template_version WHERE tenant_id = #{tenantId} "
            + "AND template_id = #{templateId} AND version_no = #{versionNo}")
    NotifyTemplateVersionPo selectByTemplateAndNo(@Param("tenantId") long tenantId,
                                                  @Param("templateId") long templateId,
                                                  @Param("versionNo") int versionNo);

    /**
     * 查询模板下全部版本。
     *
     * @param tenantId 租户 ID
     * @param templateId 模板头 ID
     * @return 版本列表
     */
    @Select("SELECT * FROM common_notify_template_version WHERE tenant_id = #{tenantId} "
            + "AND template_id = #{templateId} ORDER BY version_no ASC")
    List<NotifyTemplateVersionPo> selectListByTemplate(@Param("tenantId") long tenantId,
                                                       @Param("templateId") long templateId);

    /**
     * 查询模板当前最大版本号，无版本时返回 0。
     *
     * @param tenantId 租户 ID
     * @param templateId 模板头 ID
     * @return 最大版本号
     */
    @Select("SELECT COALESCE(MAX(version_no), 0) FROM common_notify_template_version "
            + "WHERE tenant_id = #{tenantId} AND template_id = #{templateId}")
    int selectMaxVersionNo(@Param("tenantId") long tenantId, @Param("templateId") long templateId);

    /**
     * 查询模板下指定状态的版本。
     *
     * @param tenantId 租户 ID
     * @param templateId 模板头 ID
     * @param status 状态
     * @return 版本列表
     */
    @Select("SELECT * FROM common_notify_template_version WHERE tenant_id = #{tenantId} "
            + "AND template_id = #{templateId} AND status = #{status} ORDER BY version_no DESC")
    List<NotifyTemplateVersionPo> selectByTemplateAndStatus(@Param("tenantId") long tenantId,
                                                            @Param("templateId") long templateId,
                                                            @Param("status") String status);

    /**
     * 将模板下所有 PUBLISHED 版本退役（发布新版本时调用）。
     *
     * @param tenantId 租户 ID
     * @param templateId 模板头 ID
     * @param actorId 操作者 ID
     * @param actorName 操作者姓名
     * @param now 当前时刻
     * @return 更新行数
     */
    @Update("UPDATE common_notify_template_version SET status = 'RETIRED', updater_id = #{actorId}, "
            + "updater_name = #{actorName}, update_time = #{now}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND template_id = #{templateId} AND status = 'PUBLISHED'")
    int retirePublished(@Param("tenantId") long tenantId, @Param("templateId") long templateId,
                        @Param("actorId") long actorId, @Param("actorName") String actorName,
                        @Param("now") Instant now);

    /**
     * CAS 将 DRAFT 版本发布为 PUBLISHED；版本号不匹配或状态已变化时返回 0。
     *
     * @param tenantId 租户 ID
     * @param id 版本主键
     * @param expectedVersion 期望的乐观锁版本
     * @param actorId 发布人 ID
     * @param actorName 发布人姓名
     * @param now 发布时间
     * @return 更新行数
     */
    @Update("UPDATE common_notify_template_version SET status = 'PUBLISHED', published_by_id = #{actorId}, "
            + "published_by_name = #{actorName}, published_at = #{now}, updater_id = #{actorId}, "
            + "updater_name = #{actorName}, update_time = #{now}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND status = 'DRAFT' AND version = #{expectedVersion}")
    int publishDraft(@Param("tenantId") long tenantId, @Param("id") long id,
                     @Param("expectedVersion") int expectedVersion, @Param("actorId") long actorId,
                     @Param("actorName") String actorName, @Param("now") Instant now);

    /**
     * CAS 更新 DRAFT 版本的内容版本号。
     *
     * @param tenantId 租户 ID
     * @param id 版本主键
     * @param variableSchema 变量 schema（可为 null）
     * @param expectedVersion 期望的乐观锁版本
     * @param actorId 操作者 ID
     * @param actorName 操作者姓名
     * @param now 当前时刻
     * @return 更新行数
     */
    @Update("UPDATE common_notify_template_version SET variable_schema = #{variableSchema}, "
            + "updater_id = #{actorId}, updater_name = #{actorName}, update_time = #{now}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND status = 'DRAFT' AND version = #{expectedVersion}")
    int updateDraft(@Param("tenantId") long tenantId, @Param("id") long id,
                    @Param("variableSchema") String variableSchema, @Param("expectedVersion") int expectedVersion,
                    @Param("actorId") long actorId, @Param("actorName") String actorName,
                    @Param("now") Instant now);
}
