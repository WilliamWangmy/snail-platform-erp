package com.snail.erp.common.application.repository;

import com.snail.erp.common.application.notify.model.NotifyTemplateData;
import com.snail.erp.common.application.notify.model.NotifyTemplateI18nData;
import com.snail.erp.common.application.notify.model.NotifyTemplateVersionData;
import com.snail.platform.framework.core.response.PageResult;
import java.time.Instant;
import java.util.List;

/**
 * 通知模板（模板头、版本、多语言内容）持久化仓库接口。
 */
public interface NotifyTemplateRepository {

    /**
     * 按模板编码与通道查询模板头。
     *
     * @param tenantId 租户 ID
     * @param templateCode 模板编码
     * @param channel 通道
     * @return 模板数据，不存在时返回 null
     */
    NotifyTemplateData selectByCodeAndChannel(long tenantId, String templateCode, String channel);

    /**
     * 新增模板头，并回填主键。
     *
     * @param data 模板数据
     */
    void insertTemplate(NotifyTemplateData data);

    /**
     * 分页查询模板头。
     *
     * @param tenantId 租户 ID
     * @param templateCode 模板编码模糊过滤（可选）
     * @param channel 通道精确过滤（可选）
     * @param category 分类精确过滤（可选）
     * @param status 状态精确过滤（可选）
     * @param page 页码
     * @param size 每页条数
     * @return 分页结果
     */
    PageResult<NotifyTemplateData> pageTemplates(long tenantId, String templateCode, String channel, String category,
                                                 String status, int page, int size);

    /**
     * 按主键查询模板头。
     *
     * @param tenantId 租户 ID
     * @param id 模板主键
     * @return 模板数据，不存在时返回 null
     */
    NotifyTemplateData selectByIdAndTenant(long tenantId, long id);

    /**
     * 按主键加锁查询模板头。
     *
     * @param tenantId 租户 ID
     * @param id 模板主键
     * @return 模板数据，不存在时返回 null
     */
    NotifyTemplateData selectByIdAndTenantForUpdate(long tenantId, long id);

    /**
     * 更新模板头。
     *
     * @param data 模板数据
     */
    void updateTemplate(NotifyTemplateData data);

    /**
     * 查询模板当前最大版本号。
     *
     * @param tenantId 租户 ID
     * @param templateId 模板主键
     * @return 最大版本号，无版本时返回 0
     */
    int selectMaxVersionNo(long tenantId, long templateId);

    /**
     * 新增模板版本，并回填主键。
     *
     * @param data 版本数据
     */
    void insertVersion(NotifyTemplateVersionData data);

    /**
     * 按版本号更新草稿版本。
     *
     * @return 更新行数
     */
    int updateDraftVersion(long tenantId, long versionId, String variableSchema, int expectedVersion, long actorId,
                           String actorName, Instant now);

    /**
     * 按主键查询版本。
     *
     * @return 版本数据，不存在时返回 null
     */
    NotifyTemplateVersionData selectVersionByIdAndTenant(long tenantId, long versionId);

    /**
     * 退役模板已发布版本。
     *
     * @return 更新行数
     */
    int retirePublishedVersions(long tenantId, long templateId, long actorId, String actorName, Instant now);

    /**
     * 按版本号发布草稿版本。
     *
     * @return 更新行数
     */
    int publishDraftVersion(long tenantId, long versionId, int expectedVersion, long actorId, String actorName,
                            Instant now);

    /**
     * 按模板与版本号查询版本。
     *
     * @return 版本数据，不存在时返回 null
     */
    NotifyTemplateVersionData selectVersionByTemplateAndNo(long tenantId, long templateId, int versionNo);

    /**
     * 查询模板全部版本（按版本号升序）。
     *
     * @return 版本列表
     */
    List<NotifyTemplateVersionData> listVersionsByTemplate(long tenantId, long templateId);

    /**
     * 新增版本多语言内容。
     *
     * @param data 多语言内容数据
     */
    void insertI18n(NotifyTemplateI18nData data);

    /**
     * 查询版本多语言内容列表。
     *
     * @return 多语言内容列表
     */
    List<NotifyTemplateI18nData> listI18nByVersion(long tenantId, long versionId);

    /**
     * 删除版本多语言内容。
     *
     * @return 删除行数
     */
    int deleteI18nByVersion(long tenantId, long versionId);

    /**
     * 查询租户下模板使用到的去重分类列表。
     *
     * @param tenantId 租户 ID
     * @return 分类列表
     */
    List<String> listDistinctCategories(long tenantId);
}
